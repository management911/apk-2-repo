package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "repo2apk_settings")

data class UserSettings(
    val languageCode: String = "ar",
    val githubToken: String = "",
    val githubUsername: String = "",
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val GITHUB_TOKEN = stringPreferencesKey("github_token")
        val GITHUB_USERNAME = stringPreferencesKey("github_username")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            languageCode = prefs[Keys.LANGUAGE_CODE] ?: "ar",
            githubToken = prefs[Keys.GITHUB_TOKEN] ?: "",
            githubUsername = prefs[Keys.GITHUB_USERNAME] ?: "",
        )
    }

    suspend fun setLanguage(languageCode: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LANGUAGE_CODE] = languageCode
        }
    }

    suspend fun saveGitHubAuth(token: String, username: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.GITHUB_TOKEN] = token.trim()
            prefs[Keys.GITHUB_USERNAME] = username.trim()
        }
    }

    suspend fun clearGitHubAuth() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.GITHUB_TOKEN)
            prefs.remove(Keys.GITHUB_USERNAME)
        }
    }
}
