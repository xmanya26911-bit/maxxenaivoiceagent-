package com.example.core.ai

import com.example.core.security.SecretVault
import com.example.core.security.SensitiveDataFilter
import com.example.core.settings.MaxxenSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class ResolvedAiEndpoints(
    val normalizedBaseUrl: String,
    val chatCompletionsUrl: String,
    val modelsUrl: String,
    val host: String,
    val isDefaultBluesMinds: Boolean,
    val isLocalHost: Boolean,
)

object AiEndpointResolver {
    private val localHosts = setOf("localhost", "127.0.0.1", "10.0.2.2")

    fun resolve(rawBaseUrl: String): Result<ResolvedAiEndpoints> {
        val raw = rawBaseUrl.trim().trimEnd('/')
        if (raw.isEmpty()) {
            return Result.failure(IllegalArgumentException("Base URL cannot be empty."))
        }
        val withScheme = when {
            raw.startsWith("https://", ignoreCase = true) ||
                raw.startsWith("http://", ignoreCase = true) -> raw
            raw.contains("://") -> {
                return Result.failure(IllegalArgumentException("Only https:// or http:// URLs are supported."))
            }
            else -> "https://$raw"
        }

        val parsed = withScheme.toHttpUrlOrNull()
            ?: return Result.failure(IllegalArgumentException("Malformed URL syntax."))

        if (parsed.host.isBlank()) {
            return Result.failure(IllegalArgumentException("Missing host name."))
        }

        val isLocal = parsed.host.lowercase() in localHosts ||
            parsed.host.startsWith("192.168.") ||
            parsed.host.startsWith("10.")

        if (parsed.scheme.equals("http", ignoreCase = true) && !isLocal) {
            return Result.failure(
                IllegalArgumentException("Cleartext http:// is restricted to local hosts. Use https:// for remote APIs."),
            )
        }

        val baseNoChat = if (withScheme.endsWith("/chat/completions", ignoreCase = true)) {
            withScheme.dropLast("/chat/completions".length).trimEnd('/')
        } else {
            withScheme
        }

        val defaultHost = MaxxenSettings.DEFAULT_BASE_URL.toHttpUrlOrNull()?.host.orEmpty()
        return Result.success(
            ResolvedAiEndpoints(
                normalizedBaseUrl = baseNoChat,
                chatCompletionsUrl = "$baseNoChat/chat/completions",
                modelsUrl = "$baseNoChat/models",
                host = parsed.host,
                isDefaultBluesMinds = parsed.host.equals(defaultHost, ignoreCase = true),
                isLocalHost = isLocal,
            ),
        )
    }
}

