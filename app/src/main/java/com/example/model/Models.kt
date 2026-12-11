package com.example.model

data class AuthSession(
  val uid: String,
  val email: String,
  val idToken: String,
  val refreshToken: String,
  val expiresAtMillis: Long,
)

enum class AppThemePreset {
  ORANGE,
  BLUE,
  GREEN,
  RED,
}

data class PricingConfig(
  val vipWeekly: Int = 49,
  val vipMonthly: Int = 149,
  val itemCrown: Int = 20,
  val itemTick: Int = 20,
  val itemAvatar: Int = 15,
)

data class AppStatusConfig(
  val status: String = "open",
  val message: String = "",
  val start: String = "",
  val end: String = "",
)

data class SocialLinks(
  val whatsapp: String = "",
  val instagram: String = "",
  val discord: String = "",
  val telegram: String = "",
  val youtube: String = "",
)

data class PaymentGatewayConfig(
  val enabled: Boolean = true,
  val gatewayUrl: String = "",
  val provider: String = "Okwin Own Gateway",
  val timeoutSeconds: Int = 300,
  val allowManualUtrFallback: Boolean = true,
)

enum class PaymentOrderStatus(val label: String) {
  CREATED("Created"),
  VERIFYING("Verifying"),
  SUCCESS("Success"),
  FAILED("Failed"),
  CANCELLED("Cancelled"),
  EXPIRED("Expired"),
  ;

  val isTerminal: Boolean
    get() = this == SUCCESS || this == FAILED || this == CANCELLED || this == EXPIRED

  companion object {
    fun fromRaw(raw: String): PaymentOrderStatus {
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

data class PaymentOrder(
  val orderId: String = "",
  val userId: String = "",
  val userEmail: String = "",
  val amount: Int = 0,
  val upiId: String = "",
  val upiUri: String = "",
  val paymentUrl: String = "",
  val provider: String = "Okwin Own Gateway",
  val status: PaymentOrderStatus = PaymentOrderStatus.CREATED,
  val utr: String = "",
  val failureReason: String = "",
  val cancelReason: String = "",
  val createdAtMillis: Long = 0L,
  val expiresAtMillis: Long = 0L,
  val updatedAtMillis: Long = 0L,
  val credited: Boolean = false,
)

data class AppSettings(
  val appName: String = "Okwin eSports",
  val logoUrl: String = "https://i.ibb.co/PGcLFL1n/1000266360.png",
  val whatsapp: String = "",
  val upiId: String = "",
  val minDeposit: Int = 10,
  val signupBonus: Int = 0,
  val latestVersion: Int = 1,
  val updateLink: String = "",
  val privacyPolicy: String = "",
  val fairPlayPolicy: String = "",
  val widMin: Int = 50,
  val widMax: Int = 5000,
  val referralBonus: Int = 0,
  val pricing: PricingConfig = PricingConfig(),
  val themePreset: AppThemePreset = AppThemePreset.ORANGE,
  val paymentGateway: PaymentGatewayConfig = PaymentGatewayConfig(),
)

data class BannerItem(
  val id: String = "",
  val url: String = "",
  val link: String = "",
)

data class GameCategory(
  val id: String = "",
  val name: String = "",
  val url: String = "",
)

data class WalletBalances(
  val winning: Double = 0.0,
  val deposit: Double = 0.0,
  val bonus: Double = 0.0,
) {
  val total: Double
    get() = winning + deposit + bonus
}

data class AirdropOffer(
  val type: String = "",
  val title: String = "",
  val desc: String = "",
  val price: Int = 0,
  val requirePay: Boolean = false,
  val expiresAtIso: String = "",
)

data class UserProfile(
  val uid: String = "",
  val ffName: String = "",
  val email: String = "",
  val wallets: WalletBalances = WalletBalances(),
  val purchasedItems: List<String> = emptyList(),
  val purchasedItemExpiries: Map<String, String> = emptyMap(),
  val vipExpiryIso: String? = null,
  val status: String = "Active",
  val myReferralCode: String = "",
  val avatar: String = "👦",
  val notifOn: Boolean = true,
  val lastRankMonth: Int = 0,
  val currentMonthWinnings: Double = 0.0,
  val claimedLevels: List<Int> = emptyList(),
  val activeAirdrop: AirdropOffer? = null,
  val lastAirdropClaimedIso: String? = null,
)

data class JoinedPlayer(
  val userDocId: String = "",
  val ffName: String = "",
  val ffUid: String = "",
  val slot: Int = 0,
  val avatar: String = "👦",
  val joinedAtIso: String = "",
  val vip: Boolean = false,
  val crown: Boolean = false,
  val tick: Boolean = false,
  val level: Int = 1,
  val rank: String = "Bronze",
)

data class Tournament(
  val id: String = "",
  val name: String = "",
  val serial: String? = null,
  val category: String = "",
  val type: String = "",
  val map: String = "",
  val timeRaw: String = "",
  val fee: Int = 0,
  val pool: Int = 0,
  val perKill: Int = 0,
  val max: Int = 0,
  val status: String = "Upcoming",
  val banner: String = "",
  val rules: String = "",
  val publishRoom: Boolean = false,
  val roomId: String = "",
  val roomPass: String = "",
  val isVipOnly: Boolean = false,
  val joinedUsers: List<JoinedPlayer> = emptyList(),
)

data class TransactionItem(
  val id: String = "",
  val type: String = "",
  val desc: String = "",
  val amount: Double = 0.0,
  val status: String = "Success",
  val timestampMillis: Long = 0L,
  val isCredit: Boolean = false,
  val isDebit: Boolean = false,
  val rejectReason: String = "",
  val orderId: String = "",
)

data class ReferralItem(
  val id: String = "",
  val refereeName: String = "",
  val status: String = "Pending",
  val timestampMillis: Long = 0L,
)

data class NotificationItem(
  val id: String = "",
  val title: String = "",
  val body: String = "",
  val timestampMillis: Long = 0L,
  val code: String? = null,
  val category: String? = null,
  val isManual: Boolean = false,
)

data class ChatMessage(
  val id: String = "",
  val uid: String = "",
  val senderName: String = "",
  val senderType: String = "user",
  val text: String = "",
  val avatar: String = "👦",
  val isVip: Boolean = false,
  val hasCrown: Boolean = false,
  val hasTick: Boolean = false,
  val level: Int = 1,
  val rank: String = "Bronze",
  val timestampMillis: Long = 0L,
)

data class LeaderboardEntry(
  val rankPosition: Int,
  val uid: String,
  val ffName: String,
  val avatar: String,
  val winnings: Double,
  val currentMonthWinnings: Double,
  val isVip: Boolean,
  val hasCrown: Boolean,
  val hasTick: Boolean,
  val level: Int,
)

data class RankTier(
  val name: String,
  val iconUrl: String,
)
