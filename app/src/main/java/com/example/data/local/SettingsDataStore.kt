package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "pitchiq_settings")

data class UserPreferences(
    val isDarkMode: Boolean = true,
    val language: String = "English",
    val notificationsEnabled: Boolean = true,
    val notifyNewPredictions: Boolean = true,
    val notifyKickoff: Boolean = true,
    val notifySettledSlips: Boolean = true,
    val autoRefreshMinutes: Int = 15,
    val defaultStake: Double = 25.0,
    val currencySymbol: String = "$",
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        val NOTIFY_PREDICTIONS = booleanPreferencesKey("notify_predictions")
        val NOTIFY_KICKOFF = booleanPreferencesKey("notify_kickoff")
        val NOTIFY_SETTLED = booleanPreferencesKey("notify_settled")
        val REFRESH_MINUTES = intPreferencesKey("refresh_minutes")
        val DEFAULT_STAKE = doublePreferencesKey("default_stake")
        val CURRENCY = stringPreferencesKey("currency_symbol")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs ->
            UserPreferences(
                isDarkMode = prefs[Keys.DARK_MODE] ?: true,
                language = prefs[Keys.LANGUAGE] ?: "English",
                notificationsEnabled = prefs[Keys.NOTIFICATIONS] ?: true,
                notifyNewPredictions = prefs[Keys.NOTIFY_PREDICTIONS] ?: true,
                notifyKickoff = prefs[Keys.NOTIFY_KICKOFF] ?: true,
                notifySettledSlips = prefs[Keys.NOTIFY_SETTLED] ?: true,
                autoRefreshMinutes = prefs[Keys.REFRESH_MINUTES] ?: 15,
                defaultStake = prefs[Keys.DEFAULT_STAKE] ?: 25.0,
                currencySymbol = prefs[Keys.CURRENCY] ?: "$",
            )
        }

    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun setLanguage(language: String) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATIONS] = enabled }
    }

    suspend fun setNotifyNewPredictions(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFY_PREDICTIONS] = enabled }
    }

    suspend fun setNotifyKickoff(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFY_KICKOFF] = enabled }
    }

    suspend fun setNotifySettledSlips(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFY_SETTLED] = enabled }
    }

    suspend fun setAutoRefreshMinutes(minutes: Int) {
        context.dataStore.edit { it[Keys.REFRESH_MINUTES] = minutes }
    }

    suspend fun setDefaultStake(stake: Double) {
        context.dataStore.edit { it[Keys.DEFAULT_STAKE] = stake }
    }

    suspend fun setCurrencySymbol(symbol: String) {
        context.dataStore.edit { it[Keys.CURRENCY] = symbol }
    }
}
