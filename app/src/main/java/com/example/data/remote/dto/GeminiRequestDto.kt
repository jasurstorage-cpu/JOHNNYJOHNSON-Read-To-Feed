package com.example.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GeminiGenerateRequest(
    @SerialName("contents") val contents: List<GeminiContent>,
    @SerialName("systemInstruction") val systemInstruction: GeminiContent? = null,
    @SerialName("generationConfig") val generationConfig: GeminiGenerationConfig? = null
)

@Serializable
data class GeminiContent(
    @SerialName("parts") val parts: List<GeminiPart>,
    @SerialName("role") val role: String = "user"
)

@Serializable
data class GeminiPart(
    @SerialName("text") val text: String
)

@Serializable
data class GeminiThinkingConfig(
    @SerialName("thinkingLevel") val thinkingLevel: String? = null,
    @SerialName("thinkingBudget") val thinkingBudget: Int? = null
)

@Serializable
data class GeminiGenerationConfig(
    @SerialName("responseMimeType") val responseMimeType: String = "application/json",
    @SerialName("temperature") val temperature: Double = 0.4,
    @SerialName("maxOutputTokens") val maxOutputTokens: Int? = null,
    @SerialName("thinkingConfig") val thinkingConfig: GeminiThinkingConfig? = null
)
