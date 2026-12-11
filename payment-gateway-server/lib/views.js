"use strict";

const { escapeHtml } = require("./security");

const SHARED_CSS = `
  :root {
    color-scheme: dark;
    --bg: #0b1020;
    --card: #131b32;
    --card2: #1a2442;
    --border: rgba(255,255,255,0.09);
    --text: #f3f6ff;
    --muted: #94a3b8;
    --accent: #ff7a00;
    --green: #10b981;
    --red: #ef4444;
    --amber: #f59e0b;
    --blue: #38bdf8;
  }
  * { box-sizing: border-box; }
  body {
    margin: 0;
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    background: radial-gradient(circle at top, #182246 0%, var(--bg) 55%);
    color: var(--text);
    min-height: 100vh;
    padding: 18px;
  }
  .wrap { max-width: 480px; margin: 0 auto; }
  .wrap-wide { max-width: 1120px; margin: 0 auto; }
  .card {
    background: var(--card);
    border: 1px solid var(--border);
    border-radius: 18px;
    padding: 20px;
    box-shadow: 0 20px 48px rgba(0,0,0,0.45);
  }
  .row { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
  .col { display: flex; flex-direction: column; gap: 10px; }
  .muted { color: var(--muted); font-size: 13px; }
  .mono { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
  .badge {
    display: inline-block;
    padding: 4px 10px;
    border-radius: 999px;
    font-size: 11px;
    font-weight: 700;
    letter-spacing: 0.3px;
    border: 1px solid transparent;
  }
  .badge-success { background: rgba(16,185,129,0.16); color: var(--green); border-color: rgba(16,185,129,0.4); }
  .badge-failed { background: rgba(239,68,68,0.16); color: var(--red); border-color: rgba(239,68,68,0.4); }
  .badge-cancelled { background: rgba(245,158,11,0.16); color: var(--amber); border-color: rgba(245,158,11,0.4); }
  .badge-pending { background: rgba(56,189,248,0.16); color: var(--blue); border-color: rgba(56,189,248,0.4); }
  .btn {
    display: inline-flex; align-items: center; justify-content: center;
    padding: 12px 16px; border-radius: 12px; border: 0;
    font-weight: 700; font-size: 14px; cursor: pointer; text-decoration: none;
    transition: opacity .15s ease;
  }
  .btn:disabled { opacity: 0.5; cursor: not-allowed; }
  .btn-primary { background: linear-gradient(135deg, #ff7a00, #ff4d00); color: #fff; }
  .btn-green { background: var(--green); color: #052e16; }
  .btn-red { background: rgba(239,68,68,0.14); color: var(--red); border: 1px solid rgba(239,68,68,0.45); }
  .btn-ghost { background: var(--card2); color: var(--text); border: 1px solid var(--border); }
  .btn-sm { padding: 7px 11px; font-size: 12px; border-radius: 9px; }
  .input {
    width: 100%; padding: 12px 14px; border-radius: 12px;
    border: 1px solid var(--border); background: #0d1428; color: var(--text);
    font-size: 14px; outline: none;
  }
  .input:focus { border-color: var(--accent); }
  .qr-box {
    background: #fff; padding: 14px; border-radius: 16px;
    width: 220px; height: 220px; margin: 14px auto;
    display: flex; align-items: center; justify-content: center;
  }
  .qr-box svg { width: 100%; height: 100%; display: block; }
  .amount { font-size: 32px; font-weight: 800; color: var(--green); }
  .grid-kpi { display: grid; grid-template-columns: repeat(auto-fit, minmax(170px, 1fr)); gap: 12px; margin: 16px 0; }
  .kpi { background: var(--card2); border: 1px solid var(--border); border-radius: 14px; padding: 14px; }
  .kpi-val { font-size: 22px; font-weight: 800; margin-top: 4px; }
  table { width: 100%; border-collapse: collapse; margin-top: 12px; }
  th, td { text-align: left; padding: 11px 10px; border-bottom: 1px solid var(--border); font-size: 13px; vertical-align: middle; }
  th { color: var(--muted); font-weight: 600; font-size: 11px; text-transform: uppercase; }
  .hidden { display: none !important; }
  .toast {
    position: fixed; bottom: 20px; left: 50%; transform: translateX(-50%);
    background: #1e293b; color: #fff; padding: 11px 18px; border-radius: 999px;
    border: 1px solid var(--border); font-size: 13px; font-weight: 600;
    box-shadow: 0 12px 30px rgba(0,0,0,0.5); z-index: 999;
  }
  .alert { padding: 12px 14px; border-radius: 12px; background: var(--card2); border: 1px solid var(--border); font-size: 13px; }
`;

