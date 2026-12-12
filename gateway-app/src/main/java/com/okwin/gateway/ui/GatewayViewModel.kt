package com.okwin.gateway.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.okwin.gateway.data.GatewayRepository
import com.okwin.gateway.data.GatewayRestClient
import com.okwin.gateway.data.GatewaySessionStore
import com.okwin.gateway.model.AuthSession
import com.okwin.gateway.model.FirebaseTargetConfig
import com.okwin.gateway.model.GatewayOrder
import com.okwin.gateway.model.GatewayPreferences
import com.okwin.gateway.model.GatewaySettings
import com.okwin.gateway.model.GatewayTab
import com.okwin.gateway.model.UpiAlertLog
import com.okwin.gateway.service.GatewayRuntimeBus
import com.okwin.gateway.service.UpiAlertParser
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class GatewayToast(
  val message: String,
  val isError: Boolean = false,
)

data class GatewayUiState(
  val isBootstrapping: Boolean = true,
  val session: AuthSession? = null,
  val firebaseTarget: FirebaseTargetConfig = FirebaseTargetConfig(),
  val activeProjectId: String = "",
  val defaultProjectId: String = "",
  val currentTab: GatewayTab = GatewayTab.ORDERS,
  val orders: List<GatewayOrder> = emptyList(),
  val alertLogs: List<UpiAlertLog> = emptyList(),
  val settings: GatewaySettings = GatewaySettings(),
  val prefs: GatewayPreferences = GatewayPreferences(),
  val listenerPermissionGranted: Boolean = false,
  val listenerServiceConnected: Boolean = false,
  val isRefreshing: Boolean = false,
  val isBusy: Boolean = false,
  val toast: GatewayToast? = null,
)

class GatewayViewModel(application: Application) : AndroidViewModel(application) {
  private val repository =
    GatewayRepository(
      rest = GatewayRestClient(application.applicationContext),
      store = GatewaySessionStore(application.applicationContext),
    )

  private val _uiState = MutableStateFlow(GatewayUiState())
  val uiState: StateFlow<GatewayUiState> = _uiState.asStateFlow()

  private var syncLoopJob: Job? = null
  private var toastJob: Job? = null

  init {
    refreshListenerPermission()
    observeRuntimeBus()
    bootstrap()
  }

  private fun observeRuntimeBus() {
    viewModelScope.launch {
      GatewayRuntimeBus.serviceConnected.collect { connected ->
        _uiState.update { it.copy(listenerServiceConnected = connected) }
      }
    }
    viewModelScope.launch {
      GatewayRuntimeBus.alertEvents.collect { log ->
        _uiState.update { state ->
          state.copy(alertLogs = (listOf(log) + state.alertLogs).distinctBy { it.id })
        }
        showToast(log.outcome, isError = log.matchedOrderId.isBlank())
        refreshDashboard(silent = true)
      }
    }
  }

  fun refreshListenerPermission() {
    val granted = GatewayRuntimeBus.isListenerPermissionEnabled(getApplication())
    _uiState.update { it.copy(listenerPermissionGranted = granted) }
  }

  private fun bootstrap() {
    viewModelScope.launch {
      val target = repository.loadFirebaseTarget()
      val prefs = repository.loadPreferences()
      val session = runCatching { repository.restoreSession() }.getOrNull()
      _uiState.update {
        it.copy(
          isBootstrapping = false,
          session = session,
          firebaseTarget = target,
          activeProjectId = repository.activeProjectId(),
          defaultProjectId = repository.defaultProjectId(),
          prefs = prefs,
        )
      }
      if (session != null) {
        refreshDashboard(silent = true)
        startAutoSyncLoop()
      }
    }
  }

  fun login(
    email: String,
    password: String,
    useCustomProject: Boolean = false,
    customProjectId: String = "",
    customApiKey: String = "",
  ) {
    val cleanEmail = email.trim()
    if (cleanEmail.isBlank() || password.isBlank()) {
      showToast("Enter your Merchant Firebase email & password.", isError = true)
      return
    }
    val projectArg = if (useCustomProject) customProjectId.trim() else ""
    val keyArg = if (useCustomProject) customApiKey.trim() else ""
    if (useCustomProject && (projectArg.isBlank() || keyArg.isBlank())) {
      showToast("Enter both Firebase Project ID and Web API Key.", isError = true)
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      try {
        val session = repository.login(cleanEmail, password, projectArg, keyArg)
        val savedTarget = repository.loadFirebaseTarget()
        val activeProject = repository.activeProjectId()
        _uiState.update {
          it.copy(
            session = session,
            firebaseTarget = savedTarget,
            activeProjectId = activeProject,
          )
        }
        showToast("Connected to $activeProject Gateway")
        refreshDashboard(silent = true)
        startAutoSyncLoop()
      } catch (e: Exception) {
        showToast(e.message ?: "Login failed", isError = true)
      } finally {
        _uiState.update { it.copy(isBusy = false) }
      }
    }
  }

