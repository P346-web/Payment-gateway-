"use strict";

require("dotenv").config();

const crypto = require("crypto");
const express = require("express");
const cors = require("cors");
const helmet = require("helmet");
const QRCode = require("qrcode");
const admin = require("firebase-admin");

const {
  safeTimingEqual,
  generateOrderId,
  validateUtr,
  buildUpiIntentUri,
  signCheckoutToken,
  verifyCheckoutToken,
  signAdminSession,
  verifyAdminSession,
  extractUpiDetailsFromText,
} = require("./lib/security");

const {
  renderCheckoutPage,
  renderAdminDashboardPage,
  CHECKOUT_CLIENT_JS,
  ADMIN_CLIENT_JS,
} = require("./lib/views");

// ---------------------------------------------------------------------------
// Firebase Admin Initialization
// ---------------------------------------------------------------------------
function initFirebase() {
  if (admin.apps.length > 0) return admin.app();

  const rawJson = (process.env.FIREBASE_SERVICE_ACCOUNT_JSON || "").trim();
  if (rawJson) {
    const parsed = JSON.parse(rawJson);
    return admin.initializeApp({
      credential: admin.credential.cert(parsed),
    });
  }

  return admin.initializeApp();
}

initFirebase();
const db = admin.firestore();

// ---------------------------------------------------------------------------
// Configuration
// ---------------------------------------------------------------------------
const PORT = Number(process.env.PORT || 8080);
const PROVIDER = (process.env.GATEWAY_PROVIDER || "okwin_gateway").trim().toLowerCase();
const MERCHANT_UPI_ID = (process.env.MERCHANT_UPI_ID || "Merchant@nyes").trim();
const MERCHANT_NAME = (process.env.MERCHANT_NAME || "Okwin eSports").trim();
const PUBLIC_BASE_URL = (process.env.PUBLIC_BASE_URL || "").trim().replace(/\/+$/, "");
const ORDER_TIMEOUT_SECONDS = Math.max(60, Number(process.env.ORDER_TIMEOUT_SECONDS || 300));

const ADMIN_PANEL_SECRET = (process.env.ADMIN_PANEL_SECRET || "").trim();
const SIGNING_SECRET =
  (process.env.CHECKOUT_SIGNING_SECRET || "").trim() ||
  ADMIN_PANEL_SECRET ||
  (process.env.UPI_WEBHOOK_SECRET || "").trim() ||
  crypto.randomBytes(32).toString("hex");

const UPI_WEBHOOK_SECRET = (process.env.UPI_WEBHOOK_SECRET || "").trim();
const RAZORPAY_KEY_ID = (process.env.RAZORPAY_KEY_ID || "").trim();
const RAZORPAY_KEY_SECRET = (process.env.RAZORPAY_KEY_SECRET || "").trim();
const RAZORPAY_WEBHOOK_SECRET = (process.env.RAZORPAY_WEBHOOK_SECRET || "").trim();
const CASHFREE_APP_ID = (process.env.CASHFREE_APP_ID || "").trim();
const CASHFREE_SECRET_KEY = (process.env.CASHFREE_SECRET_KEY || "").trim();
const CASHFREE_ENV = (process.env.CASHFREE_ENV || "sandbox").trim().toLowerCase();

const app = express();
app.set("trust proxy", 1);
app.use(
  helmet({
    contentSecurityPolicy: {
      directives: {
        defaultSrc: ["'self'"],
        scriptSrc: ["'self'"],
        styleSrc: ["'self'", "'unsafe-inline'"],
        imgSrc: ["'self'", "data:"],
        connectSrc: ["'self'"],
        formAction: ["'self'"],
        upgradeInsecureRequests: null,
      },
    },
  })
);
app.use(cors());

app.use(
  express.json({
    limit: "256kb",
    verify: (req, _res, buf) => {
      req.rawBody = buf;
    },
  })
);

function resolveBaseUrl(req) {
  if (PUBLIC_BASE_URL) return PUBLIC_BASE_URL;
  const proto = req.headers["x-forwarded-proto"] || req.protocol || "https";
  const host = req.headers["x-forwarded-host"] || req.get("host") || "";
  return host ? `${proto}://${host}`.replace(/\/+$/, "") : "";
}

async function getDynamicMerchantConfig() {
  try {
    const genSnap = await db.collection("settings").doc("general").get();
    const data = genSnap.exists ? genSnap.data() || {} : {};
    return {
      upiId: String(data.upiId || MERCHANT_UPI_ID || "").trim(),
      appName: String(data.appName || MERCHANT_NAME || "Okwin eSports").trim(),
    };
  } catch (_err) {
    return { upiId: MERCHANT_UPI_ID, appName: MERCHANT_NAME };
  }
}

// ---------------------------------------------------------------------------
// Auth Middlewares
// ---------------------------------------------------------------------------
async function verifyFirebaseUser(req, res, next) {
  try {
    const authHeader = req.headers.authorization || "";
    if (!authHeader.startsWith("Bearer ")) {
      return res.status(401).json({ error: "Missing Authorization Bearer token" });
    }
    const idToken = authHeader.slice(7).trim();
    if (!idToken) {
      return res.status(401).json({ error: "Empty Firebase ID token" });
    }
    const decoded = await admin.auth().verifyIdToken(idToken);
    req.user = decoded;
    return next();
  } catch (_err) {
    return res.status(401).json({ error: "Invalid or expired Firebase ID token" });
  }
}