function renderCheckoutPage({ order, qrSvg, appName, merchantUpiId, checkoutToken }) {
  const safeOrderId = escapeHtml(order.orderId);
  const safeAppName = escapeHtml(appName || "Okwin eSports");
  const safeUpiId = escapeHtml(merchantUpiId || order.upiId || "");
  const safeUpiUri = escapeHtml(order.upiUri || order.upiIntentUri || "");
  const safeToken = escapeHtml(checkoutToken || "");
  const safeAmount = Number(order.amount || 0);
  const safeExpiresMs = Number(order.expiresAtMs || 0);
  const safeStatus = escapeHtml(order.status || "Created");

  return `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>${safeAppName} — Pay ₹${safeAmount}</title>
  <style>${SHARED_CSS}</style>
</head>
<body data-order-id="${safeOrderId}" data-token="${safeToken}" data-expires-ms="${safeExpiresMs}" data-status="${safeStatus}">
  <div class="wrap">
    <div class="card">
      <div class="row">
        <div>
          <div style="font-weight:800;font-size:18px;">${safeAppName}</div>
          <div class="muted">Self-Hosted UPI Auto-Verify Gateway</div>
        </div>
        <span id="statusBadge" class="badge badge-pending">${safeStatus}</span>
      </div>

      <div style="margin-top:16px;padding:14px;border-radius:14px;background:var(--card2);" class="row">
        <div>
          <div class="muted">Order ID</div>
          <div class="mono" style="font-size:12px;font-weight:700;">${safeOrderId}</div>
          <div class="amount">₹${safeAmount}</div>
        </div>
        <div style="text-align:right;">
          <div class="muted">Time Left</div>
          <div id="countdownTimer" class="mono" style="font-size:20px;font-weight:800;color:var(--amber);">05:00</div>
        </div>
      </div>

      <div id="activeSection">
        <div class="qr-box">${qrSvg}</div>
        <div style="text-align:center;" class="muted">Scan QR with PhonePe, GPay, Paytm or any UPI App</div>

        <div class="row" style="margin-top:12px;background:#0d1428;padding:10px 12px;border-radius:12px;border:1px solid var(--border);">
          <div>
            <div class="muted" style="font-size:11px;">Merchant UPI ID</div>
            <div id="upiIdText" class="mono" style="font-weight:700;font-size:13px;">${safeUpiId}</div>
          </div>
          <button id="copyUpiBtn" type="button" class="btn btn-ghost btn-sm">Copy UPI</button>
        </div>

        <div class="col" style="margin-top:14px;">
          <a id="payUpiBtn" href="${safeUpiUri}" class="btn btn-primary">Pay ₹${safeAmount} via UPI App</a>
          <div class="row">
            <button id="verifyNowBtn" type="button" class="btn btn-green" style="flex:1;">Verify Status</button>
            <button id="cancelOrderBtn" type="button" class="btn btn-red" style="flex:1;">Cancel Payment</button>
          </div>
        </div>

        <div style="margin-top:16px;padding-top:14px;border-top:1px solid var(--border);">
          <div style="font-weight:700;font-size:13px;margin-bottom:6px;">Already Paid? Submit 12-Digit UTR</div>
          <div class="row">
            <input id="utrInput" class="input mono" maxlength="14" inputmode="numeric" placeholder="Enter 12-digit UTR number" />
            <button id="submitUtrBtn" type="button" class="btn btn-ghost" style="white-space:nowrap;">Submit UTR</button>
          </div>
          <div id="utrFeedback" class="muted" style="margin-top:6px;"></div>
        </div>
      </div>

      <div id="outcomeSection" class="hidden" style="margin-top:18px;text-align:center;">
        <div id="outcomeBox" class="alert" style="padding:22px;">
          <div id="outcomeTitle" style="font-size:22px;font-weight:800;"></div>
          <div id="outcomeDesc" class="muted" style="margin-top:8px;"></div>
        </div>
      </div>
    </div>
  </div>
  <div id="toast" class="toast hidden"></div>
  <script src="/assets/checkout.js"></script>
</body>
</html>`;
}

