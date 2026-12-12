package com.example.data

import android.net.Uri
import com.example.model.AirdropOffer
import com.example.model.AppSettings
import com.example.model.AppStatusConfig
import com.example.model.AppThemePreset
import com.example.model.AuthSession
import com.example.model.BannerItem
import com.example.model.ChatMessage
import com.example.model.GameCategory
import com.example.model.JoinedPlayer
import com.example.model.LeaderboardEntry
import com.example.model.NotificationItem
import com.example.model.PaymentGatewayConfig
import com.example.model.PaymentOrder
import com.example.model.PaymentOrderStatus
import com.example.model.PricingConfig
import com.example.model.RankTier
import com.example.model.ReferralItem
import com.example.model.SocialLinks
import com.example.model.Tournament
import com.example.model.TransactionItem
import com.example.model.UserProfile
import com.example.model.WalletBalances
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

data class StorePurchaseResult(
  val itemName: String,
  val updatedUser: UserProfile,
)

data class FetchedAppConfig(
  val settings: AppSettings,
  val socials: SocialLinks,
  val liveCount: Int,
  val appStatus: AppStatusConfig,
)

data class WalletBundleResult(
  val transactions: List<TransactionItem>,
  val paymentOrders: List<PaymentOrder>,
  val notifications: List<NotificationItem>,
  val unreadCount: Int,
)

