package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AirdropOffer
import com.example.model.AppSettings
import com.example.model.AppThemePreset
import com.example.model.AuthSession
import com.example.model.BannerItem
import com.example.model.GameCategory
import com.example.model.JoinedPlayer
import com.example.model.LeaderboardEntry
import com.example.model.PaymentGatewayConfig
import com.example.model.PricingConfig
import com.example.model.SocialLinks
import com.example.model.Tournament
import com.example.model.UserProfile
import com.example.model.WalletBalances
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "msz_session_prefs")

data class CachedStartupSnapshot(
  val settings: AppSettings? = null,
  val socials: SocialLinks? = null,
  val user: UserProfile? = null,
  val banners: List<BannerItem> = emptyList(),
  val games: List<GameCategory> = emptyList(),
  val tournaments: List<Tournament> = emptyList(),
  val leaderboard: List<LeaderboardEntry> = emptyList(),
)

data class StoredBootstrapState(
  val session: AuthSession?,
  val cache: CachedStartupSnapshot,
  val lastNotifView: Long,
)

class SessionStore(private val context: Context) {
  private val keyUid = stringPreferencesKey("auth_uid")
  private val keyEmail = stringPreferencesKey("auth_email")
  private val keyIdToken = stringPreferencesKey("auth_id_token")
  private val keyRefreshToken = stringPreferencesKey("auth_refresh_token")
  private val keyExpiresAt = longPreferencesKey("auth_expires_at")
  private val keyLastNotifView = longPreferencesKey("last_notif_view")
  private val keyConfigCache = stringPreferencesKey("cache_config_v1")
  private val keyUserHomeCache = stringPreferencesKey("cache_user_home_v1")

  suspend fun saveSession(session: AuthSession) {
    context.dataStore.edit { prefs ->
      prefs[keyUid] = session.uid
      prefs[keyEmail] = session.email
      prefs[keyIdToken] = session.idToken
      prefs[keyRefreshToken] = session.refreshToken
      prefs[keyExpiresAt] = session.expiresAtMillis
    }
  }

  suspend fun loadBootstrapState(): StoredBootstrapState {
    val prefs = context.dataStore.data.first()
    val uid = prefs[keyUid]
    val idToken = prefs[keyIdToken]
    val refreshToken = prefs[keyRefreshToken]
    val session =
      if (!uid.isNullOrBlank() && !idToken.isNullOrBlank() && !refreshToken.isNullOrBlank()) {
        AuthSession(
          uid = uid,
          email = prefs[keyEmail] ?: "",
          idToken = idToken,
          refreshToken = refreshToken,
          expiresAtMillis = prefs[keyExpiresAt] ?: 0L,
        )
      } else {
        null
      }

    val (settings, socials) = decodeConfigCache(prefs[keyConfigCache])
    val userCache =
      if (session != null) decodeUserHomeCache(prefs[keyUserHomeCache], expectedUid = session.uid)
      else CachedStartupSnapshot()

    return StoredBootstrapState(
      session = session,
      cache =
        userCache.copy(
          settings = settings,
          socials = socials,
        ),
      lastNotifView = prefs[keyLastNotifView] ?: 0L,
    )
  }

  suspend fun loadSession(): AuthSession? = loadBootstrapState().session

  suspend fun clearSession() {
    context.dataStore.edit { prefs ->
      prefs.remove(keyUid)
      prefs.remove(keyEmail)
      prefs.remove(keyIdToken)
      prefs.remove(keyRefreshToken)
      prefs.remove(keyExpiresAt)
      prefs.remove(keyUserHomeCache)
    }
  }

  suspend fun saveConfigCache(settings: AppSettings, socials: SocialLinks) {
    val json =
      runCatching {
        encodeConfigCache(settings, socials).toString()
      }.getOrNull() ?: return
    context.dataStore.edit { prefs -> prefs[keyConfigCache] = json }
  }

  suspend fun saveUserCache(user: UserProfile) {
    updateUserHomeCache(user = user)
  }

  suspend fun saveHomeCache(
    uid: String,
    banners: List<BannerItem>,
    games: List<GameCategory>,
    tournaments: List<Tournament>,
  ) {
    updateUserHomeCache(uidOverride = uid, banners = banners, games = games, tournaments = tournaments)
  }

  suspend fun saveLeaderboardCache(uid: String, leaderboard: List<LeaderboardEntry>) {
    updateUserHomeCache(uidOverride = uid, leaderboard = leaderboard)
  }