function verifyAdminAuth(req, res, next) {
  if (!ADMIN_PANEL_SECRET) {
    return res.status(503).json({
      error: "ADMIN_PANEL_SECRET is not configured on the gateway server",
    });
  }
  const authHeader = req.headers.authorization || "";
  if (!authHeader.startsWith("Bearer ")) {
    return res.status(401).json({ error: "Missing admin authorization token" });
  }
  const token = authHeader.slice(7).trim();
  if (!verifyAdminSession(SIGNING_SECRET, token)) {
    return res.status(401).json({ error: "Admin session expired or invalid" });
  }
  return next();
}

// ---------------------------------------------------------------------------
// Core Atomic Transactions
// ---------------------------------------------------------------------------
async function creditOrderSuccess({
  orderId,
  gatewayPaymentId = "",
  utr = "",
  provider = PROVIDER,
  rawNote = "",
}) {
  if (!orderId) throw new Error("orderId is required");
  const orderRef = db.collection("payment_orders").doc(orderId);

  return db.runTransaction(async (tx) => {
    const orderSnap = await tx.get(orderRef);
    if (!orderSnap.exists) {
      throw new Error(`Order ${orderId} not found`);
    }

    const order = orderSnap.data() || {};
    if (order.credited === true || order.status === "Success") {
      return { ...order, orderId, alreadyCredited: true };
    }
    if (order.status === "Cancelled") {
      return { ...order, orderId, rejectedBecauseCancelled: true };
    }

    const uid = order.userId;
    const amount = Number(order.amount || 0);
    if (!uid || amount <= 0) {
      throw new Error("Order has invalid userId or amount");
    }

    const cleanUtr = String(utr || order.utr || gatewayPaymentId || "").trim();
    if (/^\d{12}$/.test(cleanUtr)) {
      const utrLockRef = db.collection("utr_locks").doc(cleanUtr);
      const utrLockSnap = await tx.get(utrLockRef);
      if (utrLockSnap.exists && utrLockSnap.get("orderId") !== orderId) {
        throw new Error(`UTR ${cleanUtr} was already used for another order`);
      }
      tx.set(
        utrLockRef,
        {
          utr: cleanUtr,
          orderId,
          userId: uid,
          credited: true,
          updatedAt: new Date().toISOString(),
        },
        { merge: true }
      );
    }

    const userRef = db.collection("users").doc(uid);
    const userSnap = await tx.get(userRef);
    const nowIso = new Date().toISOString();

    const txnRef = db.collection("transactions").doc(`pg_${orderId}`);
    const notifRef = db.collection("notifications").doc(`notif_${orderId}`);

    const updateFields = {
      status: "Success",
      credited: true,
      gatewayPaymentId: gatewayPaymentId || order.gatewayPaymentId || cleanUtr || "",
      utr: cleanUtr,
      provider: provider || order.provider || PROVIDER,
      verifiedAt: nowIso,
      updatedAt: nowIso,
      failureReason: "",
    };
    if (rawNote) updateFields.rawNote = rawNote;

    tx.set(orderRef, updateFields, { merge: true });

    if (userSnap.exists) {
      const currentDeposit = Number(userSnap.get("wallets.deposit") || 0);
      tx.update(userRef, {
        "wallets.deposit": currentDeposit + amount,
      });
    }

    tx.set(
      txnRef,
      {
        userId: uid,
        userEmail: order.userEmail || "",
        orderId,
        type: "Deposit",
        amount,
        status: "Success",
        utr: updateFields.utr,
        gatewayPaymentId: updateFields.gatewayPaymentId,
        timestamp: nowIso,
      },
      { merge: true }
    );

    tx.set(
      notifRef,
      {
        userId: uid,
        title: "Deposit Successful",
        message: `₹${amount} verified automatically (Order ${orderId}) and added to your Deposit Wallet.`,
        type: "deposit",
        read: false,
        timestamp: nowIso,
      },
      { merge: true }
    );

    const pendingDepositsSnap = await db
      .collection("deposits")
      .where("orderId", "==", orderId)
      .where("status", "==", "Pending")
      .limit(5)
      .get();

    pendingDepositsSnap.forEach((doc) => {
      tx.update(doc.ref, {
        status: "Approved",
        approvedAt: nowIso,
        utr: updateFields.utr,
      });
    });

    return { ...order, ...updateFields, orderId };
  });
}

async function markOrderFailedOrExpired({ orderId, status = "Failed", reason = "" }) {
  const orderRef = db.collection("payment_orders").doc(orderId);
  const nowIso = new Date().toISOString();

  return db.runTransaction(async (tx) => {
    const snap = await tx.get(orderRef);
    if (!snap.exists) throw new Error(`Order ${orderId} not found`);
    const order = snap.data() || {};
    if (order.status === "Success" || order.credited === true || order.status === "Cancelled") {
      return { ...order, orderId };
    }

    const patch = {
      status,
      failureReason:
        reason ||
        (status === "Expired"
          ? "Payment window expired — no payment received"
          : "Payment failed — no money credited"),
      updatedAt: nowIso,
    };
    tx.set(orderRef, patch, { merge: true });

    if (order.userId) {
      const notifRef = db.collection("notifications").doc(`notif_fail_${orderId}`);
      tx.set(
        notifRef,
        {
          userId: order.userId,
          title: status === "Expired" ? "Payment Expired" : "Payment Failed",
          message: `Order ${orderId} (₹${order.amount}) did not complete. ${patch.failureReason}`,
          type: "deposit",
          read: false,
          timestamp: nowIso,
        },
        { merge: true }
      );
    }

    return { ...order, ...patch, orderId };
  });
}

