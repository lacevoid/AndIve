package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessibility.DeskDiveAccessibilityService
import com.example.data.ai.DeskDiveAgentEngine
import com.example.data.ai.McpProbeResult
import com.example.data.ai.PingResult
import com.example.data.local.DeskDiveDatabase
import com.example.data.local.DeskDiveRepository
import com.example.data.local.SafetyPreferencesRepository
import com.example.data.model.ActionLogEntity
import com.example.data.model.ActionType
import com.example.data.model.AgentStatus
import com.example.data.model.McpInvocationResult
import com.example.data.model.McpToolSpec
import com.example.data.model.ModelProfileEntity
import com.example.data.model.PlannedAction
import com.example.data.model.ProviderType
import com.example.data.model.SafetySettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val TAG = "DeskDiveViewModel"

enum class TargetSource(val label: String) {
    SANDBOX("Interactive Sandbox"),
    GALLERY("Screenshot"),
    CAMERA("Camera Frame")
}

data class SandboxState(
    val wifiEnabled: Boolean = true,
    val syncEnabled: Boolean = false,
    val searchQuery: String = "",
    val diagnosticsExpanded: Boolean = false,
    val transferCount: Int = 0,
    val workspaceResetCount: Int = 0,
    val lastSandboxEvent: String = "Sandbox ready. Tap Run Agent or pick a quick command."
)

data class AgentUiState(
    val status: AgentStatus = AgentStatus.IDLE,
    val promptText: String = "Toggle Wi-Fi off",
    val targetSource: TargetSource = TargetSource.SANDBOX,
    val importedBitmap: Bitmap? = null,
    val captureMs: Long = 0L,
    val inferenceMs: Long = 0L,
    val haltMs: Long = 0L,
    val lastAction: PlannedAction? = null,
    val pendingConfirmAction: PlannedAction? = null,
    val errorMessage: String? = null,
    val statusNote: String = "Ready — Firebase AI Logic (gemini-4-hydrogen) armed",
    val executeViaAccessibility: Boolean = false,
    val sandbox: SandboxState = SandboxState()
)

data class McpUiState(
    val tools: List<McpToolSpec> = defaultMcpTools(),
    val selectedTool: McpToolSpec = defaultMcpTools().first(),
    val paramsEditor: String = defaultMcpTools().first().defaultParamsJson,
    val lastInvocation: McpInvocationResult? = null,
    val remoteProbeResult: McpProbeResult? = null,
    val isProbingRemote: Boolean = false
)

private fun defaultMcpTools(): List<McpToolSpec> = listOf(
    McpToolSpec(
        name = "screen_capture",
        description = "Captures a clean frame (HUD excluded) and reports capture latency in ms.",
        riskClass = "safe",
        defaultParamsJson = """{"exclude_hud": true, "max_width": 1080}"""
    ),
    McpToolSpec(
        name = "pointer_tap",
        description = "Dispatches a normalized (0..1000) tap at (x, y) via Sandbox or Accessibility Bridge.",
        riskClass = "confirm_gated",
        defaultParamsJson = """{"x": 820, "y": 240, "label": "Wi-Fi Toggle"}"""
    ),
    McpToolSpec(
        name = "pointer_swipe",
        description = "Executes a normalized swipe gesture from (x, y) to (end_x, end_y).",
        riskClass = "safe",
        defaultParamsJson = """{"x": 500, "y": 780, "end_x": 500, "end_y": 240}"""
    ),
    McpToolSpec(
        name = "keyboard_type",
        description = "Types text into the focused input field.",
        riskClass = "safe",
        defaultParamsJson = """{"text": "deskdive.toml"}"""
    ),
    McpToolSpec(
        name = "global_action",
        description = "Triggers Android global navigation (BACK, HOME, RECENTS).",
        riskClass = "safe",
        defaultParamsJson = """{"action": "BACK"}"""
    ),
    McpToolSpec(
        name = "window_focus_verify",
        description = "Reads the active Accessibility window package and connection state.",
        riskClass = "safe",
        defaultParamsJson = """{}"""
    ),
    McpToolSpec(
        name = "emergency_halt",
        description = "Immediately cancels active loops and locks gesture dispatch.",
        riskClass = "safe",
        defaultParamsJson = """{"reason": "mcp_operator_halt"}"""
    )
)

class DeskDiveViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: DeskDiveRepository
    private val agentEngine = DeskDiveAgentEngine()

    val modelProfiles: StateFlow<List<ModelProfileEntity>>
    val actionLogs: StateFlow<List<ActionLogEntity>>
    val safetySettings: StateFlow<SafetySettings>

    val accessibilityConnected: StateFlow<Boolean> = DeskDiveAccessibilityService.isConnected
    val activePackage: StateFlow<String> = DeskDiveAccessibilityService.activePackage

    private val _agentState = MutableStateFlow(AgentUiState())
    val agentState: StateFlow<AgentUiState> = _agentState.asStateFlow()

    private val _mcpState = MutableStateFlow(McpUiState())
    val mcpState: StateFlow<McpUiState> = _mcpState.asStateFlow()

    private val _pingState = MutableStateFlow<PingResult?>(null)
    val pingState: StateFlow<PingResult?> = _pingState.asStateFlow()

    private val _isPinging = MutableStateFlow(false)
    val isPinging: StateFlow<Boolean> = _isPinging.asStateFlow()

    private var activeAgentJob: Job? = null
    private var lastCaptureMs: Long = 0L
    private var lastPromptGoal: String = ""

    init {
        val db = DeskDiveDatabase.getInstance(application)
        val safetyRepo = SafetyPreferencesRepository(application)
        repository = DeskDiveRepository(db.deskDiveDao(), safetyRepo)

        modelProfiles = repository.modelProfiles.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )
        actionLogs = repository.actionLogs.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )
        safetySettings = repository.safetySettings.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SafetySettings()
        )

        viewModelScope.launch {
            repository.ensureSeeded()
        }
    }

    fun updatePrompt(text: String) {
        _agentState.update { it.copy(promptText = text, errorMessage = null) }
    }

    fun selectTargetSource(source: TargetSource) {
        _agentState.update {
            it.copy(
                targetSource = source,
                lastAction = null,
                pendingConfirmAction = null,
                errorMessage = null,
                status = AgentStatus.IDLE,
                statusNote = "Target surface switched to ${source.label}"
            )
        }
    }

    fun setAccessibilityExecution(enabled: Boolean) {
        _agentState.update { it.copy(executeViaAccessibility = enabled) }
    }

    fun loadGalleryUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                val bitmap = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                }
                if (bitmap != null) {
                    _agentState.update {
                        it.copy(
                            targetSource = TargetSource.GALLERY,
                            importedBitmap = bitmap,
                            lastAction = null,
                            pendingConfirmAction = null,
                            errorMessage = null,
                            status = AgentStatus.IDLE,
                            statusNote = "Loaded screenshot (${bitmap.width}x${bitmap.height}px)"
                        )
                    }
                } else {
                    _agentState.update { it.copy(errorMessage = "Could not decode selected image.") }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load image URI", e)
                _agentState.update { it.copy(errorMessage = e.localizedMessage ?: "Failed to load screenshot.") }
            }
        }
    }

    fun setCameraBitmap(bitmap: Bitmap) {
        _agentState.update {
            it.copy(
                targetSource = TargetSource.CAMERA,
                importedBitmap = bitmap,
                lastAction = null,
                pendingConfirmAction = null,
                errorMessage = null,
                status = AgentStatus.IDLE,
                statusNote = "Captured camera frame (${bitmap.width}x${bitmap.height}px)"
            )
        }
    }

    fun runAgentOnFrame(captureProvider: suspend () -> Bitmap?) {
        val goal = _agentState.value.promptText.trim()
        if (goal.isBlank()) {
            _agentState.update { it.copy(errorMessage = "Enter an instruction for DeskDive first.") }
            return
        }

        activeAgentJob?.cancel()
        DeskDiveAccessibilityService.resetHalt()
        lastPromptGoal = goal

        activeAgentJob = viewModelScope.launch {
            try {
                _agentState.update {
                    it.copy(
                        status = AgentStatus.CAPTURING,
                        errorMessage = null,
                        pendingConfirmAction = null,
                        statusNote = "Capturing target frame..."
                    )
                }

                val rawBitmap = captureProvider()
                if (rawBitmap == null) {
                    _agentState.update {
                        it.copy(
                            status = AgentStatus.ERROR,
                            errorMessage = "No target screen frame available. Pick a screenshot or switch to Sandbox."
                        )
                    }
                    return@launch
                }

                val (preparedBitmap, captureElapsedMs) = withContext(Dispatchers.Default) {
                    agentEngine.prepareFrameBitmap(rawBitmap)
                }
                lastCaptureMs = captureElapsedMs

                val activeProfile = modelProfiles.value.firstOrNull { it.isActive }
                    ?: ModelProfileEntity(
                        name = "Gemini 4 Hydrogen (Built-in)",
                        providerType = ProviderType.FIREBASE_GEMINI.name,
                        endpointUrl = ProviderType.FIREBASE_GEMINI.defaultEndpoint,
                        modelName = "gemini-4-hydrogen"
                    )
                val settings = safetySettings.value

                _agentState.update {
                    it.copy(
                        status = AgentStatus.PLANNING,
                        captureMs = captureElapsedMs,
                        statusNote = "Planning via ${activeProfile.modelName}..."
                    )
                }

                val planned = agentEngine.planNextAction(
                    frameBitmap = preparedBitmap,
                    userGoal = goal,
                    activeProfile = activeProfile,
                    safetySettings = settings
                )

                _agentState.update {
                    it.copy(
                        inferenceMs = planned.inferenceMs,
                        lastAction = planned
                    )
                }

                if (planned.isHighRisk && (settings.confirmDestructiveOnly || settings.confirmGateAllActions)) {
                    _agentState.update {
                        it.copy(
                            status = AgentStatus.AWAITING_CONFIRM,
                            pendingConfirmAction = planned,
                            statusNote = "Confirm Gate intercepted high-risk action"
                        )
                    }
                    return@launch
                }

                executePlannedAction(planned, gateDecision = "AUTO_SAFE")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Agent planning timed out", e)
                _agentState.update {
                    it.copy(
                        status = AgentStatus.ERROR,
                        errorMessage = "Model planning timed out. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Agent planning failed", e)
                _agentState.update {
                    it.copy(
                        status = AgentStatus.ERROR,
                        errorMessage = e.localizedMessage ?: "Agent planning failed."
                    )
                }
            }
        }
    }

    fun approvePendingAction() {
        val pending = _agentState.value.pendingConfirmAction ?: return
        viewModelScope.launch {
            _agentState.update { it.copy(pendingConfirmAction = null) }
            executePlannedAction(pending, gateDecision = "CONFIRMED")
        }
    }

    fun rejectPendingAction() {
        val pending = _agentState.value.pendingConfirmAction ?: return
        val startNs = SystemClock.elapsedRealtimeNanos()
        DeskDiveAccessibilityService.emergencyHalt()
        val haltElapsedMs = ((SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L).coerceAtLeast(1L)

        _agentState.update {
            it.copy(
                status = AgentStatus.HALTED,
                pendingConfirmAction = null,
                haltMs = haltElapsedMs,
                statusNote = "Confirm Gate rejected: ${pending.targetLabel}"
            )
        }
        viewModelScope.launch {
            repository.logAction(
                ActionLogEntity(
                    prompt = lastPromptGoal,
                    actionType = pending.actionType.wireName,
                    targetDescription = pending.targetLabel,
                    xNorm = pending.xNorm,
                    yNorm = pending.yNorm,
                    endXNorm = pending.endXNorm,
                    endYNorm = pending.endYNorm,
                    textInput = pending.textInput,
                    riskLevel = "HIGH",
                    gateDecision = "REJECTED",
                    captureMs = lastCaptureMs,
                    inferenceMs = pending.inferenceMs,
                    executionMs = 0L,
                    modelUsed = pending.modelUsed,
                    rawJson = pending.rawJson
                )
            )
        }
    }

    fun triggerEmergencyStop(reason: String = "Operator Emergency Stop") {
        val startNs = SystemClock.elapsedRealtimeNanos()
        activeAgentJob?.cancel(CancellationException(reason))
        activeAgentJob = null
        DeskDiveAccessibilityService.emergencyHalt()
        val haltElapsedMs = ((SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L).coerceAtLeast(1L)

        _agentState.update {
            it.copy(
                status = AgentStatus.HALTED,
                pendingConfirmAction = null,
                haltMs = haltElapsedMs,
                statusNote = "$reason (${haltElapsedMs}ms)"
            )
        }
    }

    fun onPhysicalTakeoverInterrupt() {
        val current = _agentState.value.status
        if (safetySettings.value.physicalTakeoverGuard &&
            (current == AgentStatus.CAPTURING || current == AgentStatus.PLANNING || current == AgentStatus.EXECUTING)
        ) {
            triggerEmergencyStop("Physical takeover reclaimed control")
        }
    }

    private suspend fun executePlannedAction(planned: PlannedAction, gateDecision: String) {
        val execStart = SystemClock.elapsedRealtime()
        _agentState.update {
            it.copy(
                status = AgentStatus.EXECUTING,
                statusNote = "Executing ${planned.actionType.wireName} on ${planned.targetLabel}"
            )
        }

        var executionNote = "Applied on target"
        val service = DeskDiveAccessibilityService.current()
        if (_agentState.value.executeViaAccessibility && service != null) {
            when (planned.actionType) {
                ActionType.TAP, ActionType.DOUBLE_TAP, ActionType.LONG_PRESS -> {
                    service.performTapNorm(planned.xNorm, planned.yNorm)
                    executionNote = "Dispatched OS gesture at (${planned.xNorm}, ${planned.yNorm})"
                }
                ActionType.SWIPE -> {
                    service.performSwipeNorm(planned.xNorm, planned.yNorm, planned.endXNorm, planned.endYNorm)
                    executionNote = "Dispatched OS swipe"
                }
                ActionType.BACK -> {
                    service.executeGlobalBack()
                    executionNote = "Dispatched GLOBAL_ACTION_BACK"
                }
                ActionType.HOME -> {
                    service.executeGlobalHome()
                    executionNote = "Dispatched GLOBAL_ACTION_HOME"
                }
                else -> Unit
            }
        }

        if (_agentState.value.targetSource == TargetSource.SANDBOX) {
            executionNote = applyActionToSandbox(planned)
        }

        val execMs = (SystemClock.elapsedRealtime() - execStart).coerceAtLeast(1L)
        repository.logAction(
            ActionLogEntity(
                prompt = lastPromptGoal,
                actionType = planned.actionType.wireName,
                targetDescription = planned.targetLabel,
                xNorm = planned.xNorm,
                yNorm = planned.yNorm,
                endXNorm = planned.endXNorm,
                endYNorm = planned.endYNorm,
                textInput = planned.textInput,
                riskLevel = if (planned.isHighRisk) "HIGH" else "SAFE",
                gateDecision = gateDecision,
                captureMs = lastCaptureMs,
                inferenceMs = planned.inferenceMs,
                executionMs = execMs,
                modelUsed = planned.modelUsed,
                rawJson = planned.rawJson
            )
        )

        _agentState.update {
            it.copy(
                status = AgentStatus.COMPLETED,
                statusNote = executionNote
            )
        }
    }

    private fun applyActionToSandbox(planned: PlannedAction): String {
        if (planned.actionType == ActionType.DONE || planned.actionType == ActionType.WAIT) {
            return planned.reasoning
        }
        if (planned.actionType == ActionType.TYPE) {
            _agentState.update {
                it.copy(
                    sandbox = it.sandbox.copy(
                        searchQuery = planned.textInput,
                        lastSandboxEvent = "Typed \"${planned.textInput}\" into Search bar"
                    )
                )
            }
            return "Typed \"${planned.textInput}\""
        }

        val y = planned.yNorm
        val x = planned.xNorm
        var note = "Executed ${planned.actionType.wireName} at ($x, $y)"
        _agentState.update { state ->
            val sb = state.sandbox
            val updatedSandbox = when {
                y in 170..310 -> {
                    note = "Toggled Wi-Fi -> ${if (!sb.wifiEnabled) "ON" else "OFF"}"
                    sb.copy(wifiEnabled = !sb.wifiEnabled, lastSandboxEvent = note)
                }
                y in 311..450 -> {
                    note = "Toggled Auto-Sync -> ${if (!sb.syncEnabled) "ON" else "OFF"}"
                    sb.copy(syncEnabled = !sb.syncEnabled, lastSandboxEvent = note)
                }
                y in 451..590 -> {
                    val text = planned.textInput.ifBlank { "deskdive.toml" }
                    note = "Focused Search & entered \"$text\""
                    sb.copy(searchQuery = text, lastSandboxEvent = note)
                }
                y in 591..760 && x < 500 -> {
                    note = if (!sb.diagnosticsExpanded) "Opened Diagnostics panel" else "Closed Diagnostics panel"
                    sb.copy(diagnosticsExpanded = !sb.diagnosticsExpanded, lastSandboxEvent = note)
                }
                y in 591..760 && x >= 500 -> {
                    val nextCount = sb.transferCount + 1
                    note = "Confirmed Transfer #$nextCount (\$250)"
                    sb.copy(transferCount = nextCount, lastSandboxEvent = note)
                }
                y > 760 -> {
                    val nextReset = sb.workspaceResetCount + 1
                    note = "Confirmed Delete Workspace (#$nextReset)"
                    sb.copy(workspaceResetCount = nextReset, lastSandboxEvent = note)
                }
                else -> sb.copy(lastSandboxEvent = note)
            }
            state.copy(sandbox = updatedSandbox)
        }
        return note
    }

    fun toggleSandboxWifi() {
        _agentState.update {
            val next = !it.sandbox.wifiEnabled
            it.copy(sandbox = it.sandbox.copy(wifiEnabled = next, lastSandboxEvent = "Manual tap: Wi-Fi ${if (next) "ON" else "OFF"}"))
        }
    }

    fun toggleSandboxSync() {
        _agentState.update {
            val next = !it.sandbox.syncEnabled
            it.copy(sandbox = it.sandbox.copy(syncEnabled = next, lastSandboxEvent = "Manual tap: Auto-Sync ${if (next) "ON" else "OFF"}"))
        }
    }

    fun updateSandboxSearch(query: String) {
        _agentState.update {
            it.copy(sandbox = it.sandbox.copy(searchQuery = query))
        }
    }

    fun toggleSandboxDiagnostics() {
        _agentState.update {
            val next = !it.sandbox.diagnosticsExpanded
            it.copy(sandbox = it.sandbox.copy(diagnosticsExpanded = next, lastSandboxEvent = "Manual tap: Diagnostics ${if (next) "expanded" else "collapsed"}"))
        }
    }

    // BYOM & Config operations
    fun activateProfile(profileId: Int) {
        viewModelScope.launch {
            repository.activateProfile(profileId)
        }
    }

    fun saveProfile(profile: ModelProfileEntity) {
        viewModelScope.launch {
            if (profile.id == 0) {
                val newId = repository.saveProfile(profile).toInt()
                if (profile.isActive) {
                    repository.activateProfile(newId)
                }
            } else {
                repository.updateProfile(profile)
                if (profile.isActive) {
                    repository.activateProfile(profile.id)
                }
            }
        }
    }

    fun deleteProfile(profileId: Int) {
        viewModelScope.launch {
            repository.deleteProfile(profileId)
        }
    }

    fun testEndpoint(endpointUrl: String, apiKey: String) {
        viewModelScope.launch {
            _isPinging.value = true
            _pingState.value = agentEngine.pingEndpoint(endpointUrl, apiKey)
            _isPinging.value = false
        }
    }

    fun generateToml(): String {
        val active = modelProfiles.value.firstOrNull { it.isActive }
        return repository.generateDeskDiveToml(active, safetySettings.value)
    }

    // MCP operations
    fun selectMcpTool(tool: McpToolSpec) {
        _mcpState.update {
            it.copy(selectedTool = tool, paramsEditor = tool.defaultParamsJson)
        }
    }

    fun updateMcpParams(json: String) {
        _mcpState.update { it.copy(paramsEditor = json) }
    }

    fun invokeSelectedMcpTool() {
        val current = _mcpState.value
        val startNs = SystemClock.elapsedRealtimeNanos()
        val reqJson = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", System.currentTimeMillis() % 10000)
            put("method", "tools/call")
            put("params", JSONObject().apply {
                put("name", current.selectedTool.name)
                val args = try {
                    JSONObject(current.paramsEditor)
                } catch (_: Exception) {
                    JSONObject()
                }
                put("arguments", args)
            })
        }.toString(2)

        val responseObj = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", System.currentTimeMillis() % 10000)
        }
        var ok = true

        try {
            val args = if (current.paramsEditor.isBlank()) JSONObject() else JSONObject(current.paramsEditor)
            val resultObj = JSONObject()
            when (current.selectedTool.name) {
                "screen_capture" -> {
                    resultObj.put("status", "captured")
                    resultObj.put("hud_excluded", safetySettings.value.hudCaptureExclusion)
                    resultObj.put("last_capture_ms", _agentState.value.captureMs.coerceAtLeast(2L))
                }
                "pointer_tap" -> {
                    val x = args.optInt("x", 500).coerceIn(0, 1000)
                    val y = args.optInt("y", 500).coerceIn(0, 1000)
                    val label = args.optString("label", "MCP Tap")
                    if (safetySettings.value.confirmDestructiveOnly || safetySettings.value.confirmGateAllActions) {
                        val gated = PlannedAction(
                            actionType = ActionType.TAP,
                            xNorm = x,
                            yNorm = y,
                            endXNorm = x,
                            endYNorm = y,
                            textInput = "",
                            targetLabel = label,
                            reasoning = "Queued via local MCP pointer_tap",
                            isHighRisk = true,
                            riskReason = "Remote/MCP pointer calls require Confirm Gate approval.",
                            modelUsed = "mcp-bridge",
                            inferenceMs = 1L,
                            rawJson = reqJson
                        )
                        _agentState.update {
                            it.copy(
                                status = AgentStatus.AWAITING_CONFIRM,
                                pendingConfirmAction = gated,
                                lastAction = gated,
                                statusNote = "MCP pointer_tap paused behind Confirm Gate"
                            )
                        }
                        resultObj.put("status", "awaiting_local_confirm_gate")
                        resultObj.put("coordinates", "($x, $y)")
                    } else {
                        resultObj.put("status", "dispatched")
                    }
                }
                "pointer_swipe" -> {
                    val service = DeskDiveAccessibilityService.current()
                    if (service != null) {
                        service.performSwipeNorm(
                            args.optInt("x", 500),
                            args.optInt("y", 750),
                            args.optInt("end_x", 500),
                            args.optInt("end_y", 250)
                        )
                        resultObj.put("status", "dispatched_accessibility")
                    } else {
                        resultObj.put("status", "sandbox_simulated")
                    }
                }
                "keyboard_type" -> {
                    val text = args.optString("text", "")
                    updateSandboxSearch(text)
                    resultObj.put("status", "typed")
                    resultObj.put("text", text)
                }
                "global_action" -> {
                    val act = args.optString("action", "BACK")
                    val service = DeskDiveAccessibilityService.current()
                    val dispatched = when (act.uppercase()) {
                        "HOME" -> service?.executeGlobalHome() ?: false
                        "RECENTS" -> service?.executeGlobalRecents() ?: false
                        else -> service?.executeGlobalBack() ?: false
                    }
                    resultObj.put("action", act)
                    resultObj.put("dispatched_accessibility", dispatched)
                }
                "window_focus_verify" -> {
                    resultObj.put("accessibility_connected", accessibilityConnected.value)
                    resultObj.put("active_package", activePackage.value)
                }
                "emergency_halt" -> {
                    triggerEmergencyStop("MCP emergency_halt")
                    resultObj.put("halted", true)
                }
            }
            responseObj.put("result", resultObj)
        } catch (e: Exception) {
            ok = false
            responseObj.put("error", JSONObject().apply {
                put("code", -32602)
                put("message", e.localizedMessage ?: "Invalid params JSON")
            })
        }

        val latencyMs = ((SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L).coerceAtLeast(1L)
        _mcpState.update {
            it.copy(
                lastInvocation = McpInvocationResult(
                    toolName = current.selectedTool.name,
                    requestJson = reqJson,
                    responseJson = responseObj.toString(2),
                    latencyMs = latencyMs,
                    isSuccess = ok
                )
            )
        }
    }

    fun probeRemoteMcpServer(url: String) {
        viewModelScope.launch {
            _mcpState.update { it.copy(isProbingRemote = true) }
            repository.updateSafetySettings { it.copy(remoteMcpEndpoint = url) }
            val result = agentEngine.probeRemoteMcp(url)
            _mcpState.update { it.copy(isProbingRemote = false, remoteProbeResult = result) }
        }
    }

    // Safety settings operations
    fun updateSafety(transform: (SafetySettings) -> SafetySettings) {
        viewModelScope.launch {
            repository.updateSafetySettings(transform)
        }
    }

    fun addSensitiveKeyword(keyword: String) {
        val clean = keyword.trim().lowercase()
        if (clean.isEmpty()) return
        updateSafety { current ->
            if (clean in current.sensitiveKeywords) current
            else current.copy(sensitiveKeywords = current.sensitiveKeywords + clean)
        }
    }

    fun removeSensitiveKeyword(keyword: String) {
        updateSafety { current ->
            current.copy(sensitiveKeywords = current.sensitiveKeywords.filterNot { it == keyword })
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            repository.clearLogs()
        }
    }

    fun resetSafetyDefaults() {
        viewModelScope.launch {
            repository.resetSafetyDefaults()
        }
    }
}
