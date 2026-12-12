package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FirestoreRestClient
import com.example.data.SessionStore
import com.example.data.TournamentRepository
import com.example.model.AirdropOffer
import com.example.model.PaymentOrder
import com.example.model.PaymentOrderStatus
import com.example.model.Tournament
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MszViewModel(application: Application) : AndroidViewModel(application) {
  companion object {
    const val APP_VERSION = 1
    private const val TAB_SYNC_TTL_MS = 15_000L
  }

  private val repository =
    TournamentRepository(
      rest = FirestoreRestClient(application),
      sessionStore = SessionStore(application),
    )

  private val _uiState = MutableStateFlow(MszUiState())
  val uiState: StateFlow<MszUiState> = _uiState.asStateFlow()

  private var livePollingJob: Job? = null
  private var paymentVerifyJob: Job? = null
  private var matchChatJob: Job? = null
  private var globalChatJob: Job? = null
  private var dmChatJob: Job? = null
  private var lastGlobalChatMillis: Long = 0L
  private var lastHomeSyncMs: Long = 0L
  private var lastWalletSyncMs: Long = 0L
  private var lastRankSyncMs: Long = 0L
  private var lastProfileSyncMs: Long = 0L

  init {
    bootstrapApp()
  }

  private fun bootstrapApp() {
    viewModelScope.launch {
      val boot = repository.loadBootstrapState()
      val cachedSettings = boot.cache.settings
      val cachedSocials = boot.cache.socials
      if (cachedSettings != null || cachedSocials != null) {
        _uiState.update { state ->
          val nextSettings = cachedSettings ?: state.settings
          state.copy(
            settings = nextSettings,
            socials = cachedSocials ?: state.socials,
            forceUpdateRequired = nextSettings.latestVersion > APP_VERSION,
          )
        }
      }

      val storedSession = boot.session
      if (storedSession == null) {
        _uiState.update { it.copy(authStage = AuthStage.UNAUTHENTICATED) }
        loadConfigInternal()
        return@launch
      }

      repository.seedSession(storedSession)
      val cachedUser = boot.cache.user
      if (cachedUser != null && cachedUser.uid == storedSession.uid && cachedUser.status != "Blocked") {
        // Instant cold start from local snapshot while fresh Firestore state syncs in parallel
        _uiState.update { state ->
          state.copy(
            authStage = AuthStage.AUTHENTICATED,
            user = cachedUser,
            banners = boot.cache.banners,
            games = boot.cache.games,
            tournaments = boot.cache.tournaments,
            leaderboard = boot.cache.leaderboard,
          )
        }
        val validSession = repository.ensureValidSession()
        if (validSession == null) {
          _uiState.update { it.copy(authStage = AuthStage.UNAUTHENTICATED, user = null) }
          loadConfigInternal()
          return@launch
        }
        coroutineScope {
          val cfgJob = async { loadConfigInternal() }
          val profJob = async { runCatching { repository.fetchUserProfile() }.getOrNull() }
          val cfg = cfgJob.await()
          val freshProfile = profJob.await()
          if (freshProfile == null || freshProfile.status == "Blocked") {
            repository.logout(decrementLiveCount = false)
            _uiState.update { it.copy(authStage = AuthStage.UNAUTHENTICATED, user = null) }
            if (freshProfile?.status == "Blocked") {
              showToast("Account Blocked by Admin.", isError = true)
            }
            return@coroutineScope
          }
          lastProfileSyncMs = System.currentTimeMillis()
          _uiState.update { it.copy(user = freshProfile) }
          if (cfg != null) {
            _uiState.update { it.copy(appStatus = cfg.appStatus) }
          }
        }
        if (_uiState.value.authStage == AuthStage.AUTHENTICATED) {
          startLivePolling()
          viewModelScope.launch { repository.incrementLiveCount(1) }
          refreshAllAuthenticatedData()
        }
      } else {
        val validSession = repository.ensureValidSession()
        if (validSession != null) {
          onSessionEstablished()
        } else {
          _uiState.update { it.copy(authStage = AuthStage.UNAUTHENTICATED) }
          loadConfigInternal()
        }
      }
    }
  }

  private suspend fun loadConfigInternal(): com.example.data.FetchedAppConfig? {
    return runCatching {
      val cfg = repository.fetchAppConfigFull()
      _uiState.update {
        it.copy(
          settings = cfg.settings,
          socials = cfg.socials,
          liveActiveCount = cfg.liveCount,
          appStatus = cfg.appStatus,
          forceUpdateRequired = cfg.settings.latestVersion > APP_VERSION,
        )
      }
      cfg
    }.getOrNull()
  }

  private suspend fun onSessionEstablished() {
    try {
      val (profile, homeData) = coroutineScope {
        val configJob = async { loadConfigInternal() }
        val profileJob = async { repository.fetchUserProfile() }
        val homeJob = async { runCatching { repository.fetchHomeData() }.getOrNull() }
        configJob.await()
        profileJob.await() to homeJob.await()
      }
      if (profile == null) {
        repository.logout(decrementLiveCount = false)
        _uiState.update { it.copy(authStage = AuthStage.UNAUTHENTICATED, user = null) }
        return
      }
      if (profile.status == "Blocked") {
        repository.logout(decrementLiveCount = false)
        _uiState.update { it.copy(authStage = AuthStage.UNAUTHENTICATED, user = null) }
        showToast("Account Blocked by Admin.", isError = true)
        return
      }
      lastProfileSyncMs = System.currentTimeMillis()
      _uiState.update { state ->
        state.copy(
          authStage = AuthStage.AUTHENTICATED,
          user = profile,
          banners = homeData?.first ?: state.banners,
          games = homeData?.second ?: state.games,
          tournaments = homeData?.third ?: state.tournaments,
          isHomeLoading = false,
        )
      }
      if (homeData != null) {
        lastHomeSyncMs = System.currentTimeMillis()
      }
      startLivePolling()
      viewModelScope.launch { repository.incrementLiveCount(1) }
      refreshAllAuthenticatedData(skipHome = homeData != null)
    } catch (e: Exception) {
      _uiState.update { it.copy(authStage = AuthStage.UNAUTHENTICATED) }
      showToast(e.message ?: "Unable to load profile", isError = true)
    }
  }

  private fun refreshAllAuthenticatedData(skipHome: Boolean = false) {
    if (!skipHome) loadHomeData(force = true)
    loadTransactionsAndNotifications(force = true)
    loadLeaderboard(force = true)
    loadReferrals()
    checkAirdrop()
  }

  fun refreshCurrentView(showBanner: Boolean = false) {
    if (_uiState.value.isRefreshing) return
    viewModelScope.launch {
      _uiState.update { it.copy(isRefreshing = true) }
      try {
        coroutineScope {
          val cfg = async { loadConfigInternal() }
          val prof = async { runCatching { repository.fetchUserProfile() }.getOrNull() }
          val tabJob =
            async {
              when (_uiState.value.currentTab) {
                MainTab.HOME, MainTab.HELP, MainTab.PROFILE -> {
                  runCatching { repository.fetchHomeData() }.getOrNull()?.let { (b, g, t) ->
                    lastHomeSyncMs = System.currentTimeMillis()
                    _uiState.update { it.copy(banners = b, games = g, tournaments = t) }
                  }
                }
                MainTab.WALLET -> loadTransactionsSync()
                MainTab.RANK -> {
                  runCatching { repository.fetchLeaderboard() }.getOrNull()?.let { list ->
                    lastRankSyncMs = System.currentTimeMillis()
                    _uiState.update { it.copy(leaderboard = list) }
                  }
                }
              }
            }
          cfg.await()
          prof.await()?.let { profile ->
            lastProfileSyncMs = System.currentTimeMillis()
            _uiState.update { it.copy(user = profile) }
          }
          tabJob.await()
        }
        if (showBanner) showToast("Refreshed!")
      } finally {
        _uiState.update { it.copy(isRefreshing = false) }
      }
    }
  }

  fun refreshStoreData() {
    viewModelScope.launch {
      coroutineScope {
        val cfg = async { loadConfigInternal() }
        val prof = async { runCatching { repository.fetchUserProfile() }.getOrNull() }
        cfg.await()
        prof.await()?.let { profile ->
          lastProfileSyncMs = System.currentTimeMillis()
          _uiState.update { it.copy(user = profile) }
        }
      }
    }
  }

  private suspend fun loadTransactionsSync() {
    val bundle =
      runCatching {
        repository.fetchWalletBundle(
          user = _uiState.value.user,
          referralBonus = _uiState.value.settings.referralBonus,
        )
      }.getOrNull() ?: return
    lastWalletSyncMs = System.currentTimeMillis()
    _uiState.update {
      it.copy(
        transactions = bundle.transactions,
        paymentOrders = bundle.paymentOrders,
        notifications = bundle.notifications,
        unreadNotifCount = bundle.unreadCount,
      )
    }
  }

  private fun startLivePolling() {
    livePollingJob?.cancel()
    livePollingJob =
      viewModelScope.launch {
        delay(12_000L)
        while (isActive) {
          runCatching {
            coroutineScope {
              val statusJob = async { repository.fetchAppStatus() }
              val liveJob = async { repository.fetchLiveActiveCount() }
              val status = statusJob.await()
              val liveCount = liveJob.await()
              _uiState.update { it.copy(appStatus = status, liveActiveCount = liveCount) }
            }
          }
          delay(15_000L)
        }
      }
  }

  fun login(email: String, password: String) {
    val cleanEmail = email.trim()
    if (cleanEmail.isBlank() || password.isBlank()) {
      showToast("Enter credentials!", isError = true)
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(authBusy = true) }
      try {
        repository.login(cleanEmail, password)
        onSessionEstablished()
      } catch (_: Exception) {
        showToast("Login Failed! Check Email/Password.", isError = true)
      } finally {
        _uiState.update { it.copy(authBusy = false) }
      }
    }
  }

  fun register(ffName: String, email: String, password: String, referralCode: String) {
    val cleanName = ffName.trim()
    val cleanEmail = email.trim()
    if (cleanName.isBlank() || cleanEmail.isBlank() || password.isBlank()) {
      showToast("Fill required fields!", isError = true)
      return
    }
    if (password.length < 6) {
      showToast("Password must be at least 6 characters", isError = true)
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(authBusy = true) }
      try {
        loadConfigInternal()
        repository.register(
          ffName = cleanName,
          email = cleanEmail,
          password = password,
          referralCode = referralCode.trim(),
          settings = _uiState.value.settings,
        )
        onSessionEstablished()
      } catch (e: Exception) {
        showToast(e.message ?: "Signup failed", isError = true)
      } finally {
        _uiState.update { it.copy(authBusy = false) }
      }
    }
  }

  fun logout() {
    viewModelScope.launch {
      livePollingJob?.cancel()
      paymentVerifyJob?.cancel()
      stopMatchChat()
      stopGlobalChat()
      stopDirectMessages()
      lastHomeSyncMs = 0L
      lastWalletSyncMs = 0L
      lastRankSyncMs = 0L
      lastProfileSyncMs = 0L
      repository.logout(decrementLiveCount = true)
      _uiState.update {
        MszUiState(
          authStage = AuthStage.UNAUTHENTICATED,
          settings = it.settings,
          socials = it.socials,
          forceUpdateRequired = it.forceUpdateRequired,
        )
      }
    }
  }

  private fun isStale(lastSyncMs: Long): Boolean =
    System.currentTimeMillis() - lastSyncMs >= TAB_SYNC_TTL_MS

  fun selectTab(tab: MainTab) {
    _uiState.update { it.copy(currentTab = tab, selectedCategory = null) }
    val state = _uiState.value
    when (tab) {
      MainTab.HOME -> {
        if (isStale(lastHomeSyncMs) || (state.banners.isEmpty() && state.tournaments.isEmpty())) {
          loadHomeData(force = false)
        }
      }
      MainTab.WALLET -> {
        if (isStale(lastProfileSyncMs)) refreshProfile()
        if (isStale(lastWalletSyncMs) || state.transactions.isEmpty()) {
          loadTransactionsAndNotifications(force = false)
        }
      }
      MainTab.RANK -> {
        if (isStale(lastRankSyncMs) || state.leaderboard.isEmpty()) {
          loadLeaderboard(force = false)
        }
      }
      MainTab.HELP -> Unit
      MainTab.PROFILE -> {
        if (isStale(lastProfileSyncMs)) refreshProfile()
      }
    }
  }

  fun setMyMatchFilter(filter: MyMatchFilter) {
    _uiState.update { it.copy(myMatchFilter = filter) }
  }

  fun openCategory(categoryName: String) {
    _uiState.update { it.copy(selectedCategory = categoryName) }
  }

  fun closeCategory() {
    _uiState.update { it.copy(selectedCategory = null) }
  }

  fun refreshProfile() {
    viewModelScope.launch {
      runCatching { repository.fetchUserProfile() }.getOrNull()?.let { profile ->
        lastProfileSyncMs = System.currentTimeMillis()
        _uiState.update { it.copy(user = profile) }
      }
    }
  }

  fun loadHomeData(force: Boolean = true) {
    viewModelScope.launch {
      val state = _uiState.value
      val showSpinner = state.banners.isEmpty() && state.games.isEmpty() && state.tournaments.isEmpty()
      if (showSpinner) {
        _uiState.update { it.copy(isHomeLoading = true) }
      }
      runCatching { repository.fetchHomeData() }
        .onSuccess { (banners, games, tournaments) ->
          lastHomeSyncMs = System.currentTimeMillis()
          _uiState.update {
            it.copy(
              banners = banners,
              games = games,
              tournaments = tournaments,
              isHomeLoading = false,
            )
          }
        }
        .onFailure { err ->
          _uiState.update { it.copy(isHomeLoading = false) }
          if (force || showSpinner) {
            showToast(err.message ?: "Unable to load matches", isError = true)
          }
        }
    }
  }

  fun loadTransactionsAndNotifications(force: Boolean = true) {
    viewModelScope.launch {
      val showSpinner = _uiState.value.transactions.isEmpty()
      if (showSpinner) {
        _uiState.update { it.copy(isWalletLoading = true) }
      }
      runCatching {
        repository.fetchWalletBundle(
          user = _uiState.value.user,
          referralBonus = _uiState.value.settings.referralBonus,
        )
      }.onSuccess { bundle ->
        lastWalletSyncMs = System.currentTimeMillis()
        _uiState.update {
          it.copy(
            transactions = bundle.transactions,
            paymentOrders = bundle.paymentOrders,
            notifications = bundle.notifications,
            unreadNotifCount = bundle.unreadCount,
            isWalletLoading = false,
          )
        }
      }.onFailure {
        _uiState.update { it.copy(isWalletLoading = false) }
      }
    }
  }

  fun markNotificationsOpened() {
    viewModelScope.launch {
      repository.markNotificationsRead()
      _uiState.update { it.copy(unreadNotifCount = 0) }
    }
  }

  fun loadLeaderboard(force: Boolean = true) {
    viewModelScope.launch {
      val showSpinner = _uiState.value.leaderboard.isEmpty()
      if (showSpinner) {
        _uiState.update { it.copy(isLeaderboardLoading = true) }
      }
      runCatching { repository.fetchLeaderboard() }
        .onSuccess { list ->
          lastRankSyncMs = System.currentTimeMillis()
          _uiState.update { it.copy(leaderboard = list, isLeaderboardLoading = false) }
        }
        .onFailure {
          _uiState.update { it.copy(isLeaderboardLoading = false) }
          if (force || showSpinner) {
            showToast("Error loading leaderboard", isError = true)
          }
        }
    }
  }

  fun loadReferrals() {
    viewModelScope.launch {
      _uiState.update { it.copy(isReferralsLoading = true) }
      runCatching { repository.fetchReferrals() }
        .onSuccess { list ->
          _uiState.update { it.copy(referrals = list, isReferralsLoading = false) }
        }
        .onFailure {
          _uiState.update { it.copy(isReferralsLoading = false) }
        }
    }
  }

  fun joinMatch(
    tournament: Tournament,
    slots: List<Int>,
    playerInputs: Map<Int, Pair<String, String>>,
    onSuccess: () -> Unit,
  ) {
    val user = _uiState.value.user ?: return
    if (slots.isEmpty()) {
      showToast("Please select at least one slot.", isError = true)
      return
    }
    for (slot in slots.sorted()) {
      val (name, uid) = playerInputs[slot] ?: ("" to "")
      if (name.isBlank() || uid.isBlank()) {
        showToast("Fill Name and UID for Slot $slot.", isError = true)
        return
      }
    }

    viewModelScope.launch {
      _uiState.update { it.copy(isActionBusy = true) }
      try {
        val updatedUser =
          repository.joinTournament(
            tournament = tournament,
            slots = slots,
            playerInputs = playerInputs,
            user = user,
            allTournaments = _uiState.value.tournaments,
            referralBonusAmount = _uiState.value.settings.referralBonus,
          )
        _uiState.update { it.copy(user = updatedUser) }
        showToast("Successfully Joined!")
        loadHomeData()
        loadTransactionsAndNotifications()
        onSuccess()
      } catch (e: Exception) {
        showToast(e.message ?: "Failed to join match", isError = true)
      } finally {
        _uiState.update { it.copy(isActionBusy = false) }
      }
    }
  }

  fun startAutoDepositOrder(amount: Int) {
    val user = _uiState.value.user ?: return
    paymentVerifyJob?.cancel()
    viewModelScope.launch {
      _uiState.update { it.copy(isActionBusy = true) }
      try {
        val order = repository.createPaymentOrder(amount, user, _uiState.value.settings)
        _uiState.update { it.copy(activePaymentOrder = order) }
        loadTransactionsAndNotifications()
        startOrderVerificationPolling(order.orderId)
      } catch (e: Exception) {
        showToast(e.message ?: "Unable to start payment order", isError = true)
      } finally {
        _uiState.update { it.copy(isActionBusy = false) }
      }
    }
  }

  private fun startOrderVerificationPolling(orderId: String) {
    paymentVerifyJob?.cancel()
    paymentVerifyJob =
      viewModelScope.launch {
        while (isActive) {
          delay(4_000L)
          val active = _uiState.value.activePaymentOrder
          if (active == null || active.orderId != orderId || active.status.isTerminal) {
            break
          }
          verifyOrderOnce(orderId, silentIfPending = true)
        }
      }
  }

  fun verifyActiveOrderNow() {
    val orderId = _uiState.value.activePaymentOrder?.orderId ?: return
    viewModelScope.launch {
      verifyOrderOnce(orderId, silentIfPending = false)
    }
  }

  fun verifySpecificOrder(orderId: String) {
    viewModelScope.launch {
      verifyOrderOnce(orderId, silentIfPending = false)
    }
  }

  private suspend fun verifyOrderOnce(orderId: String, silentIfPending: Boolean) {
    if (_uiState.value.isVerifyingPayment) return
    _uiState.update { it.copy(isVerifyingPayment = true) }
    try {
      val updated = repository.verifyPaymentOrder(orderId, _uiState.value.settings)
      _uiState.update { state ->
        val updatedActive =
          if (state.activePaymentOrder?.orderId == orderId) updated else state.activePaymentOrder
        state.copy(activePaymentOrder = updatedActive)
      }
      when (updated.status) {
        PaymentOrderStatus.SUCCESS -> {
          paymentVerifyJob?.cancel()
          runCatching { repository.fetchUserProfile() }.getOrNull()?.let { profile ->
            _uiState.update { it.copy(user = profile) }
          }
          loadTransactionsAndNotifications()
          showToast("₹${updated.amount} Added Successfully!")
        }
        PaymentOrderStatus.FAILED, PaymentOrderStatus.EXPIRED -> {
          paymentVerifyJob?.cancel()
          loadTransactionsAndNotifications()
          showToast(
            updated.failureReason.ifBlank { "Payment Failed — No payment received" },
            isError = true,
          )
        }
        PaymentOrderStatus.CANCELLED -> {
          paymentVerifyJob?.cancel()
          loadTransactionsAndNotifications()
          showToast("Payment Cancelled", isError = true)
        }
        PaymentOrderStatus.CREATED, PaymentOrderStatus.VERIFYING -> {
          if (!silentIfPending) {
            showToast("Payment not confirmed yet. Still verifying...")
          }
        }
      }
    } catch (e: Exception) {
      if (!silentIfPending) {
        showToast(e.message ?: "Verification failed", isError = true)
      }
    } finally {
      _uiState.update { it.copy(isVerifyingPayment = false) }
    }
  }

  fun cancelPaymentOrder(orderId: String, reason: String = "Cancelled by user") {
    paymentVerifyJob?.cancel()
    viewModelScope.launch {
      _uiState.update { it.copy(isActionBusy = true) }
      try {
        val cancelled = repository.cancelPaymentOrder(orderId, reason, _uiState.value.settings)
        _uiState.update { state ->
          val nextActive =
            if (state.activePaymentOrder?.orderId == orderId) cancelled else state.activePaymentOrder
          state.copy(activePaymentOrder = nextActive)
        }
        loadTransactionsAndNotifications()
        showToast("Payment Cancelled", isError = true)
      } catch (e: Exception) {
        showToast(e.message ?: "Unable to cancel payment", isError = true)
      } finally {
        _uiState.update { it.copy(isActionBusy = false) }
      }
    }
  }

  fun clearActivePaymentOrder() {
    paymentVerifyJob?.cancel()
    _uiState.update { it.copy(activePaymentOrder = null, isVerifyingPayment = false) }
  }

  fun retryPaymentOrder(order: PaymentOrder) {
    startAutoDepositOrder(order.amount)
  }

  fun submitOrderUtr(orderId: String, rawUtr: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(isActionBusy = true) }
      try {
        val updated = repository.submitOrderUtr(orderId, rawUtr, _uiState.value.settings)
        _uiState.update { state ->
          val nextActive =
            if (state.activePaymentOrder?.orderId == orderId) updated else state.activePaymentOrder
          state.copy(activePaymentOrder = nextActive)
        }
        showToast("UTR submitted! Verifying payment...")
        loadTransactionsAndNotifications()
        verifyOrderOnce(orderId, silentIfPending = true)
      } catch (e: Exception) {
        showToast(e.message ?: "Unable to submit UTR", isError = true)
      } finally {
        _uiState.update { it.copy(isActionBusy = false) }
      }
    }
  }

  fun submitDeposit(
    amount: Int,
    utr: String,
    screenshotUri: Uri?,
    orderId: String? = null,
    onSuccess: () -> Unit,
  ) {
    val user = _uiState.value.user ?: return
    if (screenshotUri == null && utr.isBlank()) {
      showToast("Provide Screenshot OR UTR number.", isError = true)
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isActionBusy = true) }
      try {
        repository.submitDeposit(amount, utr, screenshotUri, user.email, orderId)
        if (!orderId.isNullOrBlank()) {
          _uiState.update { state ->
            val cur = state.activePaymentOrder
            if (cur?.orderId == orderId) {
              state.copy(
                activePaymentOrder =
                  cur.copy(status = PaymentOrderStatus.VERIFYING, utr = utr.trim()),
              )
            } else {
              state
            }
          }
        }
        showToast("Payment proof submitted! Verifying...")
        loadTransactionsAndNotifications()
        onSuccess()
      } catch (e: Exception) {
        showToast(e.message ?: "Error submitting request", isError = true)
      } finally {
        _uiState.update { it.copy(isActionBusy = false) }
      }
    }
  }

  fun submitWithdraw(amountText: String, upiId: String, accountName: String, onSuccess: () -> Unit) {
    val user = _uiState.value.user ?: return
    val amount = amountText.trim().toIntOrNull() ?: 0
    if (upiId.isBlank() || accountName.isBlank()) {
      showToast("Fill all withdraw details.", isError = true)
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isActionBusy = true) }
      try {
        repository.submitWithdraw(amount, upiId, accountName, user, _uiState.value.settings)
        runCatching { repository.fetchUserProfile() }.getOrNull()?.let { p ->
          _uiState.update { it.copy(user = p) }
        }
        loadTransactionsAndNotifications()
        showToast("Withdraw Request Placed!")
        onSuccess()
      } catch (e: Exception) {
        showToast(e.message ?: "Withdraw failed", isError = true)
      } finally {
        _uiState.update { it.copy(isActionBusy = false) }
      }
    }
  }

  fun redeemCode(code: String, onCleared: () -> Unit) {
    val user = _uiState.value.user ?: return
    if (code.isBlank()) {
      showToast("Enter code", isError = true)
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isActionBusy = true) }
      try {
        val amt = repository.redeemGiftCode(code, user)
        runCatching { repository.fetchUserProfile() }.getOrNull()?.let { p ->
          _uiState.update { it.copy(user = p) }
        }
        loadTransactionsAndNotifications()
        showToast("₹$amt added to Bonus Wallet!")
        onCleared()
      } catch (e: Exception) {
        showToast(e.message ?: "Invalid or Used Code!", isError = true)
      } finally {
        _uiState.update { it.copy(isActionBusy = false) }
      }
    }
  }

  fun buyStoreItem(itemKey: String, onSuccess: () -> Unit) {
    val user = _uiState.value.user ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isActionBusy = true) }
      try {
        val result = repository.buyStoreItem(itemKey, user, _uiState.value.settings.pricing)
        _uiState.update { it.copy(user = result.updatedUser) }
        showToast("${result.itemName} Activated!")
        onSuccess()
        loadTransactionsAndNotifications()
      } catch (e: Exception) {
        showToast(e.message ?: "Purchase Failed", isError = true)
      } finally {
        _uiState.update { it.copy(isActionBusy = false) }
      }
    }
  }

  fun updateUserName(newName: String, onSuccess: () -> Unit) {
    if (newName.isBlank()) {
      showToast("Enter Name", isError = true)
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isActionBusy = true) }
      try {
        repository.updateName(newName)
        _uiState.update { state ->
          state.copy(user = state.user?.copy(ffName = newName.trim()))
        }
        showToast("Username Updated (Free)!")
        onSuccess()
      } catch (_: Exception) {
        showToast("Error updating name", isError = true)
      } finally {
        _uiState.update { it.copy(isActionBusy = false) }
      }
    }
  }

  fun selectAvatarEmoji(emoji: String, onSuccess: () -> Unit) {
    viewModelScope.launch {
      runCatching { repository.updateAvatarEmoji(emoji) }
        .onSuccess {
          _uiState.update { state -> state.copy(user = state.user?.copy(avatar = emoji)) }
          showToast("Avatar Updated!")
          onSuccess()
        }
        .onFailure { showToast("Failed to update avatar", isError = true) }
    }
  }

  fun uploadAvatarPhoto(uri: Uri, onSuccess: () -> Unit) {
    viewModelScope.launch {
      _uiState.update { it.copy(isActionBusy = true) }
      try {
        val url = repository.uploadAndSaveAvatar(uri)
        _uiState.update { state -> state.copy(user = state.user?.copy(avatar = url)) }
        showToast("Profile Picture Updated!")
        onSuccess()
      } catch (_: Exception) {
        showToast("Upload Failed!", isError = true)
      } finally {
        _uiState.update { it.copy(isActionBusy = false) }
      }
    }
  }

  fun toggleNotifications(enabled: Boolean) {
    viewModelScope.launch {
      _uiState.update { state -> state.copy(user = state.user?.copy(notifOn = enabled)) }
      runCatching { repository.updateNotificationsEnabled(enabled) }
      showToast(if (enabled) "Notifications ON" else "Notifications OFF")
      loadTransactionsAndNotifications()
    }
  }

  fun changePassword(newPassword: String, onSuccess: () -> Unit) {
    val user = _uiState.value.user ?: return
    if (newPassword.length < 6) {
      showToast("Password must be 6+ chars", isError = true)
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isActionBusy = true) }
      try {
        repository.changePasswordWithFee(newPassword, user)
        runCatching { repository.fetchUserProfile() }.getOrNull()?.let { p ->
          _uiState.update { it.copy(user = p) }
        }
        loadTransactionsAndNotifications()
        showToast("Password Updated (₹10 deducted)!")
        onSuccess()
      } catch (e: Exception) {
        showToast(e.message ?: "Please Logout and Login again to change password.", isError = true)
      } finally {
        _uiState.update { it.copy(isActionBusy = false) }
      }
    }
  }

  fun claimLevelBonus(completedLevel: Int, onSuccess: () -> Unit) {
    val user = _uiState.value.user ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isActionBusy = true) }
      try {
        val reward = repository.claimLevelBonus(completedLevel, user.claimedLevels)
        runCatching { repository.fetchUserProfile() }.getOrNull()?.let { p ->
          _uiState.update { it.copy(user = p) }
        }
        loadTransactionsAndNotifications()
        showToast("₹$reward Level Bonus Claimed!")
        onSuccess()
      } catch (_: Exception) {
        showToast("Error claiming bonus", isError = true)
      } finally {
        _uiState.update { it.copy(isActionBusy = false) }
      }
    }
  }

  private fun checkAirdrop() {
    val user = _uiState.value.user ?: return
    viewModelScope.launch {
      runCatching {
        repository.checkOrGenerateAirdrop(user, _uiState.value.settings.pricing)
      }.onSuccess { (drop, newlyGenerated) ->
        _uiState.update { state ->
          state.copy(
            activeAirdrop = drop,
            openAirdropModalSignal =
              if (drop != null && newlyGenerated) state.openAirdropModalSignal + 1
              else state.openAirdropModalSignal,
          )
        }
      }
    }
  }

  fun clearExpiredAirdrop() {
    _uiState.update { it.copy(activeAirdrop = null) }
  }

  fun submitAirdrop(drop: AirdropOffer, utr: String, screenshotUri: Uri?, onSuccess: () -> Unit) {
    val user = _uiState.value.user ?: return
    if (drop.requirePay && screenshotUri == null && utr.isBlank()) {
      showToast("Provide Screenshot OR UTR number.", isError = true)
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isActionBusy = true) }
      try {
        val msg = repository.claimOrSubmitAirdrop(drop, utr, screenshotUri, user.email)
        _uiState.update { it.copy(activeAirdrop = null) }
        runCatching { repository.fetchUserProfile() }.getOrNull()?.let { p ->
          _uiState.update { it.copy(user = p) }
        }
        loadTransactionsAndNotifications()
        showToast(msg)
        onSuccess()
      } catch (e: Exception) {
        showToast(e.message ?: "Error submitting request", isError = true)
      } finally {
        _uiState.update { it.copy(isActionBusy = false) }
      }
    }
  }

  fun startMatchChat(matchId: String) {
    matchChatJob?.cancel()
    matchChatJob =
      viewModelScope.launch {
        while (isActive) {
          runCatching { repository.fetchMatchChat(matchId) }
            .onSuccess { msgs -> _uiState.update { it.copy(matchChatMessages = msgs) } }
          delay(3_000L)
        }
      }
  }

  fun stopMatchChat() {
    matchChatJob?.cancel()
    matchChatJob = null
    _uiState.update { it.copy(matchChatMessages = emptyList()) }
  }

  fun sendMatchChatMessage(matchId: String, text: String, onSent: () -> Unit) {
    val user = _uiState.value.user ?: return
    if (text.isBlank()) return
    viewModelScope.launch {
      runCatching {
        repository.sendMatchChat(matchId, text, user, _uiState.value.tournaments)
        repository.fetchMatchChat(matchId)
      }.onSuccess { msgs ->
        _uiState.update { it.copy(matchChatMessages = msgs) }
        onSent()
      }.onFailure { showToast("Failed to send message", isError = true) }
    }
  }

  fun startGlobalChat() {
    globalChatJob?.cancel()
    globalChatJob =
      viewModelScope.launch {
        while (isActive) {
          runCatching { repository.fetchGlobalChat() }
            .onSuccess { msgs -> _uiState.update { it.copy(globalChatMessages = msgs) } }
          delay(3_000L)
        }
      }
  }

  fun stopGlobalChat() {
    globalChatJob?.cancel()
    globalChatJob = null
  }

  fun sendGlobalChatMessage(text: String, onSent: () -> Unit) {
    val user = _uiState.value.user ?: return
    if (text.isBlank()) return
    val isVip = TournamentRepository.isVipActive(user)
    if (!isVip) {
      val now = System.currentTimeMillis()
      if (now - lastGlobalChatMillis < 10_000L) {
        showToast("Please wait 10 seconds before sending another message.", isError = true)
        return
      }
      lastGlobalChatMillis = now
    }
    viewModelScope.launch {
      runCatching {
        repository.sendGlobalChat(text, user, _uiState.value.tournaments)
        repository.fetchGlobalChat()
      }.onSuccess { msgs ->
        _uiState.update { it.copy(globalChatMessages = msgs) }
        onSent()
      }.onFailure { showToast("Failed to send", isError = true) }
    }
  }

  fun startDirectMessages() {
    dmChatJob?.cancel()
    dmChatJob =
      viewModelScope.launch {
        while (isActive) {
          runCatching { repository.fetchDirectMessages() }
            .onSuccess { msgs -> _uiState.update { it.copy(directMessages = msgs) } }
          delay(3_000L)
        }
      }
  }

  fun stopDirectMessages() {
    dmChatJob?.cancel()
    dmChatJob = null
  }

  fun sendDirectMessage(text: String, onSent: () -> Unit) {
    val user = _uiState.value.user ?: return
    if (text.isBlank()) return
    viewModelScope.launch {
      runCatching {
        repository.sendDirectMessage(text, user)
        repository.fetchDirectMessages()
      }.onSuccess { msgs ->
        _uiState.update { it.copy(directMessages = msgs) }
        onSent()
      }.onFailure { showToast("Failed to send message", isError = true) }
    }
  }

  fun showToast(message: String, isError: Boolean = false) {
    _uiState.update { it.copy(toast = ToastBanner(message, isError)) }
  }

  fun clearToast() {
    _uiState.update { it.copy(toast = null) }
  }

  override fun onCleared() {
    super.onCleared()
    livePollingJob?.cancel()
    matchChatJob?.cancel()
    globalChatJob?.cancel()
    dmChatJob?.cancel()
  }
}