async function cancelOrderTransaction({ orderId, uid = null, reason = "Cancelled by user" }) {
  const cleanReason = String(reason || "Cancelled by user").trim().slice(0, 120) || "Cancelled by user";
  const orderRef = db.collection("payment_orders").doc(orderId);
  const nowIso = new Date().toISOString();

  return db.runTransaction(async (tx) => {
    const snap = await tx.get(orderRef);
    if (!snap.exists) throw new Error("NOT_FOUND");
    const order = snap.data() || {};
    if (uid && order.userId !== uid) throw new Error("FORBIDDEN");
    if (order.status === "Success" || order.credited === true) throw new Error("ALREADY_PAID");

    const updated = {
      status: "Cancelled",
      cancelReason: cleanReason,
      failureReason: "",
      updatedAt: nowIso,
    };
    tx.set(orderRef, updated, { merge: true });

    const pendingDeposits = await db
      .collection("deposits")
      .where("orderId", "==", orderId)
      .where("status", "==", "Pending")
      .limit(10)
      .get();
    pendingDeposits.forEach((doc) => {
      tx.update(doc.ref, {
        status: "Cancelled",
        cancelReason: cleanReason,
        updatedAt: nowIso,
      });
    });

    if (order.userId) {
      const notifRef = db.collection("notifications").doc(`notif_cancel_${orderId}`);
      tx.set(
        notifRef,
        {
          userId: order.userId,
          title: "Payment Cancelled",
          message: `Order ${orderId} (₹${order.amount}) was cancelled: ${cleanReason}`,
          type: "deposit",
          read: false,
          timestamp: nowIso,
        },
        { merge: true }
      );
    }

    return { ...order, ...updated, orderId };
  });
}

async function submitOrderUtrTransaction({ orderId, uid = null, rawUtr }) {
  const check = validateUtr(rawUtr);
  if (!check.valid) {
    const err = new Error(check.error);
    err.statusCode = 400;
    throw err;
  }
  const utr = check.utr;
  const orderRef = db.collection("payment_orders").doc(orderId);
  const utrLockRef = db.collection("utr_locks").doc(utr);
  const nowIso = new Date().toISOString();

  return db.runTransaction(async (tx) => {
    const [orderSnap, utrSnap] = await Promise.all([tx.get(orderRef), tx.get(utrLockRef)]);
    if (!orderSnap.exists) {
      const err = new Error("Order not found");
      err.statusCode = 404;
      throw err;
    }
    const order = orderSnap.data() || {};
    if (uid && order.userId !== uid) {
      const err = new Error("Forbidden: order belongs to another user");
      err.statusCode = 403;
      throw err;
    }
    if (order.status === "Success" || order.credited === true) {
      return { ...order, orderId };
    }
    if (order.status === "Cancelled") {
      const err = new Error("Cancelled orders cannot accept UTR");
      err.statusCode = 409;
      throw err;
    }
    if (utrSnap.exists && utrSnap.get("orderId") !== orderId) {
      const err = new Error("This 12-digit UTR has already been submitted on another order");
      err.statusCode = 409;
      throw err;
    }

    tx.set(utrLockRef, {
      utr,
      orderId,
      userId: order.userId || "",
      credited: false,
      submittedAt: nowIso,
    });

    const patch = {
      utr,
      status: "Verifying",
      updatedAt: nowIso,
    };
    tx.set(orderRef, patch, { merge: true });

    const depositRef = db.collection("deposits").doc(`dep_${orderId}`);
    tx.set(
      depositRef,
      {
        orderId,
        userId: order.userId || "",
        userEmail: order.userEmail || "",
        amount: Number(order.amount || 0),
        utr,
        status: "Pending",
        timestamp: nowIso,
      },
      { merge: true }
    );

    return { ...order, ...patch, orderId };
  });
}

// ---------------------------------------------------------------------------
// Optional Third-Party Helpers (only used if GATEWAY_PROVIDER=razorpay/cashfree)
// ---------------------------------------------------------------------------
async function createRazorpayOrder(orderId, amountInr, userEmail) {
  if (!RAZORPAY_KEY_ID || !RAZORPAY_KEY_SECRET) {
    throw new Error("Razorpay keys are not configured on server");
  }
  const auth = Buffer.from(`${RAZORPAY_KEY_ID}:${RAZORPAY_KEY_SECRET}`).toString("base64");
  const resp = await fetch("https://api.razorpay.com/v1/payment_links", {
    method: "POST",
    headers: { Authorization: `Basic ${auth}`, "Content-Type": "application/json" },
    body: JSON.stringify({
      amount: amountInr * 100,
      currency: "INR",
      accept_partial: false,
      reference_id: orderId,
      description: `Okwin eSports Deposit ${orderId}`,
      customer: { email: userEmail || "player@okwinesports.app" },
      notify: { sms: false, email: false },
      reminder_enable: false,
      notes: { orderId },
    }),
  });
  const data = await resp.json();
  if (!resp.ok) throw new Error(data?.error?.description || "Razorpay link creation failed");
  return { gatewayOrderId: data.id || "", paymentUrl: data.short_url || "" };
}

