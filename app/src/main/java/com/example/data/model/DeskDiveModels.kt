package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ProviderType(val displayName: String, val defaultEndpoint: String, val defaultModel: String) {
    FIREBASE_GEMINI("Firebase AI Logic (Gemini)", "firebase://ai-logic", "gemini-4-hydrogen"),
    DEEPSEEK("DeepSeek (OpenAI-Compat)", "https://api.deepseek.com/v1/chat/completions", "deepseek-chat"),
    OLLAMA("Ollama (Local / LAN)", "http://10.0.2.2:11434/v1/chat/completions", "qwen2.5-vl:7b"),
    OPENAI_COMPATIBLE("OpenAI-Compatible", "https://api.openai.com/v1/chat/completions", "gpt-4o-mini")
}

enum class ThinkingMode(val tomlValue: String, val label: String) {
    FAST("fast", "Fast"),
    LOW("low", "Low Thinking"),
    MEDIUM("medium", "Medium Thinking")
}

@Entity(tableName = "model_profiles")
data class ModelProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val providerType: String,
    val endpointUrl: String,
    val modelName: String,
    val apiKey: String = "",
    val thinkingMode: String = ThinkingMode.LOW.tomlValue,
    val maxTokens: Int = 4096,
    val isActive: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "action_logs")
data class ActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val prompt: String,
    val actionType: String,
    val targetDescription: String,
    val xNorm: Int,
    val yNorm: Int,
    val endXNorm: Int,
    val endYNorm: Int,
    val textInput: String = "",
    val riskLevel: String,
    val gateDecision: String,
    val captureMs: Long,
    val inferenceMs: Long,
    val executionMs: Long,
    val modelUsed: String,
    val rawJson: String = ""
)

enum class ActionType(val wireName: String) {
    TAP("TAP"),
    DOUBLE_TAP("DOUBLE_TAP"),
    LONG_PRESS("LONG_PRESS"),
    SWIPE("SWIPE"),
    TYPE("TYPE"),
    BACK("BACK"),
    HOME("HOME"),
    WAIT("WAIT"),
    DONE("DONE");

    companion object {
        fun fromString(value: String): ActionType =
            entries.firstOrNull { it.wireName.equals(value.trim(), ignoreCase = true) } ?: TAP
    }
}

data class PlannedAction(
    val actionType: ActionType,
    val xNorm: Int,
    val yNorm: Int,
    val endXNorm: Int,
    val endYNorm: Int,
    val textInput: String,
    val targetLabel: String,
    val reasoning: String,
    val isHighRisk: Boolean,
    val riskReason: String,
    val modelUsed: String,
    val inferenceMs: Long,
    val rawJson: String
)

enum class AgentStatus(val label: String) {
    IDLE("IDLE"),
    CAPTURING("CAPTURING"),
    PLANNING("PLANNING"),
    AWAITING_CONFIRM("CONFIRM GATE"),
    EXECUTING("EXECUTING"),
    HALTED("HALTED"),
    COMPLETED("COMPLETED"),
    ERROR("ERROR")
}

data class SafetySettings(
    val confirmGateAllActions: Boolean = false,
    val confirmDestructiveOnly: Boolean = true,
    val sensitiveKeywords: List<String> = listOf("delete", "pay", "transfer", "send", "uninstall", "reset", "remove", "confirm"),
    val physicalTakeoverGuard: Boolean = true,
    val hudCaptureExclusion: Boolean = true,
    val remoteMcpEndpoint: String = "http://10.0.2.2:8787/mcp",
    val darkThemePreferred: Boolean = true
)

data class McpToolSpec(
    val name: String,
    val description: String,
    val riskClass: String,
    val defaultParamsJson: String
)

data class McpInvocationResult(
    val toolName: String,
    val requestJson: String,
    val responseJson: String,
    val latencyMs: Long,
    val isSuccess: Boolean
)
