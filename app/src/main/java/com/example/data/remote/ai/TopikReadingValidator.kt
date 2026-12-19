package com.example.data.remote.ai

import com.example.data.SharedJsonProvider
import com.example.domain.model.Question
import com.example.domain.model.Reading
import com.example.domain.model.ReadingWithQuestions
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.UUID

/**
 * Strict parser and validator for Agent 1 (Reading + 10 TOPIK Questions).
 * Enforces that:
 * 1. JSON conforms to [GeneratedReadingPayload]
 * 2. Title and passage are non-blank
 * 3. Exactly 10 questions are present covering all 10 canonical [TopikQuestionType] categories
 * 4. Each question has non-blank text, 4 distinct non-blank options, 0..3 answer index, and non-blank evidence
 * 5. Explanation is optional (populated later by Agent 2)
 * 6. Marker-based SENTENCE_INSERTION questions reference markers that all exist in the passage
 * 7. Lettered blank questions ([ ㉮ ], [ ㉯ ]) appear in the passage and do not leak the answer adjacent to the blank
 */
class TopikReadingValidator(
    private val json: Json = SharedJsonProvider.json
) {
    fun parseAndValidate(rawJson: String, requestedLevel: TopikLevel): Result<ReadingWithQuestions> {
        return try {
            val cleaned = cleanJsonFences(rawJson)
            val payload = json.decodeFromString<GeneratedReadingPayload>(cleaned)

            require(payload.title.isNotBlank()) { "Generated title is blank" }
            require(payload.passage.isNotBlank()) { "Generated passage is blank" }
            require(payload.questions.size == 10) {
                "Expected strictly 10 questions, but received ${payload.questions.size}"
            }

            val readingId = "reading-${UUID.randomUUID()}"
            val now = System.currentTimeMillis()

            require(payload.level.isNotBlank()) { "Generated level is blank" }
            val trimmedLevel = payload.level.trim()
            val normalizedLevel = trimmedLevel.replace('-', '–')
            val matchedLevel = TopikLevel.entries.firstOrNull {
                it.displayName.equals(normalizedLevel, ignoreCase = true) ||
                    it.name.equals(trimmedLevel, ignoreCase = true)
            } ?: throw IllegalArgumentException("Unrecognized TOPIK level: '${payload.level}'")
            require(matchedLevel == requestedLevel) {
                "Generated level '${payload.level}' does not match requested level '${requestedLevel.displayName}'"
            }
            val resolvedLevel = matchedLevel

            val reading = Reading(
                id = readingId,
                title = payload.title.trim(),
                topic = payload.topic.trim(),
                level = resolvedLevel,
                passage = payload.passage.trim(),
                createdAt = now
            )

            val parsedTypes = mutableSetOf<TopikQuestionType>()
            val questions = payload.questions.mapIndexed { index, qDto ->
                val resolvedType = TopikQuestionType.entries.firstOrNull {
                    it.name.equals(qDto.type.trim(), ignoreCase = true)
                } ?: throw IllegalArgumentException("Unknown TOPIK question type: '${qDto.type}'")

                parsedTypes.add(resolvedType)

                val trimmedText = qDto.text.trim()
                require(trimmedText.isNotBlank()) {
                    "Question ${index + 1} (${resolvedType.name}) text is blank"
                }

                require(qDto.options.size == 4) {
                    "Question ${index + 1} (${resolvedType.name}) must have 4 options, found ${qDto.options.size}"
                }
                val trimmedOptions = qDto.options.map { it.trim() }
                require(trimmedOptions.all { it.isNotBlank() }) {
                    "Question ${index + 1} (${resolvedType.name}) contains blank options"
                }
                require(trimmedOptions.distinct().size == 4) {
                    "Question ${index + 1} (${resolvedType.name}) options must be distinct"
                }

                require(qDto.correctAnswer in 0..3) {
                    "Question ${index + 1} (${resolvedType.name}) has invalid correctAnswer: ${qDto.correctAnswer}"
                }

                val trimmedEvidence = qDto.evidence.trim()
                require(trimmedEvidence.isNotBlank()) {
                    "Question ${index + 1} (${resolvedType.name}) evidence is blank"
                }

                validateQuestionIntegrity(
                    index = index,
                    type = resolvedType,
                    passage = reading.passage,
                    questionText = trimmedText,
                    options = trimmedOptions,
                    correctAnswer = qDto.correctAnswer
                )

                Question(
                    id = "$readingId-q${index + 1}",
                    readingId = readingId,
                    type = resolvedType,
                    text = trimmedText,
                    options = trimmedOptions,
                    correctAnswer = qDto.correctAnswer,
                    explanation = qDto.explanation.trim(),
                    evidence = trimmedEvidence
                )
            }

            require(parsedTypes.size == 10 && parsedTypes == TopikQuestionType.entries.toSet()) {
                val missing = TopikQuestionType.entries.toSet() - parsedTypes
                "Missing required TOPIK question categories: $missing"
            }

            Result.success(
                ReadingWithQuestions(
                    reading = reading,
                    questions = questions,
                    userProgress = null
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal fun cleanJsonFences(raw: String): String {
        var trimmed = raw.trim()
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower.startsWith("```json")) {
            trimmed = trimmed.substring(7)
        } else if (trimmed.startsWith("```")) {
            trimmed = trimmed.substring(3)
        }
        if (trimmed.endsWith("```")) {
            trimmed = trimmed.removeSuffix("```")
        }
        trimmed = trimmed.trim()
        val extracted = extractOutermostJsonObject(trimmed)
        return extracted ?: trimmed
    }

    private fun extractOutermostJsonObject(text: String): String? {
        val start = text.indexOf('{')
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escape = false
        for (i in start until text.length) {
            val ch = text[i]
            if (escape) {
                escape = false
                continue
            }
            if (ch == '\\' && inString) {
                escape = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (ch == '{') {
                    depth++
                } else if (ch == '}') {
                    depth--
                    if (depth == 0) {
                        return text.substring(start, i + 1)
                    }
                }
            }
        }
        return null
    }

    private fun validateQuestionIntegrity(
        index: Int,
        type: TopikQuestionType,
        passage: String,
        questionText: String,
        options: List<String>,
        correctAnswer: Int
    ) {
        if (type == TopikQuestionType.SENTENCE_INSERTION) {
            val isMarkerQuestion = options.all { opt -> INSERTION_MARKERS.any { opt.contains(it) } }
            if (isMarkerQuestion) {
                val missingMarkers = INSERTION_MARKERS.filterNot { passage.contains(it) }
                require(missingMarkers.isEmpty()) {
                    "Question ${index + 1} (SENTENCE_INSERTION) passage is missing markers: $missingMarkers"
                }
            }
        }

        if (type == TopikQuestionType.GRAMMAR_AND_EXPRESSION || type == TopikQuestionType.BLANK_INFERENCE) {
            val answer = options[correctAnswer]
            for (marker in BLANK_MARKERS) {
                val referencedInQuestion = questionText.contains(marker)
                val presentInPassage = passage.contains(marker)
                if (referencedInQuestion) {
                    require(presentInPassage) {
                        "Question ${index + 1} (${type.name}) references blank marker '$marker' missing from passage"
                    }
                }
                if (presentInPassage) {
                    require(!hasAdjacentSpoiler(passage, marker, answer)) {
                        "Question ${index + 1} (${type.name}) leaks answer next to blank marker '$marker' in passage"
                    }
                }
                if (referencedInQuestion) {
                    require(!hasAdjacentSpoiler(questionText, marker, answer)) {
                        "Question ${index + 1} (${type.name}) leaks answer next to blank marker '$marker' in question text"
                    }
                }
            }
        }
    }

    private fun hasAdjacentSpoiler(text: String, marker: String, correctOption: String): Boolean {
        val cleanAnswer = correctOption.trim()
        if (cleanAnswer.length < 2) return false
        val escapedMarker = Regex.escape(marker)
        val escapedAnswer = Regex.escape(cleanAnswer)
        val gap = """[\s\[\]()（）“”"'‘’,.:;·]*"""
        val spoilerBefore = Regex(
            """$escapedAnswer$gap\[\s*$escapedMarker\s*\]|$escapedAnswer$gap\(\s*$escapedMarker\s*\)|$escapedAnswer[\s,.:;·]+$escapedMarker"""
        )
        val spoilerAfter = Regex(
            """\[\s*$escapedMarker\s*\]$gap$escapedAnswer|\(\s*$escapedMarker\s*\)$gap$escapedAnswer|$escapedMarker[\s,.:;·]+$escapedAnswer"""
        )
        return spoilerBefore.containsMatchIn(text) || spoilerAfter.containsMatchIn(text)
    }

    private companion object {
        val INSERTION_MARKERS = listOf("㉠", "㉡", "㉢", "㉣")
        val BLANK_MARKERS = listOf("㉮", "㉯")
    }
}