async function fetchRazorpayLinkStatus(gatewayOrderId) {
  if (!gatewayOrderId || !RAZORPAY_KEY_ID || !RAZORPAY_KEY_SECRET) return null;
  const auth = Buffer.from(`${RAZORPAY_KEY_ID}:${RAZORPAY_KEY_SECRET}`).toString("base64");
  const resp = await fetch(
    `https://api.razorpay.com/v1/payment_links/${encodeURIComponent(gatewayOrderId)}`,
    { headers: { Authorization: `Basic ${auth}` } }
  );
  if (!resp.ok) return null;
  return resp.json();
}

async function createCashfreeOrder(orderId, amountInr, uid, userEmail) {
  if (!CASHFREE_APP_ID || !CASHFREE_SECRET_KEY) {
    throw new Error("Cashfree keys are not configured on server");
  }
  const baseUrl =
    CASHFREE_ENV === "production" ? "https://api.cashfree.com/pg" : "https://sandbox.cashfree.com/pg";
  const resp = await fetch(`${baseUrl}/links`, {
    method: "POST",
    headers: {
      "x-client-id": CASHFREE_APP_ID,
      "x-client-secret": CASHFREE_SECRET_KEY,
      "x-api-version": "2023-08-01",
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      link_id: orderId,
      link_amount: amountInr,
      link_currency: "INR",
      link_purpose: `Okwin eSports Deposit ${orderId}`,
      customer_details: {
        customer_id: uid,
        customer_email: userEmail || "player@okwinesports.app",
        customer_phone: "9999999999",
      },
    }),
  });
  const data = await resp.json();
  if (!resp.ok) throw new Error(data?.message || "Cashfree link creation failed");
  return { gatewayOrderId: data.cf_link_id ? String(data.cf_link_id) : orderId, paymentUrl: data.link_url || "" };
}

async function fetchCashfreeLinkStatus(orderId) {
  if (!CASHFREE_APP_ID || !CASHFREE_SECRET_KEY) return null;
  const baseUrl =
    CASHFREE_ENV === "production" ? "https://api.cashfree.com/pg" : "https://sandbox.cashfree.com/pg";
  const resp = await fetch(`${baseUrl}/links/${encodeURIComponent(orderId)}`, {
    headers: {
      "x-client-id": CASHFREE_APP_ID,
      "x-client-secret": CASHFREE_SECRET_KEY,
      "x-api-version": "2023-08-01",
    },
  });
  if (!resp.ok) return null;
  return resp.json();
}

// ---------------------------------------------------------------------------
// Static CSP-Safe Client Scripts & Root Routes
// ---------------------------------------------------------------------------
app.get("/assets/checkout.js", (_req, res) => {
  res.type("application/javascript").send(CHECKOUT_CLIENT_JS);
});

app.get("/assets/admin.js", (_req, res) => {
  res.type("application/javascript").send(ADMIN_CLIENT_JS);
});

app.get("/", (_req, res) => {
  res.redirect("/admin");
});

app.get("/health", async (_req, res) => {
  const merchant = await getDynamicMerchantConfig();
  res.json({
    ok: true,
    service: "okwin-own-payment-gateway",
    provider: PROVIDER,
    merchantUpiId: merchant.upiId,
    timestamp: new Date().toISOString(),
  });
});

// ---------------------------------------------------------------------------
// Self-Hosted Checkout Page & Signed Public Order Routes (/pay/:orderId)
// ---------------------------------------------------------------------------
app.get("/pay/:orderId", async (req, res) => {
  try {
    const orderId = String(req.params.orderId || "").trim();
    const token = String(req.query.token || "").trim();
    const snap = await db.collection("payment_orders").doc(orderId).get();
    if (!snap.exists) {
      return res.status(404).send("<h2>Order Not Found</h2>");
    }
    const order = snap.data() || {};
    if (!verifyCheckoutToken(SIGNING_SECRET, orderId, order.userId, token)) {
      return res.status(403).send("<h2>Invalid or Missing Checkout Token</h2>");
    }

    const merchant = await getDynamicMerchantConfig();
    const upiUri =
      order.upiUri ||
      order.upiIntentUri ||
      buildUpiIntentUri({
        upiId: order.upiId || merchant.upiId,
        payeeName: merchant.appName,
        amount: order.amount,
        orderId,
      });

    const qrSvg = await QRCode.toString(upiUri, {
      type: "svg",
      margin: 1,
      width: 220,
      color: { dark: "#0b1020", light: "#ffffff" },
    });

    return res.type("html").send(
      renderCheckoutPage({
        order: { ...order, orderId, upiUri },
        qrSvg,
        appName: merchant.appName,
        merchantUpiId: order.upiId || merchant.upiId,
        checkoutToken: token,
      })
    );
  } catch (err) {
    console.error("Checkout render error:", err);
    return res.status(500).send("<h2>Unable to load checkout page</h2>");
  }
});

app.get("/api/orders/public-status", async (req, res) => {
  try {
    const orderId = String(req.query.orderId || "").trim();
    const token = String(req.query.token || "").trim();
    const snap = await db.collection("payment_orders").doc(orderId).get();
    if (!snap.exists) return res.status(404).json({ error: "Order not found" });
    let order = snap.data() || {};
    if (!verifyCheckoutToken(SIGNING_SECRET, orderId, order.userId, token)) {
      return res.status(403).json({ error: "Invalid checkout token" });
    }
    const expiresAtMs = Number(order.expiresAtMs || 0);
    if (
      (order.status === "Created" || order.status === "Verifying") &&
      expiresAtMs > 0 &&
      Date.now() > expiresAtMs
    ) {
      order = await markOrderFailedOrExpired({
        orderId,
        status: "Failed",
        reason: "Payment Failed — Timer expired and no payment was received",
      });
    }
    return res.json({
      orderId,
      amount: order.amount,
      status: order.status,
      utr: order.utr || "",
      failureReason: order.failureReason || "",
      cancelReason: order.cancelReason || "",
      credited: Boolean(order.credited),
    });
  } catch (err) {
    return res.status(500).json({ error: err.message });
  }
});

