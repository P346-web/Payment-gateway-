package com.example.ui.viewmodel

import com.example.model.AirdropOffer
import com.example.model.AppSettings
import com.example.model.AppStatusConfig
import com.example.model.BannerItem
import com.example.model.ChatMessage
import com.example.model.GameCategory
import com.example.model.LeaderboardEntry
import com.example.model.NotificationItem
import com.example.model.PaymentOrder
import com.example.model.ReferralItem
import com.example.model.SocialLinks
import com.example.model.Tournament
import com.example.model.TransactionItem
import com.example.model.UserProfile

enum class AuthStage {
  CHECKING,
  UNAUTHENTICATED,
  AUTHENTICATED,
}

enum class MainTab {
  HOME,
  WALLET,
  RANK,
  HELP,
  PROFILE,
}

enum class MyMatchFilter(val label: String) {
  UPCOMING("Upcoming"),
  ONGOING("Ongoing"),
  RESULTS("Results"),
}

data class ToastBanner(
  val message: String,
  val isError: Boolean = false,
  val id: Long = System.currentTimeMillis(),
)

data class MszUiState(
  val authStage: AuthStage = AuthStage.CHECKING,
  val authBusy: Boolean = false,
  val currentTab: MainTab = MainTab.HOME,
  val myMatchFilter: MyMatchFilter = MyMatchFilter.UPCOMING,
  val selectedCategory: String? = null,
  val settings: AppSettings = AppSettings(),
  val socials: SocialLinks = SocialLinks(),
  val appStatus: AppStatusConfig = AppStatusConfig(),
  val liveActiveCount: Int = 0,
  val forceUpdateRequired: Boolean = false,
  val user: UserProfile? = null,
  val banners: List<BannerItem> = emptyList(),
  val games: List<GameCategory> = emptyList(),
  val tournaments: List<Tournament> = emptyList(),
  val isHomeLoading: Boolean = false,
  val transactions: List<TransactionItem> = emptyList(),
  val paymentOrders: List<PaymentOrder> = emptyList(),
  val activePaymentOrder: PaymentOrder? = null,
  val isVerifyingPayment: Boolean = false,
  val isWalletLoading: Boolean = false,
  val leaderboard: List<LeaderboardEntry> = emptyList(),
  val isLeaderboardLoading: Boolean = false,
  val referrals: List<ReferralItem> = emptyList(),
  val isReferralsLoading: Boolean = false,
  val notifications: List<NotificationItem> = emptyList(),
  val unreadNotifCount: Int = 0,
  val activeAirdrop: AirdropOffer? = null,
  val openAirdropModalSignal: Int = 0,
  val matchChatMessages: List<ChatMessage> = emptyList(),
  val globalChatMessages: List<ChatMessage> = emptyList(),
  val directMessages: List<ChatMessage> = emptyList(),
  val isActionBusy: Boolean = false,
  val isRefreshing: Boolean = false,
  val toast: ToastBanner? = null,
)
