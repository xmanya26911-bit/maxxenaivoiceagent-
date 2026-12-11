package com.example.core.ai

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * OpenAI-compatible request/response models supporting BluesMinds
 * and any custom OpenAI-compatible provider or local LLM server.
 */
data class AiMessage(
    val role: String, // "system", "user", "assistant", "tool"
    val content: String? = null,
    val toolCalls: List<AiToolCall>? = null,
    val toolCallId: String? = null,
    val imageBase64Jpeg: String? = null,
    val audioBase64Wav: String? = null,
)

data class AiToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String,
)

data class AiToolDefinition(
    val name: String,
    val description: String,
    val parametersSchemaJson: Map<String, Any>,
)

sealed class AiStreamEvent {
    data class ContentDelta(val delta: String) : AiStreamEvent()
    data class ReasoningDelta(val delta: String) : AiStreamEvent()
    data class Completed(
        val fullText: String,
        val toolCalls: List<AiToolCall>,
        val usedStreaming: Boolean,
        val latencyMs: Long,
    ) : AiStreamEvent()
    data class Failed(val error: AiError) : AiStreamEvent()
}

sealed class AiError(val userMessage: String, val technicalDetail: String = "") {
    data object MissingApiKey : AiError("API key is not configured. Add your API key in AI Setup or switch to a key-free custom endpoint.")
    data class InvalidEndpoint(val detail: String) :
        AiError("Invalid AI Base URL: $detail", detail)
    data class Unauthorized(val code: Int, val detail: String) :
        AiError("Authentication failed (HTTP $code). Verify your API key for the configured Base URL.", detail)
    data class RateLimited(val detail: String) :
        AiError("Rate limit reached (HTTP 429). Please wait a moment and retry.", detail)
    data class ModelNotFound(val model: String, val detail: String) :
        AiError("Model '$model' was rejected or not found on the configured endpoint.", detail)
    data class GatewayRejectedFeature(val feature: String, val detail: String) :
        AiError("Gateway rejected $feature for this model.", detail)
    data class NetworkError(val detail: String) :
        AiError("Network timeout or unreachable endpoint: $detail", detail)
    data class Unexpected(val detail: String) :
        AiError("AI request failed: $detail", detail)
}

data class ConnectionDiagnosticResult(
    val authOk: Boolean,
    val modelVerified: Boolean,
    val streamingSupported: Boolean,
    val toolsSupported: Boolean,
    val visionSupported: Boolean,
    val latencyMs: Long,
    val summary: String,
    val discoveredModels: List<String> = emptyList(),
    val error: AiError? = null,
)

@JsonClass(generateAdapter = true)
data class OpenAiModelsResponse(
    @Json(name = "data") val data: List<OpenAiModelItem>? = null,
)

@JsonClass(generateAdapter = true)
data class OpenAiModelItem(
    @Json(name = "id") val id: String,
)
