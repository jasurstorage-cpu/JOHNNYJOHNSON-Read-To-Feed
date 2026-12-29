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
import kotlin.math.max
import kotlin.math.min

enum class QualitySeverity {
    HARD_ERROR,
    SEMANTIC_WARNING
}

data class QualityIssue(
    val code: String,
    val severity: QualitySeverity,
    val message: String,
    val questionIndex: Int? = null,
    val type: TopikQuestionType? = null
)

data class QualityValidationReport(
    val hardErrors: List<QualityIssue> = emptyList(),
    val semanticWarnings: List<QualityIssue> = emptyList()
) {
    val hasHardErrors: Boolean get() = hardErrors.isNotEmpty()
    val isClean: Boolean get() = hardErrors.isEmpty() && semanticWarnings.isEmpty()

    /** Indices of questions with blocking defects suitable for targeted regeneration. */
    val defectiveQuestionIndices: Set<Int>
        get() = hardErrors.mapNotNull { it.questionIndex }.toSet()

    /** Indices of questions with semantic warnings suitable for blind-solve verification. */
    val suspiciousQuestionIndices: Set<Int>
        get() = semanticWarnings.mapNotNull { it.questionIndex }.toSet()
}

data class DetailedValidationResult(
    val readingWithQuestions: ReadingWithQuestions,
    val report: QualityValidationReport
)

/**
 * Parser, anti-spoiler validator, quality analyzer, and answer-position balancer
 * for Agent 1 (Reading + 10 TOPIK II Questions).
 */
