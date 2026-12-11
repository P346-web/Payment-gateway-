package com.okwin.gateway.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.okwin.gateway.data.GatewayRepository
import com.okwin.gateway.data.GatewayRestClient
import com.okwin.gateway.data.GatewaySessionStore
import com.okwin.gateway.model.UpiAlertLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

object GatewayRuntimeBus {
  private val _serviceConnected = MutableStateFlow(false)
  val serviceConnected = _serviceConnected.asStateFlow()

  private val _alertEvents = MutableSharedFlow<UpiAlertLog>(extraBufferCapacity = 32)
  val alertEvents = _alertEvents.asSharedFlow()

  fun setConnected(connected: Boolean) {
    _serviceConnected.value = connected
  }

  fun emitAlert(log: UpiAlertLog) {
    _alertEvents.tryEmit(log)
  }

  fun isListenerPermissionEnabled(context: Context): Boolean {
    val flat =
      Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        .orEmpty()
    val cn = ComponentName(context, UpiNotificationListenerService::class.java)
    return flat.split(':').any { entry ->
      ComponentName.unflattenFromString(entry) == cn
    }
  }
}

class UpiNotificationListenerService : NotificationListenerService() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private lateinit var repository: GatewayRepository
  private val recentKeys = LinkedHashSet<String>()

  override fun onCreate() {
    super.onCreate()
    repository =
      GatewayRepository(
        rest = GatewayRestClient(applicationContext),
        store = GatewaySessionStore(applicationContext),
      )
  }

  override fun onListenerConnected() {
    super.onListenerConnected()
    GatewayRuntimeBus.setConnected(true)
  }

  override fun onListenerDisconnected() {
    GatewayRuntimeBus.setConnected(false)
    super.onListenerDisconnected()
  }

  override fun onNotificationPosted(sbn: StatusBarNotification?) {
    if (sbn == null) return
    val pkg = sbn.packageName.orEmpty()
    if (pkg == packageName) return

    val extras = sbn.notification?.extras ?: return
    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
    val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
    val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
    val body = bigText.ifBlank { text }
    if (title.isBlank() && body.isBlank()) return

    val dedupKey = "$pkg|${sbn.postTime}|$title|$body"
    synchronized(recentKeys) {
      if (recentKeys.contains(dedupKey)) return
      recentKeys.add(dedupKey)
      if (recentKeys.size > 60) {
        recentKeys.iterator().let {
          if (it.hasNext()) {
            it.next()
            it.remove()
          }
        }
      }
    }

    serviceScope.launch {
      val prefs = repository.loadPreferences()
      if (!prefs.autoVerifyEnabled) return@launch
      if (!UpiAlertParser.isSupportedPackage(pkg, prefs.listenAllApps)) return@launch

      val parsed = UpiAlertParser.parseNotification(pkg, title, body) ?: return@launch
      runCatching {
        repository.restoreSession() ?: return@launch
        val result = repository.processIncomingUpiAlert(parsed)
        GatewayRuntimeBus.emitAlert(result.log)
      }
    }
  }

  override fun onDestroy() {
    GatewayRuntimeBus.setConnected(false)
    serviceScope.cancel()
    super.onDestroy()
  }
}
