package com.okwin.gateway.service

data class ParsedUpiAlert(
  val packageName: String,
  val appLabel: String,
  val title: String,
  val body: String,
  val amount: Int,
  val utr: String,
  val orderId: String,
)

object UpiAlertParser {
  private val trustedUpiPackages =
    mapOf(
      "com.phonepe.app.business" to "PhonePe Business",
      "com.phonepe.app" to "PhonePe",
      "com.google.android.apps.nbu.paisa.merchant" to "GPay Business",
      "com.google.android.apps.nbu.paisa.user" to "Google Pay",
      "com.paytm.business" to "Paytm Business",
      "net.one97.paytm" to "Paytm",
      "com.bharatpe.merchant" to "BharatPe",
      "in.org.npci.upiapp" to "BHIM UPI",
      "in.amazon.mShop.android.shopping" to "Amazon Pay",
      "com.naviapp" to "Navi UPI",
      "com.freecharge.android" to "Freecharge",
      "com.mobikwik_new" to "MobiKwik",
      "com.sbi.lotusintouch" to "YONO SBI",
      "com.csam.icici.bank.imobile" to "iMobile Pay",
      "com.snapwork.hdfc" to "HDFC Bank",
      "com.axis.mobile" to "Axis Mobile",
      "com.msf.kbank.mobile" to "Kotak811",
      "com.google.android.apps.messaging" to "Bank SMS",
      "com.android.mms" to "Bank SMS",
      "com.samsung.android.messaging" to "Bank SMS",
    )

  private val debitIgnoreKeywords =
    listOf(
      "debited",
      "paid to",
      "sent to",
      "transferred to",
      "requested from you",
      "payment request",
      "otp",
      "one time password",
      "declined",
      "failed",
      "unsuccessful",
    )

  private val creditConfirmKeywords =
    listOf(
      "received",
      "credited",
      "paid you",
      "sent you",
      "money received",
      "payment of",
      "deposited",
      "upi credit",
    )

  private val amountRegex =
    Regex("(?:₹|rs\\.?|inr)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)", RegexOption.IGNORE_CASE)
  private val orderRegex = Regex("\\b(OKW[A-Z0-9]{10,24})\\b", RegexOption.IGNORE_CASE)
  private val labeledUtrRegex =
    Regex("(?:utr|ref(?:\\s*no\\.?)?|upi\\s*ref|txn\\s*id)[:\\s#-]*(\\d{12})", RegexOption.IGNORE_CASE)
  private val twelveDigitRegex = Regex("\\b(\\d{12})\\b")

  fun isSupportedPackage(packageName: String, listenAllApps: Boolean): Boolean {
    if (listenAllApps) return true
    return trustedUpiPackages.containsKey(packageName)
  }

  fun appLabelFor(packageName: String): String =
    trustedUpiPackages[packageName] ?: packageName.substringAfterLast('.').ifBlank { "UPI App" }

  fun parseNotification(
    packageName: String,
    title: String,
    body: String,
  ): ParsedUpiAlert? {
    val combined = "$title $body".trim()
    if (combined.isBlank()) return null

    val lower = combined.lowercase()
    if (debitIgnoreKeywords.any { lower.contains(it) }) {
      return null
    }
    if (creditConfirmKeywords.none { lower.contains(it) }) {
      return null
    }

    val amountMatch = amountRegex.find(combined) ?: return null
    val rawNumeric = amountMatch.groupValues[1].replace(",", "")
    val amountDouble = rawNumeric.toDoubleOrNull() ?: return null
    val amount = amountDouble.toInt()
    if (amount <= 0) return null

    val utr =
      (labeledUtrRegex.find(combined)?.groupValues?.getOrNull(1)
        ?: twelveDigitRegex.find(combined)?.groupValues?.getOrNull(1))
        .orEmpty()

    val orderId = orderRegex.find(combined)?.groupValues?.getOrNull(1)?.uppercase().orEmpty()

    return ParsedUpiAlert(
      packageName = packageName,
      appLabel = appLabelFor(packageName),
      title = title.trim(),
      body = body.trim(),
      amount = amount,
      utr = utr,
      orderId = orderId,
    )
  }
}