function renderAdminDashboardPage({ merchantUpiId, appName, publicBaseUrl }) {
  return `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>${escapeHtml(appName)} — Own Payment Gateway Admin</title>
  <style>${SHARED_CSS}</style>
</head>
<body data-default-upi="${escapeHtml(merchantUpiId)}" data-base-url="${escapeHtml(publicBaseUrl)}">
  <div class="wrap-wide">
    <div id="loginCard" class="card" style="max-width:420px;margin:48px auto;">
      <h2 style="margin:0 0 6px 0;">Okwin Own Payment Gateway</h2>
      <p class="muted" style="margin:0 0 16px 0;">Sign in with your server ADMIN_PANEL_SECRET to verify payments, manage cancellations, and connect Firestore.</p>
      <div class="col">
        <input id="adminSecretInput" type="password" class="input" placeholder="Enter ADMIN_PANEL_SECRET" />
        <button id="adminLoginBtn" type="button" class="btn btn-primary">Sign In to Gateway Console</button>
        <div id="loginError" class="muted" style="color:var(--red);"></div>
      </div>
    </div>

    <div id="dashboardRoot" class="hidden">
      <div class="card">
        <div class="row" style="flex-wrap:wrap;">
          <div>
            <h2 style="margin:0;">Okwin Own Gateway — Merchant Console</h2>
            <div class="muted">Self-Hosted UPI Auto-Verify & Cancel Management</div>
          </div>
          <div class="row">
            <button id="refreshOrdersBtn" type="button" class="btn btn-ghost btn-sm">Refresh</button>
            <button id="logoutAdminBtn" type="button" class="btn btn-red btn-sm">Logout</button>
          </div>
        </div>

        <div class="grid-kpi">
          <div class="kpi"><div class="muted">Verified Volume</div><div id="kpiCredited" class="kpi-val" style="color:var(--green);">₹0</div></div>
          <div class="kpi"><div class="muted">Pending / Verifying</div><div id="kpiPending" class="kpi-val" style="color:var(--blue);">0</div></div>
          <div class="kpi"><div class="muted">Cancelled</div><div id="kpiCancelled" class="kpi-val" style="color:var(--amber);">0</div></div>
          <div class="kpi"><div class="muted">Failed / Expired</div><div id="kpiFailed" class="kpi-val" style="color:var(--red);">0</div></div>
        </div>

        <div class="card" style="background:var(--card2);margin:14px 0;">
          <div class="row" style="flex-wrap:wrap;">
            <div style="flex:1;min-width:240px;">
              <div style="font-weight:700;font-size:14px;">1-Click App Connection (Firestore Sync)</div>
              <div class="muted">Automatically saves your Gateway URL & UPI ID into Firestore <span class="mono">settings/paymentGateway</span> so the installed APK uses this gateway immediately.</div>
            </div>
            <div class="row" style="flex-wrap:wrap;">
              <input id="syncGatewayUrl" class="input" style="width:260px;" placeholder="https://your-gateway-url" />
              <input id="syncUpiId" class="input" style="width:180px;" placeholder="Merchant@nyes" />
              <button id="syncSettingsBtn" type="button" class="btn btn-green btn-sm">Connect Gateway to App</button>
            </div>
          </div>
        </div>

        <div class="card" style="background:var(--card2);margin:14px 0;">
          <div class="row" style="flex-wrap:wrap;">
            <div style="flex:1;min-width:240px;">
              <div style="font-weight:700;font-size:14px;">Auto-Verify UPI Webhook Endpoint</div>
              <div class="muted">Forward Merchant UPI alerts (MacroDroid / Tasker / SMS Forwarder) to <span id="webhookUrlLabel" class="mono" style="color:var(--blue);"></span> with header <span class="mono">x-webhook-secret</span>.</div>
            </div>
          </div>
        </div>

        <div class="row" style="flex-wrap:wrap;margin-top:16px;">
          <div class="row" style="flex-wrap:wrap;">
            <button data-filter="All" class="btn btn-ghost btn-sm filter-btn">All</button>
            <button data-filter="Verifying" class="btn btn-ghost btn-sm filter-btn">Verifying</button>
            <button data-filter="Created" class="btn btn-ghost btn-sm filter-btn">Created</button>
            <button data-filter="Success" class="btn btn-ghost btn-sm filter-btn">Success</button>
            <button data-filter="Cancelled" class="btn btn-ghost btn-sm filter-btn">Cancelled</button>
            <button data-filter="Failed" class="btn btn-ghost btn-sm filter-btn">Failed</button>
          </div>
          <input id="searchOrdersInput" class="input" style="max-width:260px;" placeholder="Search Order ID, Email, UTR..." />
        </div>

        <div style="overflow-x:auto;">
          <table>
            <thead>
              <tr>
                <th>Order ID</th>
                <th>Player</th>
                <th>Amount</th>
                <th>UTR / Ref</th>
                <th>Status</th>
                <th>Updated</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody id="ordersTbody"></tbody>
          </table>
        </div>
      </div>
    </div>
  </div>
  <div id="toast" class="toast hidden"></div>
  <script src="/assets/admin.js"></script>
</body>
</html>`;
}