  private suspend fun updateUserHomeCache(
    uidOverride: String? = null,
    user: UserProfile? = null,
    banners: List<BannerItem>? = null,
    games: List<GameCategory>? = null,
    tournaments: List<Tournament>? = null,
    leaderboard: List<LeaderboardEntry>? = null,
  ) {
    context.dataStore.edit { prefs ->
      val targetUid = user?.uid ?: uidOverride ?: prefs[keyUid] ?: return@edit
      val current = decodeUserHomeCache(prefs[keyUserHomeCache], expectedUid = targetUid)
      val nextUser = user ?: current.user
      val nextBanners = banners ?: current.banners
      val nextGames = games ?: current.games
      val nextTournaments = tournaments ?: current.tournaments
      val nextLeaderboard = leaderboard ?: current.leaderboard
      val encoded =
        runCatching {
          encodeUserHomeCache(
            uid = targetUid,
            user = nextUser,
            banners = nextBanners,
            games = nextGames,
            tournaments = nextTournaments,
            leaderboard = nextLeaderboard,
          ).toString()
        }.getOrNull()
      if (encoded != null) {
        prefs[keyUserHomeCache] = encoded
      }
    }
  }

  suspend fun getLastNotifView(): Long {
    return context.dataStore.data.first()[keyLastNotifView] ?: 0L
  }

  suspend fun setLastNotifView(timestampMillis: Long) {
    context.dataStore.edit { it[keyLastNotifView] = timestampMillis }
  }

  private fun encodeConfigCache(settings: AppSettings, socials: SocialLinks): JSONObject {
    return JSONObject().apply {
      put(
        "settings",
        JSONObject().apply {
          put("appName", settings.appName)
          put("logoUrl", settings.logoUrl)
          put("whatsapp", settings.whatsapp)
          put("upiId", settings.upiId)
          put("minDeposit", settings.minDeposit)
          put("signupBonus", settings.signupBonus)
          put("latestVersion", settings.latestVersion)
          put("updateLink", settings.updateLink)
          put("privacyPolicy", settings.privacyPolicy)
          put("fairPlayPolicy", settings.fairPlayPolicy)
          put("widMin", settings.widMin)
          put("widMax", settings.widMax)
          put("referralBonus", settings.referralBonus)
          put("themePreset", settings.themePreset.name)
          put(
            "pricing",
            JSONObject().apply {
              put("vipWeekly", settings.pricing.vipWeekly)
              put("vipMonthly", settings.pricing.vipMonthly)
              put("itemCrown", settings.pricing.itemCrown)
              put("itemTick", settings.pricing.itemTick)
              put("itemAvatar", settings.pricing.itemAvatar)
            },
          )
          put(
            "paymentGateway",
            JSONObject().apply {
              put("enabled", settings.paymentGateway.enabled)
              put("gatewayUrl", settings.paymentGateway.gatewayUrl)
              put("provider", settings.paymentGateway.provider)
              put("timeoutSeconds", settings.paymentGateway.timeoutSeconds)
              put("allowManualUtrFallback", settings.paymentGateway.allowManualUtrFallback)
            },
          )
        },
      )
      put(
        "socials",
        JSONObject().apply {
          put("whatsapp", socials.whatsapp)
          put("instagram", socials.instagram)
          put("discord", socials.discord)
          put("telegram", socials.telegram)
          put("youtube", socials.youtube)
        },
      )
    }
  }

