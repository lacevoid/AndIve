package com.example.data.local

import com.example.data.model.ActionLogEntity
import com.example.data.model.ModelProfileEntity
import com.example.data.model.ProviderType
import com.example.data.model.SafetySettings
import kotlinx.coroutines.flow.Flow

class DeskDiveRepository(
    private val dao: DeskDiveDao,
    private val safetyPrefs: SafetyPreferencesRepository
) {
    val modelProfiles: Flow<List<ModelProfileEntity>> = dao.observeModelProfiles()
    val actionLogs: Flow<List<ActionLogEntity>> = dao.observeActionLogs()
    val safetySettings: Flow<SafetySettings> = safetyPrefs.safetySettings

    suspend fun ensureSeeded() {
        DeskDiveDatabase.seedDefaultProfiles(dao)
    }

    suspend fun saveProfile(profile: ModelProfileEntity): Long = dao.insertProfile(profile)

    suspend fun updateProfile(profile: ModelProfileEntity) = dao.updateProfile(profile)

    suspend fun deleteProfile(id: Int) = dao.deleteProfileById(id)

    suspend fun activateProfile(id: Int) = dao.activateProfile(id)

    suspend fun logAction(log: ActionLogEntity) = dao.insertActionLog(log)

    suspend fun clearLogs() = dao.clearActionLogs()

    suspend fun updateSafetySettings(transform: (SafetySettings) -> SafetySettings) {
        safetyPrefs.updateSettings(transform)
    }

    suspend fun resetSafetyDefaults() {
        safetyPrefs.resetDefaults()
    }

    fun generateDeskDiveToml(
        profile: ModelProfileEntity?,
        safety: SafetySettings
    ): String {
        val active = profile ?: ModelProfileEntity(
            name = "Gemini 4 Hydrogen",
            providerType = ProviderType.FIREBASE_GEMINI.name,
            endpointUrl = ProviderType.FIREBASE_GEMINI.defaultEndpoint,
            modelName = "gemini-4-hydrogen"
        )
        val keywordsFormatted = safety.sensitiveKeywords.joinToString(", ") { "\"$it\"" }
        return buildString {
            appendLine("# deskdive.toml — DeskDive Android Runtime Config")
            appendLine("[agent]")
            appendLine("provider = \"${active.providerType.lowercase()}\"")
            appendLine("model = \"${active.modelName}\"")
            appendLine("endpoint = \"${active.endpointUrl}\"")
            appendLine("thinking_mode = \"${active.thinkingMode}\"")
            appendLine("max_tokens = ${active.maxTokens}")
            appendLine("fallback_model = \"gemini-3.5-flash-lite\"")
            appendLine()
            appendLine("[safety]")
            appendLine("confirm_gate_all = ${safety.confirmGateAllActions}")
            appendLine("confirm_destructive_only = ${safety.confirmDestructiveOnly}")
            appendLine("physical_takeover_guard = ${safety.physicalTakeoverGuard}")
            appendLine("hud_capture_exclusion = ${safety.hudCaptureExclusion}")
            appendLine("sensitive_keywords = [$keywordsFormatted]")
            appendLine()
            appendLine("[mcp]")
            appendLine("transport = \"android-bridge\"")
            appendLine("remote_endpoint = \"${safety.remoteMcpEndpoint}\"")
            appendLine("expose_tools = [\"screen_capture\", \"pointer_tap\", \"pointer_swipe\", \"keyboard_type\", \"global_action\", \"window_focus_verify\", \"emergency_halt\"]")
        }
    }
}
