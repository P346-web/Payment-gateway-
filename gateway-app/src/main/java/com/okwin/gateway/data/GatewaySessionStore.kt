package com.okwin.gateway.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.okwin.gateway.model.AuthSession
import com.okwin.gateway.model.GatewayPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.gatewayDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "okwin_gateway_prefs")

class GatewaySessionStore(private val context: Context) {
  private val keyUid = stringPreferencesKey("gw_uid")
  private val keyEmail = stringPreferencesKey("gw_email")
  private val keyIdToken = stringPreferencesKey("gw_id_token")
  private val keyRefreshToken = stringPreferencesKey("gw_refresh_token")
  private val keyExpiresAt = longPreferencesKey("gw_expires_at")

  private val keyAutoVerify = booleanPreferencesKey("gw_auto_verify")
  private val keyAutoFail = booleanPreferencesKey("gw_auto_fail")
  private val keyListenAll = booleanPreferencesKey("gw_listen_all")
  private val keyWebhookUrl = stringPreferencesKey("gw_webhook_url")
  private val keyWebhookSecret = stringPreferencesKey("gw_webhook_secret")
  private val keyFirebaseProjectId = stringPreferencesKey("gw_firebase_project_id")
  private val keyFirebaseApiKey = stringPreferencesKey("gw_firebase_api_key")

  suspend fun saveSession(session: AuthSession) {
    context.gatewayDataStore.edit { prefs ->
      prefs[keyUid] = session.uid
      prefs[keyEmail] = session.email
      prefs[keyIdToken] = session.idToken
      prefs[keyRefreshToken] = session.refreshToken
      prefs[keyExpiresAt] = session.expiresAtMillis
    }
  }

  suspend fun loadSession(): AuthSession? {
    return context.gatewayDataStore.data
      .map { prefs ->
        val uid = prefs[keyUid] ?: return@map null
        val email = prefs[keyEmail] ?: ""
        val idToken = prefs[keyIdToken] ?: return@map null
        val refreshToken = prefs[keyRefreshToken] ?: return@map null
        val expiresAt = prefs[keyExpiresAt] ?: 0L
        AuthSession(uid, email, idToken, refreshToken, expiresAt)
      }
      .first()
  }

  suspend fun clearSession() {
    context.gatewayDataStore.edit { prefs ->
      prefs.remove(keyUid)
      prefs.remove(keyEmail)
      prefs.remove(keyIdToken)
      prefs.remove(keyRefreshToken)
      prefs.remove(keyExpiresAt)
    }
  }

  suspend fun loadFirebaseTarget(): com.okwin.gateway.model.FirebaseTargetConfig {
    return context.gatewayDataStore.data
      .map { prefs ->
        com.okwin.gateway.model.FirebaseTargetConfig(
          projectId = prefs[keyFirebaseProjectId] ?: "",
          apiKey = prefs[keyFirebaseApiKey] ?: "",
        )
      }
      .first()
  }

  suspend fun saveFirebaseTarget(target: com.okwin.gateway.model.FirebaseTargetConfig) {
    context.gatewayDataStore.edit { prefs ->
      val pid = target.projectId.trim()
      val key = target.apiKey.trim()
      if (pid.isBlank() || key.isBlank()) {
        prefs.remove(keyFirebaseProjectId)
        prefs.remove(keyFirebaseApiKey)
      } else {
        prefs[keyFirebaseProjectId] = pid
        prefs[keyFirebaseApiKey] = key
      }
    }
  }

  suspend fun loadPreferences(): GatewayPreferences {
    return context.gatewayDataStore.data
      .map { prefs ->
        GatewayPreferences(
          autoVerifyEnabled = prefs[keyAutoVerify] ?: true,
          autoFailExpired = prefs[keyAutoFail] ?: true,
          listenAllApps = prefs[keyListenAll] ?: false,
          webhookForwardUrl = prefs[keyWebhookUrl] ?: "",
          webhookSecret = prefs[keyWebhookSecret] ?: "",
        )
      }
      .first()
  }

  suspend fun savePreferences(update: GatewayPreferences) {
    context.gatewayDataStore.edit { prefs ->
      prefs[keyAutoVerify] = update.autoVerifyEnabled
      prefs[keyAutoFail] = update.autoFailExpired
      prefs[keyListenAll] = update.listenAllApps
      prefs[keyWebhookUrl] = update.webhookForwardUrl.trim()
      prefs[keyWebhookSecret] = update.webhookSecret.trim()
    }
  }
}