app.post("/api/orders/public-submit-utr", async (req, res) => {
  try {
    const orderId = String(req.body?.orderId || "").trim();
    const token = String(req.body?.token || "").trim();
    const snap = await db.collection("payment_orders").doc(orderId).get();
    if (!snap.exists) return res.status(404).json({ error: "Order not found" });
    const order = snap.data() || {};
    if (!verifyCheckoutToken(SIGNING_SECRET, orderId, order.userId, token)) {
      return res.status(403).json({ error: "Invalid checkout token" });
    }
    const updated = await submitOrderUtrTransaction({
      orderId,
      uid: order.userId,
      rawUtr: req.body?.utr,
    });
    return res.json(updated);
  } catch (err) {
    return res.status(err.statusCode || 500).json({ error: err.message });
  }
});

app.post("/api/orders/public-cancel", async (req, res) => {
  try {
    const orderId = String(req.body?.orderId || "").trim();
    const token = String(req.body?.token || "").trim();
    const snap = await db.collection("payment_orders").doc(orderId).get();
    if (!snap.exists) return res.status(404).json({ error: "Order not found" });
    const order = snap.data() || {};
    if (!verifyCheckoutToken(SIGNING_SECRET, orderId, order.userId, token)) {
      return res.status(403).json({ error: "Invalid checkout token" });
    }
    const cancelled = await cancelOrderTransaction({
      orderId,
      uid: order.userId,
      reason: req.body?.reason,
    });
    return res.json(cancelled);
  } catch (err) {
    if (err.message === "ALREADY_PAID") return res.status(409).json({ error: "Paid orders cannot be cancelled" });
    return res.status(500).json({ error: err.message });
  }
});

// ---------------------------------------------------------------------------
// Authenticated Android App Order Routes
// ---------------------------------------------------------------------------
app.post("/api/orders/create", verifyFirebaseUser, async (req, res) => {
  try {
    const uid = req.user.uid;
    const userEmail = req.user.email || "";
    const amount = Number(req.body?.amount || 0);

    if (!Number.isFinite(amount) || amount < 1 || amount > 100000) {
      return res.status(400).json({ error: "Amount must be between ₹1 and ₹1,00,000" });
    }

    const roundedAmount = Math.floor(amount);
    const orderId = generateOrderId();
    const nowMs = Date.now();
    const expiresAtMillis = nowMs + ORDER_TIMEOUT_SECONDS * 1000;
    const nowIso = new Date(nowMs).toISOString();
    const expiresAtIso = new Date(expiresAtMillis).toISOString();

    const merchant = await getDynamicMerchantConfig();
    const activeUpiId = merchant.upiId || MERCHANT_UPI_ID;
    const upiUri = buildUpiIntentUri({
      upiId: activeUpiId,
      payeeName: merchant.appName,
      amount: roundedAmount,
      orderId,
    });

    const baseUrl = resolveBaseUrl(req);
    const checkoutToken = signCheckoutToken(SIGNING_SECRET, orderId, uid);
    let gatewayOrderId = "";
    let paymentUrl = baseUrl ? `${baseUrl}/pay/${orderId}?token=${checkoutToken}` : "";

    if (PROVIDER === "razorpay" && RAZORPAY_KEY_ID && RAZORPAY_KEY_SECRET) {
      const rp = await createRazorpayOrder(orderId, roundedAmount, userEmail);
      gatewayOrderId = rp.gatewayOrderId;
      if (rp.paymentUrl) paymentUrl = rp.paymentUrl;
    } else if (PROVIDER === "cashfree" && CASHFREE_APP_ID && CASHFREE_SECRET_KEY) {
      const cf = await createCashfreeOrder(orderId, roundedAmount, uid, userEmail);
      gatewayOrderId = cf.gatewayOrderId;
      if (cf.paymentUrl) paymentUrl = cf.paymentUrl;
    }

    const providerLabel =
      PROVIDER === "okwin_gateway" || PROVIDER === "upi_webhook"
        ? "Okwin Own Gateway"
        : PROVIDER;

    const orderDoc = {
      orderId,
      userId: uid,
      userEmail,
      amount: roundedAmount,
      currency: "INR",
      status: "Created",
      provider: providerLabel,
      upiId: activeUpiId,
      upiUri,
      upiIntentUri: upiUri,
      gatewayOrderId,
      gatewayPaymentId: "",
      paymentUrl,
      utr: "",
      failureReason: "",
      cancelReason: "",
      credited: false,
      createdAt: nowIso,
      updatedAt: nowIso,
      expiresAt: expiresAtIso,
      expiresAtMs: expiresAtMillis,
      expiresAtMillis,
      verifiedAt: "",
    };

    await db.collection("payment_orders").doc(orderId).set(orderDoc);
    return res.status(201).json(orderDoc);
  } catch (err) {
    console.error("Create order error:", err);
    return res.status(500).json({ error: err.message || "Failed to create payment order" });
  }
});

