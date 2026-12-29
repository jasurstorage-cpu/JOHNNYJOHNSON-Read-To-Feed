package com.example.data.remote.ai

import kotlinx.serialization.Serializable

@Serializable
data class GeneratedReadingPayload(
    val title: String,
    val topic: String,
    val level: String,
    val passage: String,
    val questions: List<GeneratedQuestionPayload>
)

@Serializable
data class GeneratedQuestionPayload(
    val type: String,
    val text: String,
    val options: List<String>,
    val correctAnswer: Int,
    val explanation: String = "",
    val evidence: String = ""
)

@Serializable
data class Agent2QuestionInput(
    val questionId: Int,
    val questionText: String,
    val userChoice: String,
    val correctOption: String,
    val isCorrect: Boolean,
    val evidence: String = "",
    val options: List<String> = emptyList()
)

@Serializable
data class Agent2VocabularyInput(
    val term: String,
    val contextSentence: String
)

@Serializable
data class Agent2QuestionAnalysisDto(
    val questionId: Int,
    val isCorrect: Boolean,
    val explanation: String
)

@Serializable
data class Agent2VocabularyDto(
    val term: String,
    val canonicalWord: String = "",
    val normalizedTerm: String = "",
    val entryType: String = "",
    val partOfSpeech: String = "",
    val translation: String,
    val transcription: String = "",
    val example: String = "",
    val grammarExplanation: String = ""
) {
    fun resolvedWord(fallback: String): String {
        return canonicalWord.trim()
            .ifBlank { normalizedTerm.trim() }
            .ifBlank { term.trim() }
            .ifBlank { fallback.trim() }
    }
}

@Serializable
data class Agent2SessionAnalysisResponse(
    val score: Int,
    val questionAnalyses: List<Agent2QuestionAnalysisDto> = emptyList(),
    val vocabularyList: List<Agent2VocabularyDto> = emptyList()
)

/**
 * Blind-solve validation item intentionally omits the answer key so the AI
 * must independently solve the question from the passage alone.
 */
@Serializable
data class BlindSolveQuestionInput(
    val questionId: Int,
    val type: String,
    val text: String,
    val options: List<String>
)

@Serializable
data class BlindSolveAnswerDto(
    val questionId: Int,
    val selectedIndex: Int,
    val confidence: String = "high",
    val isAmbiguous: Boolean = false,
    val reason: String = ""
)

@Serializable
data class BlindSolveResponse(
    val answers: List<BlindSolveAnswerDto> = emptyList()
)

@Serializable
data class TargetedQuestionRepairResponse(
    val questions: List<GeneratedQuestionPayload> = emptyList()
)
