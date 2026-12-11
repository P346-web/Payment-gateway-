"use strict";

const { describe, it } = require("node:test");
const assert = require("node:assert/strict");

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
  escapeHtml,
} = require("../lib/security");

describe("Okwin Self-Hosted Payment Gateway Helpers", () => {
  it("generates unique OKW-prefixed order IDs", () => {
    const id1 = generateOrderId();
    const id2 = generateOrderId();
    assert.match(id1, /^OKW\d{13}[A-F0-9]{6}$/);
    assert.notEqual(id1, id2);
  });

  it("validates 12-digit UTR strictly", () => {
    assert.deepEqual(validateUtr(" 4123 4567 8901 "), {
      valid: true,
      utr: "412345678901",
      error: "",
    });
    assert.equal(validateUtr("12345").valid, false);
    assert.equal(validateUtr("41234567890A").valid, false);
  });

  it("builds trackable UPI intent URI with tr and am parameters", () => {
    const uri = buildUpiIntentUri({
      upiId: "Merchant@nyes",
      payeeName: "Okwin eSports",
      amount: 150,
      orderId: "OKW1234567890ABC",
    });
    assert.ok(uri.startsWith("upi://pay?"));
    assert.ok(uri.includes("pa=Merchant%40nyes"));
    assert.ok(uri.includes("tr=OKW1234567890ABC"));
    assert.ok(uri.includes("am=150"));
    assert.ok(uri.includes("cu=INR"));
  });

  it("signs and verifies checkout tokens and rejects tampering", () => {
    const secret = "super-secret-signing-key";
    const token = signCheckoutToken(secret, "OKW999", "uid_1");
    assert.equal(verifyCheckoutToken(secret, "OKW999", "uid_1", token), true);
    assert.equal(verifyCheckoutToken(secret, "OKW999", "uid_2", token), false);
    assert.equal(verifyCheckoutToken(secret, "OKW888", "uid_1", token), false);
  });

  it("signs and verifies admin session tokens with expiration", () => {
    const secret = "admin-hmac-secret";
    const validToken = signAdminSession(secret, Date.now() + 60_000);
    const expiredToken = signAdminSession(secret, Date.now() - 10_000);
    assert.equal(verifyAdminSession(secret, validToken), true);
    assert.equal(verifyAdminSession(secret, expiredToken), false);
    assert.equal(verifyAdminSession(secret, "tampered.token"), false);
  });

  it("extracts orderId, amount, and 12-digit UTR from UPI alert notifications", () => {
    const parsed = extractUpiDetailsFromText({
      title: "Received ₹250 from Rahul",
      note: "Paid for OKW1733999888AABB. UPI Ref 501234567890",
    });
    assert.equal(parsed.orderId, "OKW1733999888AABB");
    assert.equal(parsed.amount, 250);
    assert.equal(parsed.utr, "501234567890");
  });

  it("performs safe timing equal and HTML escaping", () => {
    assert.equal(safeTimingEqual("abc123", "abc123"), true);
    assert.equal(safeTimingEqual("abc123", "abc124"), false);
    assert.equal(safeTimingEqual("", "abc123"), false);
    assert.equal(escapeHtml('<script>alert("x")</script>'), "&lt;script&gt;alert(&quot;x&quot;)&lt;/script&gt;");
  });
});