class TournamentRepository(
  private val rest: FirestoreRestClient,
  private val sessionStore: SessionStore,
) {
  private var cachedSession: AuthSession? = null

  suspend fun loadBootstrapState(): StoredBootstrapState = sessionStore.loadBootstrapState()

  fun seedSession(session: AuthSession) {
    cachedSession = session
  }

  suspend fun ensureValidSession(): AuthSession? = ensureFreshSession()

  suspend fun restoreSession(): AuthSession? {
    val stored = sessionStore.loadSession() ?: return null
    cachedSession = stored
    return ensureFreshSession()
  }

  private suspend fun ensureFreshSession(): AuthSession? {
    val current = cachedSession ?: sessionStore.loadSession() ?: return null
    if (System.currentTimeMillis() < current.expiresAtMillis) {
      return current
    }
    return try {
      val refreshed = rest.refreshIdToken(current.refreshToken, current.email)
      cachedSession = refreshed
      sessionStore.saveSession(refreshed)
      refreshed
    } catch (_: Exception) {
      sessionStore.clearSession()
      cachedSession = null
      null
    }
  }

  private suspend fun requireSession(): AuthSession {
    return ensureFreshSession() ?: throw IllegalStateException("Session expired. Please login again.")
  }

  suspend fun login(email: String, password: String): AuthSession {
    val session = rest.signInWithPassword(email, password)
    cachedSession = session
    sessionStore.saveSession(session)
    return session
  }

  suspend fun register(
    ffName: String,
    email: String,
    password: String,
    referralCode: String,
    settings: AppSettings,
  ): AuthSession {
    val session = rest.signUpWithPassword(email, password)
    cachedSession = session
    sessionStore.saveSession(session)

    val cleanPrefix =
      settings.appName
        .replace("\\s+".toRegex(), "")
        .take(4)
        .uppercase(Locale.US)
        .ifBlank { "APP" }
    val myRefCode = "$cleanPrefix${Random.nextInt(1000, 10000)}"
    val signupBonus = settings.signupBonus.toDouble()
    val currentMonth = Calendar.getInstance().get(Calendar.MONTH)

    val userFields =
      mapOf(
        "ffName" to ffName,
        "email" to email,
        "wallets" to mapOf("winning" to 0.0, "deposit" to 0.0, "bonus" to signupBonus),
        "purchasedItems" to emptyList<String>(),
        "purchasedItemExpiries" to emptyMap<String, String>(),
        "status" to "Active",
        "myReferralCode" to myRefCode,
        "avatar" to "👦",
        "notifOn" to true,
        "createdAt" to FirestoreRestClient.nowTimestamp(),
        "lastRankMonth" to currentMonth,
        "currentMonthWinnings" to 0.0,
      )
    rest.createDocument("users", userFields, documentId = session.uid, idToken = session.idToken)

    if (signupBonus > 0) {
      rest.createDocument(
        "transactions",
        mapOf(
          "userId" to session.uid,
          "type" to "Signup Bonus",
          "desc" to "Welcome Bonus",
          "amount" to signupBonus,
          "status" to "Success",
          "date" to FirestoreRestClient.nowTimestamp(),
        ),
        idToken = session.idToken,
      )
    }

    if (referralCode.isNotBlank()) {
      runCatching {
        val matches =
          rest.runQuery(
            collectionId = "users",
            whereField = "myReferralCode",
            whereValue = referralCode,
            limit = 1,
            idToken = session.idToken,
          )
        val referrer = matches.firstOrNull()
        if (referrer != null) {
          rest.createDocument(
            "referrals",
            mapOf(
              "referrerUid" to referrer.id,
              "referrerName" to referrer.data.str("ffName"),
              "referrerEmail" to referrer.data.str("email"),
              "refereeUid" to session.uid,
              "refereeName" to ffName,
              "refereeEmail" to email,
              "code" to referralCode,
              "status" to "Pending",
              "createdAt" to FirestoreRestClient.nowTimestamp(),
            ),
            idToken = session.idToken,
          )
        }
      }
    }
    return session
  }

  suspend fun logout(decrementLiveCount: Boolean = true) {
    val session = ensureFreshSession()
    if (decrementLiveCount && session != null) {
      runCatching {
        rest.incrementFields("settings/liveStats", mapOf("activeCount" to -1), session.idToken)
      }
    }
    cachedSession = null
    sessionStore.clearSession()
  }

  suspend fun incrementLiveCount(delta: Int) {
    val session = ensureFreshSession() ?: return
    runCatching {
      rest.incrementFields("settings/liveStats", mapOf("activeCount" to delta), session.idToken)
    }
  }

  suspend fun fetchAppConfig(): Triple<AppSettings, SocialLinks, Int> {
    val full = fetchAppConfigFull()
    return Triple(full.settings, full.socials, full.liveCount)
  }

  suspend fun fetchAppConfigFull(): FetchedAppConfig = coroutineScope {
    val token = ensureFreshSession()?.idToken
    val batchedDocs =
      runCatching { rest.listCollection("settings", token, pageSize = 30) }
        .getOrNull()
        ?.takeIf { it.isNotEmpty() }
        ?.associateBy { it.id }

    val themeDoc: FirestoreDoc?
    val genDoc: FirestoreDoc?
    val widDoc: FirestoreDoc?
    val socDoc: FirestoreDoc?
    val refDoc: FirestoreDoc?
    val priceDoc: FirestoreDoc?
    val liveDoc: FirestoreDoc?
    val gatewayDoc: FirestoreDoc?
    val statusDoc: FirestoreDoc?

    if (batchedDocs != null) {
      themeDoc = batchedDocs["theme"]
      genDoc = batchedDocs["general"]
      widDoc = batchedDocs["withdrawLimits"]
      socDoc = batchedDocs["socials"]
      refDoc = batchedDocs["referral"]
      priceDoc = batchedDocs["pricing"]
      liveDoc = batchedDocs["liveStats"]
      gatewayDoc = batchedDocs["paymentGateway"]
      statusDoc = batchedDocs["appStatus"]
    } else {
      val themeDeferred = async { runCatching { rest.getDocument("settings/theme", token) }.getOrNull() }
      val genDeferred = async { runCatching { rest.getDocument("settings/general", token) }.getOrNull() }
      val widDeferred = async { runCatching { rest.getDocument("settings/withdrawLimits", token) }.getOrNull() }
      val socDeferred = async { runCatching { rest.getDocument("settings/socials", token) }.getOrNull() }
      val refDeferred = async { runCatching { rest.getDocument("settings/referral", token) }.getOrNull() }
      val priceDeferred = async { runCatching { rest.getDocument("settings/pricing", token) }.getOrNull() }
      val liveDeferred = async { runCatching { rest.getDocument("settings/liveStats", token) }.getOrNull() }
      val gatewayDeferred = async { runCatching { rest.getDocument("settings/paymentGateway", token) }.getOrNull() }
      val statusDeferred = async { runCatching { rest.getDocument("settings/appStatus", token) }.getOrNull() }

      themeDoc = themeDeferred.await()
      genDoc = genDeferred.await()
      widDoc = widDeferred.await()
      socDoc = socDeferred.await()
      refDoc = refDeferred.await()
      priceDoc = priceDeferred.await()
      liveDoc = liveDeferred.await()
      gatewayDoc = gatewayDeferred.await()
      statusDoc = statusDeferred.await()
    }

    val themePreset =
      when (themeDoc?.data?.str("activeTheme")?.lowercase(Locale.US)) {
        "blue" -> AppThemePreset.BLUE
        "green" -> AppThemePreset.GREEN
        "red" -> AppThemePreset.RED
        else -> AppThemePreset.ORANGE
      }

    val pricing =
      PricingConfig(
        vipWeekly = priceDoc?.data?.int("vipWeekly", 49)?.takeIf { it > 0 } ?: 49,
        vipMonthly = priceDoc?.data?.int("vipMonthly", 149)?.takeIf { it > 0 } ?: 149,
        itemCrown = priceDoc?.data?.int("itemCrown", 20)?.takeIf { it > 0 } ?: 20,
        itemTick = priceDoc?.data?.int("itemTick", 20)?.takeIf { it > 0 } ?: 20,
        itemAvatar = priceDoc?.data?.int("itemAvatar", 15)?.takeIf { it > 0 } ?: 15,
      )

    val paymentGateway =
      PaymentGatewayConfig(
        enabled = gatewayDoc?.data?.bool("enabled", true) ?: true,
        gatewayUrl = gatewayDoc?.data?.str("gatewayUrl").orEmpty().trim(),
        provider =
          gatewayDoc?.data?.str("provider")?.takeIf { it.isNotBlank() } ?: "Okwin Own Gateway",
        timeoutSeconds =
          (gatewayDoc?.data?.int("timeoutSeconds", 300) ?: 300).coerceIn(60, 900),
        allowManualUtrFallback =
          gatewayDoc?.data?.bool("allowManualUtrFallback", true) ?: true,
      )

    val settings =
      AppSettings(
        appName = genDoc?.data?.str("appName").takeUnless { it.isNullOrBlank() } ?: "Okwin eSports",
        logoUrl = genDoc?.data?.str("logoUrl").orEmpty(),
        whatsapp = genDoc?.data?.str("whatsapp").orEmpty(),
        upiId = genDoc?.data?.str("upiId").orEmpty(),
        minDeposit = genDoc?.data?.int("minDeposit", 10) ?: 10,
        signupBonus = genDoc?.data?.int("signupBonus", 0) ?: 0,
        latestVersion = genDoc?.data?.int("latestVersion", 1) ?: 1,
        updateLink = genDoc?.data?.str("updateLink").orEmpty(),
        privacyPolicy = genDoc?.data?.str("privacyPolicy").orEmpty(),
        fairPlayPolicy = genDoc?.data?.str("fairPlayPolicy").orEmpty(),
        widMin = widDoc?.data?.int("min", 50) ?: 50,
        widMax = widDoc?.data?.int("max", 5000) ?: 5000,
        referralBonus = refDoc?.data?.int("bonusAmount", 0) ?: 0,
        pricing = pricing,
        themePreset = themePreset,
        paymentGateway = paymentGateway,
      )

    val socials =
      SocialLinks(
        whatsapp = socDoc?.data?.str("whatsapp").orEmpty(),
        instagram = socDoc?.data?.str("instagram").orEmpty(),
        discord = socDoc?.data?.str("discord").orEmpty(),
        telegram = socDoc?.data?.str("telegram").orEmpty(),
        youtube = socDoc?.data?.str("youtube").orEmpty(),
      )

    val appStatus =
      if (statusDoc != null) {
        AppStatusConfig(
          status = statusDoc.data.str("status").ifBlank { "open" },
          message = statusDoc.data.str("message"),
          start = statusDoc.data.str("start"),
          end = statusDoc.data.str("end"),
        )
      } else {
        AppStatusConfig()
      }

    val liveCount = liveDoc?.data?.int("activeCount", 0) ?: 0
    runCatching { sessionStore.saveConfigCache(settings, socials) }
    FetchedAppConfig(
      settings = settings,
      socials = socials,
      liveCount = liveCount,
      appStatus = appStatus,
    )
  }

  suspend fun fetchAppStatus(): AppStatusConfig {
    val token = ensureFreshSession()?.idToken
    val doc = runCatching { rest.getDocument("settings/appStatus", token) }.getOrNull() ?: return AppStatusConfig()
    return AppStatusConfig(
      status = doc.data.str("status").ifBlank { "open" },
      message = doc.data.str("message"),
      start = doc.data.str("start"),
      end = doc.data.str("end"),
    )
  }

  suspend fun fetchLiveActiveCount(): Int {
    val token = ensureFreshSession()?.idToken
    val doc = runCatching { rest.getDocument("settings/liveStats", token) }.getOrNull()
    return doc?.data?.int("activeCount", 0) ?: 0
  }

  suspend fun fetchUserProfile(): UserProfile? {
    val session = requireSession()
    val doc = rest.getDocument("users/${session.uid}", session.idToken) ?: return null
    var profile = parseUserProfile(doc)
    val currentMonth = Calendar.getInstance().get(Calendar.MONTH)
    if (profile.lastRankMonth != currentMonth) {
      runCatching {
        rest.patchDocument(
          "users/${session.uid}",
          mapOf("currentMonthWinnings" to 0.0, "lastRankMonth" to currentMonth),
          listOf("currentMonthWinnings", "lastRankMonth"),
          session.idToken,
        )
        profile = profile.copy(currentMonthWinnings = 0.0, lastRankMonth = currentMonth)
      }
    }
    runCatching { sessionStore.saveUserCache(profile) }
    return profile
  }

  suspend fun fetchHomeData(): Triple<List<BannerItem>, List<GameCategory>, List<Tournament>> =
    coroutineScope {
      val session = requireSession()
      val token = session.idToken
      val bannersDeferred = async {
        runCatching { rest.listCollection("admin_banners", token) }
          .getOrDefault(emptyList())
          .map { BannerItem(id = it.id, url = it.data.str("url"), link = it.data.str("link")) }
      }
      val gamesDeferred = async {
        runCatching { rest.listCollection("admin_games", token) }
          .getOrDefault(emptyList())
          .map { GameCategory(id = it.id, name = it.data.str("name"), url = it.data.str("url")) }
      }
      val tournamentsDeferred = async {
        runCatching { rest.listCollection("tournaments", token) }
          .getOrDefault(emptyList())
          .map { parseTournament(it) }
      }
      val banners = bannersDeferred.await()
      val games = gamesDeferred.await()
      val tournaments = tournamentsDeferred.await()
      runCatching { sessionStore.saveHomeCache(session.uid, banners, games, tournaments) }
      Triple(banners, games, tournaments)
    }

  suspend fun joinTournament(
    tournament: Tournament,
    slots: List<Int>,
    playerInputs: Map<Int, Pair<String, String>>,
    user: UserProfile,
    allTournaments: List<Tournament>,
    referralBonusAmount: Int,
  ): UserProfile {
    val session = requireSession()
    val isVip = isVipActive(user)
    val hasCrown = ownsItem(user, "gold_crown")
    val hasTick = ownsItem(user, "blue_tick")
    val playedCount =
      allTournaments.count { t -> t.joinedUsers.any { it.userDocId == user.uid } }
    val level = (playedCount / 10) + 1
    val rankName = getRankTier(user.currentMonthWinnings).name

    val nowIso = FirestoreRestClient.formatIsoUtc(System.currentTimeMillis())
    val newPlayers =
      slots.sorted().map { slot ->
        val (fName, fUid) = playerInputs[slot] ?: ("" to "")
        mapOf(
          "userDocId" to user.uid,
          "ffName" to fName.trim(),
          "ffUid" to fUid.trim(),
          "slot" to slot,
          "avatar" to user.avatar,
          "joinedAt" to nowIso,
          "vip" to isVip,
          "crown" to hasCrown,
          "tick" to hasTick,
          "level" to level,
          "rank" to rankName,
        )
      }

    val totalFee = tournament.fee.toDouble() * slots.size
    val maxBonusAllowed = totalFee * 0.40
    val bonusToUse = min(user.wallets.bonus, maxBonusAllowed)
    val remainingFee = totalFee - bonusToUse
    if (user.wallets.deposit + user.wallets.winning < remainingFee) {
      throw IllegalStateException(
        "Insufficient Balance. You need at least ₹${remainingFee.toInt()} in Deposit/Winning wallets.",
      )
    }

    var newDep = user.wallets.deposit
    var newWin = user.wallets.winning
    val newBon = user.wallets.bonus - bonusToUse
    var rem = remainingFee
    if (newDep >= rem) {
      newDep -= rem
      rem = 0.0
    } else {
      rem -= newDep
      newDep = 0.0
    }
    if (rem > 0 && newWin >= rem) {
      newWin -= rem
    }

    // Re-fetch latest tournament to avoid overwriting concurrent joins
    val latestDoc = rest.getDocument("tournaments/${tournament.id}", session.idToken)
    val latestJoinedRaw =
      (latestDoc?.data?.get("joinedUsers") as? List<*>)?.filterIsInstance<Map<*, *>>().orEmpty()
    val alreadyTakenSlots =
      latestJoinedRaw.mapNotNull { (it["slot"] as? Number)?.toInt() }.toSet()
    val conflictingSlot = slots.firstOrNull { it in alreadyTakenSlots }
    if (conflictingSlot != null) {
      throw IllegalStateException("Slot #$conflictingSlot was just taken. Please pick another slot.")
    }

    rest.patchDocument(
      "users/${session.uid}",
      mapOf(
        "wallets.deposit" to newDep,
        "wallets.winning" to newWin,
        "wallets.bonus" to newBon,
      ),
      listOf("wallets.deposit", "wallets.winning", "wallets.bonus"),
      session.idToken,
    )

    val mergedJoined = latestJoinedRaw + newPlayers
    rest.patchDocument(
      "tournaments/${tournament.id}",
      mapOf("joinedUsers" to mergedJoined),
      listOf("joinedUsers"),
      session.idToken,
    )

    val serialTag = tournament.serial?.takeIf { it.isNotBlank() }?.let { " [#$it]" }.orEmpty()
    val descText =
      if (slots.size > 1) "Joined ${tournament.name}$serialTag (${slots.size} Slots)"
      else "Joined ${tournament.name}$serialTag (Slot ${slots.first()})"

    rest.createDocument(
      "transactions",
      mapOf(
        "userId" to session.uid,
        "type" to "Match Entry",
        "desc" to descText,
        "amount" to totalFee,
        "status" to "Success",
        "date" to FirestoreRestClient.nowTimestamp(),
      ),
      idToken = session.idToken,
    )

    // Unlock pending referral on first match
    runCatching {
      val pendingRefs =
        rest.runQuery(
          collectionId = "referrals",
          whereField = "refereeUid",
          whereValue = session.uid,
          whereField2 = "status",
          whereValue2 = "Pending",
          idToken = session.idToken,
        )
      if (pendingRefs.isNotEmpty()) {
        val refDoc = pendingRefs.first()
        rest.patchDocument(
          "referrals/${refDoc.id}",
          mapOf("status" to "Approved"),
          listOf("status"),
          session.idToken,
        )
        val referrerId = refDoc.data.str("referrerUid")
        if (referrerId.isNotBlank() && referralBonusAmount > 0) {
          rest.incrementFields(
            "users/$referrerId",
            mapOf("wallets.bonus" to referralBonusAmount.toDouble()),
            session.idToken,
          )
          rest.createDocument(
            "transactions",
            mapOf(
              "userId" to referrerId,
              "type" to "Referral Bonus",
              "desc" to "Referred ${user.ffName} (Played 1st Match)",
              "amount" to referralBonusAmount.toDouble(),
              "status" to "Success",
              "date" to FirestoreRestClient.nowTimestamp(),
            ),
            idToken = session.idToken,
          )
        }
      }
    }

    return user.copy(
      wallets = user.wallets.copy(deposit = newDep, winning = newWin, bonus = newBon),
    )
  }

  suspend fun fetchTransactions(referralBonus: Int): List<TransactionItem> = coroutineScope {
    val session = requireSession()
    val txDeferred = async {
      runCatching {
        rest.runQuery("transactions", whereField = "userId", whereValue = session.uid, idToken = session.idToken)
      }.getOrDefault(emptyList())
    }
    val depDeferred = async {
      runCatching {
        rest.runQuery("deposits", whereField = "userId", whereValue = session.uid, idToken = session.idToken)
      }.getOrDefault(emptyList())
    }
    val widDeferred = async {
      runCatching {
        rest.runQuery("withdrawals", whereField = "userId", whereValue = session.uid, idToken = session.idToken)
      }.getOrDefault(emptyList())
    }
    val refDeferred = async {
      runCatching {
        rest.runQuery("referrals", whereField = "referrerUid", whereValue = session.uid, idToken = session.idToken)
      }.getOrDefault(emptyList())
    }
    val orderDeferred = async {
      runCatching {
        rest.runQuery("payment_orders", whereField = "userId", whereValue = session.uid, idToken = session.idToken)
      }.getOrDefault(emptyList())
    }

    val txDocs = txDeferred.await()
    val depDocs = depDeferred.await()
    val widDocs = widDeferred.await()
    val refDocs = refDeferred.await()
    val orderDocs = orderDeferred.await()

    val items = mutableListOf<TransactionItem>()
    val plusTypes =
      setOf(
        "Redeem Code",
        "Signup Bonus",
        "Prize Distribution",
        "Deposit",
        "Referral Bonus",
        "Refund",
        "Admin Add",
        "Level Bonus",
        "Airdrop",
      )
    val minusTypes =
      setOf("Match Entry", "Withdraw", "Store Purchase", "Password Change Fee", "Penalty")

    val orderIdsInTx = mutableSetOf<String>()
    txDocs.forEach { d ->
      val type = d.data.str("type")
      if (type != "Deposit Req" && type != "Withdraw Req") {
        val ms = parseMillis(d.data["date"] ?: d.data["createdAt"])
        val ordId = d.data.str("orderId")
        if (ordId.isNotBlank()) orderIdsInTx.add(ordId)
        items.add(
          TransactionItem(
            id = d.id,
            type = type,
            desc = d.data.str("desc"),
            amount = d.data.dbl("amount"),
            status = d.data.str("status").ifBlank { "Success" },
            timestampMillis = ms,
            isCredit = type in plusTypes,
            isDebit = type in minusTypes,
            orderId = ordId,
          ),
        )
      }
    }

    val orderIdsInDeposits = mutableSetOf<String>()
    depDocs.forEach { d ->
      val status = d.data.str("status")
      val reason = d.data.str("rejectReason")
      val ordId = d.data.str("orderId")
      if (ordId.isNotBlank()) orderIdsInDeposits.add(ordId)
      var desc = "Via ${d.data.str("type")}"
      if ((status == "Rejected" || status == "Cancelled" || status == "Failed") && reason.isNotBlank()) {
        desc += " ($reason)"
      }
      items.add(
        TransactionItem(
          id = "dep_${d.id}",
          type = "Deposit",
          desc = desc,
          amount = d.data.dbl("amount"),
          status = status,
          timestampMillis = parseMillis(d.data["createdAt"]),
          isCredit = true,
          rejectReason = reason,
          orderId = ordId,
        ),
      )
    }

    orderDocs.forEach { d ->
      val order = parsePaymentOrder(d)
      if (order.orderId.isNotBlank() &&
        order.orderId !in orderIdsInDeposits &&
        order.orderId !in orderIdsInTx
      ) {
        val desc =
          when (order.status) {
            PaymentOrderStatus.SUCCESS ->
              if (order.utr.isNotBlank()) "Auto-Verified (${order.utr})" else "Auto-Verified (${order.provider})"
            PaymentOrderStatus.CANCELLED ->
              "Gateway Cancelled" + if (order.cancelReason.isNotBlank()) " (${order.cancelReason})" else ""
            PaymentOrderStatus.FAILED, PaymentOrderStatus.EXPIRED ->
              "Gateway Failed" + if (order.failureReason.isNotBlank()) " (${order.failureReason})" else ""
            else -> "Order ${order.orderId} (${order.provider})"
          }
        items.add(
          TransactionItem(
            id = "ord_${order.orderId}",
            type = "Deposit",
            desc = desc,
            amount = order.amount.toDouble(),
            status = if (order.status == PaymentOrderStatus.EXPIRED) "Failed" else order.status.label,
            timestampMillis = order.createdAtMillis,
            isCredit = true,
            rejectReason = order.failureReason.ifBlank { order.cancelReason },
            orderId = order.orderId,
          ),
        )
      }
    }

    widDocs.forEach { d ->
      val status = d.data.str("status")
      val reason = d.data.str("rejectReason")
      var desc = "To ${d.data.str("upiId")}"
      if (status == "Rejected" && reason.isNotBlank()) desc += " (Reason: $reason)"
      items.add(
        TransactionItem(
          id = "wid_${d.id}",
          type = "Withdraw",
          desc = desc,
          amount = d.data.dbl("amount"),
          status = status,
          timestampMillis = parseMillis(d.data["createdAt"]),
          isDebit = true,
          rejectReason = reason,
        ),
      )
    }

    refDocs.forEach { d ->
      if (d.data.str("status") == "Approved") {
        items.add(
          TransactionItem(
            id = "ref_${d.id}",
            type = "Referral Bonus",
            desc = "Referred ${d.data.str("refereeName")}",
            amount = referralBonus.toDouble(),
            status = "Success",
            timestampMillis = parseMillis(d.data["createdAt"]),
            isCredit = true,
          ),
        )
      }
    }

    items.sortedByDescending { it.timestampMillis }
  }

  suspend fun submitDeposit(
    amount: Int,
    utr: String,
    screenshotUri: Uri?,
    userEmail: String,
    orderId: String? = null,
  ) {
    val session = requireSession()
    var proof = utr.trim()
    var type = "UTR"
    if (screenshotUri != null) {
      proof = rest.uploadImageToImgBb(screenshotUri)
      type = "Screenshot"
    }
    val depFields =
      mutableMapOf<String, Any?>(
        "userId" to session.uid,
        "userEmail" to userEmail,
        "amount" to amount,
        "type" to type,
        "proofUrl" to proof,
        "status" to "Pending",
        "createdAt" to FirestoreRestClient.nowTimestamp(),
      )
    if (!orderId.isNullOrBlank()) {
      depFields["orderId"] = orderId
    }
    rest.createDocument("deposits", depFields, idToken = session.idToken)
    if (!orderId.isNullOrBlank()) {
      runCatching {
        val patch =
          mutableMapOf<String, Any?>(
            "status" to PaymentOrderStatus.VERIFYING.label,
            "updatedAt" to FirestoreRestClient.nowTimestamp(),
          )
        val mask = mutableListOf("status", "updatedAt")
        if (type == "UTR" && proof.isNotBlank()) {
          patch["utr"] = proof
          mask.add("utr")
        }
        rest.patchDocument("payment_orders/$orderId", patch, mask, session.idToken)
      }
    }
  }

  suspend fun fetchPaymentOrders(): List<PaymentOrder> = coroutineScope {
    val session = requireSession()
    val docs =
      runCatching {
        rest.runQuery(
          collectionId = "payment_orders",
          whereField = "userId",
          whereValue = session.uid,
          idToken = session.idToken,
        )
      }.getOrDefault(emptyList())
    val now = System.currentTimeMillis()
    val expiredIds = mutableListOf<String>()
    val orders =
      docs
        .map { d ->
          val order = parsePaymentOrder(d)
          if (!order.status.isTerminal && order.expiresAtMillis in 1L..now) {
            expiredIds.add(order.orderId)
            order.copy(
              status = PaymentOrderStatus.FAILED,
              failureReason = "Payment window expired — no payment detected",
              updatedAtMillis = now,
            )
          } else {
            order
          }
        }
        .sortedByDescending { it.createdAtMillis }

    expiredIds.forEach { expiredOrderId ->
      async {
        runCatching {
          rest.patchDocument(
            "payment_orders/$expiredOrderId",
            mapOf(
              "status" to PaymentOrderStatus.FAILED.label,
              "failureReason" to "Payment window expired — no payment detected",
              "updatedAt" to FirestoreRestClient.nowTimestamp(),
            ),
            listOf("status", "failureReason", "updatedAt"),
            session.idToken,
          )
        }
      }
    }
    orders
  }

  suspend fun createPaymentOrder(
    amount: Int,
    user: UserProfile,
    settings: AppSettings,
  ): PaymentOrder {
    val session = requireSession()
    val isVip = isVipActive(user)
    val minDep = if (isVip) max(1, settings.minDeposit / 2) else settings.minDeposit
    if (amount < minDep) {
      throw IllegalArgumentException("Minimum deposit is ₹$minDep")
    }
    if (amount > 100_000) {
      throw IllegalArgumentException("Maximum single deposit is ₹1,00,000")
    }

    val gateway = settings.paymentGateway
    val generatedOrderId = "OKW${System.currentTimeMillis()}${Random.nextInt(1000, 9999)}"
    val now = System.currentTimeMillis()
    val timeoutMs = gateway.timeoutSeconds.coerceIn(60, 900) * 1000L
    val defaultExpiresAt = now + timeoutMs

    if (gateway.gatewayUrl.isNotBlank()) {
      val resp =
        rest.postGatewayJson(
          baseUrl = gateway.gatewayUrl,
          path = "/api/orders/create",
          payload =
            mapOf(
              "orderId" to generatedOrderId,
              "amount" to amount,
              "upiId" to settings.upiId,
              "appName" to settings.appName,
            ),
          idToken = session.idToken,
        )
      val orderId = resp.optString("orderId", generatedOrderId).ifBlank { generatedOrderId }
      val respUpiId = resp.optString("upiId", settings.upiId).ifBlank { settings.upiId }
      val upiUri =
        resp.optString("upiUri", "").ifBlank {
          resp.optString("upiIntentUri", "").ifBlank {
            buildTrackableUpiUri(respUpiId, settings.appName, amount, orderId)
          }
        }
      val paymentUrl = resp.optString("paymentUrl", "")
      val provider = resp.optString("provider", gateway.provider).ifBlank { gateway.provider }
      val expiresAt =
        when {
          resp.has("expiresAtMillis") -> resp.optLong("expiresAtMillis", defaultExpiresAt)
          resp.has("expiresAtMs") -> resp.optLong("expiresAtMs", defaultExpiresAt)
          else -> defaultExpiresAt
        }
      return PaymentOrder(
        orderId = orderId,
        userId = session.uid,
        userEmail = user.email,
        amount = amount,
        upiId = respUpiId,
        upiUri = upiUri,
        paymentUrl = paymentUrl,
        provider = provider,
        status = PaymentOrderStatus.CREATED,
        createdAtMillis = now,
        expiresAtMillis = expiresAt,
        updatedAtMillis = now,
      )
    }

    if (settings.upiId.isBlank()) {
      throw IllegalStateException("Admin UPI ID is not configured yet.")
    }

    val upiUri = buildTrackableUpiUri(settings.upiId, settings.appName, amount, generatedOrderId)
    val orderFields =
      mapOf(
        "orderId" to generatedOrderId,
        "userId" to session.uid,
        "userEmail" to user.email,
        "amount" to amount,
        "upiId" to settings.upiId,
        "upiUri" to upiUri,
        "provider" to gateway.provider,
        "status" to PaymentOrderStatus.CREATED.label,
        "credited" to false,
        "createdAt" to FirestoreRestClient.nowTimestamp(),
        "expiresAt" to FirestoreRestClient.formatIsoUtc(defaultExpiresAt),
        "updatedAt" to FirestoreRestClient.nowTimestamp(),
      )
    rest.createDocument(
      collectionPath = "payment_orders",
      fields = orderFields,
      documentId = generatedOrderId,
      idToken = session.idToken,
    )
    return PaymentOrder(
      orderId = generatedOrderId,
      userId = session.uid,
      userEmail = user.email,
      amount = amount,
      upiId = settings.upiId,
      upiUri = upiUri,
      provider = gateway.provider,
      status = PaymentOrderStatus.CREATED,
      createdAtMillis = now,
      expiresAtMillis = defaultExpiresAt,
      updatedAtMillis = now,
    )
  }

  suspend fun verifyPaymentOrder(
    orderId: String,
    settings: AppSettings,
  ): PaymentOrder {
    val session = requireSession()
    val gatewayUrl = settings.paymentGateway.gatewayUrl

    if (gatewayUrl.isNotBlank()) {
      val resp =
        rest.getGatewayJson(
          baseUrl = gatewayUrl,
          path = "/api/orders/verify",
          queryParams = mapOf("orderId" to orderId),
          idToken = session.idToken,
        )
      val firestoreOrder =
        runCatching { rest.getDocument("payment_orders/$orderId", session.idToken) }
          .getOrNull()
          ?.let { parsePaymentOrder(it) }
      val status = PaymentOrderStatus.fromRaw(resp.optString("status", "Verifying"))
      return (firestoreOrder ?: PaymentOrder(orderId = orderId, userId = session.uid)).copy(
        status = status,
        utr = resp.optString("utr", firestoreOrder?.utr.orEmpty()),
        failureReason = resp.optString("failureReason", firestoreOrder?.failureReason.orEmpty()),
        cancelReason = resp.optString("cancelReason", firestoreOrder?.cancelReason.orEmpty()),
        credited = resp.optBoolean("credited", firestoreOrder?.credited ?: (status == PaymentOrderStatus.SUCCESS)),
        updatedAtMillis = System.currentTimeMillis(),
      )
    }

    val doc =
      rest.getDocument("payment_orders/$orderId", session.idToken)
        ?: throw IllegalStateException("Payment order not found.")
    val order = parsePaymentOrder(doc)
    if (order.status.isTerminal) {
      return order
    }

    val now = System.currentTimeMillis()
    if (order.expiresAtMillis > 0L && now >= order.expiresAtMillis) {
      val failReason = "Payment not received before session timeout."
      runCatching {
        rest.patchDocument(
          "payment_orders/$orderId",
          mapOf(
            "status" to PaymentOrderStatus.FAILED.label,
            "failureReason" to failReason,
            "updatedAt" to FirestoreRestClient.nowTimestamp(),
          ),
          listOf("status", "failureReason", "updatedAt"),
          session.idToken,
        )
      }
      return order.copy(
        status = PaymentOrderStatus.FAILED,
        failureReason = failReason,
        updatedAtMillis = now,
      )
    }

    if (order.status == PaymentOrderStatus.CREATED) {
      runCatching {
        rest.patchDocument(
          "payment_orders/$orderId",
          mapOf(
            "status" to PaymentOrderStatus.VERIFYING.label,
            "updatedAt" to FirestoreRestClient.nowTimestamp(),
          ),
          listOf("status", "updatedAt"),
          session.idToken,
        )
      }
      return order.copy(status = PaymentOrderStatus.VERIFYING, updatedAtMillis = now)
    }
    return order
  }

  suspend fun cancelPaymentOrder(
    orderId: String,
    reason: String,
    settings: AppSettings,
  ): PaymentOrder {
    val session = requireSession()
    val cleanReason = reason.trim().ifBlank { "Cancelled by user" }
    val gatewayUrl = settings.paymentGateway.gatewayUrl

    if (gatewayUrl.isNotBlank()) {
      runCatching {
        rest.postGatewayJson(
          baseUrl = gatewayUrl,
          path = "/api/orders/cancel",
          payload = mapOf("orderId" to orderId, "reason" to cleanReason),
          idToken = session.idToken,
        )
      }
    }

    val existing =
      runCatching { rest.getDocument("payment_orders/$orderId", session.idToken) }
        .getOrNull()
        ?.let { parsePaymentOrder(it) }
    if (existing?.status == PaymentOrderStatus.SUCCESS) {
      throw IllegalStateException("Payment already succeeded and cannot be cancelled.")
    }

    runCatching {
      rest.patchDocument(
        "payment_orders/$orderId",
        mapOf(
          "status" to PaymentOrderStatus.CANCELLED.label,
          "cancelReason" to cleanReason,
          "updatedAt" to FirestoreRestClient.nowTimestamp(),
        ),
        listOf("status", "cancelReason", "updatedAt"),
        session.idToken,
      )
    }

    // Cancel any linked Pending manual deposit records for this order
    runCatching {
      val linkedDeps =
        rest.runQuery(
          collectionId = "deposits",
          whereField = "orderId",
          whereValue = orderId,
          idToken = session.idToken,
        )
      linkedDeps.filter { it.data.str("status") == "Pending" }.forEach { dep ->
        rest.patchDocument(
          "deposits/${dep.id}",
          mapOf("status" to "Cancelled", "rejectReason" to cleanReason),
          listOf("status", "rejectReason"),
          session.idToken,
        )
      }
    }

    return (existing ?: PaymentOrder(orderId = orderId, userId = session.uid)).copy(
      status = PaymentOrderStatus.CANCELLED,
      cancelReason = cleanReason,
      updatedAtMillis = System.currentTimeMillis(),
    )
  }

  suspend fun submitOrderUtr(
    orderId: String,
    rawUtr: String,
    settings: AppSettings,
  ): PaymentOrder {
    val session = requireSession()
    val cleanUtr = normalizeUtr(rawUtr)
    if (!isValidUtr(cleanUtr)) {
      throw IllegalArgumentException("Enter a valid 12-digit UTR / Ref number.")
    }

    val gatewayUrl = settings.paymentGateway.gatewayUrl
    if (gatewayUrl.isNotBlank()) {
      val resp =
        rest.postGatewayJson(
          baseUrl = gatewayUrl,
          path = "/api/orders/submit-utr",
          payload = mapOf("orderId" to orderId, "utr" to cleanUtr),
          idToken = session.idToken,
        )
      val firestoreOrder =
        runCatching { rest.getDocument("payment_orders/$orderId", session.idToken) }
          .getOrNull()
          ?.let { parsePaymentOrder(it) }
      return (firestoreOrder ?: PaymentOrder(orderId = orderId, userId = session.uid)).copy(
        utr = resp.optString("utr", cleanUtr),
        status = PaymentOrderStatus.fromRaw(resp.optString("status", "Verifying")),
        updatedAtMillis = System.currentTimeMillis(),
      )
    }

    val existing =
      rest.getDocument("payment_orders/$orderId", session.idToken)
        ?.let { parsePaymentOrder(it) }
        ?: throw IllegalStateException("Payment order not found.")
    if (existing.status == PaymentOrderStatus.CANCELLED) {
      throw IllegalStateException("Cancelled orders cannot accept UTR.")
    }

    val dupCheck =
      runCatching {
        rest.runQuery(
          collectionId = "payment_orders",
          whereField = "utr",
          whereValue = cleanUtr,
          limit = 2,
          idToken = session.idToken,
        )
      }.getOrDefault(emptyList())
    if (dupCheck.any { it.id != orderId }) {
      throw IllegalStateException("This UTR was already submitted on another order.")
    }

    rest.patchDocument(
      "payment_orders/$orderId",
      mapOf(
        "utr" to cleanUtr,
        "status" to PaymentOrderStatus.VERIFYING.label,
        "updatedAt" to FirestoreRestClient.nowTimestamp(),
      ),
      listOf("utr", "status", "updatedAt"),
      session.idToken,
    )
    runCatching {
      rest.createDocument(
        collectionPath = "deposits",
        fields =
          mapOf(
            "orderId" to orderId,
            "userId" to session.uid,
            "userEmail" to existing.userEmail,
            "amount" to existing.amount,
            "utr" to cleanUtr,
            "status" to "Pending",
            "timestamp" to FirestoreRestClient.nowTimestamp(),
          ),
        documentId = "dep_$orderId",
        idToken = session.idToken,
      )
    }
    return existing.copy(
      utr = cleanUtr,
      status = PaymentOrderStatus.VERIFYING,
      updatedAtMillis = System.currentTimeMillis(),
    )
  }

  private fun buildTrackableUpiUri(
    upiId: String,
    appName: String,
    amount: Int,
    orderId: String,
  ): String {
    if (upiId.isBlank()) return ""
    return "upi://pay?pa=${Uri.encode(upiId)}&pn=${Uri.encode(appName)}&tr=${Uri.encode(orderId)}&tn=${Uri.encode("OKWIN $orderId")}&am=$amount&cu=INR"
  }

  private fun parsePaymentOrder(doc: FirestoreDoc): PaymentOrder {
    val orderId = doc.data.str("orderId").ifBlank { doc.id }
    val amount = doc.data.int("amount", 0)
    val upiId = doc.data.str("upiId")
    val upiUri = doc.data.str("upiUri")
    return PaymentOrder(
      orderId = orderId,
      userId = doc.data.str("userId"),
      userEmail = doc.data.str("userEmail"),
      amount = amount,
      upiId = upiId,
      upiUri = upiUri,
      paymentUrl = doc.data.str("paymentUrl"),
      provider = doc.data.str("provider").ifBlank { "UPI Auto-Verify" },
      status = PaymentOrderStatus.fromRaw(doc.data.str("status")),
      utr = doc.data.str("utr"),
      failureReason = doc.data.str("failureReason"),
      cancelReason = doc.data.str("cancelReason"),
      createdAtMillis = parseMillis(doc.data["createdAt"]),
      expiresAtMillis = parseMillis(doc.data["expiresAt"]),
      updatedAtMillis = parseMillis(doc.data["updatedAt"]),
      credited = doc.data.bool("credited"),
    )
  }

  suspend fun submitWithdraw(
    amount: Int,
    upiId: String,
    accountName: String,
    user: UserProfile,
    settings: AppSettings,
  ) {
    val session = requireSession()
    if (amount < settings.widMin || amount > settings.widMax) {
      throw IllegalArgumentException("Amount must be between ₹${settings.widMin} and ₹${settings.widMax}")
    }
    if (amount > user.wallets.winning) {
      throw IllegalArgumentException("Insufficient Winning Balance!")
    }

    val startOfDayMillis =
      Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }.timeInMillis

    val todaysCount =
      runCatching {
        rest.runQuery("withdrawals", whereField = "userId", whereValue = session.uid, idToken = session.idToken)
          .count { parseMillis(it.data["createdAt"]) >= startOfDayMillis }
      }.getOrDefault(0)

    val maxDaily = if (isVipActive(user)) 3 else 1
    if (todaysCount >= maxDaily) {
      throw IllegalStateException("Daily limit reached! You can withdraw $maxDaily time(s) a day.")
    }

    rest.incrementFields(
      "users/${session.uid}",
      mapOf("wallets.winning" to -amount.toDouble()),
      session.idToken,
    )
    rest.createDocument(
      "withdrawals",
      mapOf(
        "userId" to session.uid,
        "userEmail" to user.email,
        "amount" to amount,
        "upiId" to upiId.trim(),
        "accountName" to accountName.trim(),
        "status" to "Pending",
        "createdAt" to FirestoreRestClient.nowTimestamp(),
      ),
      idToken = session.idToken,
    )
  }

  suspend fun redeemGiftCode(code: String, user: UserProfile): Int {
    val session = requireSession()
    val matches =
      rest.runQuery(
        collectionId = "redeem_codes",
        whereField = "code",
        whereValue = code.trim(),
        whereField2 = "status",
        whereValue2 = "Active",
        limit = 1,
        idToken = session.idToken,
      )
    val doc = matches.firstOrNull() ?: throw IllegalStateException("Invalid or Used Code!")
    val amount = doc.data.int("amount", 0)
    rest.incrementFields(
      "users/${session.uid}",
      mapOf("wallets.bonus" to amount.toDouble()),
      session.idToken,
    )
    rest.patchDocument(
      "redeem_codes/${doc.id}",
      mapOf("status" to "Used by ${user.ffName.ifBlank { "User" }}"),
      listOf("status"),
      session.idToken,
    )
    rest.createDocument(
      "transactions",
      mapOf(
        "userId" to session.uid,
        "type" to "Redeem Code",
        "desc" to code.trim(),
        "amount" to amount.toDouble(),
        "status" to "Success",
        "date" to FirestoreRestClient.nowTimestamp(),
      ),
      idToken = session.idToken,
    )
    return amount
  }

  suspend fun buyStoreItem(
    itemKey: String,
    user: UserProfile,
    pricing: PricingConfig,
  ): StorePurchaseResult {
    val session = requireSession()
    val freshUser =
      runCatching { rest.getDocument("users/${session.uid}", session.idToken) }
        .getOrNull()
        ?.let { parseUserProfile(it) }
        ?: user

    if (itemKey != "vip_weekly" && itemKey != "vip_monthly" && ownsItem(freshUser, itemKey)) {
      throw IllegalStateException("You already own this item!")
    }
    if ((itemKey == "vip_weekly" || itemKey == "vip_monthly") && isVipActive(freshUser)) {
      throw IllegalStateException("VIP is already active!")
    }

    val (price, name, isVip) =
      when (itemKey) {
        "vip_weekly" -> Triple(pricing.vipWeekly, "Weekly VIP", true)
        "vip_monthly" -> Triple(pricing.vipMonthly, "Monthly VIP", true)
        "gold_crown" -> Triple(pricing.itemCrown, "Gold Crown", false)
        "blue_tick" -> Triple(pricing.itemTick, "Blue Tick", false)
        "avatar_upload" -> Triple(pricing.itemAvatar, "Avatar Upload", false)
        else -> throw IllegalArgumentException("Unknown item")
      }

    var newDep = freshUser.wallets.deposit
    var newWin = freshUser.wallets.winning
    var newBonus = freshUser.wallets.bonus
    var rem = price.toDouble()

    val patchFields = mutableMapOf<String, Any?>()
    val mask = mutableListOf<String>()

    if (isVip) {
      if (newDep + newWin < price) {
        throw IllegalStateException("Insufficient Wallet Balance!")
      }
      if (newDep >= rem) {
        newDep -= rem
        rem = 0.0
      } else {
        rem -= newDep
        newDep = 0.0
      }
      if (rem > 0) newWin -= rem

      patchFields["wallets.deposit"] = newDep
      patchFields["wallets.winning"] = newWin
      mask.add("wallets.deposit")
      mask.add("wallets.winning")

      val days = if (itemKey == "vip_weekly") 7 else 30
      val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, days) }
      patchFields["vipExpiry"] = FirestoreRestClient.formatIsoUtc(cal.timeInMillis)
      mask.add("vipExpiry")
    } else {
      if (newBonus + newDep + newWin < price) {
        throw IllegalStateException("Insufficient Wallet Balance!")
      }
      if (newBonus >= rem) {
        newBonus -= rem
        rem = 0.0
      } else {
        rem -= newBonus
        newBonus = 0.0
      }
      if (rem > 0) {
        if (newDep >= rem) {
          newDep -= rem
          rem = 0.0
        } else {
          rem -= newDep
          newDep = 0.0
        }
      }
      if (rem > 0) newWin -= rem

      patchFields["wallets.bonus"] = newBonus
      patchFields["wallets.deposit"] = newDep
      patchFields["wallets.winning"] = newWin
      mask.add("wallets.bonus")
      mask.add("wallets.deposit")
      mask.add("wallets.winning")

      val cal = Calendar.getInstance().apply { add(Calendar.MONTH, 1) }
      val expiryIso = FirestoreRestClient.formatIsoUtc(cal.timeInMillis)
      val updatedItems = (freshUser.purchasedItems + itemKey).distinct()
      val updatedExpiries = freshUser.purchasedItemExpiries + (itemKey to expiryIso)
      patchFields["purchasedItems"] = updatedItems
      patchFields["purchasedItemExpiries"] = updatedExpiries
      mask.add("purchasedItems")
      mask.add("purchasedItemExpiries")
    }

    val patchedDoc = rest.patchDocument("users/${session.uid}", patchFields, mask, session.idToken)
    val updatedUser = parseUserProfile(patchedDoc)

    runCatching {
      rest.createDocument(
        "transactions",
        mapOf(
          "userId" to session.uid,
          "type" to "Store Purchase",
          "desc" to "Purchased $name",
          "amount" to price.toDouble(),
          "status" to "Success",
          "date" to FirestoreRestClient.nowTimestamp(),
        ),
        idToken = session.idToken,
      )
    }
    return StorePurchaseResult(itemName = name, updatedUser = updatedUser)
  }

  suspend fun updateName(newName: String) {
    val session = requireSession()
    rest.patchDocument(
      "users/${session.uid}",
      mapOf("ffName" to newName.trim()),
      listOf("ffName"),
      session.idToken,
    )
  }

  suspend fun updateAvatarEmoji(emoji: String) {
    val session = requireSession()
    rest.patchDocument(
      "users/${session.uid}",
      mapOf("avatar" to emoji),
      listOf("avatar"),
      session.idToken,
    )
  }

  suspend fun uploadAndSaveAvatar(imageUri: Uri): String {
    val session = requireSession()
    val url = rest.uploadImageToImgBb(imageUri)
    rest.patchDocument(
      "users/${session.uid}",
      mapOf("avatar" to url),
      listOf("avatar"),
      session.idToken,
    )
    return url
  }

  suspend fun updateNotificationsEnabled(enabled: Boolean) {
    val session = requireSession()
    rest.patchDocument(
      "users/${session.uid}",
      mapOf("notifOn" to enabled),
      listOf("notifOn"),
      session.idToken,
    )
  }

  suspend fun changePasswordWithFee(newPassword: String, user: UserProfile) {
    val session = requireSession()
    if (user.wallets.deposit + user.wallets.winning < 10.0) {
      throw IllegalStateException("Insufficient balance for ₹10 fee")
    }
    val updatedSession =
      rest.updatePassword(session.idToken, session.email, newPassword, session.refreshToken)
    cachedSession = updatedSession
    sessionStore.saveSession(updatedSession)

    var newDep = user.wallets.deposit
    var newWin = user.wallets.winning
    var rem = 10.0
    if (newDep >= rem) {
      newDep -= rem
    } else {
      rem -= newDep
      newDep = 0.0
      newWin -= rem
    }
    rest.patchDocument(
      "users/${updatedSession.uid}",
      mapOf("wallets.deposit" to newDep, "wallets.winning" to newWin),
      listOf("wallets.deposit", "wallets.winning"),
      updatedSession.idToken,
    )
    rest.createDocument(
      "transactions",
      mapOf(
        "userId" to updatedSession.uid,
        "type" to "Password Change Fee",
        "desc" to "Security update",
        "amount" to 10.0,
        "status" to "Success",
        "date" to FirestoreRestClient.nowTimestamp(),
      ),
      idToken = updatedSession.idToken,
    )
  }

  suspend fun claimLevelBonus(completedLevel: Int, currentClaimed: List<Int>): Int {
    val session = requireSession()
    val reward = completedLevel * 5
    val updated = (currentClaimed + completedLevel).distinct()
    rest.patchDocument(
      "users/${session.uid}",
      mapOf("claimedLevels" to updated),
      listOf("claimedLevels"),
      session.idToken,
    )
    rest.incrementFields(
      "users/${session.uid}",
      mapOf("wallets.bonus" to reward.toDouble()),
      session.idToken,
    )
    rest.createDocument(
      "transactions",
      mapOf(
        "userId" to session.uid,
        "type" to "Level Bonus",
        "desc" to "Reached Level ${completedLevel + 1}",
        "amount" to reward.toDouble(),
        "status" to "Success",
        "date" to FirestoreRestClient.nowTimestamp(),
      ),
      idToken = session.idToken,
    )
    return reward
  }

  suspend fun fetchLeaderboard(): List<LeaderboardEntry> {
    val session = requireSession()
    val docs =
      rest.runQuery(
        collectionId = "users",
        orderByField = "wallets.winning",
        descending = true,
        limit = 10,
        idToken = session.idToken,
      )
    val entries =
      docs.mapIndexed { idx, d ->
        val profile = parseUserProfile(d)
        val vip = isVipActive(profile)
        val crown = ownsItem(profile, "gold_crown")
        val tick = ownsItem(profile, "blue_tick")
        val lvl = (profile.claimedLevels.size * 10) / 10 + 1
        LeaderboardEntry(
          rankPosition = idx + 1,
          uid = profile.uid,
          ffName = profile.ffName.ifBlank { "Player" },
          avatar = profile.avatar,
          winnings = profile.wallets.winning,
          currentMonthWinnings = profile.currentMonthWinnings,
          isVip = vip,
          hasCrown = crown,
          hasTick = tick,
          level = lvl,
        )
      }
    runCatching { sessionStore.saveLeaderboardCache(session.uid, entries) }
    return entries
  }

  suspend fun fetchReferrals(): List<ReferralItem> {
    val session = requireSession()
    val docs =
      runCatching {
        rest.runQuery("referrals", whereField = "referrerUid", whereValue = session.uid, idToken = session.idToken)
      }.getOrDefault(emptyList())
    return docs
      .map {
        ReferralItem(
          id = it.id,
          refereeName = it.data.str("refereeName"),
          status = it.data.str("status").ifBlank { "Pending" },
          timestampMillis = parseMillis(it.data["createdAt"]),
        )
      }
      .sortedByDescending { it.timestampMillis }
  }

  suspend fun fetchWalletBundle(
    user: UserProfile?,
    referralBonus: Int,
  ): WalletBundleResult = coroutineScope {
    val txJob = async { fetchTransactions(referralBonus) }
    val ordJob = async { runCatching { fetchPaymentOrders() }.getOrDefault(emptyList()) }
    val notifDocsJob =
      async {
        if (user == null || !user.notifOn) {
          emptyList()
        } else {
          val session = requireSession()
          runCatching {
            rest.runQuery(
              collectionId = "notifications",
              orderByField = "createdAt",
              descending = true,
              limit = 20,
              idToken = session.idToken,
            )
          }.getOrDefault(emptyList())
        }
      }
    val lastViewJob = async { sessionStore.getLastNotifView() }

    val txns = txJob.await()
    val orders = ordJob.await()
    val notifDocs = notifDocsJob.await()
    val lastView = lastViewJob.await()
    val (notifs, unread) =
      if (user != null) {
        buildNotificationsFromDocs(user, txns, notifDocs, lastView)
      } else {
        emptyList<NotificationItem>() to 0
      }

    WalletBundleResult(
      transactions = txns,
      paymentOrders = orders,
      notifications = notifs,
      unreadCount = unread,
    )
  }

  suspend fun fetchNotifications(
    user: UserProfile,
    txns: List<TransactionItem>,
  ): Pair<List<NotificationItem>, Int> {
    val session = requireSession()
    if (!user.notifOn) return emptyList<NotificationItem>() to 0

    val docs =
      runCatching {
        rest.runQuery(
          collectionId = "notifications",
          orderByField = "createdAt",
          descending = true,
          limit = 20,
          idToken = session.idToken,
        )
      }.getOrDefault(emptyList())
    val lastView = sessionStore.getLastNotifView()
    return buildNotificationsFromDocs(user, txns, docs, lastView)
  }

  private fun buildNotificationsFromDocs(
    user: UserProfile,
    txns: List<TransactionItem>,
    docs: List<FirestoreDoc>,
    lastView: Long,
  ): Pair<List<NotificationItem>, Int> {
    if (!user.notifOn) return emptyList<NotificationItem>() to 0

    val list = mutableListOf<NotificationItem>()
    val myName = user.ffName.lowercase(Locale.US)
    docs.forEach { d ->
      val target = d.data.str("targetUser").lowercase(Locale.US)
      if (target == "all" || (myName.isNotBlank() && target == myName)) {
        list.add(
          NotificationItem(
            id = "man_${d.id}",
            title = d.data.str("title"),
            body = d.data.str("body"),
            timestampMillis = parseMillis(d.data["createdAt"]),
            code = d.data.str("code").takeIf { it.isNotBlank() },
            category = d.data.str("category").takeIf { it.isNotBlank() },
            isManual = true,
          ),
        )
      }
    }

    txns.forEach { tx ->
      val (title, body) =
        when (tx.type) {
          "Deposit" ->
            when (tx.status) {
              "Approved", "Success" -> "Deposit Successful" to "₹${tx.amount.toInt()} has been added to your wallet."
              "Rejected", "Failed" ->
                "Deposit Failed" to
                  "₹${tx.amount.toInt()} deposit failed. ${if (tx.rejectReason.isNotBlank()) "Reason: ${tx.rejectReason}" else ""}"
              "Cancelled" ->
                "Deposit Cancelled" to
                  "₹${tx.amount.toInt()} deposit was cancelled. ${if (tx.rejectReason.isNotBlank()) "(${tx.rejectReason})" else ""}"
              "Pending", "Verifying", "Created" ->
                "Deposit Verifying" to "Your deposit of ₹${tx.amount.toInt()} is being verified."
              else -> "" to ""
            }
          "Withdraw" ->
            when (tx.status) {
              "Approved" -> "Withdrawal Successful" to "₹${tx.amount.toInt()} has been sent to your account."
              "Rejected" ->
                "Withdrawal Rejected (Refunded)" to
                  "₹${tx.amount.toInt()} refunded to winning wallet. ${if (tx.rejectReason.isNotBlank()) "Reason: ${tx.rejectReason}" else ""}"
              "Pending" -> "Withdrawal Pending" to "Your withdrawal request of ₹${tx.amount.toInt()} is being processed."
              else -> "" to ""
            }
          "Match Entry" -> "Match Joined" to "Entry fee of ₹${tx.amount.toInt()} deducted for joining the match. Good luck!"
          "Signup Bonus" -> "Welcome Bonus" to "₹${tx.amount.toInt()} signup bonus added to your wallet!"
          "Referral Bonus" -> "Referral Reward" to "₹${tx.amount.toInt()} bonus credited for your successful referral!"
          "Redeem Code" -> "Gift Redeemed" to "₹${tx.amount.toInt()} added to your bonus wallet from promo code."
          "Refund" -> "Match Refund" to "₹${tx.amount.toInt()} refunded to your wallet."
          "Admin Add" -> "Wallet Credited" to "₹${tx.amount.toInt()} added to your wallet."
          "Penalty" -> "Wallet Penalty" to "₹${tx.amount.toInt()} deducted from your wallet by Admin."
          else -> "" to ""
        }
      if (title.isNotBlank()) {
        list.add(
          NotificationItem(
            id = "tx_${tx.id}",
            title = title,
            body = body.trim(),
            timestampMillis = tx.timestampMillis,
            isManual = false,
          ),
        )
      }
    }

    val sorted = list.sortedByDescending { it.timestampMillis }
    val unread = sorted.count { it.timestampMillis > lastView }
    return sorted to unread
  }

  suspend fun markNotificationsRead() {
    sessionStore.setLastNotifView(System.currentTimeMillis())
  }

  suspend fun fetchMatchChat(matchId: String): List<ChatMessage> {
    val session = requireSession()
    val docs =
      runCatching {
        rest.runQuery(
          collectionId = "chat",
          parentDocPath = "tournaments/$matchId",
          orderByField = "timestamp",
          descending = false,
          limit = 100,
          idToken = session.idToken,
        )
      }.getOrDefault(emptyList())

    return docs.map { d ->
      ChatMessage(
        id = d.id,
        uid = d.data.str("uid"),
        senderName = d.data.str("name").ifBlank { "Player" },
        senderType = "user",
        text = d.data.str("text"),
        avatar = d.data.str("avatar").ifBlank { "👦" },
        isVip = d.data.bool("vip"),
        hasCrown = d.data.bool("crown"),
        hasTick = d.data.bool("tick"),
        level = d.data.int("level", 1),
        rank = d.data.str("rank").ifBlank { "Bronze" },
        timestampMillis = parseMillis(d.data["timestamp"]),
      )
    }
  }

  suspend fun sendMatchChat(
    matchId: String,
    text: String,
    user: UserProfile,
    allTournaments: List<Tournament>,
  ) {
    val session = requireSession()
    val played = allTournaments.count { t -> t.joinedUsers.any { it.userDocId == user.uid } }
    val level = (played / 10) + 1
    val rank = getRankTier(user.currentMonthWinnings).name
    rest.createDocument(
      "tournaments/$matchId/chat",
      mapOf(
        "uid" to session.uid,
        "name" to user.ffName.ifBlank { "Player" },
        "text" to text.trim(),
        "avatar" to user.avatar.ifBlank { "👦" },
        "vip" to isVipActive(user),
        "crown" to ownsItem(user, "gold_crown"),
        "tick" to ownsItem(user, "blue_tick"),
        "level" to level,
        "rank" to rank,
        "timestamp" to FirestoreRestClient.nowTimestamp(),
      ),
      idToken = session.idToken,
    )
  }

  suspend fun fetchGlobalChat(): List<ChatMessage> {
    val session = requireSession()
    val docs =
      runCatching {
        rest.runQuery(
          collectionId = "global_chat",
          orderByField = "timestamp",
          descending = false,
          limit = 100,
          idToken = session.idToken,
        )
      }.getOrDefault(emptyList())

    return docs.map { d ->
      ChatMessage(
        id = d.id,
        uid = d.data.str("uid"),
        senderName = d.data.str("senderName").ifBlank { "User" },
        senderType = d.data.str("senderType").ifBlank { "user" },
        text = d.data.str("text"),
        avatar = d.data.str("avatar").ifBlank { "👦" },
        isVip = d.data.bool("isVip"),
        hasCrown = d.data.bool("hasCrown"),
        hasTick = d.data.bool("hasTick"),
        level = d.data.int("level", 1),
        rank = d.data.str("rank").ifBlank { "Bronze" },
        timestampMillis = parseMillis(d.data["timestamp"]),
      )
    }
  }

  suspend fun sendGlobalChat(
    text: String,
    user: UserProfile,
    allTournaments: List<Tournament>,
  ) {
    val session = requireSession()
    val played = allTournaments.count { t -> t.joinedUsers.any { it.userDocId == user.uid } }
    val level = (played / 10) + 1
    val rank = getRankTier(user.currentMonthWinnings).name
    rest.createDocument(
      "global_chat",
      mapOf(
        "uid" to session.uid,
        "senderName" to user.ffName.ifBlank { "Player" },
        "senderType" to "user",
        "avatar" to user.avatar.ifBlank { "👦" },
        "isVip" to isVipActive(user),
        "hasCrown" to ownsItem(user, "gold_crown"),
        "hasTick" to ownsItem(user, "blue_tick"),
        "rank" to rank,
        "level" to level,
        "text" to text.trim(),
        "timestamp" to FirestoreRestClient.nowTimestamp(),
      ),
      idToken = session.idToken,
    )
  }

  suspend fun fetchDirectMessages(): List<ChatMessage> {
    val session = requireSession()
    val docs =
      runCatching {
        rest.runQuery(
          collectionId = "direct_messages",
          whereField = "uid",
          whereValue = session.uid,
          idToken = session.idToken,
        )
      }.getOrDefault(emptyList())

    return docs
      .map { d ->
        ChatMessage(
          id = d.id,
          uid = d.data.str("uid"),
          senderName = d.data.str("senderName").ifBlank { "Support" },
          senderType = d.data.str("senderType").ifBlank { "user" },
          text = d.data.str("text"),
          timestampMillis = parseMillis(d.data["timestamp"]),
        )
      }
      .sortedBy { it.timestampMillis }
  }

  suspend fun sendDirectMessage(text: String, user: UserProfile) {
    val session = requireSession()
    rest.createDocument(
      "direct_messages",
      mapOf(
        "uid" to session.uid,
        "userEmail" to user.email,
        "senderName" to user.ffName.ifBlank { "Player" },
        "senderType" to "user",
        "text" to text.trim(),
        "timestamp" to FirestoreRestClient.nowTimestamp(),
      ),
      idToken = session.idToken,
    )
  }

  suspend fun checkOrGenerateAirdrop(
    user: UserProfile,
    pricing: PricingConfig,
  ): Pair<AirdropOffer?, Boolean> {
    val session = requireSession()
    val existing = user.activeAirdrop
    if (existing != null) {
      val expiresMs = parseMillis(existing.expiresAtIso)
      if (System.currentTimeMillis() < expiresMs) {
        val statusDoc =
          runCatching {
            rest.runQuery(
              collectionId = "airdrops",
              whereField = "userId",
              whereValue = session.uid,
              whereField2 = "offerType",
              whereValue2 = existing.type,
              orderByField = "createdAt",
              descending = true,
              limit = 1,
              idToken = session.idToken,
            ).firstOrNull()
          }.getOrNull()
        val adStatus = statusDoc?.data?.str("status")
        if (adStatus == "Pending") return null to false
        if (adStatus == "Success") {
          val nowIso = FirestoreRestClient.formatIsoUtc(System.currentTimeMillis())
          rest.patchDocument(
            "users/${session.uid}",
            mapOf("lastAirdropClaimed" to nowIso),
            listOf("activeAirdrop", "lastAirdropClaimed"),
            session.idToken,
          )
          return null to false
        }
        return existing to false
      } else {
        runCatching {
          rest.patchDocument(
            "users/${session.uid}",
            emptyMap(),
            listOf("activeAirdrop"),
            session.idToken,
          )
        }
      }
    }

    val lastClaimedMs = user.lastAirdropClaimedIso?.let { parseMillis(it) } ?: 0L
    val sevenDaysMs = 7L * 24L * 60L * 60L * 1000L
    if (lastClaimedMs > 0L && (System.currentTimeMillis() - lastClaimedMs) <= sevenDaysMs) {
      return null to false
    }

    val rand = Random.nextDouble(100.0)
    var offerType = ""
    var title = ""
    var desc = ""
    var price = 0
    var requirePay = false

    when {
      rand < 20.0 -> {
        offerType = "Deposit30"
        title = "Deposit Offer"
        desc = "Pay ₹30 and get ₹35 in Wallet!"
        price = 30
        requirePay = true
      }
      rand < 30.0 -> {
        offerType = "Deposit50"
        title = "Mega Deposit Offer"
        desc = "Pay ₹50 and get ₹60 in Wallet!"
        price = 50
        requirePay = true
      }
      rand < 60.0 -> {
        val candidates = mutableListOf<Triple<String, String, Int>>()
        if (!ownsItem(user, "gold_crown")) {
          candidates.add(Triple("CrownDiscount", "Exclusive Crown (30% Off)", pricing.itemCrown))
        }
        if (!ownsItem(user, "blue_tick")) {
          candidates.add(Triple("TickDiscount", "Verified Tick (30% Off)", pricing.itemTick))
        }
        if (!ownsItem(user, "avatar_upload")) {
          candidates.add(Triple("AvatarDiscount", "Custom Avatar Unlock (30% Off)", pricing.itemAvatar))
        }
        if (candidates.isNotEmpty()) {
          val sel = candidates[Random.nextInt(candidates.size)]
          val discounted = floor(sel.third * 0.7).toInt()
          offerType = sel.first
          title = sel.second
          desc = "Get 1 Month access for just ₹$discounted"
          price = discounted
          requirePay = true
        } else {
          offerType = "FreeBonus"
          title = "Lucky Bonus"
          desc = "Claim ₹2 Free Bonus directly to wallet!"
        }
      }
      rand < 80.0 -> {
        offerType = "FreeBonus"
        title = "Lucky Bonus"
        desc = "Claim ₹2 Free Bonus directly to wallet!"
      }
      else -> {
        offerType = "TryNext"
        title = "Empty Drop"
        desc = "Better luck next time. Check again later."
      }
    }

    val expiryIso =
      FirestoreRestClient.formatIsoUtc(System.currentTimeMillis() + (3L * 24L * 60L * 60L * 1000L))
    val drop =
      AirdropOffer(
        type = offerType,
        title = title,
        desc = desc,
        price = price,
        requirePay = requirePay,
        expiresAtIso = expiryIso,
      )
    val dropMap =
      mapOf(
        "type" to offerType,
        "title" to title,
        "desc" to desc,
        "price" to price,
        "requirePay" to requirePay,
        "expiresAt" to expiryIso,
      )
    rest.patchDocument(
      "users/${session.uid}",
      mapOf("activeAirdrop" to dropMap),
      listOf("activeAirdrop"),
      session.idToken,
    )
    return drop to true
  }

  suspend fun claimOrSubmitAirdrop(
    drop: AirdropOffer,
    utr: String,
    screenshotUri: Uri?,
    userEmail: String,
  ): String {
    val session = requireSession()
    val nowIso = FirestoreRestClient.formatIsoUtc(System.currentTimeMillis())
    if (drop.price <= 0 && drop.type == "FreeBonus") {
      rest.incrementFields(
        "users/${session.uid}",
        mapOf("wallets.bonus" to 2.0),
        session.idToken,
      )
      rest.patchDocument(
        "users/${session.uid}",
        mapOf("lastAirdropClaimed" to nowIso),
        listOf("activeAirdrop", "lastAirdropClaimed"),
        session.idToken,
      )
      rest.createDocument(
        "transactions",
        mapOf(
          "userId" to session.uid,
          "type" to "Airdrop",
          "desc" to "Lucky Free Bonus",
          "amount" to 2.0,
          "status" to "Success",
          "date" to FirestoreRestClient.nowTimestamp(),
        ),
        idToken = session.idToken,
      )
      return "₹2 Bonus Added!"
    }
    if (drop.type == "TryNext") {
      rest.patchDocument(
        "users/${session.uid}",
        mapOf("lastAirdropClaimed" to nowIso),
        listOf("activeAirdrop", "lastAirdropClaimed"),
        session.idToken,
      )
      return "Drop dismissed."
    }

    var proof = utr.trim()
    var proofType = "UTR"
    if (screenshotUri != null) {
      proof = rest.uploadImageToImgBb(screenshotUri)
      proofType = "Screenshot"
    }
    rest.createDocument(
      "airdrops",
      mapOf(
        "userId" to session.uid,
        "userEmail" to userEmail,
        "offerType" to drop.type,
        "amountPaid" to drop.price,
        "utr" to proof,
        "proofType" to proofType,
        "status" to "Pending",
        "createdAt" to FirestoreRestClient.nowTimestamp(),
      ),
      idToken = session.idToken,
    )
    return "Airdrop Request Sent to Admin!"
  }

  private fun parseUserProfile(doc: FirestoreDoc): UserProfile {
    val walletsMap = doc.data["wallets"] as? Map<*, *>
    val wallets =
      WalletBalances(
        winning = walletsMap?.get("winning").toDoubleOrZero(),
        deposit = walletsMap?.get("deposit").toDoubleOrZero(),
        bonus = walletsMap?.get("bonus").toDoubleOrZero(),
      )
    val purchasedItems =
      (doc.data["purchasedItems"] as? List<*>)?.mapNotNull { it as? String }.orEmpty()
    val expiriesRaw = doc.data["purchasedItemExpiries"] as? Map<*, *>
    val expiries =
      expiriesRaw
        ?.entries
        ?.mapNotNull { (k, v) ->
          val iso = anyToIsoString(v)
          if (k is String && iso.isNotBlank()) k to iso else null
        }
        ?.toMap()
        .orEmpty()
    val claimedLevels =
      (doc.data["claimedLevels"] as? List<*>)
        ?.mapNotNull { (it as? Number)?.toInt() }
        .orEmpty()
    val adMap = doc.data["activeAirdrop"] as? Map<*, *>
    val activeAirdrop =
      adMap?.let {
        AirdropOffer(
          type = it["type"] as? String ?: "",
          title = it["title"] as? String ?: "",
          desc = it["desc"] as? String ?: "",
          price = (it["price"] as? Number)?.toInt() ?: 0,
          requirePay = it["requirePay"] as? Boolean ?: false,
          expiresAtIso = anyToIsoString(it["expiresAt"]),
        )
      }

    return UserProfile(
      uid = doc.id,
      ffName = doc.data.str("ffName"),
      email = doc.data.str("email"),
      wallets = wallets,
      purchasedItems = purchasedItems,
      purchasedItemExpiries = expiries,
      vipExpiryIso = anyToIsoString(doc.data["vipExpiry"]).takeIf { it.isNotBlank() },
      status = doc.data.str("status").ifBlank { "Active" },
      myReferralCode = doc.data.str("myReferralCode"),
      avatar = doc.data.str("avatar").ifBlank { "👦" },
      notifOn = doc.data["notifOn"] as? Boolean ?: true,
      lastRankMonth = doc.data.int("lastRankMonth", Calendar.getInstance().get(Calendar.MONTH)),
      currentMonthWinnings = doc.data.dbl("currentMonthWinnings"),
      claimedLevels = claimedLevels,
      activeAirdrop = activeAirdrop,
      lastAirdropClaimedIso = anyToIsoString(doc.data["lastAirdropClaimed"]).takeIf { it.isNotBlank() },
    )
  }

  private fun parseTournament(doc: FirestoreDoc): Tournament {
    val joinedRaw = (doc.data["joinedUsers"] as? List<*>)?.filterIsInstance<Map<*, *>>().orEmpty()
    val joinedPlayers =
      joinedRaw.map { m ->
        JoinedPlayer(
          userDocId = m["userDocId"] as? String ?: "",
          ffName = m["ffName"] as? String ?: "",
          ffUid = m["ffUid"] as? String ?: "",
          slot = (m["slot"] as? Number)?.toInt() ?: 0,
          avatar = (m["avatar"] as? String)?.ifBlank { "👦" } ?: "👦",
          joinedAtIso = anyToIsoString(m["joinedAt"]),
          vip = m["vip"] as? Boolean ?: false,
          crown = m["crown"] as? Boolean ?: false,
          tick = m["tick"] as? Boolean ?: false,
          level = (m["level"] as? Number)?.toInt() ?: 1,
          rank = m["rank"] as? String ?: "Bronze",
        )
      }
    return Tournament(
      id = doc.id,
      name = doc.data.str("name"),
      serial = doc.data["serial"]?.toString()?.takeIf { it.isNotBlank() },
      category = doc.data.str("category"),
      type = doc.data.str("type"),
      map = doc.data.str("map"),
      timeRaw = (doc.data["time"] as? TimestampValue)?.isoUtc ?: doc.data.str("time"),
      fee = doc.data.int("fee", 0),
      pool = doc.data.int("pool", 0),
      perKill = doc.data.int("perKill", 0),
      max = doc.data.int("max", 0),
      status = doc.data.str("status").ifBlank { "Upcoming" },
      banner = doc.data.str("banner"),
      rules = doc.data.str("rules"),
      publishRoom = doc.data.bool("publishRoom"),
      roomId = doc.data.str("roomId"),
      roomPass = doc.data.str("roomPass"),
      isVipOnly = doc.data.bool("isVipOnly"),
      joinedUsers = joinedPlayers,
    )
  }

  companion object {
    fun isVipActive(user: UserProfile?): Boolean {
      val iso = user?.vipExpiryIso ?: return false
      val ms = parseMillis(iso)
      return ms > System.currentTimeMillis()
    }

    fun ownsItem(user: UserProfile?, itemKey: String): Boolean {
      if (user == null || !user.purchasedItems.contains(itemKey)) return false
      val expIso = user.purchasedItemExpiries[itemKey] ?: return true
      val expMs = parseMillis(expIso)
      return expMs == 0L || System.currentTimeMillis() < expMs
    }

    fun getRankTier(monthlyWinnings: Double): RankTier {
      return when {
        monthlyWinnings >= 2000 ->
          RankTier("Heroic", "https://static.wikia.nocookie.net/freefire/images/f/f6/Heroic.png")
        monthlyWinnings >= 1000 ->
          RankTier("Diamond", "https://static.wikia.nocookie.net/freefire/images/6/6d/Diamond_I.png")
        monthlyWinnings >= 500 ->
          RankTier("Platinum", "https://static.wikia.nocookie.net/freefire/images/c/c5/Platinum_I.png")
        monthlyWinnings >= 200 ->
          RankTier("Gold", "https://static.wikia.nocookie.net/freefire/images/e/ea/Gold_I.png")
        monthlyWinnings >= 100 ->
          RankTier("Silver", "https://static.wikia.nocookie.net/freefire/images/1/10/Silver_I.png")
        else ->
          RankTier("Bronze", "https://static.wikia.nocookie.net/freefire/images/b/b2/Bronze_I.png")
      }
    }

    fun parseMillis(value: Any?): Long {
      return when (value) {
        is TimestampValue -> parseIsoMillis(value.isoUtc)
        is Number -> {
          val v = value.toLong()
          if (v in 1L..99_999_999_999L) v * 1000L else v
        }
        is String -> {
          value.toLongOrNull()?.let { num ->
            return if (num in 1L..99_999_999_999L) num * 1000L else num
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
          "yyyy-MM-dd'T'HH:mm:ss" to false,
          "yyyy-MM-dd'T'HH:mm" to false,
          "yyyy-MM-dd HH:mm:ss" to false,
          "yyyy-MM-dd HH:mm" to false,
        )
      for ((pattern, isUtc) in patterns) {
        try {
          val sdf = SimpleDateFormat(pattern, Locale.US)
          if (isUtc) sdf.timeZone = TimeZone.getTimeZone("UTC")
          val parsed = sdf.parse(raw)
          if (parsed != null) return parsed.time
        } catch (_: Exception) {
        }
      }
      return 0L
    }

    fun formatDisplayDate(millis: Long): String {
      if (millis <= 0L) return ""
      val sdf = SimpleDateFormat("MMM d, hh:mm a", Locale.getDefault())
      return sdf.format(Date(millis))
    }

    fun normalizeUtr(raw: String): String = raw.replace("\\s+".toRegex(), "").trim()

    fun isValidUtr(raw: String): Boolean = normalizeUtr(raw).matches(Regex("^\\d{12}$"))
  }
}

private fun anyToIsoString(value: Any?): String =
  when (value) {
    is String -> value
    is TimestampValue -> value.isoUtc
    is Number -> {
      val v = value.toLong()
      val ms = if (v in 1L..99_999_999_999L) v * 1000L else v
      if (ms > 0L) FirestoreRestClient.formatIsoUtc(ms) else ""
    }
    else -> ""
  }

private fun Map<String, Any?>.str(key: String): String = (this[key] as? String) ?: ""

private fun Map<String, Any?>.int(key: String, default: Int = 0): Int =
  (this[key] as? Number)?.toInt() ?: (this[key] as? String)?.toDoubleOrNull()?.toInt() ?: default

private fun Map<String, Any?>.dbl(key: String, default: Double = 0.0): Double =
  (this[key] as? Number)?.toDouble() ?: (this[key] as? String)?.toDoubleOrNull() ?: default

private fun Any?.toDoubleOrZero(): Double =
  (this as? Number)?.toDouble() ?: (this as? String)?.toDoubleOrNull() ?: 0.0

private fun Map<String, Any?>.bool(key: String, default: Boolean = false): Boolean =
  (this[key] as? Boolean) ?: default
