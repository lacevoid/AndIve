package com.example.data.ai

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import com.example.data.model.ActionType
import com.example.data.model.ModelProfileEntity
import com.example.data.model.PlannedAction
import com.example.data.model.ProviderType
import com.example.data.model.SafetySettings
import com.example.data.model.ThinkingMode
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

private const val TAG = "DeskDiveAgentEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class PingResult(
    val ok: Boolean,
    val statusCode: Int,
    val latencyMs: Long,
    val message: String
)

class DeskDiveAgentEngine {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val actionResponseSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "actionType" to Schema.enumeration(
                    values = ActionType.entries.map { it.wireName },
                    description = "Next UI action to execute on the observed screen"
                ),
                "xNorm" to Schema.integer(description = "Normalized X coordinate 0..1000 from left edge"),
                "yNorm" to Schema.integer(description = "Normalized Y coordinate 0..1000 from top edge"),
                "endXNorm" to Schema.integer(description = "Normalized end X 0..1000 for SWIPE actions"),
                "endYNorm" to Schema.integer(description = "Normalized end Y 0..1000 for SWIPE actions"),
                "textInput" to Schema.string(description = "Text to enter when actionType is TYPE"),
                "targetLabel" to Schema.string(description = "Short human-readable label of the target UI control"),
                "reasoning" to Schema.string(description = "Concise explanation of why this action advances the user task"),
                "isHighRisk" to Schema.boolean(description = "True if the action deletes data, transfers funds, submits payment, changes critical security/system state, or triggers irreversible confirmation"),
                "riskReason" to Schema.string(description = "Reason why Confirm Gate should pause or empty if safe")
            ),
            optionalProperties = listOf("endXNorm", "endYNorm", "textInput", "riskReason")
        )
    }

    private fun buildSystemInstruction(sensitiveKeywords: List<String>) = content {
        text(
            """
            You are DeskDive, a fast, precise Android screen-use vision agent.
            Analyze the provided screen image and plan the SINGLE best next UI action for the user's goal.
            Coordinates use a normalized 0..1000 grid where (0,0) is top-left and (1000,1000) is bottom-right.
            Safety policy: Set isHighRisk=true if the target element matches or implies destructive/financial/irreversible actions (${sensitiveKeywords.joinToString(", ")}).
            Be accurate about visual element centers in the image. If the goal is already satisfied, return actionType="DONE".
            """.trimIndent()
        )
    }

    private fun createGeminiConfig(level: ThinkingLevel, maxTokens: Int) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = actionResponseSchema
        maxOutputTokens = maxTokens.coerceIn(1024, 8192)
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryHydrogenModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = createGeminiConfig(ThinkingLevel.LOW, 4096),
            systemInstruction = buildSystemInstruction(SafetySettings().sensitiveKeywords)
        )
    }

    private val fallbackFlashLiteModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = createGeminiConfig(ThinkingLevel.MINIMAL, 4096),
            systemInstruction = buildSystemInstruction(SafetySettings().sensitiveKeywords)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): Pair<T, String> {
        try {
            val result = withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
            return result to "gemini-4-hydrogen"
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        val fallbackResult = withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        return fallbackResult to "gemini-3.5-flash-lite"
    }

    fun prepareFrameBitmap(source: Bitmap): Pair<Bitmap, Long> {
        val startNs = SystemClock.elapsedRealtimeNanos()
        val maxDim = 1080
        val scaled = if (source.width > maxDim || source.height > maxDim) {
            val ratio = minOf(maxDim.toFloat() / source.width, maxDim.toFloat() / source.height)
            Bitmap.createScaledBitmap(
                source,
                (source.width * ratio).toInt().coerceAtLeast(1),
                (source.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else {
            source
        }
        val elapsedMs = ((SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L).coerceAtLeast(1L)
        return scaled to elapsedMs
    }

    suspend fun planNextAction(
        frameBitmap: Bitmap,
        userGoal: String,
        activeProfile: ModelProfileEntity,
        safetySettings: SafetySettings
    ): PlannedAction {
        val provider = ProviderType.entries.firstOrNull { it.name == activeProfile.providerType }
            ?: ProviderType.FIREBASE_GEMINI

        return when (provider) {
            ProviderType.FIREBASE_GEMINI -> planWithFirebaseGemini(
                frameBitmap = frameBitmap,
                userGoal = userGoal,
                activeProfile = activeProfile,
                safetySettings = safetySettings
            )
            ProviderType.DEEPSEEK,
            ProviderType.OLLAMA,
            ProviderType.OPENAI_COMPATIBLE -> planWithOpenAiCompatible(
                frameBitmap = frameBitmap,
                userGoal = userGoal,
                activeProfile = activeProfile,
                safetySettings = safetySettings
            )
        }
    }

    private suspend fun planWithFirebaseGemini(
        frameBitmap: Bitmap,
        userGoal: String,
        activeProfile: ModelProfileEntity,
        safetySettings: SafetySettings
    ): PlannedAction {
        val startMs = SystemClock.elapsedRealtime()
        val customLevel = when (activeProfile.thinkingMode) {
            ThinkingMode.MEDIUM.tomlValue -> ThinkingLevel.MEDIUM
            else -> ThinkingLevel.LOW
        }

        val primaryModel = if (activeProfile.modelName == "gemini-4-hydrogen" &&
            customLevel == ThinkingLevel.LOW &&
            activeProfile.maxTokens == 4096 &&
            safetySettings.sensitiveKeywords == SafetySettings().sensitiveKeywords
        ) {
            primaryHydrogenModel
        } else {
            val chosenName = if (activeProfile.modelName.startsWith("gemini-")) {
                activeProfile.modelName
            } else {
                "gemini-4-hydrogen"
            }
            val safeLevel = if (chosenName == "gemini-3.5-flash-lite") ThinkingLevel.MINIMAL else customLevel
            Firebase.ai.generativeModel(
                modelName = chosenName,
                generationConfig = createGeminiConfig(safeLevel, activeProfile.maxTokens),
                systemInstruction = buildSystemInstruction(safetySettings.sensitiveKeywords)
            )
        }

        val fallbackModel = if (safetySettings.sensitiveKeywords == SafetySettings().sensitiveKeywords) {
            fallbackFlashLiteModel
        } else {
            Firebase.ai.generativeModel(
                modelName = "gemini-3.5-flash-lite",
                generationConfig = createGeminiConfig(ThinkingLevel.MINIMAL, activeProfile.maxTokens),
                systemInstruction = buildSystemInstruction(safetySettings.sensitiveKeywords)
            )
        }

        val promptContent = content {
            image(frameBitmap)
            text(
                """
                User goal: $userGoal
                Screen dimensions: ${frameBitmap.width}x${frameBitmap.height}px.
                Return the single next JSON action to progress toward the user goal.
                """.trimIndent()
            )
        }

        val (jsonString, modelUsed) = runWithFallback(primaryModel, fallbackModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        val inferenceMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
        if (jsonString.isBlank()) {
            throw IllegalStateException("Gemini returned an empty action payload.")
        }
        return parsePlannedActionJson(jsonString, modelUsed, inferenceMs, safetySettings)
    }

    private suspend fun planWithOpenAiCompatible(
        frameBitmap: Bitmap,
        userGoal: String,
        activeProfile: ModelProfileEntity,
        safetySettings: SafetySettings
    ): PlannedAction = withContext(Dispatchers.IO) {
        val startMs = SystemClock.elapsedRealtime()
        val endpoint = activeProfile.endpointUrl.trim()
        require(endpoint.startsWith("http://") || endpoint.startsWith("https://")) {
            "Invalid HTTP endpoint URL: $endpoint"
        }

        val jpegBytes = ByteArrayOutputStream().use { baos ->
            frameBitmap.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            baos.toByteArray()
        }
        val b64Image = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)

        val systemText = """
            You are DeskDive, a fast screen-use vision agent.
            Respond with ONLY a raw JSON object containing:
            {"actionType":"TAP|DOUBLE_TAP|LONG_PRESS|SWIPE|TYPE|BACK|HOME|WAIT|DONE","xNorm":0..1000,"yNorm":0..1000,"endXNorm":0..1000,"endYNorm":0..1000,"textInput":"","targetLabel":"","reasoning":"","isHighRisk":false,"riskReason":""}
            Sensitive keywords requiring isHighRisk=true: ${safetySettings.sensitiveKeywords.joinToString(", ")}.
        """.trimIndent()

        val messagesArray = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", systemText)
            })
            put(JSONObject().apply {
                put("role", "user")
                put("content", JSONArray().apply {
                    put(JSONObject().apply {
                        put("type", "text")
                        put("text", "Goal: $userGoal (Frame ${frameBitmap.width}x${frameBitmap.height}px)")
                    })
                    put(JSONObject().apply {
                        put("type", "image_url")
                        put("image_url", JSONObject().apply {
                            put("url", "data:image/jpeg;base64,$b64Image")
                        })
                    })
                })
            })
        }

        val bodyJson = JSONObject().apply {
            put("model", activeProfile.modelName)
            put("messages", messagesArray)
            put("max_tokens", activeProfile.maxTokens.coerceIn(512, 8192))
            put("temperature", 0.1)
        }

        val requestBuilder = Request.Builder()
            .url(endpoint)
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .header("Content-Type", "application/json")

        if (activeProfile.apiKey.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer ${activeProfile.apiKey.trim()}")
        }

        httpClient.newCall(requestBuilder.build()).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Endpoint HTTP ${response.code}: ${rawBody.take(240)}")
            }
            val root = JSONObject(rawBody)
            val contentText = root
                .getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
                .trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

            val inferenceMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
            parsePlannedActionJson(contentText, activeProfile.modelName, inferenceMs, safetySettings)
        }
    }

    suspend fun pingEndpoint(endpointUrl: String, apiKey: String): PingResult = withContext(Dispatchers.IO) {
        val startMs = SystemClock.elapsedRealtime()
        val trimmed = endpointUrl.trim()
        if (trimmed.startsWith("firebase://")) {
            return@withContext PingResult(
                ok = true,
                statusCode = 200,
                latencyMs = 1L,
                message = "Firebase AI Logic App Check active (no API key needed)."
            )
        }
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            return@withContext PingResult(
                ok = false,
                statusCode = 0,
                latencyMs = 0L,
                message = "URL must start with http:// or https://"
            )
        }
        return@withContext try {
            val probeUrl = trimmed
                .replace("/v1/chat/completions", "/v1/models")
                .replace("/chat/completions", "/models")
            val reqBuilder = Request.Builder().url(probeUrl).get()
            if (apiKey.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
            }
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val latency = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
                PingResult(
                    ok = resp.isSuccessful,
                    statusCode = resp.code,
                    latencyMs = latency,
                    message = if (resp.isSuccessful) "Reachable (${resp.code}) in ${latency}ms" else "HTTP ${resp.code} from $probeUrl"
                )
            }
        } catch (e: Exception) {
            val latency = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
            PingResult(
                ok = false,
                statusCode = 0,
                latencyMs = latency,
                message = e.localizedMessage ?: "Connection failed"
            )
        }
    }

    suspend fun probeRemoteMcp(mcpUrl: String): McpProbeResult = withContext(Dispatchers.IO) {
        val startMs = SystemClock.elapsedRealtime()
        val trimmed = mcpUrl.trim()
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            return@withContext McpProbeResult(
                ok = false,
                latencyMs = 0L,
                payload = """{"error":"Invalid MCP URL. Expected http:// or https://"}"""
            )
        }
        val rpcBody = """{"jsonrpc":"2.0","id":1,"method":"tools/list","params":{}}"""
        return@withContext try {
            val req = Request.Builder()
                .url(trimmed)
                .post(rpcBody.toRequestBody("application/json".toMediaType()))
                .header("Content-Type", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val latency = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
                val body = resp.body?.string().orEmpty()
                McpProbeResult(
                    ok = resp.isSuccessful,
                    latencyMs = latency,
                    payload = if (body.isNotBlank()) body.take(800) else "HTTP ${resp.code}"
                )
            }
        } catch (e: Exception) {
            val latency = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
            McpProbeResult(
                ok = false,
                latencyMs = latency,
                payload = """{"error":"${(e.localizedMessage ?: "Unreachable").replace("\"", "'")}"}"""
            )
        }
    }

    private fun parsePlannedActionJson(
        jsonString: String,
        modelUsed: String,
        inferenceMs: Long,
        safetySettings: SafetySettings
    ): PlannedAction {
        val json = JSONObject(jsonString)
        val actionType = ActionType.fromString(json.optString("actionType", "TAP"))
        val xNorm = json.optInt("xNorm", 500).coerceIn(0, 1000)
        val yNorm = json.optInt("yNorm", 500).coerceIn(0, 1000)
        val endXNorm = json.optInt("endXNorm", xNorm).coerceIn(0, 1000)
        val endYNorm = json.optInt("endYNorm", yNorm).coerceIn(0, 1000)
        val textInput = json.optString("textInput", "")
        val targetLabel = json.optString("targetLabel", "Screen Target")
        val reasoning = json.optString("reasoning", "Planned next step")
        var isHighRisk = json.optBoolean("isHighRisk", false)
        var riskReason = json.optString("riskReason", "")

        val combinedText = "$targetLabel $reasoning $textInput".lowercase()
        val matchedKeyword = safetySettings.sensitiveKeywords.firstOrNull { kw ->
            kw.isNotBlank() && combinedText.contains(kw.lowercase())
        }
        if (matchedKeyword != null) {
            isHighRisk = true
            if (riskReason.isBlank()) {
                riskReason = "Matched sensitive keyword \"$matchedKeyword\" in Confirm Gate policy."
            }
        }
        if (safetySettings.confirmGateAllActions && actionType != ActionType.DONE && actionType != ActionType.WAIT) {
            isHighRisk = true
            if (riskReason.isBlank()) {
                riskReason = "Strict Confirm Gate enabled for all actions."
            }
        }

        return PlannedAction(
            actionType = actionType,
            xNorm = xNorm,
            yNorm = yNorm,
            endXNorm = endXNorm,
            endYNorm = endYNorm,
            textInput = textInput,
            targetLabel = targetLabel,
            reasoning = reasoning,
            isHighRisk = isHighRisk,
            riskReason = riskReason,
            modelUsed = modelUsed,
            inferenceMs = inferenceMs,
            rawJson = jsonString
        )
    }
}

data class McpProbeResult(
    val ok: Boolean,
    val latencyMs: Long,
    val payload: String
)
