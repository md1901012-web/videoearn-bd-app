package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppLanguage
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "videoearn_prefs")

class AppPreferences(private val context: Context) {

    private val keyLanguage = stringPreferencesKey("language")
    private val keyTheme = stringPreferencesKey("theme_mode")
    private val keyDeviceId = stringPreferencesKey("device_install_id")
    private val keyActiveUid = stringPreferencesKey("active_user_id")

    private fun keyProfileSetupDone(uid: String) = booleanPreferencesKey("profile_setup_done_$uid")
    private fun keyAvatarUri(uid: String) = stringPreferencesKey("avatar_uri_$uid")

    val language: Flow<AppLanguage> = context.dataStore.data.map { prefs ->
        val raw = prefs[keyLanguage] ?: AppLanguage.ENGLISH.code
        AppLanguage.entries.firstOrNull { it.code == raw } ?: AppLanguage.ENGLISH
    }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        val raw = prefs[keyTheme] ?: ThemeMode.DARK.key
        ThemeMode.entries.firstOrNull { it.key == raw } ?: ThemeMode.DARK
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[keyLanguage] = language.code }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[keyTheme] = mode.key }
    }

    fun observeProfileSetupComplete(uid: String): Flow<Boolean> =
        context.dataStore.data.map { prefs -> prefs[keyProfileSetupDone(uid)] ?: false }

    suspend fun isProfileSetupComplete(uid: String): Boolean =
        context.dataStore.data.first()[keyProfileSetupDone(uid)] ?: false

    suspend fun setProfileSetupComplete(uid: String, complete: Boolean) {
        context.dataStore.edit { it[keyProfileSetupDone(uid)] = complete }
    }

    fun observeAvatarUri(uid: String): Flow<String> =
        context.dataStore.data.map { prefs -> prefs[keyAvatarUri(uid)].orEmpty() }

    suspend fun getAvatarUri(uid: String): String =
        context.dataStore.data.first()[keyAvatarUri(uid)].orEmpty()

    suspend fun setAvatarUri(uid: String, uri: String) {
        context.dataStore.edit { it[keyAvatarUri(uid)] = uri }
    }

    suspend fun getOrCreateDeviceInstallId(): String {
        val current = context.dataStore.data.first()[keyDeviceId]
        if (!current.isNullOrBlank()) return current
        val created = "VE-" + UUID.randomUUID().toString().replace("-", "").take(12).uppercase()
        context.dataStore.edit { it[keyDeviceId] = created }
        return created
    }

    suspend fun getOrCreateActiveUid(): String {
        val current = context.dataStore.data.first()[keyActiveUid]
        if (!current.isNullOrBlank()) return current
        val created = "usr_" + UUID.randomUUID().toString().replace("-", "").take(10)
        context.dataStore.edit { it[keyActiveUid] = created }
        return created
    }
}