class BluesMindsClient(
    private val secretVault: SecretVault,
) {
    private val baseHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun clientForTimeout(timeoutSeconds: Int): OkHttpClient {
        val clamped = timeoutSeconds.coerceIn(15, 180)
        return if (clamped == 60) {
            baseHttpClient
        } else {
            baseHttpClient.newBuilder()
                .readTimeout(clamped.toLong(), TimeUnit.SECONDS)
                .build()
        }
    }

    fun streamChatCompletion(
        baseUrl: String,
        modelId: String,
        messages: List<AiMessage>,
        tools: List<AiToolDefinition>,
        useStreaming: Boolean,
        useTools: Boolean,
        allowVision: Boolean,
        allowAudio: Boolean,
        temperature: Double = 0.35,
        maxTokens: Int = 2048,
        timeoutSeconds: Int = 60,
    ): Flow<AiStreamEvent> = flow {
        val resolved = AiEndpointResolver.resolve(baseUrl).getOrElse { err ->
            emit(AiStreamEvent.Failed(AiError.InvalidEndpoint(err.message ?: "Invalid Base URL")))
            return@flow
        }

        val cleanModel = modelId.trim()
        if (cleanModel.isEmpty()) {
            emit(AiStreamEvent.Failed(AiError.ModelNotFound("", "Model ID cannot be empty.")))
            return@flow
        }

        val apiKey = secretVault.getApiKey()?.trim().orEmpty()
        if (apiKey.isEmpty() && resolved.isDefaultBluesMinds) {
            emit(AiStreamEvent.Failed(AiError.MissingApiKey))
            return@flow
        }

        val payload = buildChatPayload(
            modelId = cleanModel,
            messages = messages,
            tools = if (useTools) tools else emptyList(),
            stream = useStreaming,
            allowVision = allowVision,
            allowAudio = allowAudio,
            temperature = temperature,
            maxTokens = maxTokens,
        )

        val client = clientForTimeout(timeoutSeconds)
        val startTime = System.currentTimeMillis()
        val maxAttempts = 3
        var lastError: AiError? = null

        for (attempt in 1..maxAttempts) {
            var shouldRetry = false
            try {
                val request = Request.Builder()
                    .url(resolved.chatCompletionsUrl)
                    .apply {
                        if (apiKey.isNotEmpty()) {
                            addHeader("Authorization", "Bearer $apiKey")
                        }
                        if (useStreaming) {
                            addHeader("Accept", "text/event-stream")
                        }
                    }
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                val response = client.newCall(request).execute()
                response.use { resp ->
                    if (!resp.isSuccessful) {
                        val errBody = resp.body?.string().orEmpty()
                        val parsedErr = mapHttpError(resp.code, cleanModel, errBody)
                        if ((resp.code == 429 || resp.code >= 500) && attempt < maxAttempts) {
                            lastError = parsedErr
                            shouldRetry = true
                            return@use
                        }
                        emit(AiStreamEvent.Failed(parsedErr))
                        return@flow
                    }

                    val body = resp.body
                    if (body == null) {
                        emit(AiStreamEvent.Failed(AiError.Unexpected("Empty response body")))
                        return@flow
                    }

                    val contentType = resp.header("Content-Type").orEmpty()
                    if (useStreaming && contentType.contains("text/event-stream", ignoreCase = true)) {
                        val contentBuilder = StringBuilder()
                        val toolCallAccumulators = linkedMapOf<Int, MutableToolCallBuilder>()
                        val source = body.source()

                        while (!source.exhausted()) {
                            val line = source.readUtf8Line() ?: break
                            if (line.isBlank() || line.startsWith(":")) continue
                            if (!line.startsWith("data:")) continue
                            val data = line.removePrefix("data:").trim()
                            if (data == "[DONE]") break

                            val chunk = runCatching { JSONObject(data) }.getOrNull() ?: continue
                            val choices = chunk.optJSONArray("choices") ?: continue
                            if (choices.length() == 0) continue
                            val choice = choices.getJSONObject(0)
                            val delta = choice.optJSONObject("delta") ?: continue

                            val reasoning = delta.optSafeString("reasoning_content")
                            if (reasoning.isNotEmpty()) {
                                emit(AiStreamEvent.ReasoningDelta(reasoning))
                            }

                            val content = delta.optSafeString("content")
                            if (content.isNotEmpty()) {
                                contentBuilder.append(content)
                                emit(AiStreamEvent.ContentDelta(content))
                            }

                            val deltaTools = delta.optJSONArray("tool_calls")
                            if (deltaTools != null) {
                                for (i in 0 until deltaTools.length()) {
                                    val tcObj = deltaTools.getJSONObject(i)
                                    val idx = tcObj.optInt("index", i)
                                    val acc = toolCallAccumulators.getOrPut(idx) { MutableToolCallBuilder() }
                                    tcObj.optSafeString("id").takeIf { it.isNotEmpty() }?.let { acc.id = it }
                                    val fn = tcObj.optJSONObject("function")
                                    if (fn != null) {
                                        fn.optSafeString("name").takeIf { it.isNotEmpty() }?.let { acc.name += it }
                                        fn.optSafeString("arguments").takeIf { it.isNotEmpty() }?.let {
                                            acc.arguments.append(it)
                                        }
                                    }
                                }
                            }
                        }

                        val completedTools = toolCallAccumulators.values.mapIndexed { idx, builder ->
                            AiToolCall(
                                id = builder.id.ifBlank { "call_$idx" },
                                name = builder.name,
                                argumentsJson = builder.arguments.toString().ifBlank { "{}" },
                            )
                        }.filter { it.name.isNotBlank() }

                        emit(
                            AiStreamEvent.Completed(
                                fullText = contentBuilder.toString(),
                                toolCalls = completedTools,
                                usedStreaming = true,
                                latencyMs = System.currentTimeMillis() - startTime,
                            ),
                        )
                        return@flow
                    } else {
                        val rawJson = body.string()
                        val parsed = parseNonStreamingCompletion(rawJson)
                        if (parsed.first.isNotEmpty()) {
                            emit(AiStreamEvent.ContentDelta(parsed.first))
                        }
                        emit(
                            AiStreamEvent.Completed(
                                fullText = parsed.first,
                                toolCalls = parsed.second,
                                usedStreaming = false,
                                latencyMs = System.currentTimeMillis() - startTime,
                            ),
                        )
                        return@flow
                    }
                }
            } catch (io: IOException) {
                lastError = AiError.NetworkError(SensitiveDataFilter.redact(io.message ?: "I/O failure"))
                if (attempt < maxAttempts) {
                    shouldRetry = true
                }
            } catch (t: Throwable) {
                emit(AiStreamEvent.Failed(AiError.Unexpected(SensitiveDataFilter.redact(t.message ?: "Unknown error"))))
                return@flow
            }

            if (shouldRetry) {
                delay(attempt * 900L)
            }
        }

        emit(AiStreamEvent.Failed(lastError ?: AiError.NetworkError("Max retries exceeded")))
    }.flowOn(Dispatchers.IO)

    suspend fun testConnectionAndCapabilities(
        baseUrl: String,
        modelId: String,
        apiKeyOverride: String? = null,
    ): ConnectionDiagnosticResult = withContext(Dispatchers.IO) {
        val resolved = AiEndpointResolver.resolve(baseUrl).getOrElse { err ->
            val aiErr = AiError.InvalidEndpoint(err.message ?: "Invalid Base URL")
            return@withContext ConnectionDiagnosticResult(
                authOk = false,
                modelVerified = false,
                streamingSupported = false,
                toolsSupported = false,
                visionSupported = false,
                latencyMs = 0L,
                summary = aiErr.userMessage,
                error = aiErr,
            )
        }

        val cleanModel = modelId.trim()
        val apiKey = (apiKeyOverride ?: secretVault.getApiKey())?.trim().orEmpty()
        if (apiKey.isEmpty() && resolved.isDefaultBluesMinds) {
            return@withContext ConnectionDiagnosticResult(
                authOk = false,
                modelVerified = false,
                streamingSupported = false,
                toolsSupported = false,
                visionSupported = false,
                latencyMs = 0L,
                summary = "Missing API key for BluesMinds gateway.",
                error = AiError.MissingApiKey,
            )
        }

        if (cleanModel.isEmpty()) {
            val err = AiError.ModelNotFound("", "Model ID cannot be blank.")
            return@withContext ConnectionDiagnosticResult(
                authOk = false,
                modelVerified = false,
                streamingSupported = false,
                toolsSupported = false,
                visionSupported = false,
                latencyMs = 0L,
                summary = err.userMessage,
                error = err,
            )
        }

        val startMs = System.currentTimeMillis()

        // Step 1: Discover /models catalog if gateway supports it
        var modelInCatalog = false
        val discovered = mutableListOf<String>()
        runCatching {
            val modelsReq = Request.Builder()
                .url(resolved.modelsUrl)
                .apply {
                    if (apiKey.isNotEmpty()) addHeader("Authorization", "Bearer $apiKey")
                }
                .get()
                .build()
            baseHttpClient.newCall(modelsReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val txt = resp.body?.string().orEmpty()
                    val obj = JSONObject(txt)
                    val arr = obj.optJSONArray("data") ?: obj.optJSONArray("models")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val item = arr.getJSONObject(i)
                            val id = item.optSafeString("id").ifBlank { item.optSafeString("name") }
                            if (id.isNotBlank()) {
                                if (discovered.size < 16) discovered.add(id)
                                if (id == cleanModel) modelInCatalog = true
                            }
                        }
                    }
                }
            }
        }

        // Step 2: Direct completion probe on the exact user-configured model
        val pingPayload = JSONObject().apply {
            put("model", cleanModel)
            put("max_tokens", 12)
            put("temperature", 0.0)
            put(
                "messages",
                JSONArray().put(
                    JSONObject().put("role", "user").put("content", "Reply with OK."),
                ),
            )
        }

        val pingResult = executeSimplePost(resolved.chatCompletionsUrl, apiKey, pingPayload)
        val latency = System.currentTimeMillis() - startMs
        if (!pingResult.isSuccess) {
            val err = mapHttpError(pingResult.code, cleanModel, pingResult.body)
            return@withContext ConnectionDiagnosticResult(
                authOk = pingResult.code != 401 && pingResult.code != 403 && pingResult.code > 0,
                modelVerified = modelInCatalog,
                streamingSupported = false,
                toolsSupported = false,
                visionSupported = false,
                latencyMs = latency,
                summary = err.userMessage,
                discoveredModels = discovered,
                error = err,
            )
        }

        // Step 3: Probe streaming support independently
        val streamOk = probeStreaming(resolved.chatCompletionsUrl, apiKey, cleanModel)

        // Step 4: Probe tool/function calling independently
        val toolsOk = probeToolCalling(resolved.chatCompletionsUrl, apiKey, cleanModel)

        ConnectionDiagnosticResult(
            authOk = true,
            modelVerified = true,
            streamingSupported = streamOk,
            toolsSupported = toolsOk,
            visionSupported = false,
            latencyMs = latency,
            discoveredModels = discovered,
            summary = buildString {
                append("Connected (${resolved.host}) • $cleanModel (${latency}ms)")
                append(" • Stream: ${if (streamOk) "ON" else "OFF"}")
                append(" • Tools: ${if (toolsOk) "ON" else "OFF"}")
            },
            error = null,
        )
    }

    private fun probeStreaming(endpoint: String, apiKey: String, modelId: String): Boolean {
        return runCatching {
            val payload = JSONObject().apply {
                put("model", modelId)
                put("max_tokens", 6)
                put("stream", true)
                put(
                    "messages",
                    JSONArray().put(JSONObject().put("role", "user").put("content", "Ping")),
                )
            }
            val req = Request.Builder()
                .url(endpoint)
                .apply {
                    if (apiKey.isNotEmpty()) addHeader("Authorization", "Bearer $apiKey")
                }
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            baseHttpClient.newCall(req).execute().use { resp ->
                resp.isSuccessful && resp.header("Content-Type").orEmpty().contains("text/event-stream", true)
            }
        }.getOrDefault(false)
    }

    private fun probeToolCalling(endpoint: String, apiKey: String, modelId: String): Boolean {
        return runCatching {
            val toolDef = JSONObject().apply {
                put("type", "function")
                put(
                    "function",
                    JSONObject().apply {
                        put("name", "get_current_time")
                        put("description", "Get current device time")
                        put("parameters", JSONObject().put("type", "object").put("properties", JSONObject()))
                    },
                )
            }
            val payload = JSONObject().apply {
                put("model", modelId)
                put("max_tokens", 32)
                put("tools", JSONArray().put(toolDef))
                put("tool_choice", "auto")
                put(
                    "messages",
                    JSONArray().put(JSONObject().put("role", "user").put("content", "What time is it?")),
                )
            }
            val res = executeSimplePost(endpoint, apiKey, payload)
            res.isSuccess
        }.getOrDefault(false)
    }

    private data class SimplePostResult(val isSuccess: Boolean, val code: Int, val body: String)

    private fun executeSimplePost(endpoint: String, apiKey: String, payload: JSONObject): SimplePostResult {
        return try {
            val req = Request.Builder()
                .url(endpoint)
                .apply {
                    if (apiKey.isNotEmpty()) addHeader("Authorization", "Bearer $apiKey")
                }
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            baseHttpClient.newCall(req).execute().use { resp ->
                SimplePostResult(resp.isSuccessful, resp.code, resp.body?.string().orEmpty())
            }
        } catch (io: IOException) {
            SimplePostResult(false, -1, io.message ?: "Network error")
        }
    }

    private fun buildChatPayload(
        modelId: String,
        messages: List<AiMessage>,
        tools: List<AiToolDefinition>,
        stream: Boolean,
        allowVision: Boolean,
        allowAudio: Boolean,
        temperature: Double,
        maxTokens: Int,
    ): JSONObject {
        val msgArray = JSONArray()
        for (msg in messages) {
            val obj = JSONObject()
            obj.put("role", msg.role)

            if (msg.role == "tool" && msg.toolCallId != null) {
                obj.put("tool_call_id", msg.toolCallId)
                obj.put("content", msg.content.orEmpty())
            } else if ((allowVision && msg.imageBase64Jpeg != null) || (allowAudio && msg.audioBase64Wav != null)) {
                val parts = JSONArray()
                if (!msg.content.isNullOrBlank()) {
                    parts.put(JSONObject().put("type", "text").put("text", msg.content))
                }
                if (allowVision && msg.imageBase64Jpeg != null) {
                    parts.put(
                        JSONObject()
                            .put("type", "image_url")
                            .put(
                                "image_url",
                                JSONObject().put("url", "data:image/jpeg;base64,${msg.imageBase64Jpeg}"),
                            ),
                    )
                }
                if (allowAudio && msg.audioBase64Wav != null) {
                    parts.put(
                        JSONObject()
                            .put("type", "input_audio")
                            .put(
                                "input_audio",
                                JSONObject()
                                    .put("data", msg.audioBase64Wav)
                                    .put("format", "wav"),
                            ),
                    )
                }
                obj.put("content", parts)
            } else {
                if (msg.content != null) {
                    obj.put("content", msg.content)
                } else if (!msg.toolCalls.isNullOrEmpty()) {
                    obj.put("content", JSONObject.NULL)
                }
            }

            if (!msg.toolCalls.isNullOrEmpty()) {
                val tcArr = JSONArray()
                for (tc in msg.toolCalls) {
                    tcArr.put(
                        JSONObject()
                            .put("id", tc.id)
                            .put("type", "function")
                            .put(
                                "function",
                                JSONObject()
                                    .put("name", tc.name)
                                    .put("arguments", tc.argumentsJson),
                            ),
                    )
                }
                obj.put("tool_calls", tcArr)
            }

            msgArray.put(obj)
        }

        val root = JSONObject().apply {
            put("model", modelId)
            put("messages", msgArray)
            put("temperature", temperature)
            put("max_tokens", maxTokens)
            put("stream", stream)
        }

        if (tools.isNotEmpty()) {
            val toolsArr = JSONArray()
            for (tool in tools) {
                toolsArr.put(
                    JSONObject()
                        .put("type", "function")
                        .put(
                            "function",
                            JSONObject()
                                .put("name", tool.name)
                                .put("description", tool.description)
                                .put("parameters", toJsonValue(tool.parametersSchemaJson)),
                        ),
                )
            }
            root.put("tools", toolsArr)
            root.put("tool_choice", "auto")
        }

        return root
    }

    private fun toJsonValue(value: Any?): Any {
        return when (value) {
            null -> JSONObject.NULL
            is Map<*, *> -> JSONObject().apply {
                for ((k, v) in value) {
                    if (k != null) put(k.toString(), toJsonValue(v))
                }
            }
            is Collection<*> -> JSONArray().apply {
                for (item in value) put(toJsonValue(item))
            }
            else -> value
        }
    }

    private fun parseNonStreamingCompletion(rawJson: String): Pair<String, List<AiToolCall>> {
        val obj = JSONObject(rawJson)
        val choices = obj.optJSONArray("choices") ?: return "" to emptyList()
        if (choices.length() == 0) return "" to emptyList()
        val message = choices.getJSONObject(0).optJSONObject("message") ?: return "" to emptyList()
        val text = message.optSafeString("content")
        val toolCalls = mutableListOf<AiToolCall>()
        val tcArr = message.optJSONArray("tool_calls")
        if (tcArr != null) {
            for (i in 0 until tcArr.length()) {
                val tcObj = tcArr.getJSONObject(i)
                val fn = tcObj.optJSONObject("function") ?: continue
                toolCalls.add(
                    AiToolCall(
                        id = tcObj.optSafeString("id").ifBlank { "call_$i" },
                        name = fn.optSafeString("name"),
                        argumentsJson = fn.optSafeString("arguments").ifBlank { "{}" },
                    ),
                )
            }
        }
        return text to toolCalls
    }

    private fun JSONObject.optSafeString(key: String): String {
        return if (isNull(key)) "" else optString(key, "")
    }

    private fun mapHttpError(code: Int, modelId: String, rawBody: String): AiError {
        val safeBody = SensitiveDataFilter.redact(rawBody.take(300))
        return when {
            code == -1 -> AiError.NetworkError(safeBody)
            code == 401 || code == 403 -> AiError.Unauthorized(code, safeBody)
            code == 429 -> AiError.RateLimited(safeBody)
            code == 404 || (safeBody.contains("model", ignoreCase = true) && safeBody.contains("not found", true)) ->
                AiError.ModelNotFound(modelId, safeBody)
            code == 400 && safeBody.contains("tool", ignoreCase = true) ->
                AiError.GatewayRejectedFeature("tool_calling", safeBody)
            else -> AiError.Unexpected("HTTP $code: $safeBody")
        }
    }

    private class MutableToolCallBuilder {
        var id: String = ""
        var name: String = ""
        val arguments = StringBuilder()
    }
}
