package com.trackly.app.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.trackly.app.core.model.AppSettings
import com.trackly.app.core.model.ColorConvention
import com.trackly.app.core.model.LockTimeout
import com.trackly.app.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.time.DayOfWeek

class SettingsRepository(private val dataStore: DataStore<Preferences>) {

    val settings: Flow<AppSettings> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it.toSettings() }
        .distinctUntilChanged()

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setColorConvention(convention: ColorConvention) {
        dataStore.edit { it[Keys.COLOR_CONVENTION] = convention.name }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.APP_LOCK] = enabled }
    }

    suspend fun setLockTimeout(timeout: LockTimeout) {
        dataStore.edit { it[Keys.LOCK_TIMEOUT] = timeout.name }
    }

    suspend fun setHideInRecents(enabled: Boolean) {
        dataStore.edit { it[Keys.HIDE_IN_RECENTS] = enabled }
    }

    suspend fun setLastAccountId(id: Long) {
        dataStore.edit { it[Keys.LAST_ACCOUNT_ID] = id }
    }

    suspend fun setFirstDayOfWeek(day: DayOfWeek) {
        dataStore.edit { it[Keys.FIRST_DAY_OF_WEEK] = day.name }
    }

    suspend fun setReadTransferResult(enabled: Boolean) {
        dataStore.edit { it[Keys.READ_TRANSFER_RESULT] = enabled }
    }

    private fun Preferences.toSettings() = AppSettings(
        themeMode = enumOrDefault(this[Keys.THEME_MODE], ThemeMode.SYSTEM),
        dynamicColor = this[Keys.DYNAMIC_COLOR] ?: false,
        colorConvention = enumOrDefault(this[Keys.COLOR_CONVENTION], ColorConvention.RED_INCOME),
        appLockEnabled = this[Keys.APP_LOCK] ?: false,
        lockTimeout = enumOrDefault(this[Keys.LOCK_TIMEOUT], LockTimeout.IMMEDIATE),
        hideInRecents = this[Keys.HIDE_IN_RECENTS] ?: false,
        lastAccountId = this[Keys.LAST_ACCOUNT_ID],
        firstDayOfWeek = enumOrDefault(this[Keys.FIRST_DAY_OF_WEEK], DayOfWeek.MONDAY),
        readTransferResult = this[Keys.READ_TRANSFER_RESULT] ?: true,
    )

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val COLOR_CONVENTION = stringPreferencesKey("color_convention")
        val APP_LOCK = booleanPreferencesKey("app_lock")
        val LOCK_TIMEOUT = stringPreferencesKey("lock_timeout")
        val HIDE_IN_RECENTS = booleanPreferencesKey("hide_in_recents")
        val LAST_ACCOUNT_ID = longPreferencesKey("last_account_id")
        val FIRST_DAY_OF_WEEK = stringPreferencesKey("first_day_of_week")
        val READ_TRANSFER_RESULT = booleanPreferencesKey("read_transfer_result")
    }
}

private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
    name?.let { value -> enumValues<T>().firstOrNull { it.name == value } } ?: default
