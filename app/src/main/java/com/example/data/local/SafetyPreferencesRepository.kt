package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.SafetySettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.safetyDataStore: DataStore<Preferences> by preferencesDataStore(name = "deskdive_safety")

class SafetyPreferencesRepository(private val context: Context) {

    private object Keys {
        val CONFIRM_ALL = booleanPreferencesKey("confirm_gate_all_actions")
        val CONFIRM_DESTRUCTIVE = booleanPreferencesKey("confirm_destructive_only")
        val SENSITIVE_KEYWORDS = stringPreferencesKey("sensitive_keywords")
        val TAKEOVER_GUARD = booleanPreferencesKey("physical_takeover_guard")
        val HUD_EXCLUSION = booleanPreferencesKey("hud_capture_exclusion")
        val REMOTE_MCP_ENDPOINT = stringPreferencesKey("remote_mcp_endpoint")
        val DARK_THEME = booleanPreferencesKey("dark_theme_preferred")
    }

    val safetySettings: Flow<SafetySettings> = context.safetyDataStore.data.map { prefs ->
        val rawKeywords = prefs[Keys.SENSITIVE_KEYWORDS]
        val keywords = if (rawKeywords.isNullOrBlank()) {
            SafetySettings().sensitiveKeywords
        } else {
            rawKeywords.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        }
        SafetySettings(
            confirmGateAllActions = prefs[Keys.CONFIRM_ALL] ?: false,
            confirmDestructiveOnly = prefs[Keys.CONFIRM_DESTRUCTIVE] ?: true,
            sensitiveKeywords = keywords,
            physicalTakeoverGuard = prefs[Keys.TAKEOVER_GUARD] ?: true,
            hudCaptureExclusion = prefs[Keys.HUD_EXCLUSION] ?: true,
            remoteMcpEndpoint = prefs[Keys.REMOTE_MCP_ENDPOINT] ?: "http://10.0.2.2:8787/mcp",
            darkThemePreferred = prefs[Keys.DARK_THEME] ?: true
        )
    }

    suspend fun updateSettings(transform: (SafetySettings) -> SafetySettings) {
        context.safetyDataStore.edit { prefs ->
            val current = SafetySettings(
                confirmGateAllActions = prefs[Keys.CONFIRM_ALL] ?: false,
                confirmDestructiveOnly = prefs[Keys.CONFIRM_DESTRUCTIVE] ?: true,
                sensitiveKeywords = prefs[Keys.SENSITIVE_KEYWORDS]
                    ?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
                    ?: SafetySettings().sensitiveKeywords,
                physicalTakeoverGuard = prefs[Keys.TAKEOVER_GUARD] ?: true,
                hudCaptureExclusion = prefs[Keys.HUD_EXCLUSION] ?: true,
                remoteMcpEndpoint = prefs[Keys.REMOTE_MCP_ENDPOINT] ?: "http://10.0.2.2:8787/mcp",
                darkThemePreferred = prefs[Keys.DARK_THEME] ?: true
            )
            val updated = transform(current)
            prefs[Keys.CONFIRM_ALL] = updated.confirmGateAllActions
            prefs[Keys.CONFIRM_DESTRUCTIVE] = updated.confirmDestructiveOnly
            prefs[Keys.SENSITIVE_KEYWORDS] = updated.sensitiveKeywords.joinToString(",")
            prefs[Keys.TAKEOVER_GUARD] = updated.physicalTakeoverGuard
            prefs[Keys.HUD_EXCLUSION] = updated.hudCaptureExclusion
            prefs[Keys.REMOTE_MCP_ENDPOINT] = updated.remoteMcpEndpoint
            prefs[Keys.DARK_THEME] = updated.darkThemePreferred
        }
    }

    suspend fun resetDefaults() {
        context.safetyDataStore.edit { it.clear() }
    }
}