  fun logout() {
    syncLoopJob?.cancel()
    viewModelScope.launch {
      repository.logout()
      _uiState.update {
        GatewayUiState(
          isBootstrapping = false,
          firebaseTarget = it.firebaseTarget,
          activeProjectId = it.activeProjectId,
          defaultProjectId = it.defaultProjectId,
          prefs = it.prefs,
          listenerPermissionGranted = it.listenerPermissionGranted,
          listenerServiceConnected = it.listenerServiceConnected,
        )
      }
    }
  }

  fun selectTab(tab: GatewayTab) {
    _uiState.update { it.copy(currentTab = tab) }
  }

  private fun startAutoSyncLoop() {
    syncLoopJob?.cancel()
    syncLoopJob =
      viewModelScope.launch {
        while (isActive) {
          delay(6_000L)
          if (_uiState.value.session != null) {
            refreshDashboard(silent = true)
          }
        }
      }
  }

  fun refreshDashboard(silent: Boolean = false) {
    if (_uiState.value.session == null) return
    viewModelScope.launch {
      if (!silent) _uiState.update { it.copy(isRefreshing = true) }
      runCatching {
        val settings = repository.fetchGatewaySettings()
        var orders = repository.fetchOrders()
        if (_uiState.value.prefs.autoFailExpired) {
          val swept = repository.sweepExpiredOrders(orders)
          if (swept > 0) {
            orders = repository.fetchOrders()
          }
        }
        val logs = repository.fetchAlertLogs()
        Triple(settings, orders, logs)
      }.onSuccess { (settings, orders, logs) ->
        _uiState.update {
          it.copy(
            settings = settings,
            orders = orders,
            alertLogs = logs,
            isRefreshing = false,
          )
        }
      }.onFailure { err ->
        _uiState.update { it.copy(isRefreshing = false) }
        if (!silent) showToast(err.message ?: "Refresh failed", isError = true)
      }
    }
  }

  fun approveOrder(orderId: String, utr: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      try {
        val updated = repository.approveAndCreditOrder(orderId, utr)
        showToast("₹${updated.amount} Verified & Credited!")
        refreshDashboard(silent = true)
      } catch (e: Exception) {
        showToast(e.message ?: "Verify failed", isError = true)
      } finally {
        _uiState.update { it.copy(isBusy = false) }
      }
    }
  }

  fun failOrder(orderId: String, reason: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      try {
        repository.markOrderFailed(orderId, reason)
        showToast("Order marked Failed (0 credited)", isError = true)
        refreshDashboard(silent = true)
      } catch (e: Exception) {
        showToast(e.message ?: "Update failed", isError = true)
      } finally {
        _uiState.update { it.copy(isBusy = false) }
      }
    }
  }

  fun cancelOrder(orderId: String, reason: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      try {
        repository.cancelOrder(orderId, reason)
        showToast("Order Cancelled", isError = true)
        refreshDashboard(silent = true)
      } catch (e: Exception) {
        showToast(e.message ?: "Cancel failed", isError = true)
      } finally {
        _uiState.update { it.copy(isBusy = false) }
      }
    }
  }

  fun processPastedSmsOrAlert(rawText: String) {
    val clean = rawText.trim()
    if (clean.isBlank()) {
      showToast("Paste a UPI/Bank alert message first.", isError = true)
      return
    }
    val parsed = UpiAlertParser.parseNotification("manual.sms", "UPI Alert", clean)
    if (parsed == null) {
      showToast("No valid credit amount found (or message looks like debit/OTP).", isError = true)
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      try {
        val result = repository.processIncomingUpiAlert(parsed)
        _uiState.update { state ->
          state.copy(alertLogs = (listOf(result.log) + state.alertLogs).distinctBy { it.id })
        }
        showToast(result.log.outcome, isError = result.creditedOrder == null)
        refreshDashboard(silent = true)
      } catch (e: Exception) {
        showToast(e.message ?: "Processing failed", isError = true)
      } finally {
        _uiState.update { it.copy(isBusy = false) }
      }
    }
  }

  fun updatePreferences(transform: (GatewayPreferences) -> GatewayPreferences) {
    val updated = transform(_uiState.value.prefs)
    _uiState.update { it.copy(prefs = updated) }
    viewModelScope.launch {
      repository.savePreferences(updated)
    }
  }

  fun saveGatewaySettings(updated: GatewaySettings) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      try {
        val saved = repository.saveGatewaySettings(updated)
        _uiState.update { it.copy(settings = saved) }
        showToast("Gateway settings synced to Okwin eSports!")
      } catch (e: Exception) {
        showToast(e.message ?: "Could not save settings", isError = true)
      } finally {
        _uiState.update { it.copy(isBusy = false) }
      }
    }
  }

  fun showToast(message: String, isError: Boolean = false) {
    toastJob?.cancel()
    _uiState.update { it.copy(toast = GatewayToast(message, isError)) }
    toastJob =
      viewModelScope.launch {
        delay(3_200L)
        _uiState.update { it.copy(toast = null) }
      }
  }
}
