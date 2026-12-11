"use strict";

const crypto = require("crypto");

function safeTimingEqual(a, b) {
  if (!a || !b) return false;
  const bufA = Buffer.from(String(a), "utf8");
  const bufB = Buffer.from(String(b), "utf8");
  if (bufA.length !== bufB.length) return false;
  return crypto.timingSafeEqual(bufA, bufB);
}

function generateOrderId() {
  const ts = Date.now();
  const rnd = crypto.randomBytes(3).toString("hex").toUpperCase();
  return `OKW${ts}${rnd}`;
}

function validateUtr(raw) {
  const digits = String(raw || "").replace(/\s+/g, "").trim();
  if (!/^\d{12}$/.test(digits)) {
    return { valid: false, utr: "", error: "Please enter a valid 12-digit UTR / Ref number" };
  }
  return { valid: true, utr: digits, error: "" };
}

function buildUpiIntentUri({ upiId, payeeName, amount, orderId }) {
  const params = new URLSearchParams({
    pa: upiId,
    pn: payeeName,
    tr: orderId,
    tn: `Wallet Deposit ${orderId}`,
    am: String(amount),
    cu: "INR",
  });
  return `upi://pay?${params.toString()}`;
}

function signCheckoutToken(secret, orderId, userId) {
  if (!secret || !orderId || !userId) return "";
  return crypto
    .createHmac("sha256", secret)
    .update(`checkout:${orderId}:${userId}`)
    .digest("hex")
    .slice(0, 32);
}

function verifyCheckoutToken(secret, orderId, userId, token) {
  if (!secret || !orderId || !userId || !token) return false;
  const expected = signCheckoutToken(secret, orderId, userId);
  return safeTimingEqual(expected, String(token));
}

function signAdminSession(secret, expiresAtMs) {
  if (!secret || !expiresAtMs) return "";
  const exp = String(expiresAtMs);
  const sig = crypto.createHmac("sha256", secret).update(`admin:${exp}`).digest("hex");
  return `${exp}.${sig}`;
}

function verifyAdminSession(secret, token) {
  if (!secret || !token) return false;
  const raw = String(token).trim();
  const dotIdx = raw.indexOf(".");
  if (dotIdx <= 0) return false;
  const expStr = raw.slice(0, dotIdx);
  const sig = raw.slice(dotIdx + 1);
  const expMs = Number(expStr);
  if (!Number.isFinite(expMs) || expMs < Date.now()) return false;
  const expectedSig = crypto.createHmac("sha256", secret).update(`admin:${expStr}`).digest("hex");
  return safeTimingEqual(expectedSig, sig);
}

function extractUpiDetailsFromText({ note = "", title = "", message = "", orderId = "", utr = "", amount = 0 }) {
  const rawText = `${title || ""} ${note || ""} ${message || ""}`.trim();

  let matchedOrderId = String(orderId || "").trim().toUpperCase();
  if (!matchedOrderId && rawText) {
    const orderMatch = rawText.match(/OKW[A-Z0-9]{10,24}/i);
    if (orderMatch) matchedOrderId = orderMatch[0].toUpperCase();
  }

  let parsedAmount = Number(amount || 0);
  if ((!Number.isFinite(parsedAmount) || parsedAmount <= 0) && rawText) {
    const amtMatch = rawText.match(/(?:₹|Rs\.?|INR)\s*([0-9]+(?:\.[0-9]{1,2})?)/i);
    if (amtMatch) parsedAmount = Math.floor(Number(amtMatch[1]));
  }

  let parsedUtr = String(utr || "").replace(/\s+/g, "").trim();
  if (!parsedUtr && rawText) {
    const utrMatch = rawText.match(/(?:UTR|Ref(?:\s*No\.?)?|UPI\s*Ref)[:\s#-]*(\d{12})/i) ||
      rawText.match(/\b(\d{12})\b/);
    if (utrMatch) parsedUtr = utrMatch[1];
  }

  return {
    rawText,
    orderId: matchedOrderId,
    amount: Number.isFinite(parsedAmount) ? Math.floor(parsedAmount) : 0,
    utr: parsedUtr,
  };
}

function escapeHtml(value) {
  return String(value ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

module.exports = {
  safeTimingEqual,
  generateOrderId,
  validateUtr,
  buildUpiIntentUri,
  signCheckoutToken,
  verifyCheckoutToken,
  signAdminSession,
  verifyAdminSession,
  extractUpiDetailsFromText,
  escapeHtml,
};
