package com.example.data.remote.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class TopikGeneratedPayloadDto(
    @Json(name = "title") val title: String,
    @Json(name = "topic") val topic: String,
    @Json(name = "level") val level: String,
    @Json(name = "passage") val passage: String,
    @Json(name = "questions") val questions: List<GeminiQuestionItemDto>,
    @Json(name = "vocabulary") val vocabulary: List<GeminiVocabularyItemDto>? = null
)

@JsonClass(generateAdapter = true)
data class GeminiQuestionItemDto(
    @Json(name = "type") val type: String,
    @Json(name = "text") val text: String,
    @Json(name = "options") val options: List<String>,
    @Json(name = "correctAnswer") val correctAnswer: Int,
    @Json(name = "explanation") val explanation: String,
    @Json(name = "evidence") val evidence: String
)

@JsonClass(generateAdapter = true)
data class GeminiVocabularyItemDto(
    @Json(name = "word") val word: String,
    @Json(name = "translation") val translation: String,
    @Json(name = "transcription") val transcription: String? = null,
    @Json(name = "example") val example: String? = null,
    @Json(name = "exampleTranslation") val exampleTranslation: String? = null
)
