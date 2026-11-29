package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppLanguage
import com.example.model.NotificationPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(name = "examnex_session_prefs")

data class StoredSessionState(
    val restToken: String? = null,
    val restEmail: String? = null,
    val isDarkTheme: Boolean = false,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val notifications: NotificationPreferences = NotificationPreferences(),
)

class SessionPreferences(private val context: Context) {

    private object Keys {
        val REST_TOKEN = stringPreferencesKey("auth_token")
        val REST_EMAIL = stringPreferencesKey("auth_email")
        val IS_DARK_THEME = booleanPreferencesKey("is_dark_theme")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val NOTIFY_DAILY_MISSION = booleanPreferencesKey("notify_daily_mission")
        val NOTIFY_REVISION_DUE = booleanPreferencesKey("notify_revision_due")
        val NOTIFY_WEEKLY_TEST = booleanPreferencesKey("notify_weekly_test")
        val NOTIFY_STREAK_PROTECTION = booleanPreferencesKey("notify_streak_protection")
    }

    private val cachedToken = java.util.concurrent.atomic.AtomicReference<String?>(null)

    val stateFlow: Flow<StoredSessionState> = context.sessionDataStore.data.map { prefs ->
        val token = prefs[Keys.REST_TOKEN]
        cachedToken.set(token)
        val langCode = prefs[Keys.APP_LANGUAGE]
        StoredSessionState(
            restToken = token,
            restEmail = prefs[Keys.REST_EMAIL],
            isDarkTheme = prefs[Keys.IS_DARK_THEME] ?: false,
            language = if (langCode == AppLanguage.TAMIL.code) AppLanguage.TAMIL else AppLanguage.ENGLISH,
            notifications = NotificationPreferences(
                dailyMissionReminder = prefs[Keys.NOTIFY_DAILY_MISSION] ?: true,
                revisionDueAlert = prefs[Keys.NOTIFY_REVISION_DUE] ?: true,
                weeklyTestAlert = prefs[Keys.NOTIFY_WEEKLY_TEST] ?: true,
                streakProtection = prefs[Keys.NOTIFY_STREAK_PROTECTION] ?: false,
            ),
        )
    }

    fun getCachedRestToken(): String? = cachedToken.get()

    suspend fun getRestToken(): String? {
        val token = context.sessionDataStore.data.first()[Keys.REST_TOKEN]
        cachedToken.set(token)
        return token
    }

    suspend fun saveRestSession(token: String, email: String) {
        cachedToken.set(token)
        context.sessionDataStore.edit { prefs ->
            prefs[Keys.REST_TOKEN] = token
            prefs[Keys.REST_EMAIL] = email
        }
    }

    suspend fun clearRestSession() {
        cachedToken.set(null)
        context.sessionDataStore.edit { prefs ->
            prefs.remove(Keys.REST_TOKEN)
            prefs.remove(Keys.REST_EMAIL)
        }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.sessionDataStore.edit { prefs ->
            prefs[Keys.IS_DARK_THEME] = enabled
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.sessionDataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE] = language.code
        }
    }

    suspend fun setNotifications(notifications: NotificationPreferences) {
        context.sessionDataStore.edit { prefs ->
            prefs[Keys.NOTIFY_DAILY_MISSION] = notifications.dailyMissionReminder
            prefs[Keys.NOTIFY_REVISION_DUE] = notifications.revisionDueAlert
            prefs[Keys.NOTIFY_WEEKLY_TEST] = notifications.weeklyTestAlert
            prefs[Keys.NOTIFY_STREAK_PROTECTION] = notifications.streakProtection
        }
    }
}