app.post("/api/orders/submit-utr", verifyFirebaseUser, async (req, res) => {
  try {
    const uid = req.user.uid;
    const orderId = String(req.body?.orderId || "").trim();
    if (!orderId) {
      return res.status(400).json({ error: "orderId is required" });
    }
    const updated = await submitOrderUtrTransaction({
      orderId,
      uid,
      rawUtr: req.body?.utr,
    });
    return res.json(updated);
  } catch (err) {
    return res.status(err.statusCode || 500).json({ error: err.message || "Unable to submit UTR" });
  }
});

app.get("/api/orders/verify", verifyFirebaseUser, async (req, res) => {
  try {
    const uid = req.user.uid;
    const orderId = String(req.query.orderId || "").trim();
    if (!orderId) {
      return res.status(400).json({ error: "orderId query parameter is required" });
    }

    const orderSnap = await db.collection("payment_orders").doc(orderId).get();
    if (!orderSnap.exists) {
      return res.status(404).json({ error: "Payment order not found" });
    }

    let order = orderSnap.data() || {};
    if (order.userId !== uid) {
      return res.status(403).json({ error: "Forbidden: order belongs to another user" });
    }

    if (order.status === "Success" || order.status === "Cancelled" || order.status === "Failed") {
      return res.json({ ...order, orderId });
    }

    if (order.provider === "razorpay" && order.gatewayOrderId) {
      const rp = await fetchRazorpayLinkStatus(order.gatewayOrderId);
      if (rp) {
        if (rp.status === "paid") {
          const paymentId = rp.payments?.[0]?.payment_id || "";
          return res.json(
            await creditOrderSuccess({ orderId, gatewayPaymentId: paymentId, utr: paymentId, provider: "razorpay" })
          );
        }
        if (rp.status === "cancelled") {
          return res.json(await cancelOrderTransaction({ orderId, uid, reason: "Cancelled at Razorpay checkout" }));
        }
        if (rp.status === "expired") {
          return res.json(await markOrderFailedOrExpired({ orderId, status: "Expired", reason: "Razorpay link expired" }));
        }
      }
    } else if (order.provider === "cashfree") {
      const cf = await fetchCashfreeLinkStatus(orderId);
      if (cf) {
        if (cf.link_status === "PAID") {
          return res.json(
            await creditOrderSuccess({
              orderId,
              gatewayPaymentId: String(cf.cf_link_id || orderId),
              utr: String(cf.cf_link_id || orderId),
              provider: "cashfree",
            })
          );
        }
        if (cf.link_status === "EXPIRED") {
          return res.json(await markOrderFailedOrExpired({ orderId, status: "Expired", reason: "Cashfree link expired" }));
        }
        if (cf.link_status === "CANCELLED") {
          return res.json(await cancelOrderTransaction({ orderId, uid, reason: "Cancelled at Cashfree checkout" }));
        }
      }
    }

    const expiresAtMs = Number(order.expiresAtMs || order.expiresAtMillis || 0);
    if (expiresAtMs > 0 && Date.now() > expiresAtMs) {
      const failedOrder = await markOrderFailedOrExpired({
        orderId,
        status: "Failed",
        reason: "Payment Failed — Timer expired and no payment was received",
      });
      return res.json(failedOrder);
    }

    if (order.status === "Created") {
      await db.collection("payment_orders").doc(orderId).set(
        { status: "Verifying", updatedAt: new Date().toISOString() },
        { merge: true }
      );
      order.status = "Verifying";
    }

    return res.json({ ...order, orderId });
  } catch (err) {
    console.error("Verify order error:", err);
    return res.status(500).json({ error: err.message || "Verification error" });
  }
});

app.post("/api/orders/cancel", verifyFirebaseUser, async (req, res) => {
  try {
    const uid = req.user.uid;
    const orderId = String(req.body?.orderId || "").trim();
    if (!orderId) return res.status(400).json({ error: "orderId is required" });
    const result = await cancelOrderTransaction({ orderId, uid, reason: req.body?.reason });
    return res.json(result);
  } catch (err) {
    if (err.message === "NOT_FOUND") return res.status(404).json({ error: "Order not found" });
    if (err.message === "FORBIDDEN") return res.status(403).json({ error: "Forbidden: order belongs to another user" });
    if (err.message === "ALREADY_PAID") return res.status(409).json({ error: "Paid orders cannot be cancelled" });
    console.error("Cancel order error:", err);
    return res.status(500).json({ error: err.message || "Cancel error" });
  }
});

// ---------------------------------------------------------------------------
// Merchant Admin Gateway Console Routes (/admin & /api/admin/*)
// ---------------------------------------------------------------------------
app.get("/admin", async (req, res) => {
  const merchant = await getDynamicMerchantConfig();
  return res.type("html").send(
    renderAdminDashboardPage({
      merchantUpiId: merchant.upiId,
      appName: merchant.appName,
      publicBaseUrl: resolveBaseUrl(req),
    })
  );
});

app.post("/api/admin/login", (req, res) => {
  if (!ADMIN_PANEL_SECRET) {
    return res.status(503).json({ error: "ADMIN_PANEL_SECRET is not configured on the server" });
  }
  const secret = String(req.body?.secret || "").trim();
  if (!safeTimingEqual(secret, ADMIN_PANEL_SECRET)) {
    return res.status(401).json({ error: "Invalid ADMIN_PANEL_SECRET" });
  }
  const expiresAtMs = Date.now() + 12 * 60 * 60 * 1000;
  const token = signAdminSession(SIGNING_SECRET, expiresAtMs);
  return res.json({ token, expiresAtMs });
});

