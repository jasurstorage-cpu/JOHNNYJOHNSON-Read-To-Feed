package com.example

import com.example.data.local.converter.RoomTypeConverters
import com.example.data.remote.ai.TopikReadingValidator
import com.example.data.remote.fallback.TopikSeedData
import com.example.domain.model.ExportStatus
import com.example.domain.model.LearningStatus
import com.example.domain.model.Question
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import com.example.domain.model.TranslationStatus
import com.example.domain.model.Vocabulary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `TopikQuestionType has strictly 10 canonical categories`() {
        assertEquals(10, TopikQuestionType.entries.size)
        val expectedCodes = listOf(
            "MAIN_IDEA",
            "DETAIL_MATCH",
            "SENTENCE_ORDERING",
            "SENTENCE_INSERTION",
            "GRAMMAR_AND_EXPRESSION",
            "BLANK_INFERENCE",
            "MOOD_AND_ATTITUDE",
            "WRITER_PURPOSE",
            "UNDERLINED_MEANING",
            "LOGICAL_REASONING"
        )
        expectedCodes.forEach { code ->
            assertNotNull(TopikQuestionType.fromString(code))
        }
    }

    @Test
    fun `Question model strictly enforces 4 options and valid answer range`() {
        val validQuestion = Question(
            id = "q1",
            readingId = "r1",
            type = TopikQuestionType.MAIN_IDEA,
            text = "글의 중심 생각은?",
            options = listOf("1번", "2번", "3번", "4번"),
            correctAnswer = 0,
            explanation = "1번이 정답",
            evidence = "문장 1"
        )
        assertEquals(4, validQuestion.options.size)

        // Invalid options size
        assertThrows(IllegalArgumentException::class.java) {
            Question(
                id = "q2",
                readingId = "r1",
                type = TopikQuestionType.MAIN_IDEA,
                text = "잘못된 문항",
                options = listOf("1번", "2번", "3번"),
                correctAnswer = 0,
                explanation = "",
                evidence = ""
            )
        }

        // Invalid answer index
        assertThrows(IllegalArgumentException::class.java) {
            Question(
                id = "q3",
                readingId = "r1",
                type = TopikQuestionType.MAIN_IDEA,
                text = "잘못된 정답 인덱스",
                options = listOf("1번", "2번", "3번", "4번"),
                correctAnswer = 4,
                explanation = "",
                evidence = ""
            )
        }
    }

    @Test
    fun `Vocabulary has 3 strictly independent status dimensions`() {
        val vocab = Vocabulary(
            id = "v1",
            word = "과부하",
            translation = "перегрузка",
            transcription = "[과:부하]",
            example = "뇌의 과부하",
            exampleTranslation = "перегрузка мозга",
            translationStatus = TranslationStatus.Translated,
            learningStatus = LearningStatus.Learning,
            exportStatus = ExportStatus.NeedsExport
        )

        // Verify changing learningStatus does not affect translationStatus or exportStatus
        val updatedLearning = vocab.copy(learningStatus = LearningStatus.Learned)
        assertEquals(TranslationStatus.Translated, updatedLearning.translationStatus)
        assertEquals(LearningStatus.Learned, updatedLearning.learningStatus)
        assertEquals(ExportStatus.NeedsExport, updatedLearning.exportStatus)

        // Verify changing exportStatus does not mutate learningStatus
        val updatedExport = vocab.copy(exportStatus = ExportStatus.Exported)
        assertEquals(ExportStatus.Exported, updatedExport.exportStatus)
        assertEquals(LearningStatus.Learning, updatedExport.learningStatus)
    }

    @Test
    fun `RoomTypeConverters serialize and deserialize string list and int map`() {
        val converter = RoomTypeConverters()
        val originalList = listOf("옵션 1", "옵션 2", "옵션 3", "옵션 4")
        val jsonList = converter.fromStringList(originalList)
        val deserializedList = converter.toStringList(jsonList)
        assertEquals(originalList, deserializedList)

        val originalMap = mapOf("q1" to 2, "q2" to 0, "q3" to 3)
        val jsonMap = converter.fromStringIntMap(originalMap)
        val deserializedMap = converter.toStringIntMap(jsonMap)
        assertEquals(originalMap, deserializedMap)
    }

    @Test
    fun `TopikSeedData produces exactly 10 questions covering all 10 types`() {
        val (readingWithQuestions, vocabulary) = TopikSeedData.createFallbackReadingWithQuestions(
            topic = "디지털 디톡스",
            level = TopikLevel.LEVEL_4
        )

        assertEquals(10, readingWithQuestions.questions.size)
        val typesPresent = readingWithQuestions.questions.map { it.type }.toSet()
        assertEquals(10, typesPresent.size)

        readingWithQuestions.questions.forEach { question ->
            assertEquals(4, question.options.size)
            assertTrue(question.correctAnswer in 0..3)
            assertTrue(question.explanation.isNotBlank())
        }

        assertTrue(vocabulary.isNotEmpty())
    }

    @Test
    fun `TopikReadingValidator rejects payload with fewer than 10 questions`() {
        val validator = TopikReadingValidator()
        val invalidJson = """
            {
              "title": "Test",
              "topic": "Test",
              "level": "4급",
              "passage": "한국어 텍스트입니다.",
              "questions": [
                {
                  "type": "MAIN_IDEA",
                  "text": "중심 생각은?",
                  "options": ["1", "2", "3", "4"],
                  "correctAnswer": 0,
                  "explanation": "해설",
                  "evidence": "근거"
                }
              ]
            }
        """.trimIndent()

        val result = validator.parseAndValidate(invalidJson, TopikLevel.LEVEL_4)
        assertTrue(result.isFailure)
    }

    @Test
    fun `TopikReadingValidator accepts valid 10-question JSON with all 10 TOPIK types`() {
        val validator = TopikReadingValidator()
        val questionsJson = TopikQuestionType.entries.joinToString(",") { type ->
            """
            {
              "type": "${type.name}",
              "text": "질문 ${type.name}",
              "options": ["선택1", "선택2", "선택3", "선택4"],
              "correctAnswer": 1,
              "explanation": "해설",
              "evidence": "근거"
            }
            """.trimIndent()
        }
        val validJson = """
            ```json
            {
              "title": "환경 보호",
              "topic": "친환경",
              "level": "4급",
              "passage": "현대 사회에서 환경 보호는 매우 중요하다.",
              "questions": [$questionsJson]
            }
            ```
        """.trimIndent()

        val result = validator.parseAndValidate(validJson, TopikLevel.LEVEL_4)
        assertTrue(result.isSuccess)
        assertEquals(10, result.getOrThrow().questions.size)
    }

    @Test
    fun `TopikReadingValidator accepts empty explanation but rejects blank text, duplicate options, and blank evidence`() {
        val validator = TopikReadingValidator()

        fun buildPayloadJson(
            textOverride: String = "글의 중심 생각은?",
            optionsOverride: List<String> = listOf("선택1", "선택2", "선택3", "선택4"),
            explanationLine: String = "",
            evidenceOverride: String = "근거 문장"
        ): String {
            val firstQuestion = """
                {
                  "type": "MAIN_IDEA",
                  "text": "$textOverride",
                  "options": [${optionsOverride.joinToString(",") { "\"$it\"" }}],
                  "correctAnswer": 0,
                  $explanationLine
                  "evidence": "$evidenceOverride"
                }
            """.trimIndent()
            val rest = TopikQuestionType.entries.drop(1).joinToString(",") { type ->
                """
                {
                  "type": "${type.name}",
                  "text": "질문 ${type.name}",
                  "options": ["가", "나", "다", "라"],
                  "correctAnswer": 1,
                  "evidence": "본문 근거"
                }
                """.trimIndent()
            }
            return """
                {
                  "title": "제목",
                  "topic": "주제",
                  "level": "4급",
                  "passage": "한국어 본문입니다.",
                  "questions": [$firstQuestion, $rest]
                }
            """.trimIndent()
        }

        // Omitted explanation succeeds (Agent 1 does not emit explanations)
        val noExplanationResult = validator.parseAndValidate(buildPayloadJson(), TopikLevel.LEVEL_4)
        assertTrue(noExplanationResult.isSuccess)
        assertEquals("", noExplanationResult.getOrThrow().questions.first().explanation)

        // Blank question text fails
        assertTrue(validator.parseAndValidate(buildPayloadJson(textOverride = "   "), TopikLevel.LEVEL_4).isFailure)

        // Blank option fails
        assertTrue(
            validator.parseAndValidate(
                buildPayloadJson(optionsOverride = listOf("선택1", " ", "선택3", "선택4")),
                TopikLevel.LEVEL_4
            ).isFailure
        )

        // Duplicate option fails
        assertTrue(
            validator.parseAndValidate(
                buildPayloadJson(optionsOverride = listOf("선택1", "선택1", "선택3", "선택4")),
                TopikLevel.LEVEL_4
            ).isFailure
        )

        // Blank evidence fails
        assertTrue(
            validator.parseAndValidate(
                buildPayloadJson(evidenceOverride = "  "),
                TopikLevel.LEVEL_4
            ).isFailure
        )
    }

    @Test
    fun `GeminiGenerateResponse firstAnswerText skips thought parts and selects non-blank answer`() {
        val response = com.example.data.remote.dto.GeminiGenerateResponse(
            candidates = listOf(
                com.example.data.remote.dto.GeminiCandidate(
                    content = com.example.data.remote.dto.GeminiContentResponse(
                        parts = listOf(
                            com.example.data.remote.dto.GeminiPartResponse(text = "Internal reasoning...", thought = true),
                            com.example.data.remote.dto.GeminiPartResponse(text = "   ", thought = false),
                            com.example.data.remote.dto.GeminiPartResponse(text = "{\"title\":\"실제 응답\"}", thought = false)
                        )
                    )
                )
            )
        )
        assertEquals("{\"title\":\"실제 응답\"}", response.firstAnswerText())

        val onlyThought = com.example.data.remote.dto.GeminiGenerateResponse(
            candidates = listOf(
                com.example.data.remote.dto.GeminiCandidate(
                    content = com.example.data.remote.dto.GeminiContentResponse(
                        parts = listOf(
                            com.example.data.remote.dto.GeminiPartResponse(text = "Only thought", thought = true)
                        )
                    )
                )
            )
        )
        assertNull(onlyThought.firstAnswerText())
    }

    @Test
    fun `PromptConstants unifies Agent 1 schema and localizes Agent 2 target language`() {
        val agent1Prompt = com.example.data.remote.ai.PromptConstants.buildAgent1SystemPrompt(
            level = TopikLevel.LEVEL_4,
            topic = "커피의 역사"
        )
        assertTrue(agent1Prompt.contains("커피의 역사"))
        assertTrue(agent1Prompt.contains("600 to 900"))
        assertTrue(agent1Prompt.contains("\"passage\""))
        assertTrue(agent1Prompt.contains("Do NOT generate question explanations or vocabulary lists"))
        assertTrue(agent1Prompt.contains("Anti-Spoiler Rule"))
        assertTrue(agent1Prompt.contains("[ ㉮ ]"))
        assertTrue(agent1Prompt.contains("반드시"))
        assertTrue(agent1Prompt.contains("이 글의 내용으로 알 수 있는 것은 무엇입니까?"))
        assertTrue(agent1Prompt.contains("㉠"))
        assertTrue(agent1Prompt.contains("㉣"))
        assertTrue(!agent1Prompt.contains("articleTitle"))

        val agent2En = com.example.data.remote.ai.PromptConstants.buildAgent2SystemPrompt(
            com.example.data.local.AppLanguage.ENGLISH
        )
        val agent2Ru = com.example.data.remote.ai.PromptConstants.buildAgent2SystemPrompt(
            com.example.data.local.AppLanguage.RUSSIAN
        )
        assertTrue(agent2En.contains("strictly in English"))
        assertTrue(agent2Ru.contains("strictly in Russian"))
    }

    @Test
    fun `TopikReadingValidator enforces insertion markers and rejects blank-marker spoilers`() {
        val validator = TopikReadingValidator()

        fun buildExamJson(
            passage: String,
            insertionOptions: List<String> = listOf("㉠", "㉡", "㉢", "㉣"),
            grammarText: String = "다음 [ ㉮ ]에 들어갈 말로 가장 알맞은 것은? '그러나'는 제외: '사람들이 많이 모였다. [ ㉮ ] 비가 내려 행사가 취소되었다.'",
            grammarOptions: List<String> = listOf("그러나", "따라서", "게다가", "왜냐하면"),
            grammarCorrect: Int = 0
        ): String {
            val questions = TopikQuestionType.entries.joinToString(",") { type ->
                when (type) {
                    TopikQuestionType.SENTENCE_INSERTION -> """
                        {
                          "type": "${type.name}",
                          "text": "다음 문장이 들어갈 곳은?",
                          "options": [${insertionOptions.joinToString(",") { "\"$it\"" }}],
                          "correctAnswer": 1,
                          "evidence": "문맥상 자연스럽다."
                        }
                    """.trimIndent()
                    TopikQuestionType.GRAMMAR_AND_EXPRESSION -> """
                        {
                          "type": "${type.name}",
                          "text": "$grammarText",
                          "options": [${grammarOptions.joinToString(",") { "\"$it\"" }}],
                          "correctAnswer": $grammarCorrect,
                          "evidence": "앞뒤 문장이 역접 관계이다."
                        }
                    """.trimIndent()
                    else -> """
                        {
                          "type": "${type.name}",
                          "text": "질문 ${type.name}",
                          "options": ["선택1", "선택2", "선택3", "선택4"],
                          "correctAnswer": 1,
                          "evidence": "본문 근거"
                        }
                    """.trimIndent()
                }
            }
            return """
                {
                  "title": "도시 녹지",
                  "topic": "환경",
                  "level": "4급",
                  "passage": "$passage",
                  "questions": [$questions]
                }
            """.trimIndent()
        }

        // 1. Clean passage with all 4 insertion markers and non-spoiled [ ㉮ ] passes
        val cleanPassage = "첫 문장이다. [ ㉠ ] 둘째 문장이다. [ ㉡ ] 사람들이 많이 모였다. [ ㉮ ] 비가 내려 행사가 취소되었다. [ ㉢ ] 마지막 문장이다. [ ㉣ ]"
        val cleanText = "다음 [ ㉮ ]에 들어갈 말로 가장 알맞은 것은? '사람들이 많이 모였다. [ ㉮ ] 비가 내려 행사가 취소되었다.'"
        assertTrue(validator.parseAndValidate(buildExamJson(cleanPassage, grammarText = cleanText), TopikLevel.LEVEL_4).isSuccess)

        // 2. Missing ㉣ marker in passage fails for marker-based SENTENCE_INSERTION
        val missingMarkerPassage = "첫 문장이다. [ ㉠ ] 둘째 문장이다. [ ㉡ ] 사람들이 많이 모였다. [ ㉮ ] 비가 내려 행사가 취소되었다. [ ㉢ ]"
        assertTrue(validator.parseAndValidate(buildExamJson(missingMarkerPassage, grammarText = cleanText), TopikLevel.LEVEL_4).isFailure)

        // 3. Spoiler answer adjacent to [ ㉮ ] in passage fails
        val spoiledPassage = "첫 문장이다. [ ㉠ ] 둘째 문장이다. [ ㉡ ] 사람들이 많이 모였다. 그러나 [ ㉮ ] 비가 내려 행사가 취소되었다. [ ㉢ ] 끝. [ ㉣ ]"
        assertTrue(validator.parseAndValidate(buildExamJson(spoiledPassage, grammarText = cleanText), TopikLevel.LEVEL_4).isFailure)

        // 4. Spoiler answer printed right after [ ㉮ ] in question text fails
        val spoiledQuestionText = "다음 [ ㉮ ]에 들어갈 말은? '사람들이 많이 모였다. [ ㉮ ] 그러나 비가 내려 행사가 취소되었다.'"
        assertTrue(validator.parseAndValidate(buildExamJson(cleanPassage, grammarText = spoiledQuestionText), TopikLevel.LEVEL_4).isFailure)

        // 5. Missing [ ㉮ ] in passage when referenced in question fails
        val noBlankInPassage = "첫 문장이다. [ ㉠ ] 둘째 문장이다. [ ㉡ ] 사람들이 많이 모였다. 그러나 비가 내려 행사가 취소되었다. [ ㉢ ] 끝. [ ㉣ ]"
        assertTrue(validator.parseAndValidate(buildExamJson(noBlankInPassage, grammarText = cleanText), TopikLevel.LEVEL_4).isFailure)
    }

    @Test
    fun `AppLanguage maps tags safely with English default`() {
        assertEquals(com.example.data.local.AppLanguage.ENGLISH, com.example.data.local.AppLanguage.fromTag(null))
        assertEquals(com.example.data.local.AppLanguage.ENGLISH, com.example.data.local.AppLanguage.fromTag("en"))
        assertEquals(com.example.data.local.AppLanguage.RUSSIAN, com.example.data.local.AppLanguage.fromTag("ru"))
        assertEquals(com.example.data.local.AppLanguage.RUSSIAN, com.example.data.local.AppLanguage.fromTag("RU"))
        assertEquals(com.example.data.local.AppLanguage.ENGLISH, com.example.data.local.AppLanguage.fromTag("unknown"))
    }

    @Test
    fun `DateFormatUtil formats dates according to requested locale`() {
        val sampleTimestamp = 1_762_905_600_000L // Nov 2025
        val enFormatted = com.example.ui.common.DateFormatUtil.formatEditorialDate(sampleTimestamp, java.util.Locale.ENGLISH)
        val ruFormatted = com.example.ui.common.DateFormatUtil.formatEditorialDate(sampleTimestamp, java.util.Locale("ru"))
        assertTrue(enFormatted.isNotBlank())
        assertTrue(ruFormatted.isNotBlank())
        assertTrue(enFormatted != ruFormatted)

        val isoEn = com.example.ui.common.DateFormatUtil.formatIsoDateEditorial("2026-12-25", java.util.Locale.ENGLISH)
        val isoRu = com.example.ui.common.DateFormatUtil.formatIsoDateEditorial("2026-12-25", java.util.Locale("ru"))
        assertTrue(isoEn.contains("25") && isoEn.contains("2026"))
        assertTrue(isoRu.contains("25") && isoRu.contains("2026"))
        assertTrue(isoEn != isoRu)
        assertEquals("2026-13-40", com.example.ui.common.DateFormatUtil.formatIsoDateEditorial("2026-13-40", java.util.Locale.ENGLISH))
        assertEquals("not-a-date", com.example.ui.common.DateFormatUtil.formatIsoDateEditorial("not-a-date", java.util.Locale.ENGLISH))
    }

    @Test
    fun `ReminderPolicy gradually reduces frequency on repeated inactivity and stops after final pause`() {
        val utc = java.util.TimeZone.getTimeZone("UTC")
        val day1At20 = java.util.Calendar.getInstance(utc).apply {
            set(2026, java.util.Calendar.MARCH, 1, 20, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val initial = com.example.notifications.ReminderPreferences(
            enabled = true,
            hour = 20,
            minute = 0
        )

        // Trigger 1: Friendly start -> schedules +1 day (March 2)
        val eval1 = com.example.notifications.ReminderPolicy.evaluateAlarmTrigger(initial, day1At20, utc)
        assertTrue(eval1 is com.example.notifications.AlarmEvaluationResult.SendAndUpdate)
        val send1 = eval1 as com.example.notifications.AlarmEvaluationResult.SendAndUpdate
        assertEquals(com.example.notifications.ReminderMessageTier.FRIENDLY_START, send1.tier)
        assertEquals(1, send1.updatedState.ignoredCount)
        assertEquals(false, send1.updatedState.isPausedDueToInactivity)
        val day2At20 = send1.nextTriggerAtMillis!!
        assertEquals(24L * 60 * 60 * 1000, day2At20 - day1At20)

        // Trigger 2 (ignored #1): Gentle nudge -> backoff to +2 days (March 4)
        val eval2 = com.example.notifications.ReminderPolicy.evaluateAlarmTrigger(send1.updatedState, day2At20, utc)
        val send2 = eval2 as com.example.notifications.AlarmEvaluationResult.SendAndUpdate
        assertEquals(com.example.notifications.ReminderMessageTier.GENTLE_NUDGE, send2.tier)
        assertEquals(2, send2.updatedState.ignoredCount)
        val day4At20 = send2.nextTriggerAtMillis!!
        assertEquals(2L * 24 * 60 * 60 * 1000, day4At20 - day2At20)

        // Trigger 3 (ignored #2): Soft check-in -> backoff to +3 days (March 7)
        val eval3 = com.example.notifications.ReminderPolicy.evaluateAlarmTrigger(send2.updatedState, day4At20, utc)
        val send3 = eval3 as com.example.notifications.AlarmEvaluationResult.SendAndUpdate
        assertEquals(com.example.notifications.ReminderMessageTier.SOFT_CHECK_IN, send3.tier)
        assertEquals(3, send3.updatedState.ignoredCount)
        val day7At20 = send3.nextTriggerAtMillis!!
        assertEquals(3L * 24 * 60 * 60 * 1000, day7At20 - day4At20)

        // Trigger 4 (ignored #3): Final pause message and stop scheduling
        val eval4 = com.example.notifications.ReminderPolicy.evaluateAlarmTrigger(send3.updatedState, day7At20, utc)
        val send4 = eval4 as com.example.notifications.AlarmEvaluationResult.SendAndUpdate
        assertEquals(com.example.notifications.ReminderMessageTier.FINAL_PAUSE, send4.tier)
        assertEquals(true, send4.updatedState.isPausedDueToInactivity)
        assertEquals(null, send4.nextTriggerAtMillis)
        assertEquals(0L, send4.updatedState.nextScheduledTriggerAt)

        // Subsequent triggers while paused should cancel cleanly
        val eval5 = com.example.notifications.ReminderPolicy.evaluateAlarmTrigger(send4.updatedState, day7At20 + 86_400_000L, utc)
        assertTrue(eval5 is com.example.notifications.AlarmEvaluationResult.Cancel)
    }

    @Test
    fun `ReminderPolicy automatically resumes paused cycle when user returns and starts reading`() {
        val utc = java.util.TimeZone.getTimeZone("UTC")
        val pausedState = com.example.notifications.ReminderPreferences(
            enabled = true,
            hour = 20,
            minute = 0,
            ignoredCount = 3,
            isPausedDueToInactivity = true,
            lastReminderSentAt = 1_000L,
            nextScheduledTriggerAt = 0L
        )
        val returnTime = java.util.Calendar.getInstance(utc).apply {
            set(2026, java.util.Calendar.MARCH, 10, 14, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val resumed = com.example.notifications.ReminderPolicy.onReadingActivityRecorded(pausedState, returnTime, utc)
        assertEquals(0, resumed.ignoredCount)
        assertEquals(false, resumed.isPausedDueToInactivity)
        assertEquals(returnTime, resumed.lastReadingActivityAt)

        // Should schedule tomorrow (March 11 at 20:00) so user isn't reminded again today
        val expectedTomorrow = java.util.Calendar.getInstance(utc).apply {
            set(2026, java.util.Calendar.MARCH, 11, 20, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(expectedTomorrow, resumed.nextScheduledTriggerAt)
    }

    @Test
    fun `ReminderPolicy skips alarm if user already read today and resets backoff`() {
        val utc = java.util.TimeZone.getTimeZone("UTC")
        val readTodayAt15 = java.util.Calendar.getInstance(utc).apply {
            set(2026, java.util.Calendar.MARCH, 5, 15, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val alarmAt20 = java.util.Calendar.getInstance(utc).apply {
            set(2026, java.util.Calendar.MARCH, 5, 20, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val state = com.example.notifications.ReminderPreferences(
            enabled = true,
            hour = 20,
            minute = 0,
            ignoredCount = 2,
            lastReadingActivityAt = readTodayAt15
        )
        val result = com.example.notifications.ReminderPolicy.evaluateAlarmTrigger(state, alarmAt20, utc)
        assertTrue(result is com.example.notifications.AlarmEvaluationResult.SkipAndReschedule)
        val skipped = result as com.example.notifications.AlarmEvaluationResult.SkipAndReschedule
        assertEquals(0, skipped.updatedState.ignoredCount)
        assertEquals(alarmAt20 + 24L * 60 * 60 * 1000, skipped.nextTriggerAtMillis)
    }

    @Test
    fun `ReminderPolicy onPreferredTimeChanged schedules today when future or tomorrow when passed`() {
        val utc = java.util.TimeZone.getTimeZone("UTC")
        val nowAt18 = java.util.Calendar.getInstance(utc).apply {
            set(2026, java.util.Calendar.MARCH, 5, 18, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val enabledState = com.example.notifications.ReminderPreferences(
            enabled = true,
            hour = 20,
            minute = 0
        )

        // Setting 21:30 schedules today at 21:30
        val laterToday = com.example.notifications.ReminderPolicy.onPreferredTimeChanged(enabledState, 21, 30, nowAt18, utc)
        val expectedToday2130 = java.util.Calendar.getInstance(utc).apply {
            set(2026, java.util.Calendar.MARCH, 5, 21, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(expectedToday2130, laterToday.nextScheduledTriggerAt)

        // Setting 09:00 schedules tomorrow at 09:00
        val tomorrowMorning = com.example.notifications.ReminderPolicy.onPreferredTimeChanged(enabledState, 9, 0, nowAt18, utc)
        val expectedTomorrow0900 = java.util.Calendar.getInstance(utc).apply {
            set(2026, java.util.Calendar.MARCH, 6, 9, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(expectedTomorrow0900, tomorrowMorning.nextScheduledTriggerAt)
    }

    @Test
    fun `ReminderPolicy aligns same-day check with 04_00 AM study-day boundary`() {
        val utc = java.util.TimeZone.getTimeZone("UTC")
        val lateNightAt2330 = java.util.Calendar.getInstance(utc).apply {
            set(2026, java.util.Calendar.MARCH, 5, 23, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val afterMidnightAt0130 = java.util.Calendar.getInstance(utc).apply {
            set(2026, java.util.Calendar.MARCH, 6, 1, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val nextEveningAt2000 = java.util.Calendar.getInstance(utc).apply {
            set(2026, java.util.Calendar.MARCH, 6, 20, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        // 23:30 on Mar 5 and 01:30 on Mar 6 belong to the same study day (before 04:00 AM cutoff)
        assertTrue(
            com.example.notifications.ReminderPolicy.isSameCalendarDay(
                lateNightAt2330,
                afterMidnightAt0130,
                utc
            )
        )
        // 01:30 on Mar 6 (Mar 5 study day) vs 20:00 on Mar 6 (Mar 6 study day) are different study days
        assertTrue(
            !com.example.notifications.ReminderPolicy.isSameCalendarDay(
                afterMidnightAt0130,
                nextEveningAt2000,
                utc
            )
        )
    }

    @Test
    fun `ReminderPolicy distributes 1 3 5 7 reminders evenly inside 09_30 to 21_30 window`() {
        assertEquals(
            listOf(15 * 60 + 30),
            com.example.notifications.ReminderPolicy.computeDailySlotMinutes(1, 9, 30, 21, 30)
        )
        assertEquals(
            listOf(9 * 60 + 30, 15 * 60 + 30, 21 * 60 + 30),
            com.example.notifications.ReminderPolicy.computeDailySlotMinutes(3, 9, 30, 21, 30)
        )
        assertEquals(
            listOf(9 * 60 + 30, 12 * 60 + 30, 15 * 60 + 30, 18 * 60 + 30, 21 * 60 + 30),
            com.example.notifications.ReminderPolicy.computeDailySlotMinutes(5, 9, 30, 21, 30)
        )
        assertEquals(
            listOf(
                9 * 60 + 30,
                11 * 60 + 30,
                13 * 60 + 30,
                15 * 60 + 30,
                17 * 60 + 30,
                19 * 60 + 30,
                21 * 60 + 30
            ),
            com.example.notifications.ReminderPolicy.computeDailySlotMinutes(7, 9, 30, 21, 30)
        )
    }

    @Test
    fun `ReminderPolicy auto-stops silently after 5 minutes of reading and rotates 7 messages`() {
        val utc = java.util.TimeZone.getTimeZone("UTC")
        val nowAt1230 = java.util.Calendar.getInstance(utc).apply {
            set(2026, java.util.Calendar.MARCH, 10, 12, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val prefs = com.example.notifications.ReminderPreferences(
            enabled = true,
            frequencyPerDay = 5,
            windowStartHour = 9,
            windowStartMinute = 30,
            windowEndHour = 21,
            windowEndMinute = 30,
            messageCursor = 6
        )

        // Under 5 minutes -> sends message 6, wraps cursor to 0, reschedules ONLY slot 1 for tomorrow.
        val sendResult = com.example.notifications.ReminderPolicy.evaluateSlotAlarm(
            current = prefs,
            slotIndex = 1,
            todayStudySeconds = 299L,
            nowMillis = nowAt1230,
            timeZone = utc
        )
        assertTrue(sendResult is com.example.notifications.SlotEvaluationResult.SendAndRescheduleSlot)
        val sent = sendResult as com.example.notifications.SlotEvaluationResult.SendAndRescheduleSlot
        assertEquals(6, sent.messageIndex)
        assertEquals(0, sent.updatedState.messageCursor)
        assertEquals(nowAt1230 + 24L * 60 * 60 * 1000, sent.nextSlotTriggerAtMillis)

        // At 5 minutes (300s) -> skips silently and pushes all 5 slots strictly to tomorrow.
        val skipResult = com.example.notifications.ReminderPolicy.evaluateSlotAlarm(
            current = sent.updatedState,
            slotIndex = 2,
            todayStudySeconds = 300L,
            nowMillis = nowAt1230 + 3L * 60 * 60 * 1000,
            timeZone = utc
        )
        assertTrue(skipResult is com.example.notifications.SlotEvaluationResult.SkipAndRescheduleTomorrow)
        val skipped = skipResult as com.example.notifications.SlotEvaluationResult.SkipAndRescheduleTomorrow
        assertEquals(5, skipped.tomorrowSlots.size)
        val expectedTomorrowStart = java.util.Calendar.getInstance(utc).apply {
            set(2026, java.util.Calendar.MARCH, 11, 9, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(expectedTomorrowStart, skipped.tomorrowSlots.first().triggerAtMillis)
    }

    @Test
    fun `typographyForLanguage returns Cyrillic font families and balanced spacing for Russian`() {
        val en = com.example.ui.theme.typographyForLanguage(com.example.data.local.AppLanguage.ENGLISH)
        val ru = com.example.ui.theme.typographyForLanguage(com.example.data.local.AppLanguage.RUSSIAN)

        assertEquals(com.example.ui.theme.Typography, en)
        assertEquals(com.example.ui.theme.RussianTypography, ru)
        assertEquals(com.example.ui.theme.CyrillicSlabDisplayFontFamily, ru.headlineLarge.fontFamily)
        assertEquals(com.example.ui.theme.CyrillicBitterFontFamily, ru.titleMedium.fontFamily)
        assertEquals(com.example.ui.theme.CyrillicInterFontFamily, ru.bodyLarge.fontFamily)
        assertTrue(ru.bodyLarge.lineHeight > en.bodyLarge.lineHeight)
        assertTrue(ru.headlineLarge.letterSpacing > en.headlineLarge.letterSpacing)
    }

    @Test
    fun `CsvExporter uses comma delimiter by default and quotes cells with commas synonyms quotes and newlines`() {
        val seedEntries = TopikSeedData.createFallbackReadingWithQuestions(
            topic = "디지털 디톡스",
            level = TopikLevel.LEVEL_4
        ).second

        val complexEntry = Vocabulary(
            id = "v-complex",
            word = "표현, 문장",
            translation = "выражение, синоним \"фраза\", оборот",
            transcription = "[표현 / 表現]",
            example = "첫째 줄입니다.\n둘째 \"중요한\" 줄입니다.",
            exampleTranslation = "Первая строка.\r\nВторая, важная строка.",
            translationStatus = TranslationStatus.Translated,
            learningStatus = LearningStatus.Learning,
            exportStatus = ExportStatus.NeedsExport
        )

        val emptyTranslationEntry = Vocabulary(
            id = "v-empty",
            word = "공백",
            translation = "",
            transcription = "",
            example = "  앞뒤 공백  ",
            exampleTranslation = "",
            translationStatus = TranslationStatus.NotTranslated,
            learningStatus = LearningStatus.NotStarted,
            exportStatus = ExportStatus.NeedsExport
        )

        val allEntries = seedEntries + complexEntry + emptyTranslationEntry
        val csv = com.example.ui.saved.CsvExporter.formatVocabularyCsv(allEntries)

        // UTF-8 BOM + 2-column English header + CRLF + round-trip check
        assertTrue(csv.startsWith("\uFEFFTranslation,Korean\r\n"))
        val utf8Bytes = csv.toByteArray(java.nio.charset.StandardCharsets.UTF_8)
        assertEquals(0xEF.toByte(), utf8Bytes[0])
        assertEquals(0xBB.toByte(), utf8Bytes[1])
        assertEquals(0xBF.toByte(), utf8Bytes[2])
        val decoded = String(utf8Bytes, java.nio.charset.StandardCharsets.UTF_8)
        assertEquals(csv, decoded)

        // Verify strictly 2 columns: Translation first, Korean second (no transcription or example)
        assertTrue(decoded.contains("\"перегрузка, перегруженность\",과부하\r\n"))
        assertTrue(decoded.contains("\"инициатива, ведущая роль, контроль\",주도권\r\n"))
        assertTrue(decoded.contains("\"выражение, синоним \"\"фраза\"\", оборот\",\"표현, 문장\"\r\n"))
        assertTrue(!decoded.contains("[표현 / 表現]"))
        assertTrue(!decoded.contains("첫째 줄입니다."))
        // Blank translation must remain empty without synthetic dash distortion
        assertTrue(decoded.contains(",공백\r\n"))

        // Full RFC 4180 round-trip parse (stripping leading BOM): header + all data rows preserved
        val parsedRows = parseRfc4180Csv(decoded.removePrefix("\uFEFF"), delimiter = ',')
        assertEquals(allEntries.size + 1, parsedRows.size)
        assertEquals(listOf("Translation", "Korean"), parsedRows[0])
        allEntries.forEachIndexed { index, expected ->
            val row = parsedRows[index + 1]
            assertEquals(2, row.size)
            assertEquals(expected.translation, row[0])
            assertEquals(expected.word, row[1])
        }

        // Russian localized 2-column header
        val ruCsv = com.example.ui.saved.CsvExporter.formatVocabularyCsv(
            words = listOf(complexEntry),
            language = com.example.data.local.AppLanguage.RUSSIAN
        )
        assertTrue(ruCsv.startsWith("\uFEFFПеревод,Корейский\r\n"))
    }

    @Test
    fun `CsvExporter supports custom delimiter and empty list safely`() {
        assertEquals(
            "\uFEFFTranslation,Korean\r\n",
            com.example.ui.saved.CsvExporter.formatVocabularyCsv(emptyList())
        )
        assertEquals(
            "\uFEFFПеревод,Корейский\r\n",
            com.example.ui.saved.CsvExporter.formatVocabularyCsv(
                emptyList(),
                com.example.data.local.AppLanguage.RUSSIAN
            )
        )

        val vocab = Vocabulary(
            id = "v-custom",
            word = "단어;어휘",
            translation = "слово, термин",
            transcription = "daneo",
            example = "예문",
            exampleTranslation = "пример"
        )
        val semicolonCsv = com.example.ui.saved.CsvExporter.formatVocabularyCsv(
            words = listOf(vocab),
            delimiter = ';'
        )
        assertEquals(
            "\uFEFFTranslation;Korean\r\nслово, термин;\"단어;어휘\"\r\n",
            semicolonCsv
        )
        val parsed = parseRfc4180Csv(semicolonCsv.removePrefix("\uFEFF"), delimiter = ';')
        assertEquals(2, parsed.size)
        assertEquals(listOf("Translation", "Korean"), parsed[0])
        assertEquals(listOf("слово, термин", "단어;어휘"), parsed[1])
    }

    @Test
    fun `CsvExporter neutralizes spreadsheet formula injection prefixes`() {
        val entries = listOf(
            Vocabulary(id = "f1", word = "-dash", translation = "=CMD()", transcription = "", example = "", exampleTranslation = ""),
            Vocabulary(id = "f2", word = "+plus", translation = "@SUM(A1)", transcription = "", example = "", exampleTranslation = ""),
            Vocabulary(id = "f3", word = "\ttab", translation = "\rcr", transcription = "", example = "", exampleTranslation = "")
        )
        val csv = com.example.ui.saved.CsvExporter.formatVocabularyCsv(entries)
        val rows = parseRfc4180Csv(csv.removePrefix("\uFEFF"), delimiter = ',')
        assertEquals(4, rows.size)
        assertEquals("'=CMD()", rows[1][0])
        assertEquals("'-dash", rows[1][1])
        assertEquals("'@SUM(A1)", rows[2][0])
        assertEquals("'+plus", rows[2][1])
        assertEquals("'\rcr", rows[3][0])
        assertEquals("'\ttab", rows[3][1])
    }

    @Test
    fun `LocalDayUtil maps timestamps to local epoch days, day ranges, and cross-year streaks`() {
        val seoulTz = java.util.TimeZone.getTimeZone("Asia/Seoul")
        // 2026-01-01 00:30 KST == 2025-12-31 15:30 UTC
        val seoulNewYear = java.util.Calendar.getInstance(seoulTz).apply {
            set(2026, java.util.Calendar.JANUARY, 1, 0, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val seoulNewYearEve = java.util.Calendar.getInstance(seoulTz).apply {
            set(2025, java.util.Calendar.DECEMBER, 31, 23, 50, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val jan1EpochDay = com.example.ui.common.LocalDayUtil.epochDayFromTimestamp(seoulNewYear, seoulTz)
        val dec31EpochDay = com.example.ui.common.LocalDayUtil.epochDayFromTimestamp(seoulNewYearEve, seoulTz)
        assertEquals(1L, jan1EpochDay - dec31EpochDay)

        val (startMillis, endMillis) = com.example.ui.common.LocalDayUtil.dayRangeMillis(jan1EpochDay, seoulTz)
        assertTrue(seoulNewYear in startMillis until endMillis)
        assertTrue(seoulNewYearEve < startMillis)
        assertEquals(jan1EpochDay, com.example.ui.common.LocalDayUtil.epochDayFromTimestamp(endMillis - 1L, seoulTz))

        val activeSet = setOf(dec31EpochDay - 1L, dec31EpochDay, jan1EpochDay)
        assertEquals(3, com.example.ui.common.LocalDayUtil.computeStreakDays(activeSet, jan1EpochDay))
        assertEquals(3, com.example.ui.common.LocalDayUtil.computeStreakDays(activeSet, jan1EpochDay + 1L))
        assertEquals(0, com.example.ui.common.LocalDayUtil.computeStreakDays(activeSet, jan1EpochDay + 2L))
    }

    @Test
    fun `TopikSeedData sample article has 4 paragraphs, 10 TOPIK questions, isSample flag, and bilingual vocabulary`() {
        val (enAggregate, enVocab) = com.example.data.remote.fallback.TopikSeedData.createSampleReadingWithQuestions(
            language = com.example.data.local.AppLanguage.ENGLISH,
            now = 1_764_374_400_000L
        )
        val (ruAggregate, ruVocab) = com.example.data.remote.fallback.TopikSeedData.createSampleReadingWithQuestions(
            language = com.example.data.local.AppLanguage.RUSSIAN,
            now = 1_764_374_400_000L
        )

        assertTrue(enAggregate.reading.isSample)
        assertEquals(TopikLevel.LEVEL_4, enAggregate.reading.level)
        val paragraphs = enAggregate.reading.passage.split("\n").filter { it.isNotBlank() }
        assertEquals(4, paragraphs.size)
        assertEquals(10, enAggregate.questions.size)
        assertEquals(10, enAggregate.questions.map { it.type }.toSet().size)
        assertEquals(5, enVocab.size)
        assertEquals(5, ruVocab.size)
        assertTrue(enVocab.first().translation != ruVocab.first().translation)
        assertEquals(enAggregate.reading.id, ruAggregate.reading.id)
    }

    @Test
    fun `ReaderSelectionState allows single Korean syllable and arbitrary character ranges without word snapping`() {
        val state = com.example.ui.reader.ReaderSelectionState()
        val paragraph = "작업을 천천히 시작합니다."

        // Select only '작' (index 0) inside '작업을'
        state.selectRange(paragraphIndex = 0, start = 0, end = 0, paragraph = paragraph)
        val first = state.activeSelection
        assertNotNull(first)
        assertEquals("작", first?.text)
        assertEquals(0..0, first?.range)

        // Highlight '작' only, then select '을' (index 2) in the same word '작업을'
        state.toggleHighlight(first!!)
        assertEquals(listOf(0..0), state.pinnedHighlights[0])
        assertNull(state.activeSelection)

        state.selectRange(paragraphIndex = 0, start = 2, end = 2, paragraph = paragraph)
        val particle = state.activeSelection!!
        assertEquals("을", particle.text)
        assertTrue(!state.isSelectionHighlighted(particle))
        state.toggleHighlight(particle)
        assertEquals(listOf(0..0, 2..2), state.pinnedHighlights[0])

        // Overlapping/adjacent selection '작업' (0..1) merges with 0..0 and adjacent 2..2 into 0..2
        state.selectRange(paragraphIndex = 0, start = 0, end = 1, paragraph = paragraph)
        assertTrue(!state.isSelectionHighlighted(state.activeSelection!!))
        state.toggleHighlight(state.activeSelection!!)
        assertEquals(listOf(0..2), state.pinnedHighlights[0])

        // Full coverage check across adjacent ranges '작업을' (0..2) returns true
        state.selectRange(paragraphIndex = 0, start = 0, end = 2, paragraph = paragraph)
        assertTrue(state.isSelectionHighlighted(state.activeSelection!!))

        // Partial unhighlight of '업' (1..1) leaves '작' (0..0) and '을' (2..2) highlighted
        state.selectRange(paragraphIndex = 0, start = 1, end = 1, paragraph = paragraph)
        assertTrue(state.isSelectionHighlighted(state.activeSelection!!))
        state.toggleHighlight(state.activeSelection!!)
        assertEquals(listOf(0..0, 2..2), state.pinnedHighlights[0])

        // Arbitrary multi-word + punctuation selection trims outer spaces cleanly while keeping inner spaces
        state.selectRange(paragraphIndex = 0, start = 3, end = 13, paragraph = paragraph)
        assertEquals("천천히 시작합니다.", state.activeSelection?.text)
        assertEquals(4..13, state.activeSelection?.range)
    }

    @Test
    fun `StudyProgressCalculator computes Golden Hybrid stages level gates Golden Carrots and bilingual labels`() {
        val en = com.example.data.local.AppLanguage.ENGLISH
        val ru = com.example.data.local.AppLanguage.RUSSIAN

        // Fresh default snapshot starts with +5 Welcome Bite (Stage 1: 0–25)
        val fresh = com.example.domain.model.StudyProgressCalculator.calculate(
            com.example.domain.model.StudyStatsSnapshot()
        )
        assertEquals(5, fresh.totalCookies)
        assertEquals(com.example.domain.model.RabbitGrowthStage.STAGE_1_PAPER_KIT, fresh.stage)
        assertEquals(0.2f, fresh.stageProgress, 0.0001f)
        assertEquals(150, fresh.weeklyTarget)
        assertEquals(
            "5 / 25 cookies",
            com.example.domain.model.StudyProgressCalculator.formatStageCookieProgress(5, fresh.stage, en)
        )
        assertEquals(
            "5 / 25 печенек",
            com.example.domain.model.StudyProgressCalculator.formatStageCookieProgress(5, fresh.stage, ru)
        )
        assertEquals(
            "0 / 150 cookies",
            com.example.domain.model.StudyProgressCalculator.formatWeeklyCookieLabel(0, en)
        )
        assertEquals(
            "0 / 150 печенек",
            com.example.domain.model.StudyProgressCalculator.formatWeeklyCookieLabel(0, ru)
        )

        // Stage 2 Ink Hopper (25–90)
        val stage2 = com.example.domain.model.StudyProgressCalculator.calculate(
            com.example.domain.model.StudyStatsSnapshot(totalCookies = 57, totalStudySeconds = 4L * 3_600L + 20L * 60L)
        )
        assertEquals(com.example.domain.model.RabbitGrowthStage.STAGE_2_INK_HOPPER, stage2.stage)
        assertEquals(32f / 65f, stage2.stageProgress, 0.0001f)
        assertEquals("4h 20m", com.example.domain.model.StudyProgressCalculator.formatDuration(stage2.totalStudySeconds, en))
        assertEquals("4 ч 20 мин", com.example.domain.model.StudyProgressCalculator.formatDuration(stage2.totalStudySeconds, ru))

        // Stage 3 Page Runner (90–220)
        val stage3 = com.example.domain.model.StudyProgressCalculator.calculate(
            com.example.domain.model.StudyStatsSnapshot(totalCookies = 155)
        )
        assertEquals(com.example.domain.model.RabbitGrowthStage.STAGE_3_PAGE_RUNNER, stage3.stage)
        assertEquals(0.5f, stage3.stageProgress, 0.0001f)

        // Stage 4 gate: 260 cookies but only 1 TOPIK 4+ article -> held at Stage 3, stageProgress = 1f
        val gatedStage4 = com.example.domain.model.StudyProgressCalculator.calculate(
            com.example.domain.model.StudyStatsSnapshot(totalCookies = 260, completedLevel4PlusCount = 1)
        )
        assertEquals(com.example.domain.model.RabbitGrowthStage.STAGE_3_PAGE_RUNNER, gatedStage4.stage)
        assertEquals(1f, gatedStage4.stageProgress, 0.0001f)
        assertTrue(gatedStage4.isStageGated)
        assertEquals(com.example.domain.model.StageGateLevel.TOPIK_4_PLUS, gatedStage4.nextGateLevel)
        assertEquals(2, gatedStage4.remainingGateArticles)

        // Unlock Stage 4 Margin Sage (220–450) with >= 3 TOPIK 4+ articles
        val stage4 = com.example.domain.model.StudyProgressCalculator.calculate(
            com.example.domain.model.StudyStatsSnapshot(totalCookies = 335, completedLevel4PlusCount = 3)
        )
        assertEquals(com.example.domain.model.RabbitGrowthStage.STAGE_4_MARGIN_SAGE, stage4.stage)
        assertEquals(0.5f, stage4.stageProgress, 0.0001f)
        assertTrue(!stage4.isStageGated)

        // Stage 5 gate: 500 cookies, 3 L4+, only 2 L5-6 -> held at Stage 4, 3 remaining
        val gatedStage5 = com.example.domain.model.StudyProgressCalculator.calculate(
            com.example.domain.model.StudyStatsSnapshot(
                totalCookies = 500,
                completedLevel4PlusCount = 3,
                completedLevel56Count = 2
            )
        )
        assertEquals(com.example.domain.model.RabbitGrowthStage.STAGE_4_MARGIN_SAGE, gatedStage5.stage)
        assertEquals(1f, gatedStage5.stageProgress, 0.0001f)
        assertTrue(gatedStage5.isStageGated)
        assertEquals(com.example.domain.model.StageGateLevel.TOPIK_5_6, gatedStage5.nextGateLevel)
        assertEquals(3, gatedStage5.remainingGateArticles)

        // Stage 5 Moonlight Archivist (450+) & Golden Carrots (+1 per 150 cookies after 450)
        val stage5 = com.example.domain.model.StudyProgressCalculator.calculate(
            com.example.domain.model.StudyStatsSnapshot(
                totalCookies = 760,
                completedLevel4PlusCount = 5,
                completedLevel56Count = 5
            )
        )
        assertEquals(com.example.domain.model.RabbitGrowthStage.STAGE_5_MOONLIGHT_ARCHIVIST, stage5.stage)
        assertEquals(1f, stage5.stageProgress, 0.0001f)
        assertEquals(2, stage5.goldenCarrotsCount) // (760 - 450) / 150 = 2
        assertEquals("760 / 450+ cookies", com.example.domain.model.StudyProgressCalculator.formatStageCookieProgress(760, stage5.stage, en))
        assertEquals("760 / 450+ печенек", com.example.domain.model.StudyProgressCalculator.formatStageCookieProgress(760, stage5.stage, ru))

        // Stage gate & overflow progress formatting (never shows e.g. 91 / 90 or 260 / 220)
        assertEquals(
            "260 cookies · gate pending",
            com.example.domain.model.StudyProgressCalculator.formatStageCookieProgress(
                totalCookies = 260,
                stage = gatedStage4.stage,
                language = en,
                isStageGated = gatedStage4.isStageGated,
                nextGateLevel = gatedStage4.nextGateLevel
            )
        )
        assertEquals(
            "260 печ. · нужен тест 4급+",
            com.example.domain.model.StudyProgressCalculator.formatStageCookieProgress(
                totalCookies = 260,
                stage = gatedStage4.stage,
                language = ru,
                isStageGated = gatedStage4.isStageGated,
                nextGateLevel = gatedStage4.nextGateLevel
            )
        )
        assertEquals(
            "500 печ. · нужен тест 5–6급",
            com.example.domain.model.StudyProgressCalculator.formatStageCookieProgress(
                totalCookies = 500,
                stage = gatedStage5.stage,
                language = ru,
                isStageGated = gatedStage5.isStageGated,
                nextGateLevel = gatedStage5.nextGateLevel
            )
        )
        assertEquals(
            "91 cookies · gate pending",
            com.example.domain.model.StudyProgressCalculator.formatStageCookieProgress(
                totalCookies = 91,
                stage = com.example.domain.model.RabbitGrowthStage.STAGE_2_INK_HOPPER,
                language = en
            )
        )

        // Snow particle alpha over foreground content stays <= 0.25f
        for (factor in listOf(0f, 0.5f, 1f)) {
            val alpha = com.example.ui.theme.computeSnowParticleAlpha(0.35f, 0.75f, factor)
            assertTrue("Snow alpha $alpha exceeded 0.25f", alpha <= 0.25f)
            assertTrue("Snow alpha $alpha should be positive", alpha > 0f)
        }
    }

    @Test
    fun `StudyProgressCalculator Golden Hybrid quiz reward covers anti-clicker bonuses caps and anti-rollback`() {
        val calc = com.example.domain.model.StudyProgressCalculator

        // T_min clamping: 90s floor, 240s ceiling
        assertEquals(90L, calc.minReadingSecondsForLength(100))
        assertEquals(140L, calc.minReadingSecondsForLength(600))
        assertEquals(240L, calc.minReadingSecondsForLength(2000))

        // Anti-clicker gate blocks < T_min
        val blocked = calc.calculateQuizReward(
            level = TopikLevel.LEVEL_4,
            correctCount = 10,
            totalQuestions = 10,
            sessionSeconds = 89L,
            passageLength = 100,
            wordsSavedForReading = 5,
            isFirstBiteEligible = true
        )
        assertTrue(!blocked.passedAntiClickerGate)
        assertEquals(0, blocked.totalCookies)

        // TOPIK 3: 8/10, 200s (<= T_fast 430 for L=500), 2 words saved, First Bite eligible
        // Effort 3 + Accuracy 8 + Mastery 2 + ExamPace 2 + Vocab 1 + FirstBite 5 = 21
        val t3 = calc.calculateQuizReward(
            level = TopikLevel.LEVEL_3,
            correctCount = 8,
            totalQuestions = 10,
            sessionSeconds = 200L,
            passageLength = 500,
            wordsSavedForReading = 2,
            isFirstBiteEligible = true,
            topik3BonusesToday = 0
        )
        assertTrue(t3.passedAntiClickerGate)
        assertEquals(3, t3.effortBase)
        assertEquals(8, t3.accuracyCookies)
        assertEquals(2, t3.masteryBonus)
        assertEquals(2, t3.examPaceBonus)
        assertEquals(1, t3.vocabularyBonus)
        assertEquals(5, t3.firstBiteBonus)
        assertEquals(21, t3.totalCookies)
        assertTrue(t3.consumedTopik3BonusSlot)

        // TOPIK 3 anti-farm cap: 2 bonuses already used today -> Mastery & Exam Pace = 0
        val t3Capped = calc.calculateQuizReward(
            level = TopikLevel.LEVEL_3,
            correctCount = 10,
            totalQuestions = 10,
            sessionSeconds = 200L,
            passageLength = 500,
            wordsSavedForReading = 3,
            isFirstBiteEligible = false,
            topik3BonusesToday = 2
        )
        assertEquals(0, t3Capped.masteryBonus)
        assertEquals(0, t3Capped.examPaceBonus)
        assertEquals(2, t3Capped.vocabularyBonus)
        assertEquals(3 + 10 + 2, t3Capped.totalCookies)

        // TOPIK 5-6 long session (> 1200s): Mastery & Exam Pace omitted, vocab & base still apply
        val t56Slow = calc.calculateQuizReward(
            level = TopikLevel.LEVEL_5_6,
            correctCount = 10,
            totalQuestions = 10,
            sessionSeconds = 1_201L,
            passageLength = 900,
            wordsSavedForReading = 4,
            isFirstBiteEligible = true,
            isClockRolledBack = true // blocks First Bite!
        )
        assertEquals(7, t56Slow.effortBase)
        assertEquals(30, t56Slow.accuracyCookies)
        assertEquals(0, t56Slow.masteryBonus)
        assertEquals(0, t56Slow.examPaceBonus)
        assertEquals(2, t56Slow.vocabularyBonus)
        assertEquals(0, t56Slow.firstBiteBonus)
        assertEquals(39, t56Slow.totalCookies)

        // Stopwatch formatting
        assertEquals("00:00", calc.formatStopwatch(0L))
        assertEquals("02:05", calc.formatStopwatch(125L))
        assertEquals("100:00", calc.formatStopwatch(6_000L))
    }

    @Test
    fun `LocalDayUtil 04_00 AM study day boundary anti-rollback and Spare Carrot weekly rollover work`() {
        val seoulTz = java.util.TimeZone.getTimeZone("Asia/Seoul")
        // Monday 2026-12-07 03:59 KST still belongs to Sunday 2026-12-06 (ISO week 2026-W49)
        val beforeBoundary = java.util.Calendar.getInstance(seoulTz).apply {
            clear()
            set(2026, java.util.Calendar.DECEMBER, 7, 3, 59, 0)
        }.timeInMillis
        // Monday 2026-12-07 04:00 KST starts Monday 2026-12-07 (ISO week 2026-W50)
        val atBoundary = beforeBoundary + 60_000L

        assertEquals("2026-12-06", com.example.ui.common.LocalDayUtil.studyDayDateString(beforeBoundary, seoulTz))
        assertEquals("2026-W49", com.example.ui.common.LocalDayUtil.studyIsoWeekId(beforeBoundary, seoulTz))
        assertEquals("2026-12-07", com.example.ui.common.LocalDayUtil.studyDayDateString(atBoundary, seoulTz))
        assertEquals("2026-W50", com.example.ui.common.LocalDayUtil.studyIsoWeekId(atBoundary, seoulTz))

        // Anti-clock-rollback: 5-min tolerance
        val calc = com.example.domain.model.StudyProgressCalculator
        assertTrue(!calc.isClockRolledBack(atBoundary - 120_000L, atBoundary))
        assertTrue(calc.isClockRolledBack(atBoundary - 301_000L, atBoundary))

        // Weekly rollover with Spare Carrot saves weekly streak when week closed with < 3 articles
        val savedRollover = calc.evaluateWeeklyRollover(
            lastResetWeekId = "2026-W49",
            currentWeekId = "2026-W50",
            weeklyCookies = 80,
            weeklyValidArticlesCount = 2,
            weeklySealClaimed = false,
            weeklyStreakCount = 4,
            spareCarrotsCount = 1
        )
        assertTrue(savedRollover.rolledOver)
        assertEquals(0, savedRollover.weeklyCookies)
        assertEquals(0, savedRollover.weeklyValidArticlesCount)
        assertEquals(4, savedRollover.weeklyStreakCount)
        assertEquals(0, savedRollover.spareCarrotsCount)

        // Multi-week gap exceeding stored Spare Carrots resets weekly streak to 0
        val brokenRollover = calc.evaluateWeeklyRollover(
            lastResetWeekId = "2026-W48",
            currentWeekId = "2026-W50",
            weeklyCookies = 20,
            weeklyValidArticlesCount = 1,
            weeklySealClaimed = false,
            weeklyStreakCount = 4,
            spareCarrotsCount = 1
        )
        assertEquals(0, brokenRollover.weeklyStreakCount)
        assertEquals(0, brokenRollover.spareCarrotsCount)
    }


    @Test
    fun `StudySessionTracker pauses after 90s idle resumes on interaction and flushes once`() {
        var nowMs = 1_000L
        val flushedChunks = mutableListOf<Long>()
        val tracker = com.example.ui.common.StudySessionTracker(
            idleTimeoutMs = 90_000L,
            clockMs = { nowMs },
            onFlushSeconds = { flushedChunks.add(it) }
        )

        // Active ticks within 90s window
        nowMs += 1_000L
        assertTrue(tracker.onTick())
        nowMs += 89_000L // exactly 90_000ms since start (1_000 -> 91_000) -> still counted
        assertTrue(tracker.onTick())
        assertEquals(2L, tracker.pendingSecondsCount())

        // Cross 90s idle threshold -> paused
        nowMs += 1_000L // 91_000ms elapsed since last interaction
        assertTrue(!tracker.onTick())
        assertEquals(2L, tracker.pendingSecondsCount())

        // Scroll interaction resets idle clock and resumes counting
        tracker.nestedScrollConnection.onPreScroll(
            available = androidx.compose.ui.geometry.Offset(0f, -12f),
            source = androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput
        )
        nowMs += 1_000L
        assertTrue(tracker.onTick())
        assertEquals(3L, tracker.pendingSecondsCount())

        // ON_PAUSE flushes once, ON_STOP + onDispose don't double-flush
        tracker.onLifecyclePauseOrStop()
        tracker.onLifecyclePauseOrStop()
        tracker.flush()
        assertEquals(listOf(3L), flushedChunks)
        assertEquals(0L, tracker.pendingSecondsCount())

        // Ticking while paused does not accumulate until ON_RESUME
        nowMs += 1_000L
        assertTrue(!tracker.onTick())
        tracker.onLifecycleResume()
        nowMs += 1_000L
        assertTrue(tracker.onTick())
        tracker.flush()
        assertEquals(listOf(3L, 1L), flushedChunks)
    }

    @Test
    fun `AppTheme presets define exact colors snow flags and safe storage mapping`() {
        assertEquals(2, com.example.ui.theme.AppTheme.entries.size)
        assertEquals(com.example.ui.theme.AppTheme.CRISP_CREAM, com.example.ui.theme.AppTheme.fromStorageKey(null))
        assertEquals(com.example.ui.theme.AppTheme.CRISP_CREAM, com.example.ui.theme.AppTheme.fromStorageKey("unknown"))
        assertEquals(com.example.ui.theme.AppTheme.CRISP_CREAM, com.example.ui.theme.AppTheme.fromStorageKey("WINTER_PAPER"))
        assertEquals(com.example.ui.theme.AppTheme.WARM_CHARCOAL, com.example.ui.theme.AppTheme.fromStorageKey("WARM_CHARCOAL"))

        val cream = com.example.ui.theme.paletteForTheme(com.example.ui.theme.AppTheme.CRISP_CREAM)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFF4EFE6), cream.background)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFEAE2D3), cream.sheetBackground)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFEAE2D3), cream.surface)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF2B2118), cream.textPrimary)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF2B2118), cream.borderStrong)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF5C5248), cream.textSecondary)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFD5CCB9), cream.progressTrack)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFD5CCB9), cream.surfaceSoft)
        org.junit.Assert.assertNotEquals(cream.surface, cream.surfaceSoft)
        org.junit.Assert.assertNotEquals(cream.accentDark, cream.sheetOptionSurface)
        assertEquals(false, cream.isDark)
        assertEquals(false, cream.hasSnow)
        assertEquals(false, cream.hasSnowdrift)
        assertEquals(true, cream.isFestiveDecorEnabled)

        val charcoal = com.example.ui.theme.paletteForTheme(com.example.ui.theme.AppTheme.WARM_CHARCOAL)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF1E1B18), charcoal.background)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF0D0B0A), charcoal.sheetBackground)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF0D0B0A), charcoal.surface)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFE8E0CC), charcoal.textPrimary)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFE8E0CC), charcoal.borderStrong)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFACA395), charcoal.textSecondary)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF3A332C), charcoal.surfaceSoft)
        org.junit.Assert.assertNotEquals(charcoal.accentDark, charcoal.sheetOptionSurface)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF3A332C), charcoal.progressTrack)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFFFFFFF), charcoal.snowParticleColor)
        assertEquals(0.35f, charcoal.snowAlphaMin, 0.0001f)
        assertEquals(0.75f, charcoal.snowAlphaMax, 0.0001f)
        assertEquals(true, charcoal.isDark)
        assertEquals(true, charcoal.hasSnow)
        assertEquals(true, charcoal.hasSnowdrift)
        assertEquals(true, charcoal.isFestiveDecorEnabled)
    }

    @Test
    fun `CrispCream textSecondary satisfies WCAG AA contrast on all cream surfaces`() {
        val cream = com.example.ui.theme.paletteForTheme(com.example.ui.theme.AppTheme.CRISP_CREAM)
        assertTrue(wcagContrast(cream.textSecondary, cream.background) >= 4.5)
        assertTrue(wcagContrast(cream.textSecondary, cream.surface) >= 4.5)
        assertTrue(wcagContrast(cream.textSecondary, cream.surfaceSoft) >= 4.5)
    }

    private fun wcagContrast(fg: androidx.compose.ui.graphics.Color, bg: androidx.compose.ui.graphics.Color): Double {
        fun linearize(channel: Float): Double {
            val c = channel.toDouble()
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        fun relLuminance(color: androidx.compose.ui.graphics.Color): Double =
            0.2126 * linearize(color.red) + 0.7152 * linearize(color.green) + 0.0722 * linearize(color.blue)

        val l1 = relLuminance(fg)
        val l2 = relLuminance(bg)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun parseRfc4180Csv(content: String, delimiter: Char): List<List<String>> {
        if (content.isEmpty()) return emptyList()
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < content.length) {
            val ch = content[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < content.length && content[i + 1] == '"') {
                        currentField.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    currentField.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    delimiter -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                    }
                    '\r' -> {
                        if (i + 1 < content.length && content[i + 1] == '\n') {
                            // Skip CR in CRLF sequence
                        } else {
                            currentRow.add(currentField.toString())
                            currentField.clear()
                            rows.add(currentRow)
                            currentRow = mutableListOf()
                        }
                    }
                    '\n' -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    else -> currentField.append(ch)
                }
            }
            i++
        }
        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            rows.add(currentRow)
        }
        return rows
    }
}