const CHECKOUT_CLIENT_JS = `
(function () {
  const body = document.body;
  const orderId = body.dataset.orderId;
  const token = body.dataset.token;
  const expiresMs = Number(body.dataset.expiresMs || 0);
  let currentStatus = body.dataset.status || "Created";

  const statusBadge = document.getElementById("statusBadge");
  const timerEl = document.getElementById("countdownTimer");
  const activeSection = document.getElementById("activeSection");
  const outcomeSection = document.getElementById("outcomeSection");
  const outcomeTitle = document.getElementById("outcomeTitle");
  const outcomeDesc = document.getElementById("outcomeDesc");
  const utrInput = document.getElementById("utrInput");
  const utrFeedback = document.getElementById("utrFeedback");
  const toastEl = document.getElementById("toast");

  function showToast(msg) {
    toastEl.textContent = msg;
    toastEl.classList.remove("hidden");
    setTimeout(() => toastEl.classList.add("hidden"), 2600);
  }

  function applyStatus(order) {
    currentStatus = order.status || "Created";
    statusBadge.textContent = currentStatus;
    statusBadge.className = "badge " + (
      currentStatus === "Success" ? "badge-success" :
      currentStatus === "Cancelled" ? "badge-cancelled" :
      (currentStatus === "Failed" || currentStatus === "Expired") ? "badge-failed" :
      "badge-pending"
    );

    if (currentStatus === "Success" || currentStatus === "Cancelled" || currentStatus === "Failed" || currentStatus === "Expired") {
      activeSection.classList.add("hidden");
      outcomeSection.classList.remove("hidden");
      if (currentStatus === "Success") {
        outcomeTitle.textContent = "Payment Successful!";
        outcomeTitle.style.color = "var(--green)";
        outcomeDesc.textContent = "₹" + order.amount + " has been verified and credited to your Okwin eSports Deposit Wallet.";
      } else if (currentStatus === "Cancelled") {
        outcomeTitle.textContent = "Payment Cancelled";
        outcomeTitle.style.color = "var(--amber)";
        outcomeDesc.textContent = order.cancelReason || "This payment was cancelled.";
      } else {
        outcomeTitle.textContent = "Payment Failed";
        outcomeTitle.style.color = "var(--red)";
        outcomeDesc.textContent = order.failureReason || "Payment window expired without confirmation.";
      }
      return true;
    }
    return false;
  }

  async function pollStatus() {
    try {
      const resp = await fetch("/api/orders/public-status?orderId=" + encodeURIComponent(orderId) + "&token=" + encodeURIComponent(token));
      if (!resp.ok) return;
      const data = await resp.json();
      applyStatus(data);
    } catch (_) {}
  }

  function tickCountdown() {
    if (!expiresMs) return;
    const rem = Math.max(0, Math.floor((expiresMs - Date.now()) / 1000));
    const mm = String(Math.floor(rem / 60)).padStart(2, "0");
    const ss = String(rem % 60).padStart(2, "0");
    timerEl.textContent = mm + ":" + ss;
    if (rem === 0) pollStatus();
  }

  document.getElementById("copyUpiBtn").addEventListener("click", async () => {
    const upi = document.getElementById("upiIdText").textContent.trim();
    try {
      await navigator.clipboard.writeText(upi);
      showToast("UPI ID Copied!");
    } catch (_) {
      showToast("Copy UPI: " + upi);
    }
  });

  document.getElementById("verifyNowBtn").addEventListener("click", async () => {
    showToast("Checking payment status...");
    await pollStatus();
  });

  document.getElementById("submitUtrBtn").addEventListener("click", async () => {
    const utr = utrInput.value.replace(/\\s+/g, "").trim();
    utrFeedback.textContent = "Submitting UTR...";
    try {
      const resp = await fetch("/api/orders/public-submit-utr", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ orderId, token, utr }),
      });
      const data = await resp.json();
      if (!resp.ok) {
        utrFeedback.style.color = "var(--red)";
        utrFeedback.textContent = data.error || "Invalid UTR";
        return;
      }
      utrFeedback.style.color = "var(--green)";
      utrFeedback.textContent = "UTR submitted (" + utr + "). Awaiting automatic confirmation...";
      applyStatus(data);
    } catch (e) {
      utrFeedback.style.color = "var(--red)";
      utrFeedback.textContent = "Network error submitting UTR";
    }
  });

  document.getElementById("cancelOrderBtn").addEventListener("click", async () => {
    const reason = window.prompt("Cancel reason (optional):", "Changed my mind");
    if (reason === null) return;
    try {
      const resp = await fetch("/api/orders/public-cancel", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ orderId, token, reason }),
      });
      const data = await resp.json();
      if (!resp.ok) {
        showToast(data.error || "Could not cancel order");
        return;
      }
      applyStatus(data);
      showToast("Payment Cancelled");
    } catch (_) {
      showToast("Network error while cancelling");
    }
  });

  tickCountdown();
  setInterval(tickCountdown, 1000);
  const pollTimer = setInterval(async () => {
    if (["Success", "Cancelled", "Failed", "Expired"].includes(currentStatus)) {
      clearInterval(pollTimer);
      return;
    }
    await pollStatus();
  }, 3000);
})();
`;

