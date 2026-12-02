package com.example.data.remote.fallback

import com.example.data.local.AppLanguage
import com.example.domain.model.ExportStatus
import com.example.domain.model.LearningStatus
import com.example.domain.model.Question
import com.example.domain.model.Reading
import com.example.domain.model.ReadingWithQuestions
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import com.example.domain.model.TranslationStatus
import com.example.domain.model.Vocabulary
import java.util.UUID

/**
 * Curated offline fallback TOPIK reading data.
 * Used whenever network connection is lost or Gemini API returns an error.
 */
object TopikSeedData {

    fun createFallbackReadingWithQuestions(topic: String, level: TopikLevel): Pair<ReadingWithQuestions, List<Vocabulary>> {
        val readingId = "reading-seed-${UUID.randomUUID()}"
        val now = System.currentTimeMillis()

        val passage = """
            현대인들은 하루의 대부분을 스마트폰과 컴퓨터 화면 앞에서 보낸다. 정보통신 기술의 발달은 우리의 일상을 편리하게 만들었지만, 동시에 뇌의 피로도를 급격히 증가시키는 부작용을 낳았다. 뇌는 끊임없이 밀려드는 자극과 알림을 처리하느라 깊은 휴식을 취하지 못하고 만성 과부하 상태에 빠지게 된다.
            
            이러한 문제의 대안으로 최근 ‘디지털 디톡스(Digital Detox)’가 큰 주목을 받고 있다. 디지털 디톡스란 일정 기간 전자기기 사용을 의도적으로 중단하거나 최소화하여 심신의 안정을 되찾는 활동을 의미한다. [ ㉠ ] 실제로 한 대학 연구팀의 실험에 따르면, 일주일 동안 스마트폰 사용 시간을 절반으로 줄인 참가자들은 스트레스 수치가 약 23% 감소했고 집중력과 수면의 질이 크게 향상된 것으로 나타났다. [ ㉡ ]
            
            그러나 무턱대고 모든 디지털 기기를 차단하는 극단적인 방식은 오히려 불안감과 고립감을 유발할 수 있다. [ ㉢ ] 전문가들은 기기를 완전히 끊는 것보다 ‘식사 시간 스마트폰 내려놓기’, ‘취침 1시간 전 화면 끄기’와 같이 일상에서 실천 가능한 작은 규칙부터 정착시키는 것이 ㉣바람직하다고 조언한다. 결국 진정한 디지털 디톡스는 기술을 거부하는 것이 아니라 기술에 종속된 주도권을 다시 인간의 손으로 되찾아오는 과정이다.
        """.trimIndent()

        val reading = Reading(
            id = readingId,
            title = if (topic.isNotBlank()) "디지털 디톡스와 건강: $topic" else "현대 사회의 디지털 디톡스와 뇌 휴식",
            topic = topic.ifBlank { "디지털 디톡스와 뇌 건강" },
            level = level,
            passage = passage,
            createdAt = now
        )

        val questions = listOf(
            // 1. MAIN_IDEA
            Question(
                id = "$readingId-q1",
                readingId = readingId,
                type = TopikQuestionType.MAIN_IDEA,
                text = "이 글의 중심 생각으로 가장 알맞은 것을 고르십시오.",
                options = listOf(
                    "스마트폰의 기능 향상을 위한 기술 개발이 시급하다.",
                    "무리한 차단보다 일상 속 점진적인 디지털 디톡스 실천이 필요하다.",
                    "디지털 기기는 인간 관계 단절을 유발하므로 영구히 금지해야 한다.",
                    "집중력 향상을 위해서는 스마트폰 어플리케이션을 적극 활용해야 한다."
                ),
                correctAnswer = 1,
                explanation = "글쓴이는 기술을 무조건 거부하거나 극단적으로 차단하기보다 일상 속에서 실천 가능한 작은 규칙을 통해 기술에 대한 주도권을 회복해야 한다고 강조하고 있습니다.",
                evidence = "전문가들은 기기를 완전히 끊는 것보다 ... 작은 규칙부터 정착시키는 것이 바람직하다고 조언한다."
            ),

            // 2. DETAIL_MATCH
            Question(
                id = "$readingId-q2",
                readingId = readingId,
                type = TopikQuestionType.DETAIL_MATCH,
                text = "이 글의 내용과 일치하는 것을 고르십시오.",
                options = listOf(
                    "현대인의 뇌는 디지털 자극으로 인해 만성 과부하 상태에 노출되기 쉽다.",
                    "실험 참가자들은 스마트폰을 줄였을 때 수면 장애가 더 악화되었다.",
                    "디지털 디톡스는 모든 전자기기를 영원히 처분하는 운동이다.",
                    "스마트폰 사용 시간을 줄여도 스트레스 수치에는 아무런 변화가 없다."
                ),
                correctAnswer = 0,
                explanation = "본문 첫 문단에서 뇌가 쏟아지는 자극과 알림으로 인해 만성 과부하 상태에 빠진다고 명시되어 있습니다.",
                evidence = "뇌는 끊임없이 밀려드는 자극과 알림을 처리하느라 ... 만성 과부하 상태에 빠지게 된다."
            ),

            // 3. SENTENCE_ORDERING
            Question(
                id = "$readingId-q3",
                readingId = readingId,
                type = TopikQuestionType.SENTENCE_ORDERING,
                text = "다음을 순서대로 맞게 배열한 것을 고르십시오.\n(가) 이에 따라 피로를 줄이려는 시도가 늘고 있다.\n(나) 현대인은 많은 시간을 전자기기와 함께한다.\n(다) 그 결과 뇌는 심각한 자극 과잉에 직면한다.\n(라) 대표적인 예로 디지털 디톡스를 들 수 있다.",
                options = listOf(
                    "(나) - (다) - (가) - (라)",
                    "(나) - (가) - (다) - (라)",
                    "(다) - (나) - (라) - (가)",
                    "(가) - (나) - (라) - (다)"
                ),
                correctAnswer = 0,
                explanation = "(나) 전자기기 사용 현황 제시 -> (다) 그로 인한 뇌 과잉 결과 -> (가) 피로 감소 노력 등장 -> (라) 구체적 예시 제시 순서가 가장 자연스럽습니다.",
                evidence = "원인(현대인의 기기 사용) -> 문제점(뇌 과부하) -> 대안 모색 -> 구체적 예시(디톡스)"
            ),

            // 4. SENTENCE_INSERTION
            Question(
                id = "$readingId-q4",
                readingId = readingId,
                type = TopikQuestionType.SENTENCE_INSERTION,
                text = "다음 문장이 들어가기에 가장 알맞은 곳을 고르십시오.\n[ 특히 자기 전 화면을 멀리하면 멜라토닌 분비가 원활해져 깊은 잠에 들 수 있다. ]",
                options = listOf(
                    "㉠",
                    "㉡",
                    "㉢",
                    "㉣"
                ),
                correctAnswer = 1,
                explanation = "수면의 질 향상과 스트레스 감소를 언급한 연구 결과 직후인 ㉡에 배치되는 것이 맥락상 가장 적합합니다.",
                evidence = "일주일 동안 스마트폰 사용 시간을 절반으로 줄인 참가자들은 ... 수면의 질이 크게 향상된 것으로 나타났다."
            ),

            // 5. GRAMMAR_AND_EXPRESSION
            Question(
                id = "$readingId-q5",
                readingId = readingId,
                type = TopikQuestionType.GRAMMAR_AND_EXPRESSION,
                text = "다음 밑줄 친 부분과 바꾸어 쓸 때 가장 알맞은 문법 표현을 고르십시오.\n[ 알림을 처리하느라 깊은 휴식을 취하지 못하고 ]",
                options = listOf(
                    "알림을 처리하기는커녕",
                    "알림을 처리하는 탓에",
                    "알림을 처리하는 대신에",
                    "알림을 처리할 정도로"
                ),
                correctAnswer = 1,
                explanation = "'-느라'는 부정적인 결과의 원인을 나타내므로, 부정적 원인을 나타내는 '-는 탓에'와 교체 가능합니다.",
                evidence = "부정적 결과(휴식을 취하지 못함)의 원인을 나타내는 연결어미 문법 파악"
            ),

            // 6. BLANK_INFERENCE
            Question(
                id = "$readingId-q6",
                readingId = readingId,
                type = TopikQuestionType.BLANK_INFERENCE,
                text = "글의 흐름으로 보아 다음 [   ]에 들어갈 말로 가장 알맞은 것을 고르십시오.\n'극단적인 차단은 고립감을 낳으므로 작은 습관부터 (         ) 것이 중요하다.'",
                options = listOf(
                    "차츰차츰 형성해 나가는",
                    "남김없이 포기해 버리는",
                    "주변 사람들에게 강요하는",
                    "미래로 한없이 미루는"
                ),
                correctAnswer = 0,
                explanation = "본문에서 작은 규칙부터 점진적으로 정착시키라고 조언하므로 '차츰차츰 형성해 나가는'이 정답입니다.",
                evidence = "작은 규칙부터 정착시키는 것이 바람직하다고 조언한다."
            ),

            // 7. MOOD_AND_ATTITUDE
            Question(
                id = "$readingId-q7",
                readingId = readingId,
                type = TopikQuestionType.MOOD_AND_ATTITUDE,
                text = "이 글에 나타난 글쓴이의 태도로 가장 적절한 것을 고르십시오.",
                options = listOf(
                    "비관적이고 기술 혐오적인 태도",
                    "균형 잡히고 현실적인 실천을 권유하는 태도",
                    "방관자적이고 무관심한 태도",
                    "과거 지향적이고 감상적인 태도"
                ),
                correctAnswer = 1,
                explanation = "글쓴이는 디지털 기술 자체를 배척하지 않으면서도 인간의 주도권을 되찾기 위한 실천적이고 균형 있는 방안을 제시하고 있습니다.",
                evidence = "기술을 거부하는 것이 아니라 기술에 종속된 주도권을 다시 인간의 손으로 되찾아오는 과정이다."
            ),

            // 8. WRITER_PURPOSE
            Question(
                id = "$readingId-q8",
                readingId = readingId,
                type = TopikQuestionType.WRITER_PURPOSE,
                text = "글쓴이가 이 글을 쓴 주된 목적으로 가장 알맞은 것을 고르십시오.",
                options = listOf(
                    "디지털 기기의 과도한 사용 폐해를 알리고 현명한 사용 습관 형성을 독려하기 위해",
                    "최신 스마트폰 애플리케이션의 편리성을 홍보하기 위해",
                    "대학 연구팀의 실험 윤리 위반 문제를 고발하기 위해",
                    "전자기기 제조 기업에 대한 정부의 강력한 규제를 촉구하기 위해"
                ),
                correctAnswer = 0,
                explanation = "글 전체를 통해 전자기기 과용의 문제점을 짚고, 건강하고 현실적인 디지털 디톡스 실천을 독려하고 있습니다.",
                evidence = "글의 전체 맥락 및 전문가 조언 인용"
            ),

            // 9. UNDERLINED_MEANING
            Question(
                id = "$readingId-q9",
                readingId = readingId,
                type = TopikQuestionType.UNDERLINED_MEANING,
                text = "밑줄 친 ㉣'바람직하다'의 문맥적 의미와 가장 가까운 것을 고르십시오.",
                options = listOf(
                    "이상적이고 옳다",
                    "복잡하고 모호하다",
                    "불필요하고 번거롭다",
                    "불가피하고 위험하다"
                ),
                correctAnswer = 0,
                explanation = "'바람직하다'는 '좋게 생각할 만한 가치가 있다', '옳거나 이상적이다'의 뜻입니다.",
                evidence = "전문가들이 권장하는 올바른 실천 방향 제시"
            ),

            // 10. LOGICAL_REASONING
            Question(
                id = "$readingId-q10",
                readingId = readingId,
                type = TopikQuestionType.LOGICAL_REASONING,
                text = "이 글의 내용을 바탕으로 유추할 수 있는 사실로 가장 적절한 것을 고르십시오.",
                options = listOf(
                    "기기를 억지로 완전히 끄면 심리적 불안감이 증폭될 위험이 있다.",
                    "디지털 디톡스를 하면 뇌 기능이 영구적으로 멈추게 된다.",
                    "스마트폰을 사용할수록 스트레스 수치는 무조건 떨어진다.",
                    "미래에는 모든 정보통신 기술이 사라지게 될 것이다."
                ),
                correctAnswer = 0,
                explanation = "본문에서 '무턱대고 모든 디지털 기기를 차단하는 극단적인 방식은 오히려 불안감과 고립감을 유발할 수 있다'고 논리적으로 서술하고 있습니다.",
                evidence = "극단적인 방식은 오히려 불안감과 고립감을 유발할 수 있다."
            )
        )

        val vocabulary = listOf(
            Vocabulary(
                id = "vocab-seed-1",
                word = "과부하",
                translation = "перегрузка, перегруженность",
                transcription = "[과:부하 / 過負荷]",
                example = "뇌는 끊임없이 밀려드는 자극으로 인해 만성 과부하 상태에 빠지게 된다.",
                exampleTranslation = "Мозг впадает в состояние хронической перегрузки из-за непрерывно нарастающих раздражителей.",
                translationStatus = TranslationStatus.Translated,
                learningStatus = LearningStatus.NotStarted,
                exportStatus = ExportStatus.NeedsExport,
                sourceReadingId = readingId,
                createdAt = now,
                updatedAt = now
            ),
            Vocabulary(
                id = "vocab-seed-2",
                word = "주도권",
                translation = "инициатива, ведущая роль, контроль",
                transcription = "[주도꿘 / 主導權]",
                example = "기술에 종속된 주도권을 다시 인간의 손으로 되찾아오는 과정이다.",
                exampleTranslation = "Это процесс возвращения контроля, порабощенного технологиями, обратно в руки человека.",
                translationStatus = TranslationStatus.Translated,
                learningStatus = LearningStatus.Learning,
                exportStatus = ExportStatus.NeedsExport,
                sourceReadingId = readingId,
                createdAt = now,
                updatedAt = now
            ),
            Vocabulary(
                id = "vocab-seed-3",
                word = "종속되다",
                translation = "подчиняться, зависеть, быть порабощенным",
                transcription = "[종속뙤다 / 從屬-]",
                example = "스마트폰에 삶이 종속되지 않도록 주의해야 한다.",
                exampleTranslation = "Нужно следить за тем, чтобы жизнь не стала зависимой от смартфона.",
                translationStatus = TranslationStatus.Translated,
                learningStatus = LearningStatus.NotStarted,
                exportStatus = ExportStatus.NeedsExport,
                sourceReadingId = readingId,
                createdAt = now,
                updatedAt = now
            ),
            Vocabulary(
                id = "vocab-seed-4",
                word = "고립감",
                translation = "чувство изоляции, оторванности",
                transcription = "[고립깜 / 孤立感]",
                example = "극단적으로 기기를 차단하면 극심한 고립감을 느낄 수 있다.",
                exampleTranslation = "Крайнее ограничение устройств может вызвать острое чувство изоляции.",
                translationStatus = TranslationStatus.Translated,
                learningStatus = LearningStatus.NotStarted,
                exportStatus = ExportStatus.NeedsExport,
                sourceReadingId = readingId,
                createdAt = now,
                updatedAt = now
            ),
            Vocabulary(
                id = "vocab-seed-5",
                word = "정착시키다",
                translation = "внедрять, укоренять, закреплять",
                transcription = "[정착씨키다 / 定着-]",
                example = "작은 습관부터 생활 속에 정착시키는 노력이 필요하다.",
                exampleTranslation = "Необходимо прилагать усилия для закрепления в жизни даже небольших привычек.",
                translationStatus = TranslationStatus.Translated,
                learningStatus = LearningStatus.Learned,
                exportStatus = ExportStatus.Exported,
                sourceReadingId = readingId,
                createdAt = now,
                updatedAt = now
            )
        )

        return Pair(ReadingWithQuestions(reading, questions), vocabulary)
    }

