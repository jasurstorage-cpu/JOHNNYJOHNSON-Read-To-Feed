package com.example.data.remote.ai

import com.example.data.SharedJsonProvider
import com.example.domain.model.Question
import com.example.domain.model.Reading
import com.example.domain.model.ReadingWithQuestions
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * Strict parser and validator for Pipeline #1 (Reading + 10 TOPIK Questions).
 * Enforces that:
 * 1. JSON conforms to [GeneratedReadingPayload]
 * 2. Passage is non-blank
 * 3. Exactly 10 questions are present
 * 4. All 10 canonical [TopikQuestionType] categories are covered
 * 5. Each question has 4 options and a valid 0..3 answer index
 */
class TopikReadingValidator(
    private val json: Json = SharedJsonProvider.json
) {
    fun parseAndValidate(rawJson: String, requestedLevel: TopikLevel): Result<ReadingWithQuestions> {
        return runCatching {
            val cleaned = cleanJsonFences(rawJson)
            val payload = json.decodeFromString<GeneratedReadingPayload>(cleaned)

            require(payload.title.isNotBlank()) { "Generated title is blank" }
            require(payload.passage.isNotBlank()) { "Generated passage is blank" }
            require(payload.questions.size == 10) {
                "Expected strictly 10 questions, but received ${payload.questions.size}"
            }

            val readingId = "reading-${UUID.randomUUID()}"
            val now = System.currentTimeMillis()

            val reading = Reading(
                id = readingId,
                title = payload.title.trim(),
                topic = payload.topic.trim(),
                level = TopikLevel.fromDisplayName(payload.level.ifBlank { requestedLevel.displayName }),
                passage = payload.passage.trim(),
                createdAt = now
            )

            val parsedTypes = mutableSetOf<TopikQuestionType>()
            val questions = payload.questions.mapIndexed { index, qDto ->
                val resolvedType = TopikQuestionType.entries.firstOrNull {
                    it.name.equals(qDto.type.trim(), ignoreCase = true)
                } ?: throw IllegalArgumentException("Unknown TOPIK question type: '${qDto.type}'")

                parsedTypes.add(resolvedType)

                require(qDto.options.size == 4) {
                    "Question ${index + 1} (${resolvedType.name}) must have 4 options, found ${qDto.options.size}"
                }
                require(qDto.correctAnswer in 0..3) {
                    "Question ${index + 1} (${resolvedType.name}) has invalid correctAnswer: ${qDto.correctAnswer}"
                }

                Question(
                    id = "$readingId-q${index + 1}",
                    readingId = readingId,
                    type = resolvedType,
                    text = qDto.text.trim(),
                    options = qDto.options.map { it.trim() },
                    correctAnswer = qDto.correctAnswer,
                    explanation = qDto.explanation.trim(),
                    evidence = qDto.evidence.trim()
                )
            }

            require(parsedTypes.size == 10 && parsedTypes == TopikQuestionType.entries.toSet()) {
                val missing = TopikQuestionType.entries.toSet() - parsedTypes
                "Missing required TOPIK question categories: $missing"
            }

            ReadingWithQuestions(
                reading = reading,
                questions = questions,
                userProgress = null
            )
        }
    }

    private fun parseAgent1Payload(
        cleanedJson: String,
        requestedLevel: TopikLevel,
        requestedTopic: String
    ): ReadingWithQuestions {
        val payload = json.decodeFromString<Agent1ArticlePayload>(cleanedJson)
        require(payload.articleTitle.isNotBlank()) { "Generated articleTitle is blank" }
        require(payload.articleBody.isNotBlank()) { "Generated articleBody is blank" }
        require(payload.questions.size == 10) {
            "Expected strictly 10 questions, but received ${payload.questions.size}"
        }

        val readingId = "reading-${UUID.randomUUID()}"
        val now = System.currentTimeMillis()

        val reading = Reading(
            id = readingId,
            title = payload.articleTitle.trim(),
            topic = requestedTopic.ifBlank { payload.articleTitle.trim() },
            level = requestedLevel,
            passage = payload.articleBody.trim(),
            createdAt = now
        )

        val defaultTypes = TopikQuestionType.entries
        val questions = payload.questions.mapIndexed { index, qDto ->
            require(qDto.options.size == 4) {
                "Question ${index + 1} must have 4 options, found ${qDto.options.size}"
            }
            require(qDto.correctOptionIndex in 0..3) {
                "Question ${index + 1} has invalid correctOptionIndex: ${qDto.correctOptionIndex}"
            }
            Question(
                id = "$readingId-q${qDto.id}",
                readingId = readingId,
                type = defaultTypes[index % defaultTypes.size],
                text = qDto.questionText.trim(),
                options = qDto.options.map { it.trim() },
                correctAnswer = qDto.correctOptionIndex,
                explanation = "",
                evidence = ""
            )
        }

        return ReadingWithQuestions(
            reading = reading,
            questions = questions,
            userProgress = null
        )
    }

    internal fun cleanJsonFences(raw: String): String {
        var trimmed = raw.trim()
        if (trimmed.startsWith("```json")) {
            trimmed = trimmed.removePrefix("```json")
        } else if (trimmed.startsWith("```")) {
            trimmed = trimmed.removePrefix("```")
        }
        if (trimmed.endsWith("```")) {
            trimmed = trimmed.removeSuffix("```")
        }
        return trimmed.trim()
    }
}
