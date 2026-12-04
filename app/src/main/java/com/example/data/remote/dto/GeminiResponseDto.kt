package com.example.data.remote.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class GeminiGenerateResponse(
    @Json(name = "candidates") val candidates: List<GeminiCandidate>? = null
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

@JsonClass(generateAdapter = true)
data class GeminiCandidate(
    @Json(name = "content") val content: GeminiContentResponse? = null
)

@JsonClass(generateAdapter = true)
data class GeminiContentResponse(
    @Json(name = "parts") val parts: List<GeminiPartResponse>? = null
)

@JsonClass(generateAdapter = true)
data class GeminiPartResponse(
    @Json(name = "text") val text: String? = null,
    @Json(name = "thought") val thought: Boolean? = null
)
