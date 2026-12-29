package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class ExamManifest(
    val schemaVersion: Int = 1,
    val exams: List<ExamManifestEntry> = emptyList()
)

@Serializable
data class ExamManifestEntry(
    val examId: String,
    val fileName: String,
    val titleKo: String,
    val subtitleEn: String = "",
    val subtitleRu: String = "",
    val questionCount: Int = 50,
    val timeLimitMinutes: Int = 70,
    val totalPoints: Int = 100,
    val verified: Boolean = false
)

@Serializable
data class ExamDocument(
    val schemaVersion: Int = 2,
    val examId: String,
    val titleKo: String,
    val timeLimitMinutes: Int = 70,
    val totalPoints: Int = 100,
    val groups: List<ExamGroup> = emptyList(),
    val passages: List<ExamPassage> = emptyList(),
    val questions: List<ExamQuestion> = emptyList()
) {
    fun groupById(groupId: String): ExamGroup? = groups.firstOrNull { it.groupId == groupId }
    fun passageById(passageId: String): ExamPassage? = passages.firstOrNull { it.passageId == passageId }
}

@Serializable
data class ExamGroup(
    val groupId: String,
    val rangeLabel: String = "",
    val instructionKo: String = "",
    val pointsPerQuestion: Int = 2
)

@Serializable
data class ExamPassage(
    val passageId: String,
    val displayType: String = "plain_text",
    val hasFirstLineIndent: Boolean = false,
    val text: String? = null,
    val blanks: List<ExamBlank> = emptyList(),
    val underlines: List<ExamUnderline> = emptyList(),
    val blocks: List<ExamBlock> = emptyList(),
    val notice: ExamNotice? = null,
    val chart: ExamChart? = null,
    val orderSentences: List<ExamOrderSentence> = emptyList()
)

@Serializable
data class ExamBlank(
    val blankId: String = "",
    val token: String = "",
    val linkedQuestionNumber: Int = 0
)

@Serializable
data class ExamUnderline(
    val spanId: String = "",
    val text: String = "",
    val linkedQuestionNumber: Int = 0
)

@Serializable
data class ExamBlock(
    val type: String = "paragraph",
    val text: String = "",
    val underlineSpanId: String? = null
)

@Serializable
data class ExamNotice(
    val title: String = "",
    val subtitle: String? = null,
    val fields: List<ExamNoticeField> = emptyList()
)

@Serializable
data class ExamNoticeField(
    val label: String = "",
    val value: String = "",
    val routeStops: List<String> = emptyList()
)

@Serializable
data class ExamChart(
    val title: String = "",
    val subtitle: String? = null,
    val yAxisUnit: String = "",
    val yAxisMax: Int = 100,
    val yAxisTicks: List<Int> = emptyList(),
    val series: List<String> = emptyList(),
    val categories: List<ExamChartCategory> = emptyList()
)

@Serializable
data class ExamChartCategory(
    val label: String = "",
    val values: List<Int> = emptyList()
)

@Serializable
data class ExamOrderSentence(
    val marker: String = "",
    val text: String = ""
)

@Serializable
data class ExamQuestion(
    val number: Int,
    val groupId: String = "",
    val passageId: String = "",
    val subtype: String = "",
    val level: String = "",
    val promptKo: String? = null,
    val givenSentenceKo: String? = null,
    val showGivenLabel: Boolean = false,
    val insertMarkers: List<String> = emptyList(),
    val optionsLayout: String = "VERTICAL_LIST",
    val options: List<String> = emptyList(),
    val correctIndex: Int = 0,
    val answerVerified: Boolean = false,
    val distractorTags: List<String> = emptyList(),
    val explanationEn: String = "",
    val explanationRu: String = ""
) {
    val parsedLayout: ExamOptionsLayout
        get() = when (optionsLayout.uppercase()) {
            "GRID_2X2" -> ExamOptionsLayout.GRID_2X2
            "ROW_1X4" -> ExamOptionsLayout.ROW_1X4
            else -> ExamOptionsLayout.VERTICAL_LIST
        }
}

enum class ExamOptionsLayout {
    GRID_2X2,
    ROW_1X4,
    VERTICAL_LIST
}

@Serializable
enum class ExamMode {
    TIMED_EXAM,
    FREE_REVIEW;

    companion object {
        fun fromRouteValue(value: String?): ExamMode = when (value?.uppercase()) {
            "FREE_REVIEW" -> FREE_REVIEW
            else -> TIMED_EXAM
        }
    }
}

@Serializable
data class ExamDraft(
    val examId: String,
    val mode: ExamMode = ExamMode.TIMED_EXAM,
    val currentIndex: Int = 0,
    val answers: Map<Int, Int> = emptyMap(),
    val flaggedQuestions: Set<Int> = emptySet(),
    val remainingSeconds: Int = 70 * 60,
    val elapsedSeconds: Int = 0,
    val updatedAtMillis: Long = 0L,
    val sessionStartedAtMillis: Long = 0L,
    val deadlineAtMillis: Long = 0L
)

@Serializable
data class ExamSubtypeStat(
    val subtype: String,
    val correctCount: Int,
    val totalCount: Int
) {
    val accuracyFraction: Float
        get() = if (totalCount <= 0) 0f else correctCount.toFloat() / totalCount.toFloat()
}

@Serializable
data class ExamAttempt(
    val attemptId: String,
    val examId: String,
    val mode: ExamMode = ExamMode.TIMED_EXAM,
    val timestampMillis: Long = 0L,
    val score: Int = 0,
    val totalPoints: Int = 100,
    val correctCount: Int = 0,
    val questionCount: Int = 50,
    val elapsedSeconds: Int = 0,
    val answers: Map<Int, Int> = emptyMap(),
    val flaggedQuestions: Set<Int> = emptySet(),
    val subtypeStats: List<ExamSubtypeStat> = emptyList()
)

@Serializable
data class ExamPersistenceState(
    val draftsByExamId: Map<String, ExamDraft> = emptyMap(),
    val attemptsByExamId: Map<String, List<ExamAttempt>> = emptyMap()
) {
    fun bestAttempt(examId: String): ExamAttempt? =
        attemptsByExamId[examId]?.maxWithOrNull(compareBy<ExamAttempt> { it.score }.thenBy { it.timestampMillis })

    fun attemptsFor(examId: String): List<ExamAttempt> =
        attemptsByExamId[examId]?.sortedByDescending { it.timestampMillis }.orEmpty()
}

enum class ExamReadingLevelBand {
    BELOW_LEVEL_3,
    LEVEL_3,
    LEVEL_4,
    LEVEL_5,
    LEVEL_6;

    companion object {
        /**
         * Reading-only provisional TOPIK II estimate scaled to the 100-point Reading section.
         * Standard full TOPIK II thresholds are 120/300 (3), 150/300 (4), 190/300 (5), 230/300 (6).
         */
        fun fromReadingScore(score: Int, totalPoints: Int): ExamReadingLevelBand {
            if (totalPoints <= 0) return BELOW_LEVEL_3
            val pct = (score * 100f) / totalPoints.toFloat()
            return when {
                pct >= 77f -> LEVEL_6
                pct >= 63f -> LEVEL_5
                pct >= 50f -> LEVEL_4
                pct >= 40f -> LEVEL_3
                else -> BELOW_LEVEL_3
            }
        }
    }
}