  private fun decodeConfigCache(raw: String?): Pair<AppSettings?, SocialLinks?> {
    if (raw.isNullOrBlank()) return null to null
    return runCatching {
      val root = JSONObject(raw)
      val sObj = root.optJSONObject("settings")
      val settings =
        sObj?.let { s ->
          val pObj = s.optJSONObject("pricing")
          val gObj = s.optJSONObject("paymentGateway")
          val preset =
            runCatching { AppThemePreset.valueOf(s.optString("themePreset", "ORANGE")) }
              .getOrDefault(AppThemePreset.ORANGE)
          AppSettings(
            appName = s.optString("appName", "Okwin eSports"),
            logoUrl = s.optString("logoUrl", "https://i.ibb.co/PGcLFL1n/1000266360.png"),
            whatsapp = s.optString("whatsapp", ""),
            upiId = s.optString("upiId", ""),
            minDeposit = s.optInt("minDeposit", 10),
            signupBonus = s.optInt("signupBonus", 0),
            latestVersion = s.optInt("latestVersion", 1),
            updateLink = s.optString("updateLink", ""),
            privacyPolicy = s.optString("privacyPolicy", ""),
            fairPlayPolicy = s.optString("fairPlayPolicy", ""),
            widMin = s.optInt("widMin", 50),
            widMax = s.optInt("widMax", 5000),
            referralBonus = s.optInt("referralBonus", 0),
            pricing =
              PricingConfig(
                vipWeekly = pObj?.optInt("vipWeekly", 49) ?: 49,
                vipMonthly = pObj?.optInt("vipMonthly", 149) ?: 149,
                itemCrown = pObj?.optInt("itemCrown", 20) ?: 20,
                itemTick = pObj?.optInt("itemTick", 20) ?: 20,
                itemAvatar = pObj?.optInt("itemAvatar", 15) ?: 15,
              ),
            themePreset = preset,
            paymentGateway =
              PaymentGatewayConfig(
                enabled = gObj?.optBoolean("enabled", true) ?: true,
                gatewayUrl = gObj?.optString("gatewayUrl", "") ?: "",
                provider = gObj?.optString("provider", "Okwin Own Gateway") ?: "Okwin Own Gateway",
                timeoutSeconds = gObj?.optInt("timeoutSeconds", 300) ?: 300,
                allowManualUtrFallback = gObj?.optBoolean("allowManualUtrFallback", true) ?: true,
              ),
          )
        }
      val socObj = root.optJSONObject("socials")
      val socials =
        socObj?.let { soc ->
          SocialLinks(
            whatsapp = soc.optString("whatsapp", ""),
            instagram = soc.optString("instagram", ""),
            discord = soc.optString("discord", ""),
            telegram = soc.optString("telegram", ""),
            youtube = soc.optString("youtube", ""),
          )
        }
      settings to socials
    }.getOrDefault(null to null)
  }

  private fun encodeUserHomeCache(
    uid: String,
    user: UserProfile?,
    banners: List<BannerItem>,
    games: List<GameCategory>,
    tournaments: List<Tournament>,
    leaderboard: List<LeaderboardEntry>,
  ): JSONObject {
    return JSONObject().apply {
      put("uid", uid)
      if (user != null) {
        put(
          "user",
          JSONObject().apply {
            put("uid", user.uid)
            put("ffName", user.ffName)
            put("email", user.email)
            put(
              "wallets",
              JSONObject().apply {
                put("winning", user.wallets.winning)
                put("deposit", user.wallets.deposit)
                put("bonus", user.wallets.bonus)
              },
            )
            put("purchasedItems", JSONArray(user.purchasedItems))
            put(
              "purchasedItemExpiries",
              JSONObject().apply {
                user.purchasedItemExpiries.forEach { (k, v) -> put(k, v) }
              },
            )
            if (user.vipExpiryIso != null) put("vipExpiryIso", user.vipExpiryIso)
            put("status", user.status)
            put("myReferralCode", user.myReferralCode)
            put("avatar", user.avatar)
            put("notifOn", user.notifOn)
            put("lastRankMonth", user.lastRankMonth)
            put("currentMonthWinnings", user.currentMonthWinnings)
            put("claimedLevels", JSONArray(user.claimedLevels))
            if (user.activeAirdrop != null) {
              put(
                "activeAirdrop",
                JSONObject().apply {
                  put("type", user.activeAirdrop.type)
                  put("title", user.activeAirdrop.title)
                  put("desc", user.activeAirdrop.desc)
                  put("price", user.activeAirdrop.price)
                  put("requirePay", user.activeAirdrop.requirePay)
                  put("expiresAtIso", user.activeAirdrop.expiresAtIso)
                },
              )
            }
            if (user.lastAirdropClaimedIso != null) {
              put("lastAirdropClaimedIso", user.lastAirdropClaimedIso)
            }
          },
        )
      }
      put(
        "banners",
        JSONArray().apply {
          banners.forEach { b ->
            put(
              JSONObject().apply {
                put("id", b.id)
                put("url", b.url)
                put("link", b.link)
              },
            )
          }
        },
      )
      put(
        "games",
        JSONArray().apply {
          games.forEach { g ->
            put(
              JSONObject().apply {
                put("id", g.id)
                put("name", g.name)
                put("url", g.url)
              },
            )
          }
        },
      )
      put(
        "tournaments",
        JSONArray().apply {
          tournaments.forEach { t ->
            put(
              JSONObject().apply {
                put("id", t.id)
                put("name", t.name)
                if (t.serial != null) put("serial", t.serial)
                put("category", t.category)
                put("type", t.type)
                put("map", t.map)
                put("timeRaw", t.timeRaw)
                put("fee", t.fee)
                put("pool", t.pool)
                put("perKill", t.perKill)
                put("max", t.max)
                put("status", t.status)
                put("banner", t.banner)
                put("rules", t.rules)
                put("publishRoom", t.publishRoom)
                put("roomId", t.roomId)
                put("roomPass", t.roomPass)
                put("isVipOnly", t.isVipOnly)
                put(
                  "joinedUsers",
                  JSONArray().apply {
                    t.joinedUsers.forEach { p ->
                      put(
                        JSONObject().apply {
                          put("userDocId", p.userDocId)
                          put("ffName", p.ffName)
                          put("ffUid", p.ffUid)
                          put("slot", p.slot)
                          put("avatar", p.avatar)
                          put("joinedAtIso", p.joinedAtIso)
                          put("vip", p.vip)
                          put("crown", p.crown)
                          put("tick", p.tick)
                          put("level", p.level)
                          put("rank", p.rank)
                        },
                      )
                    }
                  },
                )
              },
            )
          }
        },
      )
      put(
        "leaderboard",
        JSONArray().apply {
          leaderboard.forEach { e ->
            put(
              JSONObject().apply {
                put("rankPosition", e.rankPosition)
                put("uid", e.uid)
                put("ffName", e.ffName)
                put("avatar", e.avatar)
                put("winnings", e.winnings)
                put("currentMonthWinnings", e.currentMonthWinnings)
                put("isVip", e.isVip)
                put("hasCrown", e.hasCrown)
                put("hasTick", e.hasTick)
                put("level", e.level)
              },
            )
          }
        },
      )
    }
  }