    const val SAMPLE_READING_ID = "sample_topik_level_4_reading"

    fun isSampleReadingId(id: String): Boolean = id == SAMPLE_READING_ID

    fun createSampleReadingWithQuestions(
        language: AppLanguage = AppLanguage.ENGLISH,
        now: Long = System.currentTimeMillis()
    ): Pair<ReadingWithQuestions, List<Vocabulary>> {
        val readingId = SAMPLE_READING_ID
        val isRussian = language == AppLanguage.RUSSIAN

        val passage = """
            요즘 사람들은 짧은 영상과 뉴스 요약본에 익숙해지면서 긴 글을 끝까지 읽는 데 어려움을 겪곤 한다. 화면을 빠르게 내리며 핵심 단어만 훑어보는 습관은 정보를 신속하게 얻는 데에는 유리하지만, 글의 전체 맥락을 깊이 이해하는 능력은 점차 약화시킨다.

            이러한 문제에 대응하여 최근 주목받고 있는 독서 방식이 바로 ‘슬로우 리딩(Slow Reading)’이다. [ ㉠ ] 슬로우 리딩이란 정해진 분량을 빨리 끝내는 데 목적을 두지 않고, 한 문장씩 천천히 곱씹으며 글쓴이의 의도와 근거를 스스로 따져 보는 읽기 방법이다. [ ㉡ ] 실제로 한 독서 교육 연구에 따르면, 하루에 20분씩 천천히 글을 읽고 핵심 내용을 정리한 학생들은 빠르게 다독한 학생들보다 글의 논리 구조를 파악하는 능력이 눈에 띄게 향상되었다.

            천천히 읽기는 단순히 문자를 해독하는 과정을 넘어 자신만의 생각을 키우는 훈련이기도 하다. 낯선 어휘가 나올 때마다 문맥 속에서 의미를 짐작해 보고, 중요하거나 인상 깊은 표현에 밑줄을 그으며 읽으면 기억에 훨씬 오래 남는다. [ ㉢ ] 또한 글의 주장과 반대되는 관점도 함께 떠올려 봄으로써 비판적 사고력을 자연스럽게 기를 수 있다.

            물론 바쁜 일상 속에서 매일 긴 글을 정독하는 일이 처음에는 ㉣만만치 않게 느껴질 수 있다. 그러나 하루 10분이라도 속도를 늦추고 문장과 문장 사이의 숨은 뜻을 음미하는 습관을 들인다면, 읽기는 단순한 정보 소비를 넘어 삶을 풍요롭게 만드는 지적 경험으로 자리 잡을 것이다.
        """.trimIndent()

        val reading = Reading(
            id = readingId,
            title = "천천히 읽기와 깊은 사고의 힘",
            topic = if (isRussian) "Медленное чтение и концентрация · TOPIK II" else "Slow Reading & Deep Focus · TOPIK II",
            level = TopikLevel.LEVEL_4,
            passage = passage,
            createdAt = now
        )

        val questions = listOf(
            Question(
                id = "$readingId-q1",
                readingId = readingId,
                type = TopikQuestionType.MAIN_IDEA,
                text = "이 글의 중심 생각으로 가장 알맞은 것을 고르십시오.",
                options = listOf(
                    "짧은 영상을 활용하면 독서 속도를 빠르게 높일 수 있다.",
                    "속도를 늦추고 깊이 있게 읽는 습관이 사고력과 이해력을 키워 준다.",
                    "다독을 실천하려면 하루에 최소 세 권 이상의 책을 읽어야 한다.",
                    "어려운 어휘가 나오면 사전을 찾지 말고 바로 넘어가야 한다."
                ),
                correctAnswer = 1,
                explanation = "글쓴이는 빠른 정보 소비보다 한 문장씩 곱씹으며 천천히 읽는 습관이 글의 맥락 파악과 비판적 사고력을 길러 준다고 강조하고 있습니다.",
                evidence = "하루 10분이라도 속도를 늦추고 문장과 문장 사이의 숨은 뜻을 음미하는 습관을 들인다면 ... 삶을 풍요롭게 만드는 지적 경험으로 자리 잡을 것이다."
            ),
            Question(
                id = "$readingId-q2",
                readingId = readingId,
                type = TopikQuestionType.DETAIL_MATCH,
                text = "이 글의 내용과 일치하는 것을 고르십시오.",
                options = listOf(
                    "핵심 단어만 빠르게 훑어보는 습관은 글의 전체 맥락을 깊이 이해하는 데 도움이 된다.",
                    "슬로우 리딩은 정해진 분량을 최대한 짧은 시간 안에 읽는 훈련이다.",
                    "천천히 글을 읽고 핵심을 정리한 학생들은 논리 구조 파악 능력이 향상되었다.",
                    "글의 주장과 반대되는 관점을 떠올리면 글의 흐름을 놓치기 쉽다."
                ),
                correctAnswer = 2,
                explanation = "둘째 문단의 연구 결과에서 하루 20분씩 천천히 글을 읽고 핵심 내용을 정리한 학생들의 논리 구조 파악 능력이 향상되었다고 밝혔습니다.",
                evidence = "하루에 20분씩 천천히 글을 읽고 핵심 내용을 정리한 학생들은 빠르게 다독한 학생들보다 글의 논리 구조를 파악하는 능력이 눈에 띄게 향상되었다."
            ),
            Question(
                id = "$readingId-q3",
                readingId = readingId,
                type = TopikQuestionType.SENTENCE_ORDERING,
                text = "다음을 순서대로 맞게 배열한 것을 고르십시오.\n(가) 이에 비해 천천히 읽기는 글의 논리를 깊이 따져 보게 한다.\n(나) 현대인은 짧은 글과 영상에 익숙해져 긴 글을 버거워한다.\n(다) 그 결과 전체 맥락을 놓친 채 단편적인 정보만 소비하기 쉽다.\n(라) 따라서 하루 10분이라도 정독하는 습관을 기를 필요가 있다.",
                options = listOf(
                    "(나) - (다) - (가) - (라)",
                    "(나) - (가) - (다) - (라)",
                    "(다) - (나) - (라) - (가)",
                    "(가) - (다) - (나) - (라)"
                ),
                correctAnswer = 0,
                explanation = "현황 제시(나) -> 문제점 결과(다) -> 대조되는 대안 제시(가) -> 결론 및 실천 제안(라) 순서가 글의 논리에 맞습니다.",
                evidence = "현대인의 읽기 습관 문제 -> 맥락 상실 -> 슬로우 리딩 대안 -> 하루 10분 실천 제안"
            ),
            Question(
                id = "$readingId-q4",
                readingId = readingId,
                type = TopikQuestionType.SENTENCE_INSERTION,
                text = "다음 문장이 들어가기에 가장 알맞은 곳을 고르십시오.\n[ 이는 독서의 속도보다 이해의 깊이에 가치를 두는 태도에서 출발한다. ]",
                options = listOf(
                    "㉠",
                    "㉡",
                    "㉢",
                    "㉣"
                ),
                correctAnswer = 0,
                explanation = "'이는'이 앞 문장의 '슬로우 리딩'을 가리키고, 이어지는 문장에서 슬로우 리딩의 구체적 정의를 설명하므로 ㉠이 가장 자연스럽습니다.",
                evidence = "최근 주목받고 있는 독서 방식이 바로 ‘슬로우 리딩(Slow Reading)’이다. [ ㉠ ] 슬로우 리딩이란..."
            ),
            Question(
                id = "$readingId-q5",
                readingId = readingId,
                type = TopikQuestionType.GRAMMAR_AND_EXPRESSION,
                text = "다음 밑줄 친 부분과 바꾸어 쓸 때 가장 알맞은 문법 표현을 고르십시오.\n[ 정보를 신속하게 얻는 데에는 유리하지만 ]",
                options = listOf(
                    "정보를 신속하게 얻기는커녕",
                    "정보를 신속하게 얻기에는",
                    "정보를 신속하게 얻을 정도로",
                    "정보를 신속하게 얻는 탓에"
                ),
                correctAnswer = 1,
                explanation = "'-는 데에는'은 어떤 일이나 상황을 기준으로 평가할 때 쓰이며 '-기에는'으로 자연스럽게 바꾸어 쓸 수 있습니다.",
                evidence = "정보를 신속하게 얻는 데에는 유리하지만(얻기에는 유리하지만)"
            ),
            Question(
                id = "$readingId-q6",
                readingId = readingId,
                type = TopikQuestionType.BLANK_INFERENCE,
                text = "글의 흐름으로 보아 다음 [   ]에 들어갈 말로 가장 알맞은 것을 고르십시오.\n'천천히 읽기는 단순한 정보 소비가 아니라 스스로 생각하는 힘을 (         ) 과정이다.'",
                options = listOf(
                    "차근차근 길러 나가는",
                    "완전히 포기해 버리는",
                    "남에게 대신 맡겨 두는",
                    "시간이 지날수록 잊어버리는"
                ),
                correctAnswer = 0,
                explanation = "본문 셋째 문단에서 천천히 읽기가 자신만의 생각과 비판적 사고력을 키우는 훈련이라고 설명하므로 '차근차근 길러 나가는'이 정답입니다.",
                evidence = "자신만의 생각을 키우는 훈련이기도 하다 ... 비판적 사고력을 자연스럽게 기를 수 있다."
            ),
            Question(
                id = "$readingId-q7",
                readingId = readingId,
                type = TopikQuestionType.MOOD_AND_ATTITUDE,
                text = "이 글에 나타난 글쓴이의 태도로 가장 적절한 것을 고르십시오.",
                options = listOf(
                    "현실의 어려움을 인정하면서도 차분하게 대안을 권유하는 태도",
                    "디지털 매체 사용을 전면적으로 비난하고 거부하는 태도",
                    "독서 교육 연구의 신뢰성을 강하게 의심하는 태도",
                    "독자의 읽기 습관 변화에 대해 무관심하고 냉소적인 태도"
                ),
                correctAnswer = 0,
                explanation = "글쓴이는 바쁜 일상에서 정독이 쉽지 않음을 공감하면서도 하루 10분 실천을 차분하게 권하고 있습니다.",
                evidence = "처음에는 만만치 않게 느껴질 수 있다. 그러나 하루 10분이라도 속도를 늦추고 ... 습관을 들인다면"
            ),
            Question(
                id = "$readingId-q8",
                readingId = readingId,
                type = TopikQuestionType.WRITER_PURPOSE,
                text = "글쓴이가 이 글을 쓴 주된 목적으로 가장 알맞은 것을 고르십시오.",
                options = listOf(
                    "슬로우 리딩의 효과와 실천 방법을 소개하여 깊이 있는 읽기를 독려하기 위해",
                    "뉴스 요약 서비스를 유료로 홍보하고 가입을 유도하기 위해",
                    "빠른 속독 학원의 장단점을 객관적으로 비교하기 위해",
                    "종이책 출판 산업의 경제적 위기를 경고하기 위해"
                ),
                correctAnswer = 0,
                explanation = "글 전체가 슬로우 리딩의 의미, 연구를 통한 효과, 구체적 실천 방법(밑줄 긋기, 비판적 질문 등)을 안내하고 있습니다.",
                evidence = "문맥 속에서 의미를 짐작해 보고 ... 하루 10분이라도 속도를 늦추고 ... 습관을 들인다면"
            ),
            Question(
                id = "$readingId-q9",
                readingId = readingId,
                type = TopikQuestionType.UNDERLINED_MEANING,
                text = "밑줄 친 ㉣'만만치 않다'의 문맥적 의미와 가장 가까운 것을 고르십시오.",
                options = listOf(
                    "쉽지 않고 부담스럽다",
                    "흥미롭고 재미있다",
                    "단순하고 지루하다",
                    "불필요하고 사소하다"
                ),
                correctAnswer = 0,
                explanation = "'만만치 않다'는 대수롭게 보거나 쉽게 다룰 수 없을 만큼 어렵고 버겁다는 뜻입니다.",
                evidence = "바쁜 일상 속에서 매일 긴 글을 정독하는 일이 처음에는 만만치 않게 느껴질 수 있다."
            ),
            Question(
                id = "$readingId-q10",
                readingId = readingId,
                type = TopikQuestionType.LOGICAL_REASONING,
                text = "이 글의 내용을 바탕으로 유추할 수 있는 사실로 가장 적절한 것을 고르십시오.",
                options = listOf(
                    "긴 글을 읽을 때 밑줄을 긋고 능동적으로 질문하면 기억과 사고에 도움이 된다.",
                    "하루 20분 이상 읽으면 오히려 글의 논리 구조를 파악하기 어려워진다.",
                    "글쓴이는 스마트폰이나 짧은 요약본을 아예 보지 말아야 한다고 주장한다.",
                    "낯선 어휘는 문맥으로 짐작할 수 없으므로 읽기를 중단해야 한다."
                ),
                correctAnswer = 0,
                explanation = "셋째 문단에서 중요한 표현에 밑줄을 그으며 읽으면 기억에 오래 남고, 반대 관점을 떠올리면 비판적 사고력이 자란다고 설명했습니다.",
                evidence = "인상 깊은 표현에 밑줄을 그으며 읽으면 기억에 훨씬 오래 남는다. 또한 ... 비판적 사고력을 자연스럽게 기를 수 있다."
            )
        )

        val vocabulary = listOf(
            Vocabulary(
                id = "sample-vocab-1",
                word = "맥락",
                translation = if (isRussian) "контекст, логическая связь" else "context, thread of meaning",
                transcription = "[맹낙 / 脈絡]",
                example = "문맥 속에서 낯선 단어의 의미를 짐작해 보며 읽으면 이해가 깊어진다.",
                exampleTranslation = if (isRussian) {
                    "Если догадываться о значении незнакомых слов по контексту, понимание становится глубже."
                } else {
                    "Guessing unfamiliar words from context deepens comprehension."
                },
                translationStatus = TranslationStatus.Translated,
                learningStatus = LearningStatus.NotStarted,
                exportStatus = ExportStatus.NeedsExport,
                sourceReadingId = readingId,
                createdAt = now,
                updatedAt = now
            ),
            Vocabulary(
                id = "sample-vocab-2",
                word = "곱씹다",
                translation = if (isRussian) "осмыслять, обдумывать заново" else "chew over, reflect deeply on",
                transcription = "[곱씹따]",
                example = "한 문장씩 천천히 곱씹으며 글쓴이의 의도를 따져 보았다.",
                exampleTranslation = if (isRussian) {
                    "Я медленно осмыслял предложение за предложением, разбирая замысел автора."
                } else {
                    "I reflected slowly on each sentence to examine the writer's intent."
                },
                translationStatus = TranslationStatus.Translated,
                learningStatus = LearningStatus.NotStarted,
                exportStatus = ExportStatus.NeedsExport,
                sourceReadingId = readingId,
                createdAt = now,
                updatedAt = now
            ),
            Vocabulary(
                id = "sample-vocab-3",
                word = "해독하다",
                translation = if (isRussian) "расшифровывать, декодировать" else "decipher, decode",
                transcription = "[해:도카다 / 解讀-]",
                example = "읽기는 단순히 문자를 해독하는 것을 넘어 생각을 키우는 과정이다.",
                exampleTranslation = if (isRussian) {
                    "Чтение — это не просто расшифровка букв, а процесс развития мышления."
                } else {
                    "Reading goes beyond decoding characters to cultivating your own thoughts."
                },
                translationStatus = TranslationStatus.Translated,
                learningStatus = LearningStatus.NotStarted,
                exportStatus = ExportStatus.NeedsExport,
                sourceReadingId = readingId,
                createdAt = now,
                updatedAt = now
            ),
            Vocabulary(
                id = "sample-vocab-4",
                word = "비판적 사고력",
                translation = if (isRussian) "критическое мышление" else "critical thinking ability",
                transcription = "[비판쩍 싸고력]",
                example = "반대되는 관점을 떠올려 보면 비판적 사고력을 자연스럽게 기를 수 있다.",
                exampleTranslation = if (isRussian) {
                    "Размышление о противоположной точке зрения естественно развивает критическое мышление."
                } else {
                    "Considering opposing viewpoints naturally builds critical thinking."
                },
                translationStatus = TranslationStatus.Translated,
                learningStatus = LearningStatus.NotStarted,
                exportStatus = ExportStatus.NeedsExport,
                sourceReadingId = readingId,
                createdAt = now,
                updatedAt = now
            ),
            Vocabulary(
                id = "sample-vocab-5",
                word = "음미하다",
                translation = if (isRussian) "смаковать, вдумчиво наслаждаться" else "savor, appreciate deeply",
                transcription = "[음미하다 / 吟味-]",
                example = "문장과 문장 사이의 숨은 뜻을 음미하며 읽는 습관이 중요하다.",
                exampleTranslation = if (isRussian) {
                    "Важна привычка читать, вдумчиво улавливая скрытый смысл между строк."
                } else {
                    "It is important to build the habit of savoring the meaning between lines."
                },
                translationStatus = TranslationStatus.Translated,
                learningStatus = LearningStatus.NotStarted,
                exportStatus = ExportStatus.NeedsExport,
                sourceReadingId = readingId,
                createdAt = now,
                updatedAt = now
            )
        )

        return Pair(ReadingWithQuestions(reading, questions), vocabulary)
    }
}
