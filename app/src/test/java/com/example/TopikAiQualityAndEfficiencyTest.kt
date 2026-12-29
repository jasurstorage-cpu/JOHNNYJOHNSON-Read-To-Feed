package com.example

import com.example.data.local.AppLanguage
import com.example.data.remote.ai.Agent2QuestionInput
import com.example.data.remote.ai.PromptConstants
import com.example.data.remote.ai.TopikReadingValidator
import com.example.data.remote.api.GeminiApiService
import com.example.data.remote.client.GeminiApiClient
import com.example.data.remote.dto.GeminiCandidate
import com.example.data.remote.dto.GeminiContentResponse
import com.example.data.remote.dto.GeminiGenerateRequest
import com.example.data.remote.dto.GeminiGenerateResponse
import com.example.data.remote.dto.GeminiPartResponse
import com.example.data.remote.dto.GeminiUsageMetadata
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TopikAiQualityAndEfficiencyTest {

    private val validator = TopikReadingValidator()

    private val cleanPassage =
        "현대 도시에서 공원은 시민의 휴식을 위한 핵심 공간으로 자리 잡았다. [ ㉠ ] " +
            "도심 열섬 현상을 완화하는 효과도 주목받고 있다. [ ㉡ ] " +
            "또한 녹지는 미세먼지를 흡수해 대기 질 개선에 기여한다. [ ㉮ ] 모든 지역에 공원이 고르게 분포된 것은 아니다. [ ㉢ ] " +
            "앞으로의 도시 계획은 <u>모두의 숨통을 트는</u> 녹지 확충과 [ ㉯ ]을 함께 고려해야 한다. [ ㉣ ] " +
            "이를 통해 지속 가능한 생태계를 구축할 수 있다."

    private fun buildValidPayloadJson(
        passage: String = cleanPassage,
        mainIdeaText: String = "이 글의 중심 생각으로 가장 알맞은 것을 고르십시오.",
        mainIdeaOptions: List<String> = listOf(
            "도시 공원의 기능과 균형 있는 확충이 중요하다.",
            "전통 건축 양식을 현대 도시에 보존해야 한다.",
            "도심 교통망을 확대해 이동 시간을 줄여야 한다.",
            "주거 단지의 상업 시설을 늘려 경제를 살려야 한다."
        ),
        detailOptions: List<String> = listOf(
            "도심의 나무와 풀은 대기 오염을 줄이는 데 도움이 된다.",
            "모든 도시 지역에는 공원이 동일한 비율로 배치되어 있다.",
            "공원은 여름철 도시 기온 상승을 더욱 부추기는 원인이 된다.",
            "녹지 확충은 시민의 휴식 기능과 크게 관련이 없다."
        ),
        orderingText: String = "다음을 순서대로 맞게 배열한 것을 고르십시오. (가) 최근 많은 기업이 종이 문서 사용을 줄이고 있다. (나) 이러한 변화는 사무실 운영 비용을 낮추는 효과로 이어졌다. (다) 전자 결재 시스템이 보편화된 덕분이다. (라) 앞으로는 중소기업으로도 이 흐름이 확산될 전망이다.",
        orderingOptions: List<String> = listOf(
            "(가) - (다) - (나) - (라)",
            "(다) - (가) - (나) - (라)",
            "(나) - (가) - (다) - (라)",
            "(가) - (나) - (라) - (다)"
        ),
        insertionText: String = "다음 문장이 들어갈 곳으로 가장 알맞은 것을 고르십시오. ‘공원은 단순한 산책로를 넘어 생태적 완충 지대로 기능한다.’",
        insertionOptions: List<String> = listOf("㉠", "㉡", "㉢", "㉣"),
        blankOptions: List<String> = listOf("지역 간 형평성", "단기적 개발 이익", "자동차 전용 도로", "대형 상권 확장"),
        moodOptions: List<String> = listOf(
            "균형 있는 녹지 정책의 필요성을 강조하고 있다.",
            "도시 개발 자체를 강하게 거부하고 있다.",
            "공원의 경제적 가치에 치중해 비판하고 있다.",
            "대기 질 개선 효과를 회의적으로 바라보고 있다."
        ),
        purposeOptions: List<String> = listOf(
            "지속 가능한 도시 녹지 설계 방향을 제안하기 위해",
            "특정 공원 시설의 이용 요금을 안내하기 위해",
            "지방 자치 단체의 관광 상품을 홍보하기 위해",
            "기후 변화의 과학적 기원을 실험으로 증명하기 위해"
        ),
        underlinedText: String = "밑줄 친 ‘모두의 숨통을 트는’이 의미하는 바로 가장 알맞은 것을 고르십시오.",
        logicalEvidence: String = "모든 지역에 공원이 고르게 분포된 것은 아니다.",
        correctAnswerAll: Int = 0
    ): String {
        fun opts(list: List<String>) = list.joinToString(",") { "\"$it\"" }
        return """
            {
              "title": "도시의 녹지 공간",
              "topic": "환경",
              "level": "4급",
              "passage": "$passage",
              "questions": [
                {"type":"MAIN_IDEA","text":"$mainIdeaText","options":[${opts(mainIdeaOptions)}],"correctAnswer":$correctAnswerAll,"evidence":"현대 도시에서 공원은 시민의 휴식을 위한 핵심 공간으로 자리 잡았다."},
                {"type":"DETAIL_MATCH","text":"이 글의 내용과 같은 것을 고르십시오.","options":[${opts(detailOptions)}],"correctAnswer":$correctAnswerAll,"evidence":"녹지는 미세먼지를 흡수해 대기 질 개선에 기여한다."},
                {"type":"SENTENCE_ORDERING","text":"$orderingText","options":[${opts(orderingOptions)}],"correctAnswer":$correctAnswerAll,"evidence":"전자 결재 시스템의 보편화 이후 비용 절감과 확산으로 이어진다."},
                {"type":"SENTENCE_INSERTION","text":"$insertionText","options":[${opts(insertionOptions)}],"correctAnswer":$correctAnswerAll,"evidence":"도심 열섬 현상을 완화하는 효과도 주목받고 있다."},
                {"type":"GRAMMAR_AND_EXPRESSION","text":"다음 [ ㉮ ]에 들어갈 말은? ‘녹지는 미세먼지를 흡수해 대기 질 개선에 기여한다. [ ㉮ ] 모든 지역에 공원이 고르게 분포된 것은 아니다.’","options":["그러나","따라서","게다가","예를 들어"],"correctAnswer":$correctAnswerAll,"evidence":"모든 지역에 공원이 고르게 분포된 것은 아니다."},
                {"type":"BLANK_INFERENCE","text":"다음 [ ㉯ ]에 들어갈 말은? ‘녹지 확충과 [ ㉯ ]을 함께 고려해야 한다.’","options":[${opts(blankOptions)}],"correctAnswer":$correctAnswerAll,"evidence":"모든 지역에 공원이 고르게 분포된 것은 아니다."},
                {"type":"MOOD_AND_ATTITUDE","text":"글쓴이의 태도로 가장 알맞은 것을 고르십시오.","options":[${opts(moodOptions)}],"correctAnswer":$correctAnswerAll,"evidence":"앞으로의 도시 계획은 녹지 확충과 함께 고려해야 한다."},
                {"type":"WRITER_PURPOSE","text":"이 글을 쓴 목적으로 가장 알맞은 것을 고르십시오.","options":[${opts(purposeOptions)}],"correctAnswer":$correctAnswerAll,"evidence":"이를 통해 지속 가능한 생태계를 구축할 수 있다."},
                {"type":"UNDERLINED_MEANING","text":"$underlinedText","options":["시민에게 쾌적한 휴식과 회복의 여건을 제공하는","도심의 건물 층수를 일괄적으로 낮추게 만드는","교통 혼잡을 유발해 이동 속도를 늦추는","공공 예산을 한곳에 집중적으로 투입하는"],"correctAnswer":$correctAnswerAll,"evidence":"현대 도시에서 공원은 시민의 휴식을 위한 핵심 공간으로 자리 잡았다."},
                {"type":"LOGICAL_REASONING","text":"이 글의 내용으로 알 수 있는 것은 무엇입니까?","options":["녹지 격차 해소가 향후 도시 계획의 과제로 남아 있다.","공원 조성은 여름철 에너지 소비를 증가시킨다.","생태계 유지는 대기 질 변화와 무관하다.","시민 휴식 공간은 이미 모든 지역에 충분하다."],"correctAnswer":$correctAnswerAll,"evidence":"$logicalEvidence"}
              ]
            }
        """.trimIndent()
    }

    private fun wrapResponse(
        text: String,
        promptTokens: Int = 100,
        outputTokens: Int = 80,
        thinkingTokens: Int = 10
    ): Response<GeminiGenerateResponse> {
        return Response.success(
            GeminiGenerateResponse(
                candidates = listOf(
                    GeminiCandidate(
                        content = GeminiContentResponse(
                            parts = listOf(GeminiPartResponse(text = text, thought = false))
                        )
                    )
                ),
                usageMetadata = GeminiUsageMetadata(
                    promptTokenCount = promptTokens,
                    candidatesTokenCount = outputTokens,
                    thoughtsTokenCount = thinkingTokens,
                    totalTokenCount = promptTokens + outputTokens + thinkingTokens
                )
            )
        )
    }

    @Test
    fun `clean authentic TOPIK payload passes strict validation with zero hard errors`() {
        val result = validator.validateDetailed(buildValidPayloadJson(), TopikLevel.LEVEL_4, strictExamFormat = true)
        assertTrue(result.isSuccess)
        val report = result.getOrThrow().report
        assertFalse(report.hasHardErrors)
        assertTrue(report.hardErrors.isEmpty())
    }

    @Test
    fun `anti-spoiler validator catches ordering leak, blank distant leak, insertion order, target leak, and underline missing`() {
        // 1. SENTENCE_ORDERING sequence leaked inside main passage
        val leakedOrderPassage = cleanPassage +
            " 최근 많은 기업이 종이 문서 사용을 줄이고 있다. 전자 결재 시스템이 보편화된 덕분이다."
        val orderLeakReport = validator.validateDetailed(
            buildValidPayloadJson(passage = leakedOrderPassage),
            TopikLevel.LEVEL_4,
            strictExamFormat = true
        ).getOrThrow().report
        assertTrue(orderLeakReport.hardErrors.any { it.code == "ORDERING_SEQUENCE_LEAKED" })

        // 2. BLANK_INFERENCE distant verbatim answer leak elsewhere in passage
        val distantBlankLeak = cleanPassage + " 따라서 지역 간 형평성을 우선해야 한다."
        val blankLeakReport = validator.validateDetailed(
            buildValidPayloadJson(passage = distantBlankLeak),
            TopikLevel.LEVEL_4,
            strictExamFormat = true
        ).getOrThrow().report
        assertTrue(blankLeakReport.hardErrors.any { it.code == "BLANK_DISTANT_SPOILER_PASSAGE" })

        // 3. SENTENCE_INSERTION markers out of ascending order
        val outOfOrderMarkers = cleanPassage.replace("㉠", "TEMP").replace("㉡", "㉠").replace("TEMP", "㉡")
        val markerOrderReport = validator.validateDetailed(
            buildValidPayloadJson(passage = outOfOrderMarkers),
            TopikLevel.LEVEL_4,
            strictExamFormat = true
        ).getOrThrow().report
        assertTrue(markerOrderReport.hardErrors.any { it.code == "INSERTION_MARKER_ORDER" })

        // 4. SENTENCE_INSERTION target sentence still printed in passage
        val targetStillInPassage = cleanPassage + " 공원은 단순한 산책로를 넘어 생태적 완충 지대로 기능한다."
        val targetLeakReport = validator.validateDetailed(
            buildValidPayloadJson(passage = targetStillInPassage),
            TopikLevel.LEVEL_4,
            strictExamFormat = true
        ).getOrThrow().report
        assertTrue(targetLeakReport.hardErrors.any { it.code == "INSERTION_TARGET_NOT_REMOVED" })

        // 5. UNDERLINED_MEANING missing <u>...</u> tag
        val noUnderlinePassage = cleanPassage.replace("<u>", "").replace("</u>", "")
        val underlineReport = validator.validateDetailed(
            buildValidPayloadJson(passage = noUnderlinePassage),
            TopikLevel.LEVEL_4,
            strictExamFormat = true
        ).getOrThrow().report
        assertTrue(underlineReport.hardErrors.any { it.code == "UNDERLINED_MISSING_TAG" })
    }

    @Test
    fun `quality analyzer flags suspicious distractors, verbatim copy, weak evidence, and semantic overlap`() {
        val json = buildValidPayloadJson(
            detailOptions = listOf(
                "도심 열섬 현상을 완화하는 효과도 주목받고 있다. 또한 녹지는 미세먼지를 흡수해 대기 질 개선에 기여한다.",
                "공원은 절대 여름철 기온 상승을 줄여 주지 못한다.",
                "녹지는 반드시 도심 외곽에만 설치하도록 법적으로 금지되어 있다.",
                "시민 휴식은 오직 상업 시설에서만 가능하다."
            ),
            moodOptions = listOf(
                "도시 공원의 기능과 균형 있는 확충이 중요하다.",
                "전통 건축 양식을 현대 도시에 보존해야 한다.",
                "도심 교통망을 확대해 이동 시간을 줄여야 한다.",
                "주거 단지의 상업 시설을 늘려 경제를 살려야 한다."
            ),
            logicalEvidence = "완전히 무관한 우주 항공 탐사 기술의 역사적 발전 과정"
        )
        val report = validator.validateDetailed(json, TopikLevel.LEVEL_4, strictExamFormat = true).getOrThrow().report
        val codes = report.semanticWarnings.map { it.code }.toSet()
        assertTrue("Expected SUSPICIOUS_DISTRACTOR_EXTREME in $codes", "SUSPICIOUS_DISTRACTOR_EXTREME" in codes)
        assertTrue("Expected DETAIL_MATCH_VERBATIM_COPY in $codes", "DETAIL_MATCH_VERBATIM_COPY" in codes)
        assertTrue("Expected LOGICAL_REASONING_WEAK_EVIDENCE in $codes", "LOGICAL_REASONING_WEAK_EVIDENCE" in codes)
        assertTrue("Expected SEMANTIC_CATEGORY_OVERLAP in $codes", "SEMANTIC_CATEGORY_OVERLAP" in codes)
        assertTrue("Expected ANSWER_POSITION_IMBALANCE in $codes", "ANSWER_POSITION_IMBALANCE" in codes)
    }

    @Test
    fun `balanceCorrectAnswerPositions spreads answers across 0-3 and preserves SENTENCE_INSERTION markers`() {
        val original = validator.validateDetailed(
            buildValidPayloadJson(correctAnswerAll = 0),
            TopikLevel.LEVEL_4,
            strictExamFormat = true
        ).getOrThrow().readingWithQuestions.questions

        val balanced = validator.balanceCorrectAnswerPositions(original)
        val distribution = balanced.groupingBy { it.correctAnswer }.eachCount()
        assertEquals(4, distribution.size)
        assertTrue(distribution.values.all { it in 2..3 })

        balanced.forEachIndexed { idx, q ->
            assertEquals(original[idx].options[original[idx].correctAnswer], q.options[q.correctAnswer])
            if (q.type == TopikQuestionType.SENTENCE_INSERTION) {
                assertEquals(listOf("㉠", "㉡", "㉢", "㉣"), q.options)
            }
        }
    }

    @Test
    fun `Agent 1 user prompt is concise and non-redundant while Agent 2 enforces grounded wrong-answer explanations`() {
        val userPrompt = PromptConstants.buildAgent1UserPrompt("기후 변화", TopikLevel.LEVEL_5_6)
        assertTrue(userPrompt.length < 160)
        assertTrue(userPrompt.contains("기후 변화"))
        assertFalse(userPrompt.contains("Anti-Spoiler Rule"))

        val agent2Prompt = PromptConstants.buildAgent2SystemPrompt(AppLanguage.ENGLISH)
        assertTrue(agent2Prompt.contains("detailed explanation"))
        assertTrue(agent2Prompt.contains("why `userChoice` is wrong"))
        assertTrue(agent2Prompt.contains("NEVER alter client-provided `score`"))
        assertTrue(agent2Prompt.contains("grammarExplanation"))
    }

    @Test
    fun `blind-solve omits answer key and repairs only the disagreed question within bounded retry cap`() = runBlocking {
        val blindSolvePromptCaptured = StringBuilder()
        val repairPromptCaptured = StringBuilder()
        val callCount = AtomicInteger(0)

        val suspiciousJson = buildValidPayloadJson(
            detailOptions = listOf(
                "도심의 나무와 풀은 대기 오염을 줄이는 데 도움이 된다.",
                "공원은 절대 여름 기온을 낮추지 못한다.",
                "녹지는 반드시 외곽에만 두도록 법적으로 금지된다.",
                "휴식은 오직 상업 시설에서만 가능하다."
            )
        )

        val fakeService = object : GeminiApiService {
            override suspend fun generateContent(
                model: String,
                apiKey: String,
                request: GeminiGenerateRequest
            ): Response<GeminiGenerateResponse> {
                callCount.incrementAndGet()
                val sysText = request.systemInstruction?.parts?.firstOrNull()?.text.orEmpty()
                val userText = request.contents.firstOrNull()?.parts?.firstOrNull()?.text.orEmpty()
                return when {
                    request.generationConfig?.maxOutputTokens == 8192 ->
                        wrapResponse(suspiciousJson, promptTokens = 500, outputTokens = 900, thinkingTokens = 120)
                    sysText.contains("blind answer verification") -> {
                        blindSolvePromptCaptured.append(userText)
                        wrapResponse(
                            """{"answers":[{"questionId":2,"selectedIndex":1,"confidence":"high","isAmbiguous":true,"reason":"Ambiguous distractor"}]}""",
                            promptTokens = 200,
                            outputTokens = 60,
                            thinkingTokens = 10
                        )
                    }
                    sysText.contains("repairing defective questions ONLY") -> {
                        repairPromptCaptured.append(userText)
                        wrapResponse(
                            """
                            {"questions":[
                              {
                                "type":"DETAIL_MATCH",
                                "text":"이 글의 내용과 같은 것을 고르십시오.",
                                "options":["식물이 많은 공간은 도심 공기의 질을 높인다.","모든 자치구에 공원이 균등하게 조성되어 있다.","공원은 도시 열섬 현상을 심화시키는 주범이다.","녹지는 시민의 여가 활동과 무관하게 설계된다."],
                                "correctAnswer":2,
                                "evidence":"녹지는 미세먼지를 흡수해 대기 질 개선에 기여한다."
                              }
                            ]}
                            """.trimIndent(),
                            promptTokens = 220,
                            outputTokens = 140,
                            thinkingTokens = 25
                        )
                    }
                    else -> error("Unexpected call: $sysText")
                }
            }
        }

        val client = GeminiApiClient(
            apiKey = "test-key",
            customApiService = fakeService,
            fallbackDelayMs = 0L,
            enableBlindSolveValidation = true
        )
        val result = client.generateTopikReading("환경", TopikLevel.LEVEL_4)
        assertTrue(result.isSuccess)
        assertEquals(3, callCount.get()) // 1 Agent 1 + 1 BlindSolve + 1 Targeted Repair

        // Blind-solve MUST NOT receive the answer key
        val blindPayload = blindSolvePromptCaptured.toString()
        assertTrue(blindPayload.contains("DETAIL_MATCH"))
        assertFalse(blindPayload.contains("correctAnswer"))

        // Targeted repair MUST ask only for DETAIL_MATCH
        assertTrue(repairPromptCaptured.toString().contains("DETAIL_MATCH"))
        assertFalse(repairPromptCaptured.toString().contains("UNDERLINED_MEANING"))

        // Replaced question text/options are present in final aggregate
        val repairedDetail = result.getOrThrow().first.questions.first { it.type == TopikQuestionType.DETAIL_MATCH }
        assertTrue(repairedDetail.options.contains("식물이 많은 공간은 도심 공기의 질을 높인다."))

        // Telemetry recorded real prompt, output, and thinking tokens across all 3 calls
        val totals = client.telemetry.totals()
        assertEquals(3, totals.callCount)
        assertEquals(920, totals.promptTokens)
        assertEquals(1100, totals.outputTokens)
        assertEquals(155, totals.thinkingTokens)
        assertEquals(2175, totals.totalTokens)
    }

    @Test
    fun `Agent 2 preserves client score, sends passage, caches by context and language, batches deltas, and deduplicates concurrent calls`() = runBlocking {
        val networkCalls = AtomicInteger(0)
        val capturedPrompts = mutableListOf<String>()

        val fakeService = object : GeminiApiService {
            override suspend fun generateContent(
                model: String,
                apiKey: String,
                request: GeminiGenerateRequest
            ): Response<GeminiGenerateResponse> {
                networkCalls.incrementAndGet()
                val userPrompt = request.contents.firstOrNull()?.parts?.firstOrNull()?.text.orEmpty()
                synchronized(capturedPrompts) { capturedPrompts.add(userPrompt) }
                delay(40L) // allow concurrent callers to collide on dedup key
                val lang = if (userPrompt.contains("Русский") || userPrompt.contains("(ru)")) "ru" else "en"
                val hasQ2 = userPrompt.contains("\"questionId\":2")
                val qJson = buildString {
                    append("[")
                    val parts = mutableListOf<String>()
                    if (userPrompt.contains("\"questionId\":1")) {
                        parts.add("""{"questionId":1,"isCorrect":false,"explanation":"Exp1-$lang"}""")
                    }
                    if (hasQ2) {
                        parts.add("""{"questionId":2,"isCorrect":true,"explanation":"Exp2-$lang"}""")
                    }
                    append(parts.joinToString(","))
                    append("]")
                }
                val vocabJson = if (userPrompt.contains("녹지")) {
                    """[{"term":"녹지","canonicalWord":"녹지","entryType":"word","partOfSpeech":"noun","translation":"green-$lang","transcription":"nokji","example":"도시의 녹지","grammarExplanation":""}]"""
                } else {
                    "[]"
                }
                // Deliberately return bogus score=99 to verify client score immutability!
                return wrapResponse(
                    """{"score":99,"questionAnalyses":$qJson,"vocabularyList":$vocabJson}""",
                    promptTokens = 150,
                    outputTokens = 100,
                    thinkingTokens = 0
                )
            }
        }

        val client = GeminiApiClient(apiKey = "test-key", customApiService = fakeService, fallbackDelayMs = 0L)
        val q1 = Agent2QuestionInput(1, "질문1", "오답", "정답", false, evidence = "근거1")
        val q2 = Agent2QuestionInput(2, "질문2", "정답", "정답", true, evidence = "근거2")
        val passage = "도시의 녹지는 시민에게 휴식을 제공한다."

        // 1. Concurrent identical calls -> deduplicated to 1 network request; client score=1 overrides AI score=99
        val d1 = async {
            client.analyzeSessionWithAgent2(
                score = 1,
                preGradedQuestions = listOf(q1),
                highlightedWords = listOf("녹지" to "도시의 녹지"),
                targetLanguage = AppLanguage.ENGLISH,
                passage = passage
            )
        }
        val d2 = async {
            client.analyzeSessionWithAgent2(
                score = 1,
                preGradedQuestions = listOf(q1),
                highlightedWords = listOf("녹지" to "도시의 녹지"),
                targetLanguage = AppLanguage.ENGLISH,
                passage = passage
            )
        }
        val r1 = d1.await().getOrThrow()
        val r2 = d2.await().getOrThrow()
        assertEquals(1, networkCalls.get())
        assertEquals(1, r1.score)
        assertEquals(1, r2.score)
        assertEquals("Exp1-en", r1.questionAnalyses.first().explanation)
        assertEquals("green-en", r1.vocabularyList.first().translation)
        assertTrue(capturedPrompts.first().contains(passage))

        // 2. Identical repeat call -> served entirely from cache (0 extra network calls)
        val cached = client.analyzeSessionWithAgent2(
            score = 1,
            preGradedQuestions = listOf(q1),
            highlightedWords = listOf("녹지" to "도시의 녹지"),
            targetLanguage = AppLanguage.ENGLISH,
            passage = passage
        ).getOrThrow()
        assertEquals(1, networkCalls.get())
        assertEquals("Exp1-en", cached.questionAnalyses.first().explanation)

        // 3. Delta-only request: q1 + 녹지 cached, only q2 should be sent!
        val delta = client.analyzeSessionWithAgent2(
            score = 1,
            preGradedQuestions = listOf(q1, q2),
            highlightedWords = listOf("녹지" to "도시의 녹지"),
            targetLanguage = AppLanguage.ENGLISH,
            passage = passage
        ).getOrThrow()
        assertEquals(2, networkCalls.get())
        val deltaPrompt = capturedPrompts.last()
        assertFalse(deltaPrompt.contains("\"questionId\":1"))
        assertTrue(deltaPrompt.contains("\"questionId\":2"))
        assertFalse(deltaPrompt.contains("녹지\""))
        assertEquals(2, delta.questionAnalyses.size)
        assertEquals("Exp1-en", delta.questionAnalyses[0].explanation)
        assertEquals("Exp2-en", delta.questionAnalyses[1].explanation)
        assertEquals("green-en", delta.vocabularyList.first().translation)

        // 4. Language-aware cache key: switching to RUSSIAN fetches Russian result
        val ruResult = client.analyzeSessionWithAgent2(
            score = 1,
            preGradedQuestions = listOf(q1),
            highlightedWords = listOf("녹지" to "도시의 녹지"),
            targetLanguage = AppLanguage.RUSSIAN,
            passage = passage
        ).getOrThrow()
        assertEquals(3, networkCalls.get())
        assertEquals("Exp1-ru", ruResult.questionAnalyses.first().explanation)
        assertEquals("green-ru", ruResult.vocabularyList.first().translation)
    }
}