const ADMIN_CLIENT_JS = `
(function () {
  const loginCard = document.getElementById("loginCard");
  const dashboardRoot = document.getElementById("dashboardRoot");
  const secretInput = document.getElementById("adminSecretInput");
  const loginErr = document.getElementById("loginError");
  const ordersTbody = document.getElementById("ordersTbody");
  const searchInput = document.getElementById("searchOrdersInput");
  const syncGatewayUrl = document.getElementById("syncGatewayUrl");
  const syncUpiId = document.getElementById("syncUpiId");
  const webhookUrlLabel = document.getElementById("webhookUrlLabel");
  const toastEl = document.getElementById("toast");

  let adminToken = sessionStorage.getItem("okwin_admin_token") || "";
  let allOrders = [];
  let activeFilter = "All";

  const originUrl = document.body.dataset.baseUrl || window.location.origin;
  syncGatewayUrl.value = originUrl;
  syncUpiId.value = document.body.dataset.defaultUpi || "";
  webhookUrlLabel.textContent = originUrl + "/api/webhooks/upi-alert";

  function showToast(msg) {
    toastEl.textContent = msg;
    toastEl.classList.remove("hidden");
    setTimeout(() => toastEl.classList.add("hidden"), 2800);
  }

  function authHeaders() {
    return {
      "Content-Type": "application/json",
      "Authorization": "Bearer " + adminToken,
    };
  }

  function badgeClass(status) {
    if (status === "Success") return "badge-success";
    if (status === "Cancelled") return "badge-cancelled";
    if (status === "Failed" || status === "Expired") return "badge-failed";
    return "badge-pending";
  }

  function renderTable() {
    const query = (searchInput.value || "").trim().toLowerCase();
    const filtered = allOrders.filter((o) => {
      if (activeFilter !== "All" && o.status !== activeFilter) return false;
      if (!query) return true;
      return (
        String(o.orderId || "").toLowerCase().includes(query) ||
        String(o.userEmail || "").toLowerCase().includes(query) ||
        String(o.utr || "").toLowerCase().includes(query)
      );
    });

    ordersTbody.textContent = "";
    if (filtered.length === 0) {
      const tr = document.createElement("tr");
      const td = document.createElement("td");
      td.colSpan = 7;
      td.className = "muted";
      td.textContent = "No matching orders found.";
      tr.appendChild(td);
      ordersTbody.appendChild(tr);
      return;
    }

    for (const o of filtered) {
      const tr = document.createElement("tr");

      const tdId = document.createElement("td");
      tdId.className = "mono";
      tdId.textContent = o.orderId;
      tr.appendChild(tdId);

      const tdPlayer = document.createElement("td");
      tdPlayer.textContent = o.userEmail || o.userId || "-";
      tr.appendChild(tdPlayer);

      const tdAmt = document.createElement("td");
      tdAmt.style.fontWeight = "700";
      tdAmt.textContent = "₹" + Number(o.amount || 0);
      tr.appendChild(tdAmt);

      const tdUtr = document.createElement("td");
      tdUtr.className = "mono";
      tdUtr.textContent = o.utr || "-";
      tr.appendChild(tdUtr);

      const tdStatus = document.createElement("td");
      const badge = document.createElement("span");
      badge.className = "badge " + badgeClass(o.status);
      badge.textContent = o.status;
      tdStatus.appendChild(badge);
      if (o.cancelReason || o.failureReason) {
        const sub = document.createElement("div");
        sub.className = "muted";
        sub.style.fontSize = "11px";
        sub.textContent = o.cancelReason || o.failureReason;
        tdStatus.appendChild(sub);
      }
      tr.appendChild(tdStatus);

      const tdTime = document.createElement("td");
      tdTime.className = "muted";
      tdTime.textContent = o.updatedAt ? new Date(o.updatedAt).toLocaleString() : "-";
      tr.appendChild(tdTime);

      const tdActions = document.createElement("td");
      if (o.status === "Created" || o.status === "Verifying") {
        const wrap = document.createElement("div");
        wrap.className = "row";

        const btnApprove = document.createElement("button");
        btnApprove.type = "button";
        btnApprove.className = "btn btn-green btn-sm";
        btnApprove.textContent = "Verify Paid";
        btnApprove.addEventListener("click", () => handleOrderAction(o.orderId, "approve"));

        const btnFail = document.createElement("button");
        btnFail.type = "button";
        btnFail.className = "btn btn-red btn-sm";
        btnFail.textContent = "Fail";
        btnFail.addEventListener("click", () => handleOrderAction(o.orderId, "fail"));

        const btnCancel = document.createElement("button");
        btnCancel.type = "button";
        btnCancel.className = "btn btn-ghost btn-sm";
        btnCancel.textContent = "Cancel";
        btnCancel.addEventListener("click", () => handleOrderAction(o.orderId, "cancel"));

        wrap.appendChild(btnApprove);
        wrap.appendChild(btnFail);
        wrap.appendChild(btnCancel);
        tdActions.appendChild(wrap);
      } else {
        tdActions.className = "muted";
        tdActions.textContent = o.credited ? "Credited" : "Closed";
      }
      tr.appendChild(tdActions);
      ordersTbody.appendChild(tr);
    }
  }

  function updateKpis() {
    let credited = 0;
    let pending = 0;
    let cancelled = 0;
    let failed = 0;
    for (const o of allOrders) {
      if (o.status === "Success") credited += Number(o.amount || 0);
      else if (o.status === "Created" || o.status === "Verifying") pending += 1;
      else if (o.status === "Cancelled") cancelled += 1;
      else if (o.status === "Failed" || o.status === "Expired") failed += 1;
    }
    document.getElementById("kpiCredited").textContent = "₹" + credited;
    document.getElementById("kpiPending").textContent = String(pending);
    document.getElementById("kpiCancelled").textContent = String(cancelled);
    document.getElementById("kpiFailed").textContent = String(failed);
  }

  async function loadOrders() {
    const resp = await fetch("/api/admin/orders", { headers: authHeaders() });
    if (resp.status === 401) {
      logout();
      return;
    }
    const data = await resp.json();
    if (!resp.ok) {
      showToast(data.error || "Failed to load orders");
      return;
    }
    allOrders = data.orders || [];
    updateKpis();
    renderTable();
  }

  async function handleOrderAction(orderId, action) {
    let payload = {};
    if (action === "approve") {
      const utr = window.prompt("Enter UTR / Ref (optional, leaves existing UTR if blank):", "");
      if (utr === null) return;
      payload = { utr: utr.trim() };
    } else if (action === "fail") {
      const reason = window.prompt("Failure reason:", "Payment not received in bank statement");
      if (reason === null) return;
      payload = { reason };
    } else if (action === "cancel") {
      const reason = window.prompt("Cancel reason:", "Cancelled by merchant admin");
      if (reason === null) return;
      payload = { reason };
    }
    const resp = await fetch("/api/admin/orders/" + encodeURIComponent(orderId) + "/" + action, {
      method: "POST",
      headers: authHeaders(),
      body: JSON.stringify(payload),
    });
    const data = await resp.json();
    if (!resp.ok) {
      showToast(data.error || "Action failed");
      return;
    }
    showToast("Order " + orderId + " -> " + (data.status || action));
    await loadOrders();
  }

  function logout() {
    adminToken = "";
    sessionStorage.removeItem("okwin_admin_token");
    dashboardRoot.classList.add("hidden");
    loginCard.classList.remove("hidden");
  }

  document.getElementById("adminLoginBtn").addEventListener("click", async () => {
    loginErr.textContent = "";
    const secret = secretInput.value.trim();
    if (!secret) {
      loginErr.textContent = "Please enter ADMIN_PANEL_SECRET";
      return;
    }
    const resp = await fetch("/api/admin/login", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ secret }),
    });
    const data = await resp.json();
    if (!resp.ok) {
      loginErr.textContent = data.error || "Invalid secret";
      return;
    }
    adminToken = data.token;
    sessionStorage.setItem("okwin_admin_token", adminToken);
    loginCard.classList.add("hidden");
    dashboardRoot.classList.remove("hidden");
    await loadOrders();
  });

  document.getElementById("logoutAdminBtn").addEventListener("click", logout);
  document.getElementById("refreshOrdersBtn").addEventListener("click", loadOrders);
  searchInput.addEventListener("input", renderTable);

  document.querySelectorAll(".filter-btn").forEach((btn) => {
    btn.addEventListener("click", () => {
      activeFilter = btn.dataset.filter || "All";
      renderTable();
    });
  });

  document.getElementById("syncSettingsBtn").addEventListener("click", async () => {
    const gatewayUrl = syncGatewayUrl.value.trim();
    const upiId = syncUpiId.value.trim();
    const resp = await fetch("/api/admin/sync-settings", {
      method: "POST",
      headers: authHeaders(),
      body: JSON.stringify({ gatewayUrl, upiId }),
    });
    const data = await resp.json();
    if (!resp.ok) {
      showToast(data.error || "Sync failed");
      return;
    }
    showToast("Connected to Okwin eSports Firestore!");
  });

  if (adminToken) {
    loginCard.classList.add("hidden");
    dashboardRoot.classList.remove("hidden");
    loadOrders();
  }
})();
`;

module.exports = {
  renderCheckoutPage,
  renderAdminDashboardPage,
  CHECKOUT_CLIENT_JS,
  ADMIN_CLIENT_JS,
};