app.get("/api/admin/orders", verifyAdminAuth, async (_req, res) => {
  try {
    const snap = await db.collection("payment_orders").orderBy("createdAt", "desc").limit(100).get();
    const orders = snap.docs.map((doc) => ({ orderId: doc.id, ...doc.data() }));
    return res.json({ orders });
  } catch (err) {
    return res.status(500).json({ error: err.message || "Failed to fetch orders" });
  }
});

app.post("/api/admin/orders/:orderId/approve", verifyAdminAuth, async (req, res) => {
  try {
    const orderId = String(req.params.orderId || "").trim();
    const utr = String(req.body?.utr || "").trim();
    const result = await creditOrderSuccess({
      orderId,
      gatewayPaymentId: utr || `MERCHANT_${Date.now()}`,
      utr,
      provider: "Okwin Own Gateway",
    });
    return res.json(result);
  } catch (err) {
    return res.status(400).json({ error: err.message });
  }
});

app.post("/api/admin/orders/:orderId/fail", verifyAdminAuth, async (req, res) => {
  try {
    const orderId = String(req.params.orderId || "").trim();
    const reason = String(req.body?.reason || "Payment not received in merchant account").trim();
    const result = await markOrderFailedOrExpired({ orderId, status: "Failed", reason });
    return res.json(result);
  } catch (err) {
    return res.status(400).json({ error: err.message });
  }
});

app.post("/api/admin/orders/:orderId/cancel", verifyAdminAuth, async (req, res) => {
  try {
    const orderId = String(req.params.orderId || "").trim();
    const reason = String(req.body?.reason || "Cancelled by merchant admin").trim();
    const result = await cancelOrderTransaction({ orderId, uid: null, reason });
    return res.json(result);
  } catch (err) {
    if (err.message === "ALREADY_PAID") return res.status(409).json({ error: "Paid orders cannot be cancelled" });
    return res.status(400).json({ error: err.message });
  }
});

app.post("/api/admin/sync-settings", verifyAdminAuth, async (req, res) => {
  try {
    const rawUrl = String(req.body?.gatewayUrl || "").trim().replace(/\/+$/, "");
    const upiId = String(req.body?.upiId || "").trim();
    if (!rawUrl.startsWith("https://")) {
      return res.status(400).json({ error: "gatewayUrl must start with https://" });
    }
    await db.collection("settings").doc("paymentGateway").set(
      {
        enabled: true,
        gatewayUrl: rawUrl,
        provider: "Okwin Own Gateway",
        timeoutSeconds: ORDER_TIMEOUT_SECONDS,
        allowManualUtrFallback: true,
        updatedAt: new Date().toISOString(),
      },
      { merge: true }
    );
    if (upiId) {
      await db.collection("settings").doc("general").set({ upiId }, { merge: true });
    }
    return res.json({ synced: true, gatewayUrl: rawUrl, upiId });
  } catch (err) {
    return res.status(500).json({ error: err.message });
  }
});

// ---------------------------------------------------------------------------
// Direct UPI Auto-Verify Webhook (Merchant Phone Notification / SMS Forwarder)
// ---------------------------------------------------------------------------
app.post("/api/webhooks/upi-alert", async (req, res) => {
  try {
    if (!UPI_WEBHOOK_SECRET) {
      return res.status(503).json({ error: "UPI_WEBHOOK_SECRET not configured on server" });
    }
    const providedSecret = req.headers["x-webhook-secret"];
    if (!safeTimingEqual(providedSecret, UPI_WEBHOOK_SECRET)) {
      return res.status(401).json({ error: "Unauthorized UPI webhook secret" });
    }

    const extracted = extractUpiDetailsFromText({
      title: req.body?.title,
      note: req.body?.note,
      message: req.body?.message,
      orderId: req.body?.orderId,
      utr: req.body?.utr || req.body?.txnId,
      amount: req.body?.amount,
    });

    let matchedOrderId = extracted.orderId;
    const amount = extracted.amount;
    const utr = extracted.utr;

    // 1. If UTR was already submitted by the player in app/checkout, match directly by UTR!
    if (!matchedOrderId && /^\d{12}$/.test(utr)) {
      const utrSnap = await db.collection("utr_locks").doc(utr).get();
      if (utrSnap.exists && utrSnap.get("orderId")) {
        matchedOrderId = String(utrSnap.get("orderId"));
      }
    }

    // 2. Fallback: match unique active Created/Verifying order with exact amount
    if (!matchedOrderId && amount > 0) {
      const snap = await db
        .collection("payment_orders")
        .where("amount", "==", amount)
        .where("status", "in", ["Created", "Verifying"])
        .limit(5)
        .get();

      const nowMs = Date.now();
      const nonExpired = snap.docs.filter((doc) => {
        const exp = Number(doc.get("expiresAtMs") || doc.get("expiresAtMillis") || 0);
        return exp === 0 || exp >= nowMs;
      });

      if (nonExpired.length === 1) {
        matchedOrderId = nonExpired[0].id;
      } else if (nonExpired.length > 1) {
        return res.status(409).json({
          error: "Multiple active orders match this exact amount; include orderId or UTR",
        });
      }
    }

    if (!matchedOrderId) {
      return res.status(404).json({ error: "No matching active payment order found" });
    }

    const orderSnap = await db.collection("payment_orders").doc(matchedOrderId).get();
    if (!orderSnap.exists) {
      return res.status(404).json({ error: `Order ${matchedOrderId} not found` });
    }
    const orderData = orderSnap.data() || {};

    if (amount > 0 && Number(orderData.amount) !== amount) {
      await markOrderFailedOrExpired({
        orderId: matchedOrderId,
        status: "Failed",
        reason: `Amount mismatch: expected ₹${orderData.amount}, received ₹${amount}`,
      });
      return res.status(400).json({ error: "Paid amount does not match order amount" });
    }

    const result = await creditOrderSuccess({
      orderId: matchedOrderId,
      gatewayPaymentId: utr || `UPI_${Date.now()}`,
      utr,
      provider: "Okwin Own Gateway",
      rawNote: extracted.rawText.slice(0, 240),
    });

    return res.json({ verified: true, order: result });
  } catch (err) {
    console.error("UPI alert webhook error:", err);
    return res.status(500).json({ error: err.message });
  }
});

