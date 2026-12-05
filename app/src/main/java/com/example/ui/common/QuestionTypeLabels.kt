package com.example.ui.common

import androidx.annotation.StringRes
import com.example.R
import com.example.domain.model.TopikQuestionType

@StringRes
fun questionTypeLabelRes(type: TopikQuestionType): Int = when (type) {
    TopikQuestionType.MAIN_IDEA -> R.string.question_type_main_idea
    TopikQuestionType.DETAIL_MATCH -> R.string.question_type_detail_match
    TopikQuestionType.SENTENCE_ORDERING -> R.string.question_type_sentence_ordering
    TopikQuestionType.SENTENCE_INSERTION -> R.string.question_type_sentence_insertion
    TopikQuestionType.GRAMMAR_AND_EXPRESSION -> R.string.question_type_grammar_and_expression
    TopikQuestionType.BLANK_INFERENCE -> R.string.question_type_blank_inference
    TopikQuestionType.MOOD_AND_ATTITUDE -> R.string.question_type_mood_and_attitude
    TopikQuestionType.WRITER_PURPOSE -> R.string.question_type_writer_purpose
    TopikQuestionType.UNDERLINED_MEANING -> R.string.question_type_underlined_meaning
    TopikQuestionType.LOGICAL_REASONING -> R.string.question_type_logical_reasoning
}
