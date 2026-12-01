package com.example.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.i18n.AppLang
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "page_sathi_prefs")

class AppPreferences(private val context: Context) {
    private val keyLang = stringPreferencesKey("ui_lang")
    private val keySessionToken = stringPreferencesKey("session_token")
    private val keyDarkMode = booleanPreferencesKey("dark_mode")

    val languageFlow: Flow<AppLang> = context.dataStore.data.map { prefs ->
        AppLang.fromCode(prefs[keyLang])
    }

    val sessionTokenFlow: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[keySessionToken]
    }

    val darkModeFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[keyDarkMode] ?: false
    }

    suspend fun setLanguage(lang: AppLang) {
        context.dataStore.edit { it[keyLang] = lang.code }
    }

    suspend fun setSessionToken(token: String?) {
        context.dataStore.edit {
            if (token.isNullOrBlank()) it.remove(keySessionToken)
            else it[keySessionToken] = token
        }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { it[keyDarkMode] = enabled }
    }
}
