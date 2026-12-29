package com.example.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GeminiGenerateResponse(
    @SerialName("candidates") val candidates: List<GeminiCandidate>? = null,
    @SerialName("usageMetadata") val usageMetadata: GeminiUsageMetadata? = null
) {
    fun firstAnswerText(): String? {
        return candidates
            ?.firstOrNull()
            ?.content
            ?.parts
            ?.firstOrNull { it.thought != true && !it.text.isNullOrBlank() }
            ?.text
    }
}

@Serializable
data class GeminiUsageMetadata(
    @SerialName("promptTokenCount") val promptTokenCount: Int = 0,
    @SerialName("candidatesTokenCount") val candidatesTokenCount: Int = 0,
    @SerialName("thoughtsTokenCount") val thoughtsTokenCount: Int = 0,
    @SerialName("totalTokenCount") val totalTokenCount: Int = 0
)

@Serializable
data class GeminiCandidate(
    @SerialName("content") val content: GeminiContentResponse? = null
)

@Serializable
data class GeminiContentResponse(
    @SerialName("parts") val parts: List<GeminiPartResponse>? = null
)

@Serializable
data class GeminiPartResponse(
    @SerialName("text") val text: String? = null,
    @SerialName("thought") val thought: Boolean? = null
)
