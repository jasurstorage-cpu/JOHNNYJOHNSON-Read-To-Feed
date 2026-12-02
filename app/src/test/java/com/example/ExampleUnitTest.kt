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

        // UTF-8 round-trip check
        val utf8Bytes = csv.toByteArray(java.nio.charset.StandardCharsets.UTF_8)
        val decoded = String(utf8Bytes, java.nio.charset.StandardCharsets.UTF_8)
        assertEquals(csv, decoded)

        // Verify comma delimiter & quoting of synonyms with commas
        assertTrue(decoded.contains("과부하,\"перегрузка, перегруженность\",[과:부하 / 過負荷],"))
        assertTrue(decoded.contains("주도권,\"инициатива, ведущая роль, контроль\",[주도꿘 / 主導權],"))
        assertTrue(decoded.contains("\"표현, 문장\",\"выражение, синоним \"\"фраза\"\", оборот\",[표현 / 表現],\"첫째 줄입니다.\n둘째 \"\"중요한\"\" 줄입니다.\",\"Первая строка.\r\nВторая, важная строка.\""))
        // Blank translation must remain empty without synthetic dash distortion, whitespace preserved in quotes
        assertTrue(decoded.contains("공백,,,\"  앞뒤 공백  \",\n"))

        // Full RFC 4180 round-trip parse: zero lost/corrupted rows or cells
        val parsedRows = parseRfc4180Csv(decoded, delimiter = ',')
        assertEquals(allEntries.size, parsedRows.size)
        allEntries.forEachIndexed { index, expected ->
            val row = parsedRows[index]
            assertEquals(5, row.size)
            assertEquals(expected.word, row[0])
            assertEquals(expected.translation, row[1])
            assertEquals(expected.transcription, row[2])
            assertEquals(expected.example, row[3])
            assertEquals(expected.exampleTranslation, row[4])
        }
    }

    @Test
    fun `CsvExporter supports custom delimiter and empty list safely`() {
        assertEquals("", com.example.ui.saved.CsvExporter.formatVocabularyCsv(emptyList()))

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
        assertEquals("\"단어;어휘\";слово, термин;daneo;예문;пример\n", semicolonCsv)
        val parsed = parseRfc4180Csv(semicolonCsv, delimiter = ';')
        assertEquals(1, parsed.size)
        assertEquals(listOf("단어;어휘", "слово, термин", "daneo", "예문", "пример"), parsed[0])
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
