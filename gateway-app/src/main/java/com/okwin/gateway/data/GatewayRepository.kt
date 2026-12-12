package com.okwin.gateway.data

import com.okwin.gateway.model.AuthSession
import com.okwin.gateway.model.FirebaseTargetConfig
import com.okwin.gateway.model.GatewayOrder
import com.okwin.gateway.model.GatewayPreferences
import com.okwin.gateway.model.GatewaySettings
import com.okwin.gateway.model.OrderStatus
import com.okwin.gateway.model.UpiAlertLog
import com.okwin.gateway.service.ParsedUpiAlert
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

data class AlertProcessResult(
  val log: UpiAlertLog,
  val creditedOrder: GatewayOrder? = null,
)

class GatewayRepository(
  private val rest: GatewayRestClient,
  private val store: GatewaySessionStore,
) {
  private var cachedSession: AuthSession? = null

  fun defaultProjectId(): String = rest.defaultProjectId()

  fun activeProjectId(): String = rest.activeProjectId()

  suspend fun loadFirebaseTarget(): FirebaseTargetConfig {
    val target = store.loadFirebaseTarget()
    runCatching {
      rest.configureTarget(target.projectId, target.apiKey)
    }.onFailure {
      rest.configureTarget("", "")
      store.saveFirebaseTarget(FirebaseTargetConfig())
    }
    return FirebaseTargetConfig(
      projectId = if (target.isCustom) rest.activeProjectId() else "",
      apiKey = if (target.isCustom) rest.activeApiKey() else "",
    )
  }

  suspend fun restoreSession(): AuthSession? {
    loadFirebaseTarget()
    val stored = store.loadSession() ?: return null
    cachedSession = stored
    return ensureFreshSession()
  }

  private suspend fun ensureFreshSession(): AuthSession? {
    val cur = cachedSession ?: store.loadSession() ?: return null
    if (System.currentTimeMillis() < cur.expiresAtMillis) return cur
    return try {
      val refreshed = rest.refreshIdToken(cur.refreshToken, cur.email)
      cachedSession = refreshed
      store.saveSession(refreshed)
      refreshed
    } catch (_: Exception) {
      store.clearSession()
      cachedSession = null
      null
    }
  }

  private suspend fun requireSession(): AuthSession {
    return ensureFreshSession() ?: throw IllegalStateException("Session expired. Sign in again.")
  }

  suspend fun login(
    email: String,
    password: String,
    customProjectId: String = "",
    customApiKey: String = "",
  ): AuthSession {
    val previousTarget = store.loadFirebaseTarget()
    val nextTarget = FirebaseTargetConfig(customProjectId.trim(), customApiKey.trim())
    if (nextTarget.projectId.isNotBlank() || nextTarget.apiKey.isNotBlank()) {
      rest.configureTarget(nextTarget.projectId, nextTarget.apiKey)
    } else {
      rest.configureTarget("", "")
    }
    return try {
      val session = rest.signInWithPassword(email, password)
      store.saveFirebaseTarget(
        if (nextTarget.projectId.isNotBlank() && nextTarget.apiKey.isNotBlank()) nextTarget else FirebaseTargetConfig(),
      )
      cachedSession = session
      store.saveSession(session)
      session
    } catch (e: Exception) {
      runCatching { rest.configureTarget(previousTarget.projectId, previousTarget.apiKey) }
      throw e
    }
  }

  suspend fun logout() {
    cachedSession = null
    store.clearSession()
  }

  suspend fun loadPreferences(): GatewayPreferences = store.loadPreferences()

  suspend fun savePreferences(prefs: GatewayPreferences) = store.savePreferences(prefs)

  suspend fun fetchGatewaySettings(): GatewaySettings = coroutineScope {
    val token = requireSession().idToken
    val genDeferred = async { runCatching { rest.getDocument("settings/general", token) }.getOrNull() }
    val gwDeferred = async { runCatching { rest.getDocument("settings/paymentGateway", token) }.getOrNull() }
    val gen = genDeferred.await()?.data
    val gw = gwDeferred.await()?.data

    GatewaySettings(
      enabled = gw?.bool("enabled", true) ?: true,
      gatewayUrl = gw?.str("gatewayUrl").orEmpty().trim(),
      provider = gw?.str("provider")?.ifBlank { "Okwin Own Gateway" } ?: "Okwin Own Gateway",
      timeoutSeconds = (gw?.int("timeoutSeconds", 300) ?: 300).coerceIn(60, 900),
      allowManualUtrFallback = gw?.bool("allowManualUtrFallback", true) ?: true,
      upiId = gen?.str("upiId")?.ifBlank { "Merchant@nyes" } ?: "Merchant@nyes",
      appName = gen?.str("appName")?.ifBlank { "Okwin eSports" } ?: "Okwin eSports",
    )
  }

  suspend fun saveGatewaySettings(settings: GatewaySettings): GatewaySettings {
    val token = requireSession().idToken
    val cleanUrl = settings.gatewayUrl.trim().trimEnd('/')
    if (cleanUrl.isNotBlank() && !cleanUrl.startsWith("https://")) {
      throw IllegalArgumentException("External Gateway URL must start with https://")
    }
    if (settings.upiId.isBlank() || !settings.upiId.contains("@")) {
      throw IllegalArgumentException("Enter a valid Merchant UPI ID (e.g. Merchant@nyes)")
    }

    runCatching {
      rest.patchDocument(
        path = "settings/paymentGateway",
        fields =
          mapOf(
            "enabled" to settings.enabled,
            "gatewayUrl" to cleanUrl,
            "provider" to settings.provider.ifBlank { "Okwin Own Gateway" },
            "timeoutSeconds" to settings.timeoutSeconds.coerceIn(60, 900),
            "allowManualUtrFallback" to settings.allowManualUtrFallback,
            "updatedAt" to GatewayRestClient.nowTimestamp(),
          ),
        updateMaskFields =
          listOf("enabled", "gatewayUrl", "provider", "timeoutSeconds", "allowManualUtrFallback", "updatedAt"),
        idToken = token,
      )
    }.onFailure {
      rest.createDocument(
        collectionPath = "settings",
        fields =
          mapOf(
            "enabled" to settings.enabled,
            "gatewayUrl" to cleanUrl,
            "provider" to settings.provider.ifBlank { "Okwin Own Gateway" },
            "timeoutSeconds" to settings.timeoutSeconds.coerceIn(60, 900),
            "allowManualUtrFallback" to settings.allowManualUtrFallback,
            "updatedAt" to GatewayRestClient.nowTimestamp(),
          ),
        documentId = "paymentGateway",
        idToken = token,
      )
    }

    rest.patchDocument(
      path = "settings/general",
      fields = mapOf("upiId" to settings.upiId.trim()),
      updateMaskFields = listOf("upiId"),
      idToken = token,
    )
    return settings.copy(gatewayUrl = cleanUrl, upiId = settings.upiId.trim())
  }

  suspend fun fetchOrders(): List<GatewayOrder> {
    val token = requireSession().idToken
    val docs =
      rest.listCollection(
        collectionPath = "payment_orders",
        idToken = token,
        pageSize = 150,
      )
    return docs
      .map { doc -> parseOrder(doc) }
      .sortedByDescending { max(it.updatedAtMillis, it.createdAtMillis) }
  }

  suspend fun fetchAlertLogs(): List<UpiAlertLog> {
    val token = requireSession().idToken
    val docs =
      runCatching {
        rest.listCollection(
          collectionPath = "gateway_alert_logs",
          idToken = token,
          pageSize = 80,
        )
      }.getOrDefault(emptyList())
    return docs
      .map { doc ->
        UpiAlertLog(
          id = doc.id,
          packageName = doc.data.str("packageName"),
          appLabel = doc.data.str("appLabel"),
          title = doc.data.str("title"),
          body = doc.data.str("body"),
          parsedAmount = doc.data.int("parsedAmount"),
          parsedUtr = doc.data.str("parsedUtr"),
          parsedOrderId = doc.data.str("parsedOrderId"),
          matchedOrderId = doc.data.str("matchedOrderId"),
          outcome = doc.data.str("outcome"),
          timestampMillis = parseMillis(doc.data["timestamp"]),
        )
      }
      .sortedByDescending { it.timestampMillis }
  }

  suspend fun sweepExpiredOrders(orders: List<GatewayOrder>): Int {
    val now = System.currentTimeMillis()
    var swept = 0
    orders
      .filter { it.status.isActive && it.expiresAtMillis > 0L && now > it.expiresAtMillis }
      .forEach { expired ->
        runCatching {
          markOrderFailed(
            orderId = expired.orderId,
            reason = "Payment Failed — Timer expired and no payment was received",
          )
          swept++
        }
      }
    return swept
  }

  suspend fun approveAndCreditOrder(
    orderId: String,
    utrInput: String = "",
    rawNote: String = "",
  ): GatewayOrder {
    val token = requireSession().idToken
    val orderDoc =
      rest.getDocument("payment_orders/$orderId", token)
        ?: throw IllegalStateException("Order $orderId not found.")
    val order = parseOrder(orderDoc)

    if (order.credited || order.status == OrderStatus.SUCCESS) {
      return order
    }
    if (order.status == OrderStatus.CANCELLED) {
      throw IllegalStateException("Order $orderId was already cancelled.")
    }
    if (order.userId.isBlank() || order.amount <= 0) {
      throw IllegalStateException("Order $orderId has invalid userId or amount.")
    }

    val finalUtr =
      utrInput.replace("\\s+".toRegex(), "").trim().ifBlank {
        order.utr.ifBlank { "GW${System.currentTimeMillis()}" }
      }

    // Duplicate UTR guard if 12-digit numeric UTR is present
    if (Regex("^\\d{12}$").matches(finalUtr)) {
      val existingLock = runCatching { rest.getDocument("utr_locks/$finalUtr", token) }.getOrNull()
      val lockedOrderId = existingLock?.data?.str("orderId").orEmpty()
      if (lockedOrderId.isNotBlank() && lockedOrderId != orderId) {
        throw IllegalStateException("Duplicate UTR $finalUtr is already locked to $lockedOrderId.")
      }
      runCatching {
        rest.createDocument(
          collectionPath = "utr_locks",
          fields =
            mapOf(
              "utr" to finalUtr,
              "orderId" to orderId,
              "userId" to order.userId,
              "credited" to true,
              "updatedAt" to GatewayRestClient.nowTimestamp(),
            ),
          documentId = finalUtr,
          idToken = token,
        )
      }.onFailure {
        rest.patchDocument(
          path = "utr_locks/$finalUtr",
          fields =
            mapOf(
              "utr" to finalUtr,
              "orderId" to orderId,
              "userId" to order.userId,
              "credited" to true,
              "updatedAt" to GatewayRestClient.nowTimestamp(),
            ),
          updateMaskFields = listOf("utr", "orderId", "userId", "credited", "updatedAt"),
          idToken = token,
        )
      }
    }

    val nowTs = GatewayRestClient.nowTimestamp()
    rest.patchDocument(
      path = "payment_orders/$orderId",
      fields =
        mapOf(
          "status" to OrderStatus.SUCCESS.label,
          "credited" to true,
          "utr" to finalUtr,
          "gatewayPaymentId" to finalUtr,
          "failureReason" to "",
          "rawNote" to rawNote.take(240),
          "verifiedAt" to nowTs,
          "updatedAt" to nowTs,
        ),
      updateMaskFields =
        listOf("status", "credited", "utr", "gatewayPaymentId", "failureReason", "rawNote", "verifiedAt", "updatedAt"),
      idToken = token,
    )

    // Atomically increment player's Deposit Wallet
    rest.incrementFields(
      documentPath = "users/${order.userId}",
      increments = mapOf("wallets.deposit" to order.amount.toDouble()),
      idToken = token,
    )

    // Record transaction & user notification (idempotent doc IDs)
    val txnFields =
      mapOf(
        "userId" to order.userId,
        "userEmail" to order.userEmail,
        "orderId" to orderId,
        "type" to "Deposit",
        "amount" to order.amount.toDouble(),
        "status" to "Success",
        "utr" to finalUtr,
        "timestamp" to nowTs,
      )
    runCatching {
      rest.patchDocument("transactions/pg_$orderId", txnFields, null, token)
    }.onFailure {
      rest.createDocument("transactions", txnFields, "pg_$orderId", token)
    }

    val notifFields =
      mapOf(
        "userId" to order.userId,
        "title" to "Deposit Successful",
        "message" to "₹${order.amount} verified automatically (Order $orderId) and added to Deposit Wallet.",
        "type" to "deposit",
        "read" to false,
        "timestamp" to nowTs,
      )
    runCatching {
      rest.patchDocument("notifications/notif_$orderId", notifFields, null, token)
    }.onFailure {
      rest.createDocument("notifications", notifFields, "notif_$orderId", token)
    }

    // Approve any linked Pending manual deposit
    runCatching {
      val deps =
        rest.runQuery(
          collectionId = "deposits",
          whereField = "orderId",
          whereValue = orderId,
          limit = 10,
          idToken = token,
        )
      deps.filter { it.data.str("status") == "Pending" }.forEach { dep ->
        rest.patchDocument(
          path = "deposits/${dep.id}",
          fields = mapOf("status" to "Approved", "utr" to finalUtr, "approvedAt" to nowTs),
          updateMaskFields = listOf("status", "utr", "approvedAt"),
          idToken = token,
        )
      }
    }

    return order.copy(
      status = OrderStatus.SUCCESS,
      credited = true,
      utr = finalUtr,
      failureReason = "",
      updatedAtMillis = System.currentTimeMillis(),
    )
  }

  suspend fun markOrderFailed(
    orderId: String,
    reason: String = "Payment not received",
  ): GatewayOrder {
    val token = requireSession().idToken
    val orderDoc =
      rest.getDocument("payment_orders/$orderId", token)
        ?: throw IllegalStateException("Order $orderId not found.")
    val order = parseOrder(orderDoc)
    if (order.credited || order.status == OrderStatus.SUCCESS || order.status == OrderStatus.CANCELLED) {
      return order
    }
    val cleanReason = reason.trim().ifBlank { "Payment failed — no money received" }
    val nowTs = GatewayRestClient.nowTimestamp()
    rest.patchDocument(
      path = "payment_orders/$orderId",
      fields =
        mapOf(
          "status" to OrderStatus.FAILED.label,
          "failureReason" to cleanReason,
          "updatedAt" to nowTs,
        ),
      updateMaskFields = listOf("status", "failureReason", "updatedAt"),
      idToken = token,
    )
    if (order.userId.isNotBlank()) {
      runCatching {
        rest.createDocument(
          collectionPath = "notifications",
          fields =
            mapOf(
              "userId" to order.userId,
              "title" to "Payment Failed",
              "message" to "Order $orderId (₹${order.amount}) failed: $cleanReason",
              "type" to "deposit",
              "read" to false,
              "timestamp" to nowTs,
            ),
          documentId = "notif_fail_$orderId",
          idToken = token,
        )
      }
    }
    return order.copy(
      status = OrderStatus.FAILED,
      failureReason = cleanReason,
      updatedAtMillis = System.currentTimeMillis(),
    )
  }

  suspend fun cancelOrder(
    orderId: String,
    reason: String = "Cancelled by Merchant Gateway",
  ): GatewayOrder {
    val token = requireSession().idToken
    val orderDoc =
      rest.getDocument("payment_orders/$orderId", token)
        ?: throw IllegalStateException("Order $orderId not found.")
    val order = parseOrder(orderDoc)
    if (order.credited || order.status == OrderStatus.SUCCESS) {
      throw IllegalStateException("Paid orders cannot be cancelled.")
    }
    val cleanReason = reason.trim().ifBlank { "Cancelled by Merchant Gateway" }
    val nowTs = GatewayRestClient.nowTimestamp()
    rest.patchDocument(
      path = "payment_orders/$orderId",
      fields =
        mapOf(
          "status" to OrderStatus.CANCELLED.label,
          "cancelReason" to cleanReason,
          "failureReason" to "",
          "updatedAt" to nowTs,
        ),
      updateMaskFields = listOf("status", "cancelReason", "failureReason", "updatedAt"),
      idToken = token,
    )

    runCatching {
      val deps =
        rest.runQuery(
          collectionId = "deposits",
          whereField = "orderId",
          whereValue = orderId,
          limit = 10,
          idToken = token,
        )
      deps.filter { it.data.str("status") == "Pending" }.forEach { dep ->
        rest.patchDocument(
          path = "deposits/${dep.id}",
          fields = mapOf("status" to "Cancelled", "rejectReason" to cleanReason),
          updateMaskFields = listOf("status", "rejectReason"),
          idToken = token,
        )
      }
    }

    if (order.userId.isNotBlank()) {
      runCatching {
        rest.createDocument(
          collectionPath = "notifications",
          fields =
            mapOf(
              "userId" to order.userId,
              "title" to "Payment Cancelled",
              "message" to "Order $orderId (₹${order.amount}) was cancelled: $cleanReason",
              "type" to "deposit",
              "read" to false,
              "timestamp" to nowTs,
            ),
          documentId = "notif_cancel_$orderId",
          idToken = token,
        )
      }
    }
    return order.copy(
      status = OrderStatus.CANCELLED,
      cancelReason = cleanReason,
      updatedAtMillis = System.currentTimeMillis(),
    )
  }

  suspend fun processIncomingUpiAlert(parsed: ParsedUpiAlert): AlertProcessResult {
    val prefs = store.loadPreferences()
    val token = requireSession().idToken
    val now = System.currentTimeMillis()

    // Forward to external webhook server too if configured
    if (prefs.webhookForwardUrl.startsWith("https://") && prefs.webhookSecret.isNotBlank()) {
      runCatching {
        rest.postWebhookAlert(
          webhookUrl = prefs.webhookForwardUrl,
          webhookSecret = prefs.webhookSecret,
          payload =
            mapOf(
              "title" to parsed.title,
              "note" to parsed.body,
              "amount" to parsed.amount,
              "utr" to parsed.utr,
              "orderId" to parsed.orderId,
            ),
        )
      }
    }

    val orders = fetchOrders()
    val activeOrders =
      orders.filter { it.status.isActive && (it.expiresAtMillis == 0L || it.expiresAtMillis >= now) }

    // 1. Match by explicit OKW... orderId
    var target: GatewayOrder? =
      if (parsed.orderId.isNotBlank()) {
        activeOrders.firstOrNull { it.orderId.equals(parsed.orderId, ignoreCase = true) }
      } else null

    // 2. Match by UTR already submitted on an active order
    if (target == null && parsed.utr.isNotBlank()) {
      target = activeOrders.firstOrNull { it.utr == parsed.utr }
    }

    // 3. Fallback: unique active non-expired order with matching exact amount
    var outcome: String
    var creditedOrder: GatewayOrder? = null
    if (target == null) {
      val amountMatches = activeOrders.filter { it.amount == parsed.amount }
      when {
        amountMatches.size == 1 -> target = amountMatches.first()
        amountMatches.size > 1 -> {
          val log =
            persistAlertLog(
              parsed = parsed,
              matchedOrderId = "",
              outcome = "Multiple Active Orders Match ₹${parsed.amount}",
              token = token,
            )
          return AlertProcessResult(log = log)
        }
      }
    }

    if (target == null) {
      val log =
        persistAlertLog(
          parsed = parsed,
          matchedOrderId = "",
          outcome = "No Active Matching Order for ₹${parsed.amount}",
          token = token,
        )
      return AlertProcessResult(log = log)
    }

    if (target.amount != parsed.amount) {
      runCatching {
        markOrderFailed(
          orderId = target.orderId,
          reason = "Amount mismatch: expected ₹${target.amount}, received ₹${parsed.amount}",
        )
      }
      val log =
        persistAlertLog(
          parsed = parsed,
          matchedOrderId = target.orderId,
          outcome = "Failed: Amount Mismatch (₹${parsed.amount} vs ₹${target.amount})",
          token = token,
        )
      return AlertProcessResult(log = log)
    }

    creditedOrder =
      runCatching {
        approveAndCreditOrder(
          orderId = target.orderId,
          utrInput = parsed.utr,
          rawNote = "${parsed.title} ${parsed.body}",
        )
      }.onFailure { err ->
        outcome = "Error: ${err.message ?: "Verify failed"}"
      }.getOrNull()

    outcome =
      if (creditedOrder != null) {
        "Auto-Credited ₹${creditedOrder.amount} -> ${creditedOrder.orderId}"
      } else {
        "Verification Failed / Duplicate UTR Blocked"
      }

    val log =
      persistAlertLog(
        parsed = parsed,
        matchedOrderId = target.orderId,
        outcome = outcome,
        token = token,
      )
    return AlertProcessResult(log = log, creditedOrder = creditedOrder)
  }

  private suspend fun persistAlertLog(
    parsed: ParsedUpiAlert,
    matchedOrderId: String,
    outcome: String,
    token: String,
  ): UpiAlertLog {
    val logId = "ALERT_${System.currentTimeMillis()}"
    val nowTs = GatewayRestClient.nowTimestamp()
    val fields =
      mapOf(
        "packageName" to parsed.packageName,
        "appLabel" to parsed.appLabel,
        "title" to parsed.title.take(120),
        "body" to parsed.body.take(240),
        "parsedAmount" to parsed.amount,
        "parsedUtr" to parsed.utr,
        "parsedOrderId" to parsed.orderId,
        "matchedOrderId" to matchedOrderId,
        "outcome" to outcome,
        "timestamp" to nowTs,
      )
    runCatching {
      rest.createDocument("gateway_alert_logs", fields, logId, token)
    }
    return UpiAlertLog(
      id = logId,
      packageName = parsed.packageName,
      appLabel = parsed.appLabel,
      title = parsed.title,
      body = parsed.body,
      parsedAmount = parsed.amount,
      parsedUtr = parsed.utr,
      parsedOrderId = parsed.orderId,
      matchedOrderId = matchedOrderId,
      outcome = outcome,
      timestampMillis = System.currentTimeMillis(),
    )
  }

  private fun parseOrder(doc: FirestoreDoc): GatewayOrder {
    val d = doc.data
    val created = parseMillis(d["createdAt"])
    val expires =
      parseMillis(d["expiresAt"]).takeIf { it > 0L }
        ?: parseMillis(d["expiresAtMillis"]).takeIf { it > 0L }
        ?: parseMillis(d["expiresAtMs"])
    val updated = parseMillis(d["updatedAt"]).takeIf { it > 0L } ?: created
    return GatewayOrder(
      orderId = d.str("orderId").ifBlank { doc.id },
      userId = d.str("userId"),
      userEmail = d.str("userEmail"),
      amount = d.int("amount"),
      upiId = d.str("upiId"),
      provider = d.str("provider").ifBlank { "Okwin Own Gateway" },
      status = OrderStatus.fromRaw(d.str("status")),
      utr = d.str("utr"),
      failureReason = d.str("failureReason"),
      cancelReason = d.str("cancelReason"),
      createdAtMillis = created,
      expiresAtMillis = expires,
      updatedAtMillis = updated,
      credited = d.bool("credited"),
    )
  }

  companion object {
    fun parseMillis(value: Any?): Long {
      return when (value) {
        is TimestampValue -> parseIsoMillis(value.isoUtc)
        is Number -> {
          val v = value.toLong()
          if (v in 1L..99_999_999_999L) v * 1000L else v
        }
        is String -> {
          value.toLongOrNull()?.let { n ->
            return if (n in 1L..99_999_999_999L) n * 1000L else n
          }
          parseIsoMillis(value)
        }
        else -> 0L
      }
    }

    private fun parseIsoMillis(raw: String): Long {
      if (raw.isBlank()) return 0L
      val patterns =
        listOf(
          "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'" to true,
          "yyyy-MM-dd'T'HH:mm:ss'Z'" to true,
          "yyyy-MM-dd'T'HH:mm:ssXXX" to false,
          "yyyy-MM-dd'T'HH:mm:ss.SSSXXX" to false,
        )
      for ((pat, utc) in patterns) {
        try {
          val sdf = SimpleDateFormat(pat, Locale.US)
          if (utc) sdf.timeZone = TimeZone.getTimeZone("UTC")
          sdf.parse(raw)?.time?.let { return it }
        } catch (_: Exception) {
        }
      }
      return 0L
    }

    fun formatDisplayDate(millis: Long): String {
      if (millis <= 0L) return ""
      return SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(millis))
    }
  }
}

private fun Map<String, Any?>.str(key: String): String = (this[key] as? String) ?: ""

private fun Map<String, Any?>.int(key: String, default: Int = 0): Int =
  (this[key] as? Number)?.toInt() ?: (this[key] as? String)?.toDoubleOrNull()?.toInt() ?: default

private fun Map<String, Any?>.bool(key: String, default: Boolean = false): Boolean =
  (this[key] as? Boolean) ?: default
