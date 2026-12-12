package com.okwin.gateway.model

data class AuthSession(
  val uid: String,
  val email: String,
  val idToken: String,
  val refreshToken: String,
  val expiresAtMillis: Long,
)

data class FirebaseTargetConfig(
  val projectId: String = "",
  val apiKey: String = "",
) {
  val isCustom: Boolean
    get() = projectId.isNotBlank() && apiKey.isNotBlank()
}

enum class OrderStatus(val label: String) {
  CREATED("Created"),
  VERIFYING("Verifying"),
  SUCCESS("Success"),
  FAILED("Failed"),
  CANCELLED("Cancelled"),
  EXPIRED("Expired"),
  ;

  val isActive: Boolean
    get() = this == CREATED || this == VERIFYING

  val isTerminal: Boolean
    get() = !isActive

  companion object {
    fun fromRaw(raw: String): OrderStatus {
      return when (raw.trim().lowercase()) {
        "success", "approved", "paid", "completed" -> SUCCESS
        "verifying", "pending", "processing" -> VERIFYING
        "failed", "rejected", "error" -> FAILED
        "cancelled", "canceled" -> CANCELLED
        "expired", "timeout" -> EXPIRED
        else -> CREATED
      }
    }
  }
}

data class GatewayOrder(
  val orderId: String = "",
  val userId: String = "",
  val userEmail: String = "",
  val amount: Int = 0,
  val upiId: String = "",
  val provider: String = "Okwin Own Gateway",
  val status: OrderStatus = OrderStatus.CREATED,
  val utr: String = "",
  val failureReason: String = "",
  val cancelReason: String = "",
  val createdAtMillis: Long = 0L,
  val expiresAtMillis: Long = 0L,
  val updatedAtMillis: Long = 0L,
  val credited: Boolean = false,
)

data class GatewaySettings(
  val enabled: Boolean = true,
  val gatewayUrl: String = "",
  val provider: String = "Okwin Own Gateway",
  val timeoutSeconds: Int = 300,
  val allowManualUtrFallback: Boolean = true,
  val upiId: String = "Merchant@nyes",
  val appName: String = "Okwin eSports",
)

data class GatewayPreferences(
  val autoVerifyEnabled: Boolean = true,
  val autoFailExpired: Boolean = true,
  val listenAllApps: Boolean = false,
  val webhookForwardUrl: String = "",
  val webhookSecret: String = "",
)

data class UpiAlertLog(
  val id: String = "",
  val packageName: String = "",
  val appLabel: String = "",
  val title: String = "",
  val body: String = "",
  val parsedAmount: Int = 0,
  val parsedUtr: String = "",
  val parsedOrderId: String = "",
  val matchedOrderId: String = "",
  val outcome: String = "",
  val timestampMillis: Long = 0L,
)

enum class GatewayTab(val label: String) {
  ORDERS("Orders"),
  ALERTS("UPI Alerts"),
  CANCELS("Cancels"),
  SETUP("Setup"),
}