// Optional Third-Party Webhooks (Razorpay / Cashfree)
app.post("/api/webhooks/razorpay", async (req, res) => {
  try {
    if (!RAZORPAY_WEBHOOK_SECRET) return res.status(503).json({ error: "RAZORPAY_WEBHOOK_SECRET not configured" });
    const signature = req.headers["x-razorpay-signature"];
    const expected = crypto
      .createHmac("sha256", RAZORPAY_WEBHOOK_SECRET)
      .update(req.rawBody || Buffer.from(""))
      .digest("hex");
    if (!safeTimingEqual(signature, expected)) return res.status(401).json({ error: "Invalid Razorpay signature" });

    const event = req.body?.event || "";
    const paymentEntity = req.body?.payload?.payment?.entity || {};
    const linkEntity = req.body?.payload?.payment_link?.entity || {};
    const orderId = paymentEntity.notes?.orderId || linkEntity.reference_id || linkEntity.notes?.orderId || "";
    if (!orderId) return res.json({ received: true });

    if (event === "payment_link.paid" || event === "payment.captured") {
      await creditOrderSuccess({
        orderId,
        gatewayPaymentId: paymentEntity.id || "",
        utr: paymentEntity.acquirer_data?.rrn || paymentEntity.id || "",
        provider: "razorpay",
      });
    } else if (event === "payment.failed") {
      await markOrderFailedOrExpired({
        orderId,
        status: "Failed",
        reason: paymentEntity.error_description || "Payment failed",
      });
    } else if (event === "payment_link.cancelled") {
      await cancelOrderTransaction({ orderId, reason: "Cancelled via Razorpay webhook" });
    }
    return res.json({ received: true });
  } catch (err) {
    return res.status(500).json({ error: err.message });
  }
});

app.post("/api/webhooks/cashfree", async (req, res) => {
  try {
    if (!CASHFREE_SECRET_KEY) return res.status(503).json({ error: "CASHFREE_SECRET_KEY not configured" });
    const timestamp = String(req.headers["x-webhook-timestamp"] || "");
    const signature = String(req.headers["x-webhook-signature"] || "");
    const rawStr = (req.rawBody || Buffer.from("")).toString("utf8");
    const expected = crypto
      .createHmac("sha256", CASHFREE_SECRET_KEY)
      .update(timestamp + rawStr)
      .digest("base64");
    if (!safeTimingEqual(signature, expected)) return res.status(401).json({ error: "Invalid Cashfree signature" });

    const type = req.body?.type || "";
    const data = req.body?.data || {};
    const orderId = data?.order?.order_id || data?.link_id || "";
    const payment = data?.payment || {};
    if (!orderId) return res.json({ received: true });

    if (type === "PAYMENT_SUCCESS_WEBHOOK" || payment.payment_status === "SUCCESS") {
      await creditOrderSuccess({
        orderId,
        gatewayPaymentId: String(payment.cf_payment_id || ""),
        utr: String(payment.bank_reference || payment.cf_payment_id || ""),
        provider: "cashfree",
      });
    } else if (type === "PAYMENT_FAILED_WEBHOOK" || payment.payment_status === "FAILED") {
      await markOrderFailedOrExpired({
        orderId,
        status: "Failed",
        reason: payment.payment_message || "Payment failed",
      });
    } else if (type === "PAYMENT_USER_DROPPED_WEBHOOK" || payment.payment_status === "USER_DROPPED") {
      await cancelOrderTransaction({ orderId, reason: "User dropped out of Cashfree checkout" });
    }
    return res.json({ received: true });
  } catch (err) {
    return res.status(500).json({ error: err.message });
  }
});

// ---------------------------------------------------------------------------
// Background Order Expiry Sweeper (marks overdue unpaid orders as Failed)
// ---------------------------------------------------------------------------
async function sweepExpiredOrders() {
  try {
    const nowMs = Date.now();
    const snap = await db
      .collection("payment_orders")
      .where("status", "in", ["Created", "Verifying"])
      .where("expiresAtMs", "<", nowMs)
      .limit(20)
      .get();

    for (const doc of snap.docs) {
      await markOrderFailedOrExpired({
        orderId: doc.id,
        status: "Failed",
        reason: "Payment Failed — Timer expired and no payment was received",
      }).catch(() => {});
    }
  } catch (_err) {
    // Firestore index may still be creating on initial run; /api/orders/verify handles inline expiry
  }
}

if (require.main === module) {
  setInterval(sweepExpiredOrders, 30_000).unref();
  app.listen(PORT, () => {
    console.log(`Okwin Own Payment Gateway listening on port ${PORT} (provider=${PROVIDER})`);
  });
}

module.exports = { app };
