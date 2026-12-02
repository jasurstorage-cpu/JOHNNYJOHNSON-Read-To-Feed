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
    val explanation: String,
    val evidence: String
)

@Serializable
data class GeneratedVocabularyPayload(
    val word: String,
    val translation: String,
    val transcription: String,
    val example: String,
    val exampleTranslation: String
)

@Serializable
data class Agent1ArticlePayload(
    val articleTitle: String,
    val articleBody: String,
    val questions: List<Agent1QuestionPayload>
)

@Serializable
data class Agent1QuestionPayload(
    val id: Int,
    val questionText: String,
    val options: List<String>,
    val correctOptionIndex: Int
)
@Serializable
data class Agent2QuestionInput(
    val questionId: Int,
    val questionText: String,
    val userChoice: String,
    val correctOption: String,
    val isCorrect: Boolean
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
    val partOfSpeech: String = "",
    val translation: String,
    val example: String = ""
)

@Serializable
data class Agent2SessionAnalysisResponse(
    val score: Int,
    val questionAnalyses: List<Agent2QuestionAnalysisDto> = emptyList(),
    val vocabularyList: List<Agent2VocabularyDto> = emptyList()
)
