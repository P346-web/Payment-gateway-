package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Paragliding
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.HeadsetMic
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.data.TournamentRepository
import com.example.model.AirdropOffer
import com.example.ui.components.FloatingToastBanner
import com.example.ui.components.openWhatsAppSupport
import com.example.ui.screens.AirdropDialog
import com.example.ui.screens.AppScheduleLockOverlay
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.AvatarPickerBottomSheet
import com.example.ui.screens.CategoryMatchesScreen
import com.example.ui.screens.ChangePasswordDialog
import com.example.ui.screens.ChatModalDialog
import com.example.ui.screens.DepositBottomSheet
import com.example.ui.screens.EditNameDialog
import com.example.ui.screens.ForceUpdateOverlay
import com.example.ui.screens.HelpScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LeaderboardScreen
import com.example.ui.screens.LevelRewardsDialog
import com.example.ui.screens.MatchDetailDialog
import com.example.ui.screens.NotificationsBottomSheet
import com.example.ui.screens.PolicyDialog
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ReferEarnBottomSheet
import com.example.ui.screens.VipStoreBottomSheet
import com.example.ui.screens.WalletScreen
import com.example.ui.screens.WithdrawBottomSheet
import com.example.ui.theme.BrandGold
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.AuthStage
import com.example.ui.viewmodel.MainTab
import com.example.ui.viewmodel.MszUiState
import com.example.ui.viewmodel.MszViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val viewModel: MszViewModel = viewModel()
      val uiState by viewModel.uiState.collectAsStateWithLifecycle()
      val focusManager = LocalFocusManager.current
      val keyboardController = LocalSoftwareKeyboardController.current
      val textToolbar = LocalTextToolbar.current

      LaunchedEffect(
        uiState.authStage,
        uiState.currentTab,
        uiState.selectedCategory,
        uiState.forceUpdateRequired,
        uiState.appStatus,
      ) {
        if (textToolbar.status == TextToolbarStatus.Shown) {
          textToolbar.hide()
        }
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
      }

      LaunchedEffect(uiState.toast?.id) {
        if (uiState.toast != null) {
          delay(3500L)
          viewModel.clearToast()
        }
      }

      MyApplicationTheme(themePreset = uiState.settings.themePreset) {
        Box(modifier = Modifier.fillMaxSize()) {
          when (uiState.authStage) {
            AuthStage.CHECKING -> SplashLoadingScreen(appName = uiState.settings.appName, logoUrl = uiState.settings.logoUrl)
            AuthStage.UNAUTHENTICATED -> {
              Box(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                AuthScreen(
                  settings = uiState.settings,
                  isBusy = uiState.authBusy,
                  onLogin = viewModel::login,
                  onRegister = viewModel::register,
                )
              }
            }
            AuthStage.AUTHENTICATED -> {
              AuthenticatedAppContent(uiState = uiState, viewModel = viewModel)
            }
          }

          AppScheduleLockOverlay(appStatus = uiState.appStatus)

          if (uiState.forceUpdateRequired) {
            ForceUpdateOverlay(updateLink = uiState.settings.updateLink)
          }

          FloatingToastBanner(
            toast = uiState.toast,
            modifier =
              Modifier.align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 84.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun SplashLoadingScreen(appName: String, logoUrl: String) {
  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .windowInsetsPadding(WindowInsets.safeDrawing),
    contentAlignment = Alignment.Center,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      AsyncImage(
        model = logoUrl.ifBlank { R.drawable.web_logo },
        placeholder = painterResource(R.drawable.web_logo),
        error = painterResource(R.drawable.web_logo),
        contentDescription = appName,
        contentScale = ContentScale.Fit,
        modifier = Modifier.height(104.dp).aspectRatio(1.5f).clip(RoundedCornerShape(16.dp)),
      )
      Spacer(modifier = Modifier.height(14.dp))
      Text(
        text = appName.uppercase(),
        fontSize = 22.sp,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.primary,
        letterSpacing = 1.5.sp,
      )
      Spacer(modifier = Modifier.height(16.dp))
      CircularProgressIndicator(
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(32.dp),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedAppContent(
  uiState: MszUiState,
  viewModel: MszViewModel,
) {
  val context = LocalContext.current

  var selectedMatchId by remember { mutableStateOf<String?>(null) }
  var showDepositSheet by remember { mutableStateOf(false) }
  var showWithdrawSheet by remember { mutableStateOf(false) }
  var showVipStoreSheet by remember { mutableStateOf(false) }
  var showAirdropDialog by remember { mutableStateOf(false) }
  var showAvatarSheet by remember { mutableStateOf(false) }
  var showGlobalChat by remember { mutableStateOf(false) }
  var showDirectMessages by remember { mutableStateOf(false) }
  var showNotificationsSheet by remember { mutableStateOf(false) }
  var showReferSheet by remember { mutableStateOf(false) }
  var showLevelDialog by remember { mutableStateOf(false) }
  var showEditNameDialog by remember { mutableStateOf(false) }
  var showChangePasswordDialog by remember { mutableStateOf(false) }
  var policyDialogTitle by remember { mutableStateOf<String?>(null) }
  var showLogoutConfirm by remember { mutableStateOf(false) }

  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val textToolbar = LocalTextToolbar.current
  LaunchedEffect(
    selectedMatchId,
    showDepositSheet,
    showWithdrawSheet,
    showVipStoreSheet,
    showAirdropDialog,
    showAvatarSheet,
    showGlobalChat,
    showDirectMessages,
    showNotificationsSheet,
    showReferSheet,
    showLevelDialog,
    showEditNameDialog,
    showChangePasswordDialog,
    policyDialogTitle,
    showLogoutConfirm,
  ) {
    if (textToolbar.status == TextToolbarStatus.Shown) {
      textToolbar.hide()
    }
    focusManager.clearFocus(force = true)
    keyboardController?.hide()
  }

  var lastHandledAirdropSignal by remember { mutableIntStateOf(0) }
  LaunchedEffect(uiState.openAirdropModalSignal) {
    if (uiState.openAirdropModalSignal > lastHandledAirdropSignal && uiState.activeAirdrop != null) {
      lastHandledAirdropSignal = uiState.openAirdropModalSignal
      showAirdropDialog = true
    }
  }

  BackHandler(enabled = uiState.currentTab != MainTab.HOME && uiState.selectedCategory == null) {
    viewModel.selectTab(MainTab.HOME)
  }

  val totalBalance =
    (uiState.user?.wallets?.deposit ?: 0.0) +
      (uiState.user?.wallets?.winning ?: 0.0) +
      (uiState.user?.wallets?.bonus ?: 0.0)

  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      if (uiState.selectedCategory == null) {
        TopAppBar(
          title = {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              AsyncImage(
                model = uiState.settings.logoUrl.ifBlank { R.drawable.web_logo },
                placeholder = painterResource(R.drawable.web_logo),
                error = painterResource(R.drawable.web_logo),
                contentDescription = uiState.settings.appName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.height(38.dp).aspectRatio(1.5f).clip(RoundedCornerShape(6.dp)),
              )
            }
          },
          actions = {
            IconButton(
              onClick = { viewModel.refreshCurrentView(showBanner = true) },
              enabled = !uiState.isRefreshing,
              modifier = Modifier.testTag("top_refresh_button"),
            ) {
              if (uiState.isRefreshing) {
                CircularProgressIndicator(
                  strokeWidth = 2.dp,
                  modifier = Modifier.size(18.dp),
                )
              } else {
                Icon(
                  imageVector = Icons.Filled.Refresh,
                  contentDescription = "Refresh",
                )
              }
            }

            IconButton(
              onClick = {
                viewModel.markNotificationsOpened()
                showNotificationsSheet = true
              },
              modifier = Modifier.testTag("notifications_button"),
            ) {
              BadgedBox(
                badge = {
                  if (uiState.unreadNotifCount > 0) {
                    Badge(containerColor = ErrorRed, contentColor = Color.White) {
                      Text(
                        text = if (uiState.unreadNotifCount > 9) "9+" else "${uiState.unreadNotifCount}",
                        fontSize = 10.sp,
                      )
                    }
                  }
                },
              ) {
                Icon(
                  imageVector = Icons.Filled.Notifications,
                  contentDescription = "Notifications",
                )
              }
            }

            Surface(
              modifier =
                Modifier.padding(end = 12.dp)
                  .clip(RoundedCornerShape(20.dp))
                  .clickable { viewModel.selectTab(MainTab.WALLET) }
                  .testTag("header_wallet_pill"),
              shape = RoundedCornerShape(20.dp),
              color = MaterialTheme.colorScheme.primaryContainer,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.AccountBalanceWallet,
                  contentDescription = "Wallet Balance",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = "₹${totalBalance.toInt()}",
                  fontSize = 13.sp,
                  fontWeight = FontWeight.ExtraBold,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
              }
            }
          },
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.surface,
              titleContentColor = MaterialTheme.colorScheme.onSurface,
            ),
        )
      }
    },
    bottomBar = {
      if (uiState.selectedCategory == null) {
        NavigationBar(
          containerColor = MaterialTheme.colorScheme.surface,
        ) {
          MainNavItem(
            tab = MainTab.HOME,
            label = "Home",
            selectedIcon = Icons.Filled.Home,
            unselectedIcon = Icons.Outlined.Home,
            selected = uiState.currentTab == MainTab.HOME,
            onClick = { viewModel.selectTab(MainTab.HOME) },
          )
          MainNavItem(
            tab = MainTab.WALLET,
            label = "Wallet",
            selectedIcon = Icons.Filled.AccountBalanceWallet,
            unselectedIcon = Icons.Outlined.AccountBalanceWallet,
            selected = uiState.currentTab == MainTab.WALLET,
            onClick = { viewModel.selectTab(MainTab.WALLET) },
          )
          MainNavItem(
            tab = MainTab.RANK,
            label = "Rank",
            selectedIcon = Icons.Filled.EmojiEvents,
            unselectedIcon = Icons.Outlined.EmojiEvents,
            selected = uiState.currentTab == MainTab.RANK,
            onClick = { viewModel.selectTab(MainTab.RANK) },
          )
          MainNavItem(
            tab = MainTab.HELP,
            label = "Help",
            selectedIcon = Icons.Filled.HeadsetMic,
            unselectedIcon = Icons.Outlined.HeadsetMic,
            selected = uiState.currentTab == MainTab.HELP,
            onClick = { viewModel.selectTab(MainTab.HELP) },
          )
          MainNavItem(
            tab = MainTab.PROFILE,
            label = "Profile",
            selectedIcon = Icons.Filled.Person,
            unselectedIcon = Icons.Outlined.Person,
            selected = uiState.currentTab == MainTab.PROFILE,
            onClick = { viewModel.selectTab(MainTab.PROFILE) },
          )
        }
      }
    },
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      val activeCategory = uiState.selectedCategory
      if (activeCategory != null) {
        CategoryMatchesScreen(
          categoryName = activeCategory,
          tournaments = uiState.tournaments,
          currentUid = uiState.user?.uid.orEmpty(),
          isRefreshing = uiState.isRefreshing,
          onRefresh = { viewModel.refreshCurrentView() },
          onBack = viewModel::closeCategory,
          onOpenMatch = { selectedMatchId = it.id },
        )
      } else {
        when (uiState.currentTab) {
          MainTab.HOME -> {
            HomeScreen(
              banners = uiState.banners,
              games = uiState.games,
              tournaments = uiState.tournaments,
              currentUid = uiState.user?.uid.orEmpty(),
              myMatchFilter = uiState.myMatchFilter,
              isLoading = uiState.isHomeLoading,
              isRefreshing = uiState.isRefreshing,
              onRefresh = { viewModel.refreshCurrentView() },
              onSelectFilter = viewModel::setMyMatchFilter,
              onSelectCategory = viewModel::openCategory,
              onOpenMatch = { selectedMatchId = it.id },
            )
          }
          MainTab.WALLET -> {
            WalletScreen(
              user = uiState.user,
              transactions = uiState.transactions,
              paymentOrders = uiState.paymentOrders,
              isVerifying = uiState.isVerifyingPayment,
              isLoading = uiState.isWalletLoading,
              isRefreshing = uiState.isRefreshing,
              onRefresh = { viewModel.refreshCurrentView() },
              onOpenDeposit = {
                viewModel.refreshProfile()
                viewModel.clearActivePaymentOrder()
                showDepositSheet = true
              },
              onOpenWithdraw = {
                viewModel.refreshProfile()
                showWithdrawSheet = true
              },
              onVerifyOrder = viewModel::verifySpecificOrder,
              onCancelOrder = { orderId -> viewModel.cancelPaymentOrder(orderId) },
              onRetryOrder = { order ->
                viewModel.retryPaymentOrder(order)
                showDepositSheet = true
              },
            )
          }
          MainTab.RANK -> {
            LeaderboardScreen(
              entries = uiState.leaderboard,
              isLoading = uiState.isLeaderboardLoading,
              isRefreshing = uiState.isRefreshing,
              onRefresh = { viewModel.refreshCurrentView() },
            )
          }
          MainTab.HELP -> {
            HelpScreen(
              socials = uiState.socials,
              banners = uiState.banners,
            )
          }
          MainTab.PROFILE -> {
            ProfileScreen(
              user = uiState.user,
              settings = uiState.settings,
              tournaments = uiState.tournaments,
              isBusy = uiState.isActionBusy,
              isRefreshing = uiState.isRefreshing,
              onRefresh = { viewModel.refreshCurrentView() },
              onOpenAvatarPicker = { showAvatarSheet = true },
              onOpenEditName = { showEditNameDialog = true },
              onOpenLevelModal = { showLevelDialog = true },
              onOpenVipStore = {
                viewModel.refreshStoreData()
                showVipStoreSheet = true
              },
              onOpenDirectMessage = {
                if (TournamentRepository.isVipActive(uiState.user)) {
                  showDirectMessages = true
                } else {
                  viewModel.showToast("Exclusive Feature for VIP Members Only!", isError = true)
                }
              },
              onRedeemCode = viewModel::redeemCode,
              onOpenRefer = {
                viewModel.loadReferrals()
                showReferSheet = true
              },
              onOpenGlobalChat = { showGlobalChat = true },
              onOpenChangePassword = { showChangePasswordDialog = true },
              onToggleNotifications = viewModel::toggleNotifications,
              onOpenPolicy = { title -> policyDialogTitle = title },
              onLogout = { showLogoutConfirm = true },
            )
          }
        }
      }

      if (uiState.selectedCategory == null) {
        Column(
          modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
          horizontalAlignment = Alignment.End,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          uiState.activeAirdrop?.let { drop ->
            AirdropFloatingPill(
              drop = drop,
              onExpired = viewModel::clearExpiredAirdrop,
              onClick = { showAirdropDialog = true },
            )
          }
          if (uiState.settings.whatsapp.isNotBlank()) {
            FloatingActionButton(
              onClick = {
                openWhatsAppSupport(
                  context = context,
                  phone = uiState.settings.whatsapp,
                  message = "Hi, I need support regarding ${uiState.settings.appName}.",
                )
              },
              containerColor = Color(0xFF25D366),
              contentColor = Color.White,
              modifier = Modifier.testTag("whatsapp_support_fab"),
            ) {
              Icon(
                imageVector = Icons.Filled.Chat,
                contentDescription = "WhatsApp Support",
              )
            }
          }
        }
      }
    }
  }

  val selectedMatch = selectedMatchId?.let { id -> uiState.tournaments.firstOrNull { it.id == id } }
  if (selectedMatch != null) {
    MatchDetailDialog(
      tournament = selectedMatch,
      user = uiState.user,
      isBusy = uiState.isActionBusy,
      toast = uiState.toast,
      chatMessages = uiState.matchChatMessages,
      onStartChat = viewModel::startMatchChat,
      onStopChat = viewModel::stopMatchChat,
      onSendChat = viewModel::sendMatchChatMessage,
      onJoinMatch = viewModel::joinMatch,
      onShowToast = viewModel::showToast,
      onDismiss = {
        viewModel.stopMatchChat()
        selectedMatchId = null
      },
    )
  }

  if (showDepositSheet) {
    DepositBottomSheet(
      user = uiState.user,
      settings = uiState.settings,
      activeOrder = uiState.activePaymentOrder,
      isVerifying = uiState.isVerifyingPayment,
      isBusy = uiState.isActionBusy,
      toast = uiState.toast,
      onStartAutoOrder = viewModel::startAutoDepositOrder,
      onVerifyNow = viewModel::verifyActiveOrderNow,
      onCancelOrder = viewModel::cancelPaymentOrder,
      onSubmitUtr = viewModel::submitOrderUtr,
      onClearOrder = viewModel::clearActivePaymentOrder,
      onSubmitDeposit = viewModel::submitDeposit,
      onShowToast = viewModel::showToast,
      onDismiss = {
        viewModel.clearActivePaymentOrder()
        showDepositSheet = false
      },
    )
  }

  if (showWithdrawSheet) {
    WithdrawBottomSheet(
      user = uiState.user,
      settings = uiState.settings,
      isBusy = uiState.isActionBusy,
      toast = uiState.toast,
      onSubmitWithdraw = viewModel::submitWithdraw,
      onDismiss = { showWithdrawSheet = false },
    )
  }

  if (showVipStoreSheet) {
    VipStoreBottomSheet(
      user = uiState.user,
      settings = uiState.settings,
      isBusy = uiState.isActionBusy,
      toast = uiState.toast,
      onBuyItem = viewModel::buyStoreItem,
      onOpenDeposit = {
        viewModel.refreshProfile()
        showDepositSheet = true
      },
      onRefreshStore = viewModel::refreshStoreData,
      onDismiss = { showVipStoreSheet = false },
    )
  }

  val currentDrop = uiState.activeAirdrop
  if (showAirdropDialog && currentDrop != null) {
    AirdropDialog(
      drop = currentDrop,
      settings = uiState.settings,
      isBusy = uiState.isActionBusy,
      toast = uiState.toast,
      onSubmit = viewModel::submitAirdrop,
      onExpired = {
        viewModel.clearExpiredAirdrop()
        showAirdropDialog = false
      },
      onDismiss = { showAirdropDialog = false },
    )
  }

  if (showAvatarSheet) {
    AvatarPickerBottomSheet(
      user = uiState.user,
      isBusy = uiState.isActionBusy,
      toast = uiState.toast,
      onSelectEmoji = viewModel::selectAvatarEmoji,
      onUploadPhoto = viewModel::uploadAvatarPhoto,
      onLockedUploadClick = {
        viewModel.refreshStoreData()
        showVipStoreSheet = true
      },
      onDismiss = { showAvatarSheet = false },
    )
  }

  if (showGlobalChat) {
    ChatModalDialog(
      title = "Global Public Chat",
      isVipSupport = false,
      emptyMessage = "Welcome to Global Chat! Be respectful.",
      placeholder = "Type a public message...",
      messages = uiState.globalChatMessages,
      currentUid = uiState.user?.uid.orEmpty(),
      toast = uiState.toast,
      onStartPolling = viewModel::startGlobalChat,
      onStopPolling = viewModel::stopGlobalChat,
      onSendMessage = viewModel::sendGlobalChatMessage,
      onDismiss = { showGlobalChat = false },
    )
  }

  if (showDirectMessages) {
    ChatModalDialog(
      title = "VIP Support Desk",
      isVipSupport = true,
      emptyMessage = "Priority 1-on-1 Direct Message with Admin. Ask anything!",
      placeholder = "Message Admin directly...",
      messages = uiState.directMessages,
      currentUid = uiState.user?.uid.orEmpty(),
      toast = uiState.toast,
      onStartPolling = viewModel::startDirectMessages,
      onStopPolling = viewModel::stopDirectMessages,
      onSendMessage = viewModel::sendDirectMessage,
      onDismiss = { showDirectMessages = false },
    )
  }

  if (showNotificationsSheet) {
    NotificationsBottomSheet(
      notifications = uiState.notifications,
      toast = uiState.toast,
      onShowToast = viewModel::showToast,
      onDismiss = { showNotificationsSheet = false },
    )
  }

  if (showReferSheet) {
    ReferEarnBottomSheet(
      user = uiState.user,
      settings = uiState.settings,
      referrals = uiState.referrals,
      toast = uiState.toast,
      onShowToast = viewModel::showToast,
      onDismiss = { showReferSheet = false },
    )
  }

  if (showLevelDialog) {
    LevelRewardsDialog(
      user = uiState.user,
      tournaments = uiState.tournaments,
      isBusy = uiState.isActionBusy,
      toast = uiState.toast,
      onClaimReward = viewModel::claimLevelBonus,
      onDismiss = { showLevelDialog = false },
    )
  }

  if (showEditNameDialog) {
    EditNameDialog(
      initialName = uiState.user?.ffName.orEmpty(),
      isBusy = uiState.isActionBusy,
      toast = uiState.toast,
      onSave = viewModel::updateUserName,
      onDismiss = { showEditNameDialog = false },
    )
  }

  if (showChangePasswordDialog) {
    ChangePasswordDialog(
      isBusy = uiState.isActionBusy,
      toast = uiState.toast,
      onSubmit = viewModel::changePassword,
      onDismiss = { showChangePasswordDialog = false },
    )
  }

  policyDialogTitle?.let { title ->
    val content =
      if (title == "Privacy Policy") uiState.settings.privacyPolicy
      else uiState.settings.fairPlayPolicy
    PolicyDialog(
      title = title,
      content = content,
      onDismiss = { policyDialogTitle = null },
    )
  }

  if (showLogoutConfirm) {
    AlertDialog(
      onDismissRequest = { showLogoutConfirm = false },
      title = { Text("Logout?", fontWeight = FontWeight.Bold) },
      text = { Text("Are you sure you want to logout from your account?") },
      confirmButton = {
        Button(
          onClick = {
            showLogoutConfirm = false
            viewModel.logout()
          },
          colors = ButtonDefaults.buttonColors(containerColor = ErrorRed),
        ) {
          Text("Logout", fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showLogoutConfirm = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.MainNavItem(
  tab: MainTab,
  label: String,
  selectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
  unselectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
) {
  NavigationBarItem(
    selected = selected,
    onClick = onClick,
    icon = {
      Icon(
        imageVector = if (selected) selectedIcon else unselectedIcon,
        contentDescription = label,
      )
    },
    label = {
      Text(
        text = label,
        fontSize = 11.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      )
    },
    colors =
      NavigationBarItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.primary,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
      ),
    modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
  )
}

@Composable
private fun AirdropFloatingPill(
  drop: AirdropOffer,
  onExpired: () -> Unit,
  onClick: () -> Unit,
) {
  val expiresMs = TournamentRepository.parseMillis(drop.expiresAtIso)
  var remainingMs by remember(drop.expiresAtIso) {
    mutableLongStateOf((expiresMs - System.currentTimeMillis()).coerceAtLeast(0L))
  }
  LaunchedEffect(drop.expiresAtIso) {
    while (true) {
      val diff = expiresMs - System.currentTimeMillis()
      remainingMs = diff.coerceAtLeast(0L)
      if (diff <= 0L) {
        onExpired()
        break
      }
      delay(1000L)
    }
  }

  val infiniteTransition = rememberInfiniteTransition(label = "airdrop_pulse")
  val scale by
    infiniteTransition.animateFloat(
      initialValue = 1f,
      targetValue = 1.07f,
      animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
      label = "airdrop_scale",
    )

  val totalSec = remainingMs / 1000L
  val h = totalSec / 3600L
  val m = (totalSec % 3600L) / 60L
  val s = totalSec % 60L

  Surface(
    modifier =
      Modifier.scale(scale)
        .clip(RoundedCornerShape(28.dp))
        .clickable(onClick = onClick)
        .testTag("airdrop_fab"),
    shape = RoundedCornerShape(28.dp),
    border = BorderStroke(1.5.dp, BrandGold),
    shadowElevation = 6.dp,
  ) {
    Row(
      modifier =
        Modifier.background(Brush.horizontalGradient(listOf(ErrorRed, DeepNavy)))
          .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.Paragliding,
        contentDescription = "Special Airdrop",
        tint = BrandGold,
        modifier = Modifier.size(20.dp),
      )
      Text(
        text = "${h}h ${m}m ${s}s",
        color = Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.ExtraBold,
      )
    }
  }
}