class TopikReadingValidator(
    private val json: Json = SharedJsonProvider.json
) {
    /**
     * Backwards-compatible strict structural & active anti-spoiler validator.
     * Use [validateDetailed] when you also need full strict-format checks and semantic warnings.
     */
    fun parseAndValidate(rawJson: String, requestedLevel: TopikLevel): Result<ReadingWithQuestions> {
        return validateDetailed(
            rawJson = rawJson,
            requestedLevel = requestedLevel,
            strictExamFormat = false
        ).fold(
            onSuccess = { detailed ->
                if (detailed.report.hasHardErrors) {
                    Result.failure(IllegalArgumentException(detailed.report.hardErrors.first().message))
                } else {
                    Result.success(detailed.readingWithQuestions)
                }
            },
            onFailure = { Result.failure(it) }
        )
    }

    /**
     * Parses Agent 1 JSON and produces both the validated [ReadingWithQuestions] and a structured
     * [QualityValidationReport] separating blocking [QualitySeverity.HARD_ERROR]s from soft
     * [QualitySeverity.SEMANTIC_WARNING]s.
     *
     * Note: Fatal JSON/schema failures (unparseable JSON, missing level/title/passage, wrong question
     * count, duplicate options) return [Result.failure]. Per-question marker, anti-spoiler, and
     * semantic defects are captured in [QualityValidationReport] so callers can run targeted repair
     * or blind-solve verification without discarding an otherwise valid passage.
     */
    fun validateDetailed(
        rawJson: String,
        requestedLevel: TopikLevel,
        strictExamFormat: Boolean = true
    ): Result<DetailedValidationResult> {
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

            val reading = Reading(
                id = readingId,
                title = payload.title.trim(),
                topic = payload.topic.trim(),
                level = matchedLevel,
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

            val aggregate = ReadingWithQuestions(
                reading = reading,
                questions = questions,
                userProgress = null
            )
            val report = validateQuality(aggregate, strictExamFormat = strictExamFormat)
            Result.success(DetailedValidationResult(aggregate, report))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Validates a single replacement [GeneratedQuestionPayload] against an existing [passage]
     * during targeted defective-question repair.
     */
    fun validateReplacementQuestion(
        readingId: String,
        index: Int,
        passage: String,
        qDto: GeneratedQuestionPayload,
        expectedType: TopikQuestionType,
        strictExamFormat: Boolean = true
    ): Result<Question> {
        return try {
            val resolvedType = TopikQuestionType.entries.firstOrNull {
                it.name.equals(qDto.type.trim(), ignoreCase = true)
            } ?: return Result.failure(IllegalArgumentException("Unknown question type: '${qDto.type}'"))
            require(resolvedType == expectedType) {
                "Expected replacement type ${expectedType.name}, got ${resolvedType.name}"
            }
            val trimmedText = qDto.text.trim()
            require(trimmedText.isNotBlank()) { "Replacement ${expectedType.name} text is blank" }
            require(qDto.options.size == 4) { "Replacement ${expectedType.name} must have 4 options" }
            val trimmedOptions = qDto.options.map { it.trim() }
            require(trimmedOptions.all { it.isNotBlank() } && trimmedOptions.distinct().size == 4) {
                "Replacement ${expectedType.name} options must be 4 distinct non-blank strings"
            }
            require(qDto.correctAnswer in 0..3) { "Replacement ${expectedType.name} invalid correctAnswer" }
            val trimmedEvidence = qDto.evidence.trim()
            require(trimmedEvidence.isNotBlank()) { "Replacement ${expectedType.name} evidence is blank" }

            val candidate = Question(
                id = "$readingId-q${index + 1}",
                readingId = readingId,
                type = resolvedType,
                text = trimmedText,
                options = trimmedOptions,
                correctAnswer = qDto.correctAnswer,
                explanation = qDto.explanation.trim(),
                evidence = trimmedEvidence
            )
            val issues = mutableListOf<QualityIssue>()
            validateSingleQuestion(
                index = index,
                question = candidate,
                passage = passage,
                strictExamFormat = strictExamFormat,
                outIssues = issues
            )
            val firstHard = issues.firstOrNull { it.severity == QualitySeverity.HARD_ERROR }
            if (firstHard != null) {
                Result.failure(IllegalArgumentException(firstHard.message))
            } else {
                Result.success(candidate)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Runs all local anti-spoiler, marker-ordering, distractor-quality, semantic-overlap,
     * paraphrasing, and evidence-consistency checks against [aggregate].
     */
    fun validateQuality(
        aggregate: ReadingWithQuestions,
        strictExamFormat: Boolean = true
    ): QualityValidationReport {
        val passage = aggregate.reading.passage
        val questions = aggregate.questions
        val issues = mutableListOf<QualityIssue>()

        questions.forEachIndexed { index, q ->
            validateSingleQuestion(
                index = index,
                question = q,
                passage = passage,
                strictExamFormat = strictExamFormat,
                outIssues = issues
            )
        }

        checkDuplicateAndOverlappingQuestions(questions, issues)
        checkAnswerPositionBalance(questions, issues)

        return QualityValidationReport(
            hardErrors = issues.filter { it.severity == QualitySeverity.HARD_ERROR },
            semanticWarnings = issues.filter { it.severity == QualitySeverity.SEMANTIC_WARNING }
        )
    }

    /**
     * Balances `correctAnswer` positions across indices 0..3 for shuffleable questions while
     * strictly preserving option ordering on marker-based questions (e.g., SENTENCE_INSERTION
     * `["㉠", "㉡", "㉢", "㉣"]`).
     */
    fun balanceCorrectAnswerPositions(questions: List<Question>): List<Question> {
        val counts = IntArray(4)
        questions.forEach { if (it.correctAnswer in 0..3) counts[it.correctAnswer]++ }
        val maxCount = counts.maxOrNull() ?: 0
        val minCount = counts.minOrNull() ?: 0
        if (maxCount <= 3 && minCount >= 1) {
            return questions
        }

        val fixedCounts = IntArray(4)
        val isFixed = questions.map { isMarkerLockedQuestion(it) }
        questions.forEachIndexed { i, q ->
            if (isFixed[i] && q.correctAnswer in 0..3) {
                fixedCounts[q.correctAnswer]++
            }
        }

        val workingCounts = fixedCounts.copyOf()
        return questions.mapIndexed { idx, q ->
            if (isFixed[idx]) {
                q
            } else {
                val targetSlot = workingCounts.indices.minByOrNull { slot ->
                    workingCounts[slot] * 10 + ((slot + idx) % 4)
                } ?: q.correctAnswer
                workingCounts[targetSlot]++
                if (targetSlot == q.correctAnswer) {
                    q
                } else {
                    val rotated = q.options.toMutableList()
                    val temp = rotated[targetSlot]
                    rotated[targetSlot] = rotated[q.correctAnswer]
                    rotated[q.correctAnswer] = temp
                    q.copy(options = rotated, correctAnswer = targetSlot)
                }
            }
        }
    }

    private fun isMarkerLockedQuestion(question: Question): Boolean {
        return question.type == TopikQuestionType.SENTENCE_INSERTION &&
            question.options.all { opt -> INSERTION_MARKERS.any { opt.contains(it) } }
    }

    private fun validateSingleQuestion(
        index: Int,
        question: Question,
        passage: String,
        strictExamFormat: Boolean,
        outIssues: MutableList<QualityIssue>
    ) {
        val type = question.type
        val qNum = index + 1
        val answer = question.options[question.correctAnswer]

        when (type) {
            TopikQuestionType.SENTENCE_INSERTION -> {
                val isMarkerOptions = question.options.all { opt ->
                    INSERTION_MARKERS.any { opt.contains(it) }
                }
                if (strictExamFormat && !isMarkerOptions) {
                    outIssues.add(
                        QualityIssue(
                            code = "INSERTION_OPTIONS_FORMAT",
                            severity = QualitySeverity.HARD_ERROR,
                            message = "Question $qNum (SENTENCE_INSERTION) must use marker options ㉠..㉣",
                            questionIndex = index,
                            type = type
                        )
                    )
                }
                if (isMarkerOptions) {
                    val missingMarkers = INSERTION_MARKERS.filterNot { passage.contains(it) }
                    if (missingMarkers.isNotEmpty()) {
                        outIssues.add(
                            QualityIssue(
                                code = "INSERTION_MISSING_MARKERS",
                                severity = QualitySeverity.HARD_ERROR,
                                message = "Question $qNum (SENTENCE_INSERTION) passage is missing markers: $missingMarkers",
                                questionIndex = index,
                                type = type
                            )
                        )
                    } else {
                        val positions = INSERTION_MARKERS.map { passage.indexOf(it) }
                        if (positions != positions.sorted() || positions.distinct().size != 4) {
                            outIssues.add(
                                QualityIssue(
                                    code = "INSERTION_MARKER_ORDER",
                                    severity = QualitySeverity.HARD_ERROR,
                                    message = "Question $qNum (SENTENCE_INSERTION) markers ㉠..㉣ must appear strictly in ascending order in passage",
                                    questionIndex = index,
                                    type = type
                                )
                            )
                        }
                    }
                    // Verify target sentence is NOT still printed verbatim in the passage
                    val targetSentence = extractInsertionTargetSentence(question.text)
                    if (targetSentence != null && containsNormalizedSnippet(passage, targetSentence)) {
                        outIssues.add(
                            QualityIssue(
                                code = "INSERTION_TARGET_NOT_REMOVED",
                                severity = QualitySeverity.HARD_ERROR,
                                message = "Question $qNum (SENTENCE_INSERTION) target sentence is still visible inside the passage",
                                questionIndex = index,
                                type = type
                            )
                        )
                    }
                }
            }

            TopikQuestionType.SENTENCE_ORDERING -> {
                val presentLabels = ORDER_LABELS.filter { question.text.contains(it) }
                val usesOrderLabels = presentLabels.isNotEmpty()
                if (strictExamFormat && presentLabels.size != 4) {
                    outIssues.add(
                        QualityIssue(
                            code = "ORDERING_MISSING_LABELS",
                            severity = QualitySeverity.HARD_ERROR,
                            message = "Question $qNum (SENTENCE_ORDERING) must contain all 4 mini-passage labels (가)..(라)",
                            questionIndex = index,
                            type = type
                        )
                    )
                } else if (usesOrderLabels && presentLabels.size != 4) {
                    outIssues.add(
                        QualityIssue(
                            code = "ORDERING_INCOMPLETE_LABELS",
                            severity = QualitySeverity.HARD_ERROR,
                            message = "Question $qNum (SENTENCE_ORDERING) is missing labels: ${ORDER_LABELS - presentLabels.toSet()}",
                            questionIndex = index,
                            type = type
                        )
                    )
                }
                if (presentLabels.size == 4) {
                    val invalidPermutations = question.options.any { opt ->
                        extractOrderSequence(opt)?.toSet() != ORDER_CHARS.toSet()
                    }
                    if (invalidPermutations) {
                        outIssues.add(
                            QualityIssue(
                                code = "ORDERING_INVALID_OPTIONS",
                                severity = QualitySeverity.HARD_ERROR,
                                message = "Question $qNum (SENTENCE_ORDERING) options must be permutations of (가), (나), (다), (라)",
                                questionIndex = index,
                                type = type
                            )
                        )
                    }
                    val sentencesByLabel = extractOrderingSentences(question.text)
                    val correctOrder = extractOrderSequence(answer)
                    if (correctOrder != null && sentencesByLabel.size == 4) {
                        if (isSequenceLeakedInPassage(passage, correctOrder, sentencesByLabel)) {
                            outIssues.add(
                                QualityIssue(
                                    code = "ORDERING_SEQUENCE_LEAKED",
                                    severity = QualitySeverity.HARD_ERROR,
                                    message = "Question $qNum (SENTENCE_ORDERING) correct sequence is visible in the main reading passage",
                                    questionIndex = index,
                                    type = type
                                )
                            )
                        }
                    }
                }
            }

            TopikQuestionType.GRAMMAR_AND_EXPRESSION,
            TopikQuestionType.BLANK_INFERENCE -> {
                val expectedMarker = if (type == TopikQuestionType.BLANK_INFERENCE) "㉯" else "㉮"
                val anyReferencedInQuestion = BLANK_MARKERS.any { question.text.contains(it) }
                if (strictExamFormat && !passage.contains(expectedMarker)) {
                    outIssues.add(
                        QualityIssue(
                            code = "BLANK_MARKER_MISSING",
                            severity = QualitySeverity.HARD_ERROR,
                            message = "Question $qNum (${type.name}) passage is missing blank marker '[ $expectedMarker ]'",
                            questionIndex = index,
                            type = type
                        )
                    )
                }
                for (marker in BLANK_MARKERS) {
                    val referencedInQuestion = question.text.contains(marker)
                    val presentInPassage = passage.contains(marker)
                    if (referencedInQuestion && !presentInPassage) {
                        outIssues.add(
                            QualityIssue(
                                code = "BLANK_MARKER_MISSING_IN_PASSAGE",
                                severity = QualitySeverity.HARD_ERROR,
                                message = "Question $qNum (${type.name}) references blank marker '$marker' missing from passage",
                                questionIndex = index,
                                type = type
                            )
                        )
                    }
                    if (presentInPassage) {
                        if (hasAdjacentSpoiler(passage, marker, answer)) {
                            outIssues.add(
                                QualityIssue(
                                    code = "BLANK_ADJACENT_SPOILER_PASSAGE",
                                    severity = QualitySeverity.HARD_ERROR,
                                    message = "Question $qNum (${type.name}) leaks answer next to blank marker '$marker' in passage",
                                    questionIndex = index,
                                    type = type
                                )
                            )
                        } else if (hasDistantAnswerLeak(passage, answer)) {
                            outIssues.add(
                                QualityIssue(
                                    code = "BLANK_DISTANT_SPOILER_PASSAGE",
                                    severity = QualitySeverity.HARD_ERROR,
                                    message = "Question $qNum (${type.name}) reveals the missing answer elsewhere in the passage",
                                    questionIndex = index,
                                    type = type
                                )
                            )
                        }
                    }
                    if (referencedInQuestion && hasAdjacentSpoiler(question.text, marker, answer)) {
                        outIssues.add(
                            QualityIssue(
                                code = "BLANK_ADJACENT_SPOILER_QUESTION",
                                severity = QualitySeverity.HARD_ERROR,
                                message = "Question $qNum (${type.name}) leaks answer next to blank marker '$marker' in question text",
                                questionIndex = index,
                                type = type
                            )
                        )
                    }
                }
                if (strictExamFormat && !anyReferencedInQuestion) {
                    outIssues.add(
                        QualityIssue(
                            code = "BLANK_CONTEXT_NOT_IN_QUESTION",
                            severity = QualitySeverity.SEMANTIC_WARNING,
                            message = "Question $qNum (${type.name}) should include the context sentence with '[ $expectedMarker ]'",
                            questionIndex = index,
                            type = type
                        )
                    )
                }
            }

            TopikQuestionType.UNDERLINED_MEANING -> {
                val underlinedSpans = UNDERLINE_REGEX.findAll(passage)
                    .map { it.groupValues[1].trim() }
                    .filter { it.isNotBlank() }
                    .toList()
                val textClaimsUnderline = question.text.contains("밑줄") || question.text.contains("<u>")
                if (underlinedSpans.isEmpty()) {
                    if (strictExamFormat || textClaimsUnderline) {
                        outIssues.add(
                            QualityIssue(
                                code = "UNDERLINED_MISSING_TAG",
                                severity = QualitySeverity.HARD_ERROR,
                                message = "Question $qNum (UNDERLINED_MEANING) requires a <u>...</u> target expression in passage",
                                questionIndex = index,
                                type = type
                            )
                        )
                    }
                } else {
                    val normalizedQ = compactText(question.text)
                    val matchedSpan = underlinedSpans.any { span ->
                        val compactSpan = compactText(span)
                        compactSpan.isNotEmpty() && (
                            normalizedQ.contains(compactSpan) ||
                                tokenJaccard(span, question.text) >= 0.35
                            )
                    }
                    if (!matchedSpan) {
                        outIssues.add(
                            QualityIssue(
                                code = "UNDERLINED_MISMATCH",
                                severity = QualitySeverity.SEMANTIC_WARNING,
                                message = "Question $qNum (UNDERLINED_MEANING) does not reference the underlined <u>...</u> span in passage",
                                questionIndex = index,
                                type = type
                            )
                        )
                    }
                }
            }

            TopikQuestionType.DETAIL_MATCH -> {
                val compactPassage = compactText(stripHtml(passage))
                val answerVerbatimLen = longestCommonSubstringLength(compactText(answer), compactPassage)
                val distractorMaxLen = question.options.filterIndexed { i, _ -> i != question.correctAnswer }
                    .maxOfOrNull { longestCommonSubstringLength(compactText(it), compactPassage) } ?: 0
                if (answerVerbatimLen >= 18 && answerVerbatimLen >= distractorMaxLen + 8) {
                    outIssues.add(
                        QualityIssue(
                            code = "DETAIL_MATCH_VERBATIM_COPY",
                            severity = QualitySeverity.SEMANTIC_WARNING,
                            message = "Question $qNum (DETAIL_MATCH) correct option copies passage text verbatim instead of paraphrasing",
                            questionIndex = index,
                            type = type
                        )
                    )
                }
            }

            TopikQuestionType.LOGICAL_REASONING -> {
                val overlap = evidencePassageOverlap(question.evidence, passage)
                if (overlap < 0.25 && question.evidence.length >= 6) {
                    outIssues.add(
                        QualityIssue(
                            code = "LOGICAL_REASONING_WEAK_EVIDENCE",
                            severity = QualitySeverity.SEMANTIC_WARNING,
                            message = "Question $qNum (LOGICAL_REASONING) evidence does not clearly match the passage",
                            questionIndex = index,
                            type = type
                        )
                    )
                }
            }

            else -> Unit
        }

        // General distractor & evidence quality checks (skip marker-only options)
        if (!isMarkerLockedQuestion(question) && type != TopikQuestionType.SENTENCE_ORDERING) {
            checkSuspiciousDistractors(index, question, outIssues)
            checkOptionLengthSkew(index, question, outIssues)
        }

        if (type != TopikQuestionType.SENTENCE_ORDERING && type != TopikQuestionType.LOGICAL_REASONING) {
            val cleanEvidence = question.evidence.trim()
            if (cleanEvidence.length >= 10 && evidencePassageOverlap(cleanEvidence, passage) < 0.20) {
                outIssues.add(
                    QualityIssue(
                        code = "EVIDENCE_NOT_GROUNDED",
                        severity = QualitySeverity.SEMANTIC_WARNING,
                        message = "Question $qNum (${type.name}) evidence quote shows low overlap with the passage",
                        questionIndex = index,
                        type = type
                    )
                )
            }
        }
    }

    private fun checkSuspiciousDistractors(
        index: Int,
        question: Question,
        outIssues: MutableList<QualityIssue>
    ) {
        val correctText = question.options[question.correctAnswer]
        val correctHasExtreme = EXTREME_DISTRACTOR_MARKERS.any { correctText.contains(it) }
        val flaggedDistractors = question.options.filterIndexed { i, opt ->
            i != question.correctAnswer && EXTREME_DISTRACTOR_MARKERS.any { opt.contains(it) }
        }
        if (flaggedDistractors.isNotEmpty() && !correctHasExtreme) {
            outIssues.add(
                QualityIssue(
                    code = "SUSPICIOUS_DISTRACTOR_EXTREME",
                    severity = QualitySeverity.SEMANTIC_WARNING,
                    message = "Question ${index + 1} (${question.type.name}) contains extreme giveaway words only in wrong options",
                    questionIndex = index,
                    type = question.type
                )
            )
        }
    }

    private fun checkOptionLengthSkew(
        index: Int,
        question: Question,
        outIssues: MutableList<QualityIssue>
    ) {
        val lengths = question.options.map { compactText(it).length }
        val minLen = lengths.minOrNull() ?: return
        val maxLen = lengths.maxOrNull() ?: return
        if (minLen > 0 && maxLen - minLen >= 14 && maxLen.toDouble() / minLen.toDouble() > 2.8) {
            outIssues.add(
                QualityIssue(
                    code = "OPTION_LENGTH_SKEW",
                    severity = QualitySeverity.SEMANTIC_WARNING,
                    message = "Question ${index + 1} (${question.type.name}) has noticeably skewed option lengths ($minLen..$maxLen chars)",
                    questionIndex = index,
                    type = question.type
                )
            )
        }
    }

    private fun checkDuplicateAndOverlappingQuestions(
        questions: List<Question>,
        outIssues: MutableList<QualityIssue>
    ) {
        for (i in questions.indices) {
            for (j in i + 1 until questions.size) {
                val a = questions[i]
                val b = questions[j]
                val textSim = tokenJaccard(a.text, b.text)
                val sameNormText = compactText(a.text) == compactText(b.text)
                if ((sameNormText || textSim >= 0.80) && compactText(a.text).length >= 8) {
                    outIssues.add(
                        QualityIssue(
                            code = "DUPLICATE_QUESTION_TEXT",
                            severity = QualitySeverity.SEMANTIC_WARNING,
                            message = "Questions ${i + 1} (${a.type.name}) and ${j + 1} (${b.type.name}) have duplicate/near-duplicate wording",
                            questionIndex = j,
                            type = b.type
                        )
                    )
                    continue
                }

                if (a.type in OVERLAP_SENSITIVE_TYPES && b.type in OVERLAP_SENSITIVE_TYPES) {
                    val correctOptSim = tokenJaccard(
                        a.options[a.correctAnswer],
                        b.options[b.correctAnswer]
                    )
                    val optionSetSim = tokenJaccard(
                        a.options.joinToString(" "),
                        b.options.joinToString(" ")
                    )
                    if (correctOptSim >= 0.55 || optionSetSim >= 0.50) {
                        outIssues.add(
                            QualityIssue(
                                code = "SEMANTIC_CATEGORY_OVERLAP",
                                severity = QualitySeverity.SEMANTIC_WARNING,
                                message = "Questions ${i + 1} (${a.type.name}) and ${j + 1} (${b.type.name}) appear semantically redundant",
                                questionIndex = j,
                                type = b.type
                            )
                        )
                    }
                }
            }
        }
    }

    private fun checkAnswerPositionBalance(
        questions: List<Question>,
        outIssues: MutableList<QualityIssue>
    ) {
        val counts = IntArray(4)
        questions.forEach { if (it.correctAnswer in 0..3) counts[it.correctAnswer]++ }
        val maxCount = counts.maxOrNull() ?: 0
        if (maxCount >= 5) {
            outIssues.add(
                QualityIssue(
                    code = "ANSWER_POSITION_IMBALANCE",
                    severity = QualitySeverity.SEMANTIC_WARNING,
                    message = "Correct answers are heavily clustered (max $maxCount/10 at the same option index)"
                )
            )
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
                if (ch == '{') depth++
                else if (ch == '}') {
                    depth--
                    if (depth == 0) return text.substring(start, i + 1)
                }
            }
        }
        return null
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

    /**
     * Flags distinctive multi-character phrases (e.g. blank-inference target phrases >= 6 non-space chars)
     * that still appear verbatim somewhere else in the passage.
     */
    private fun hasDistantAnswerLeak(passage: String, correctOption: String): Boolean {
        val compactAnswer = compactText(correctOption)
        if (compactAnswer.length < 6) return false
        val compactPassage = compactText(stripHtml(passage))
        return compactPassage.contains(compactAnswer)
    }

    private fun extractInsertionTargetSentence(questionText: String): String? {
        val quoted = QUOTED_SPAN_REGEX.findAll(questionText)
            .map { it.groupValues[1].trim() }
            .firstOrNull { compactText(it).length >= 12 }
        if (quoted != null) return quoted
        // Fallback: sentence inside question text that is not the standard instruction prompt
        val candidate = questionText.split('\n', '<', '>')
            .map { it.trim() }
            .filter { !it.contains("들어가") && !it.contains("위치") && !it.contains("고르십시오") && !it.contains("알맞은") }
            .firstOrNull { compactText(it).length >= 14 }
        return candidate
    }

    private fun extractOrderingSentences(questionText: String): Map<Char, String> {
        val result = mutableMapOf<Char, String>()
        val matches = ORDER_SEGMENT_REGEX.findAll(questionText).toList()
        for (i in matches.indices) {
            val labelChar = matches[i].groupValues[1].first()
            val start = matches[i].range.last + 1
            val end = if (i + 1 < matches.size) matches[i + 1].range.first else questionText.length
            val body = questionText.substring(start, end)
                .trim()
                .removeSuffix(".")
                .trim()
            if (body.isNotBlank()) {
                result[labelChar] = body
            }
        }
        return result
    }

    private fun extractOrderSequence(optionText: String): List<Char>? {
        val seq = optionText.filter { it in ORDER_CHARS }
        return if (seq.length == 4) seq.toList() else null
    }

    private fun isSequenceLeakedInPassage(
        passage: String,
        correctOrder: List<Char>,
        sentencesByLabel: Map<Char, String>
    ): Boolean {
        val compactPassage = compactText(stripHtml(passage))
        val positions = correctOrder.map { ch ->
            val sentence = sentencesByLabel[ch] ?: return@map -1
            val compactSent = compactText(sentence)
            if (compactSent.length < 10) -1 else compactPassage.indexOf(compactSent)
        }
        // Check if at least 2 consecutive sentences from the correct order appear consecutively/in-order in the main passage
        var matchedInOrder = 0
        var lastPos = -1
        for (pos in positions) {
            if (pos >= 0 && pos > lastPos) {
                matchedInOrder++
                lastPos = pos
            }
        }
        return matchedInOrder >= 2
    }

    private fun containsNormalizedSnippet(passage: String, snippet: String): Boolean {
        val cleanPassage = compactText(stripHtml(passage))
        val cleanSnippet = compactText(snippet)
        return cleanSnippet.length >= 10 && cleanPassage.contains(cleanSnippet)
    }

    private fun evidencePassageOverlap(evidence: String, passage: String): Double {
        val cleanEv = stripHtml(evidence).replace(MARKER_STRIP_REGEX, "").trim()
        val cleanPassage = stripHtml(passage).replace(MARKER_STRIP_REGEX, "").trim()
        if (cleanEv.isBlank() || cleanPassage.isBlank()) return 0.0
        val compactEv = compactText(cleanEv)
        val compactPassage = compactText(cleanPassage)
        if (compactPassage.contains(compactEv)) return 1.0
        return max(tokenJaccard(cleanEv, cleanPassage), bigramRecall(compactEv, compactPassage))
    }

    private fun bigramRecall(needle: String, haystack: String): Double {
        if (needle.length < 2 || haystack.length < 2) return 0.0
        val needleGrams = (0 until needle.length - 1).map { needle.substring(it, it + 2) }.toSet()
        if (needleGrams.isEmpty()) return 0.0
        val hits = needleGrams.count { haystack.contains(it) }
        return hits.toDouble() / needleGrams.size.toDouble()
    }

    private fun tokenJaccard(a: String, b: String): Double {
        val tokensA = tokenize(a)
        val tokensB = tokenize(b)
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0
        val intersection = tokensA.intersect(tokensB).size
        val union = tokensA.union(tokensB).size
        return if (union == 0) 0.0 else intersection.toDouble() / union.toDouble()
    }

    private fun tokenize(text: String): Set<String> {
        return stripHtml(text)
            .split(Regex("[^가-힣a-zA-Z0-9]+"))
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.length >= 2 && it !in KOREAN_STOPWORDS }
            .toSet()
    }

    private fun longestCommonSubstringLength(a: String, b: String): Int {
        if (a.isEmpty() || b.isEmpty()) return 0
        val capA = a.take(160)
        val capB = b.take(1200)
        val prev = IntArray(capB.length + 1)
        var best = 0
        for (i in 1..capA.length) {
            var diag = 0
            for (j in 1..capB.length) {
                val temp = prev[j]
                if (capA[i - 1] == capB[j - 1]) {
                    val value = diag + 1
                    prev[j] = value
                    if (value > best) best = value
                } else {
                    prev[j] = 0
                }
                diag = temp
            }
        }
        return best
    }

    private fun stripHtml(text: String): String = HTML_TAG_REGEX.replace(text, " ")

    private fun compactText(text: String): String =
        PUNCT_AND_SPACE_REGEX.replace(stripHtml(text), "").lowercase(Locale.ROOT)

    private companion object {
        val INSERTION_MARKERS = listOf("㉠", "㉡", "㉢", "㉣")
        val BLANK_MARKERS = listOf("㉮", "㉯")
        val ORDER_CHARS = listOf('가', '나', '다', '라')
        val ORDER_LABELS = listOf("(가)", "(나)", "(다)", "(라)")
        val OVERLAP_SENSITIVE_TYPES = setOf(
            TopikQuestionType.MAIN_IDEA,
            TopikQuestionType.WRITER_PURPOSE,
            TopikQuestionType.MOOD_AND_ATTITUDE,
            TopikQuestionType.LOGICAL_REASONING
        )
        val EXTREME_DISTRACTOR_MARKERS = listOf(
            "반드시", "오직", "항상", "절대", "절대로", "전혀", "법적으로 금지", "만을", "무조건"
        )
        val KOREAN_STOPWORDS = setOf(
            "이", "그", "저", "것", "수", "등", "및", "또는", "있다", "없다", "한다", "이다", "글의", "가장", "알맞은", "고르십시오"
        )
        val UNDERLINE_REGEX = Regex("<u>(.*?)</u>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val HTML_TAG_REGEX = Regex("<[^>]+>")
        val MARKER_STRIP_REGEX = Regex("[\\[\\]()㉠㉡㉢㉣㉮㉯]")
        val PUNCT_AND_SPACE_REGEX = Regex("[\\s.,!?;:'\"“”‘’()\\[\\]<>·\\-—~]+")
        val QUOTED_SPAN_REGEX = Regex("[‘'\"“]([^‘'\"”]{10,})[’'\"”]")
        val ORDER_SEGMENT_REGEX = Regex("\\(([가나다라])\\)")
    }
}