  private fun decodeUserHomeCache(raw: String?, expectedUid: String): CachedStartupSnapshot {
    if (raw.isNullOrBlank()) return CachedStartupSnapshot()
    return runCatching {
      val root = JSONObject(raw)
      if (root.optString("uid") != expectedUid) return CachedStartupSnapshot()

      val user =
        root.optJSONObject("user")?.let { u ->
          val w = u.optJSONObject("wallets")
          val purchasedArr = u.optJSONArray("purchasedItems")
          val purchased =
            buildList {
              if (purchasedArr != null) {
                for (i in 0 until purchasedArr.length()) {
                  val item = purchasedArr.optString(i)
                  if (item.isNotBlank()) add(item)
                }
              }
            }
          val expiriesObj = u.optJSONObject("purchasedItemExpiries")
          val expiries =
            buildMap {
              if (expiriesObj != null) {
                val keys = expiriesObj.keys()
                while (keys.hasNext()) {
                  val k = keys.next()
                  val v = expiriesObj.optString(k)
                  if (v.isNotBlank()) put(k, v)
                }
              }
            }
          val levelsArr = u.optJSONArray("claimedLevels")
          val claimedLevels =
            buildList {
              if (levelsArr != null) {
                for (i in 0 until levelsArr.length()) {
                  add(levelsArr.optInt(i))
                }
              }
            }
          val adObj = u.optJSONObject("activeAirdrop")
          val activeAirdrop =
            adObj?.let { a ->
              AirdropOffer(
                type = a.optString("type", ""),
                title = a.optString("title", ""),
                desc = a.optString("desc", ""),
                price = a.optInt("price", 0),
                requirePay = a.optBoolean("requirePay", false),
                expiresAtIso = a.optString("expiresAtIso", ""),
              )
            }
          UserProfile(
            uid = u.optString("uid", expectedUid),
            ffName = u.optString("ffName", ""),
            email = u.optString("email", ""),
            wallets =
              WalletBalances(
                winning = w?.optDouble("winning", 0.0) ?: 0.0,
                deposit = w?.optDouble("deposit", 0.0) ?: 0.0,
                bonus = w?.optDouble("bonus", 0.0) ?: 0.0,
              ),
            purchasedItems = purchased,
            purchasedItemExpiries = expiries,
            vipExpiryIso = u.optString("vipExpiryIso", "").takeIf { it.isNotBlank() },
            status = u.optString("status", "Active"),
            myReferralCode = u.optString("myReferralCode", ""),
            avatar = u.optString("avatar", "👦"),
            notifOn = u.optBoolean("notifOn", true),
            lastRankMonth = u.optInt("lastRankMonth", 0),
            currentMonthWinnings = u.optDouble("currentMonthWinnings", 0.0),
            claimedLevels = claimedLevels,
            activeAirdrop = activeAirdrop,
            lastAirdropClaimedIso = u.optString("lastAirdropClaimedIso", "").takeIf { it.isNotBlank() },
          )
        }

      val bannersArr = root.optJSONArray("banners")
      val banners =
        buildList {
          if (bannersArr != null) {
            for (i in 0 until bannersArr.length()) {
              val b = bannersArr.getJSONObject(i)
              add(
                BannerItem(
                  id = b.optString("id", ""),
                  url = b.optString("url", ""),
                  link = b.optString("link", ""),
                ),
              )
            }
          }
        }

      val gamesArr = root.optJSONArray("games")
      val games =
        buildList {
          if (gamesArr != null) {
            for (i in 0 until gamesArr.length()) {
              val g = gamesArr.getJSONObject(i)
              add(
                GameCategory(
                  id = g.optString("id", ""),
                  name = g.optString("name", ""),
                  url = g.optString("url", ""),
                ),
              )
            }
          }
        }

      val tourArr = root.optJSONArray("tournaments")
      val tournaments =
        buildList {
          if (tourArr != null) {
            for (i in 0 until tourArr.length()) {
              val t = tourArr.getJSONObject(i)
              val joinedArr = t.optJSONArray("joinedUsers")
              val joined =
                buildList {
                  if (joinedArr != null) {
                    for (j in 0 until joinedArr.length()) {
                      val p = joinedArr.getJSONObject(j)
                      add(
                        JoinedPlayer(
                          userDocId = p.optString("userDocId", ""),
                          ffName = p.optString("ffName", ""),
                          ffUid = p.optString("ffUid", ""),
                          slot = p.optInt("slot", 0),
                          avatar = p.optString("avatar", "👦"),
                          joinedAtIso = p.optString("joinedAtIso", ""),
                          vip = p.optBoolean("vip", false),
                          crown = p.optBoolean("crown", false),
                          tick = p.optBoolean("tick", false),
                          level = p.optInt("level", 1),
                          rank = p.optString("rank", "Bronze"),
                        ),
                      )
                    }
                  }
                }
              add(
                Tournament(
                  id = t.optString("id", ""),
                  name = t.optString("name", ""),
                  serial = t.optString("serial", "").takeIf { it.isNotBlank() },
                  category = t.optString("category", ""),
                  type = t.optString("type", ""),
                  map = t.optString("map", ""),
                  timeRaw = t.optString("timeRaw", ""),
                  fee = t.optInt("fee", 0),
                  pool = t.optInt("pool", 0),
                  perKill = t.optInt("perKill", 0),
                  max = t.optInt("max", 0),
                  status = t.optString("status", "Upcoming"),
                  banner = t.optString("banner", ""),
                  rules = t.optString("rules", ""),
                  publishRoom = t.optBoolean("publishRoom", false),
                  roomId = t.optString("roomId", ""),
                  roomPass = t.optString("roomPass", ""),
                  isVipOnly = t.optBoolean("isVipOnly", false),
                  joinedUsers = joined,
                ),
              )
            }
          }
        }

      val lbArr = root.optJSONArray("leaderboard")
      val leaderboard =
        buildList {
          if (lbArr != null) {
            for (i in 0 until lbArr.length()) {
              val e = lbArr.getJSONObject(i)
              add(
                LeaderboardEntry(
                  rankPosition = e.optInt("rankPosition", i + 1),
                  uid = e.optString("uid", ""),
                  ffName = e.optString("ffName", ""),
                  avatar = e.optString("avatar", "👦"),
                  winnings = e.optDouble("winnings", 0.0),
                  currentMonthWinnings = e.optDouble("currentMonthWinnings", 0.0),
                  isVip = e.optBoolean("isVip", false),
                  hasCrown = e.optBoolean("hasCrown", false),
                  hasTick = e.optBoolean("hasTick", false),
                  level = e.optInt("level", 1),
                ),
              )
            }
          }
        }

      CachedStartupSnapshot(
        user = user,
        banners = banners,
        games = games,
        tournaments = tournaments,
        leaderboard = leaderboard,
      )
    }.getOrDefault(CachedStartupSnapshot())
  }
}
