package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AuthSession
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "msz_session_prefs")

class SessionStore(private val context: Context) {
  private val keyUid = stringPreferencesKey("auth_uid")
  private val keyEmail = stringPreferencesKey("auth_email")
  private val keyIdToken = stringPreferencesKey("auth_id_token")
  private val keyRefreshToken = stringPreferencesKey("auth_refresh_token")
  private val keyExpiresAt = longPreferencesKey("auth_expires_at")
  private val keyLastNotifView = longPreferencesKey("last_notif_view")

  suspend fun saveSession(session: AuthSession) {
    context.dataStore.edit { prefs ->
      prefs[keyUid] = session.uid
      prefs[keyEmail] = session.email
      prefs[keyIdToken] = session.idToken
      prefs[keyRefreshToken] = session.refreshToken
      prefs[keyExpiresAt] = session.expiresAtMillis
    }
  }

  suspend fun loadSession(): AuthSession? {
    return context.dataStore.data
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
    context.dataStore.edit { prefs ->
      prefs.remove(keyUid)
      prefs.remove(keyEmail)
      prefs.remove(keyIdToken)
      prefs.remove(keyRefreshToken)
      prefs.remove(keyExpiresAt)
    }
  }

  suspend fun getLastNotifView(): Long {
    return context.dataStore.data.map { it[keyLastNotifView] ?: 0L }.first()
  }

  suspend fun setLastNotifView(timestampMillis: Long) {
    context.dataStore.edit { it[keyLastNotifView] = timestampMillis }
  }
}
