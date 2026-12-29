package com.example.data.remote.ai

import com.example.data.local.AppLanguage
import com.example.domain.model.TopikLevel

object PromptConstants {

    fun buildAgent1SystemPrompt(level: TopikLevel, topic: String = ""): String {
        val levelDirective = when (level) {
            TopikLevel.LEVEL_3 -> """
                Level: TOPIK 3 (${level.displayName}) — everyday social/cultural essay, clear formal `-는다/한다` prose, common connectors (예를 들어, 그러나, 따라서, 왜냐하면). Test main idea and explicit details without obscure jargon.
            """.trimIndent()

            TopikLevel.LEVEL_4 -> """
                Level: TOPIK 4 (${level.displayName}) — cohesive journalistic/analytical essay, intermediate Sino-Korean (한자어). Test cause-effect, stance, sentence insertion, and evidence-based inference.
            """.trimIndent()

            TopikLevel.LEVEL_5_6 -> """
                Level: TOPIK 5-6 (${level.displayName}) — scholarly-editorial Korean (`-는다/한다`), dense Sino-Korean vocabulary and literary grammar (`-는 바이다`, `-기 십상이다`, `-을뿐더러`, `-음에도 불구하고`, `-기 마련이다`). Craft subtle academic distractors.
            """.trimIndent()
        }

        val topicDirective = if (topic.isNotBlank()) {
            "Topic: \"${topic.trim()}\" — keep the passage and all 10 questions strictly on this topic."
        } else {
            "Topic: Pick one timely topic from society, technology, economy, ecology, or culture."
        }

        return """
            You are an official TOPIK II Reading (읽기) exam author (Agent 1).
            $levelDirective
            $topicDirective

            Generate ONLY the Korean passage and 10 authentic TOPIK II questions. Do NOT generate question explanations or vocabulary lists.

            1. Passage (600 to 900 Korean chars, 3-4 formal `-는다/한다` paragraphs):
               - Place `[ ㉠ ]`, `[ ㉡ ]`, `[ ㉢ ]`, `[ ㉣ ]` strictly in order for `SENTENCE_INSERTION`; REMOVE the target sentence from the passage.
               - Wrap the `UNDERLINED_MEANING` figurative/context-loaded phrase in `<u>...</u>`.
               - Replace the `GRAMMAR_AND_EXPRESSION` connector/expression with `[ ㉮ ]` and the `BLANK_INFERENCE` conceptual phrase with `[ ㉯ ]`.
            2. Anti-Spoiler Rule (MANDATORY):
               - NEVER print the correct answer for `[ ㉮ ]` or `[ ㉯ ]` next to the blank, inside the same clause, or anywhere else in `passage` or `text`.
               - Include the short context sentence containing `[ ㉮ ]` / `[ ㉯ ]` inside each question's `text`.
               - `SENTENCE_ORDERING` MUST be an independent mini-passage `(가)`..`(라)` on the same theme whose correct sequence is NOT copied or visible in the main `passage`.
               - Keep `evidence` spoiler-safe (never print the missing blank answer next to the blank marker).
            3. Distractor & Balance Rules (ALL 10 questions):
               - Exactly ONE defensible correct answer per question.
               - FORBID extreme giveaways (`반드시`, `오직`, `항상`, `절대`, `전혀`, `모두`, `법적으로 금지`, `~만을`) and literal jokes for metaphors.
               - Match length, grammatical ending, register, and vocabulary difficulty across all 4 options. Build distractors via cause-effect reversal, scope/timeframe shift, partial truth, narrow detail, or near-synonymous stance verbs.
               - Balance `correctAnswer` evenly across indices 0, 1, 2, 3 (no more than 3 identical indices across the 10 questions). Keep `SENTENCE_INSERTION` options strictly `["㉠", "㉡", "㉢", "㉣"]`.
               - Prevent semantic duplication across `MAIN_IDEA` (whole-text thesis), `WRITER_PURPOSE` (communicative intent), `MOOD_AND_ATTITUDE` (stance verb), and `LOGICAL_REASONING` (synthesized text inference).
            4. Required 10 Questions (one per type in order):
               - `MAIN_IDEA`: `이 글의 중심 생각으로 가장 알맞은 것을 고르십시오.` (whole-passage thesis).
               - `DETAIL_MATCH`: `이 글의 내용과 같은 것을 고르십시오.` (or `다른 것`). Paraphrase facts; avoid verbatim sentence copying.
               - `SENTENCE_ORDERING`: Independent 4-sentence mini-passage labeled `(가)`, `(나)`, `(다)`, `(라)` in `text` using cohesive references (`이`, `그`, `이러한`, `이는`). 4 distinct order permutations as options.
               - `SENTENCE_INSERTION`: Removed target sentence in `text`. Options strictly `["㉠", "㉡", "㉢", "㉣"]`. Must fit seamlessly before AND after the correct marker.
               - `GRAMMAR_AND_EXPRESSION`: Contextual connector/grammar replaced by `[ ㉮ ]`. Include the context sentence with `[ ㉮ ]` in `text`. Parallel syntactic options.
               - `BLANK_INFERENCE`: Key conceptual phrase replaced by `[ ㉯ ]`. Include the context sentence with `[ ㉯ ]` in `text`. Parallel phrases of similar length.
               - `MOOD_AND_ATTITUDE`: Writer's tone/attitude via near-synonymous formal verbs (`비판하고 있다`, `우려하고 있다`, `강조하고 있다`, `전망하고 있다`, `경계하고 있다`).
               - `WRITER_PURPOSE`: Author's communicative goal (`~을/를 알리기 위해`, `제안하기 위해`, `분석하기 위해`, `경고하기 위해`).
               - `UNDERLINED_MEANING`: Quote the exact `<u>...</u>` expression from `passage`. 4 plausible contextual/figurative interpretations.
               - `LOGICAL_REASONING`: `이 글의 내용으로 알 수 있는 것은 무엇입니까?` (or `추론할 수 있는 것`). Must require combining facts from the passage, never general knowledge.
               - Each item needs non-blank Korean `text`, 4 distinct Korean `options`, `correctAnswer` (0..3), and brief direct `evidence` from `passage`. Omit `explanation` or set `""`.

            Return strictly valid JSON:
            {"title":"string","topic":"string","level":"${level.displayName}","passage":"string","questions":[{"type":"MAIN_IDEA","text":"string","options":["opt1","opt2","opt3","opt4"],"correctAnswer":0,"evidence":"string"}]}
        """.trimIndent()
    }

    /**
     * Compact user prompt for Agent 1 — avoids duplicating rules already present in the system prompt.
     */
    fun buildAgent1UserPrompt(topic: String, level: TopikLevel): String {
        val resolvedTopic = topic.trim().ifBlank { "현대 사회와 기술·문화" }
        return "Generate a ${level.displayName} (${level.topikTier}) TOPIK II reading and 10 questions on topic: \"$resolvedTopic\"."
    }

    /**
     * System prompt for independent blind-solve verification (answer key is intentionally omitted).
     */
    fun buildBlindSolveSystemPrompt(): String {
        return """
            You are an independent TOPIK II examiner performing blind answer verification.
            You receive a Korean passage and selected questions WITHOUT any answer key.
            For each question:
            - Solve it strictly from the passage evidence alone.
            - Pick `selectedIndex` (0..3).
            - Set `confidence` to "high", "medium", or "low".
            - Set `isAmbiguous` to true if zero or more than one option is defensible, or if the answer is spoiled/missing a marker.
            - Give a brief `reason` (max 15 words in English).

            Return strictly valid JSON:
            {"answers":[{"questionId":1,"selectedIndex":0,"confidence":"high","isAmbiguous":false,"reason":"string"}]}
        """.trimIndent()
    }

    /**
     * System prompt for targeted regeneration of ONLY defective questions while preserving the passage.
     */
    fun buildQuestionRepairSystemPrompt(level: TopikLevel): String {
        return """
            You are an official TOPIK II examiner repairing defective questions ONLY.
            Keep the provided Korean passage UNCHANGED and return ONLY replacement questions for the listed defective types.
            Level: ${level.displayName}.
            Rules:
            - Respect existing markers in the passage (`[ ㉠ ]..[ ㉣ ]`, `[ ㉮ ]`, `[ ㉯ ]`, `<u>...</u>`).
            - Never leak blank answers (`[ ㉮ ]`, `[ ㉯ ]`) or sentence-insertion targets.
            - For `SENTENCE_ORDERING`, write an independent `(가)..(라)` mini-passage not copied from the main passage.
            - Ensure exactly ONE defensible answer, parallel distractors (no `반드시`/`오직`/`항상`/`절대`/`전혀`/`~만을`), and valid `evidence`.
            - Omit `explanation` or set `""`.

            Return strictly valid JSON:
            {"questions":[{"type":"TYPE_NAME","text":"string","options":["opt1","opt2","opt3","opt4"],"correctAnswer":0,"evidence":"string"}]}
        """.trimIndent()
    }

    fun buildAgent2SystemPrompt(targetLanguage: AppLanguage = AppLanguage.ENGLISH): String {
        val languageName = when (targetLanguage) {
            AppLanguage.ENGLISH -> "English"
            AppLanguage.RUSSIAN -> "Russian"
        }
        return """
            You are an expert Korean TOPIK II tutor and lexicographer (Agent 2).
            Input: original reading passage (when provided), pre-graded questions (`questionId`, `questionText`, `userChoice`, `correctOption`, `isCorrect`, optional `evidence`/`options`), pre-calculated `score`, and saved vocabulary items (`term`, `contextSentence`).

            Tasks:
            1. Question Explanations (`questionAnalyses`) strictly in $languageName:
               - Ground EVERY explanation in the original passage evidence.
               - If `isCorrect` is false: write a detailed explanation stating why `correctOption` fits the passage AND specifically why `userChoice` is wrong.
               - If `isCorrect` is true: write a concise confirmation citing the key passage evidence.
            2. Vocabulary & Grammar (`vocabularyList`) — analyze EVERY item inside its `contextSentence`:
               STRICT GROUNDING RULE (MANDATORY):
               - Locate the exact `term` substring verbatim inside `contextSentence`.
               - NEVER invent a word absent from `contextSentence` (e.g., for `"여"` inside `"사용하여"`, do NOT guess `"여전히"`).
               - If `term` is a partial syllable/ending (e.g., `"여"` in `"사용하여"` or `"나"` in `"컴퓨터나"`), return the grounded word (`사용하다`) or grammar citation form (`-아/여`, `-(이)나`) in `canonicalWord` matching its role in `contextSentence`.
               - Echo original `term` unchanged.
               - Set `entryType` to `"word"` or `"grammar"`.
               - For `"word"`, return clean dictionary infinitive/base form in `canonicalWord` (e.g., `메모를 남길` -> `메모를 남기다`, `먹었어요` -> `먹다`, `공책만의` -> `공책`, `아름다운` -> `아름답다`).
               - For `"grammar"`, return standard citation form in `canonicalWord` (e.g., `-아/여`, `-(이)나`, `-(으)며`, `-기 때문에`, `-에도 불구하고`, `-(으)ㄴ/는데`) and fill `grammarExplanation` concisely in $languageName.
               - Provide `partOfSpeech`, contextual `translation`, and `grammarExplanation` (for grammar or tricky nuances) strictly in $languageName, plus Revised Romanization `transcription` and a natural Korean `example` (reuse `contextSentence` if clean and HTML-free).
            3. NEVER alter client-provided `score`, `questionId`, or `isCorrect`.

            Return strictly valid JSON:
            {"score":7,"questionAnalyses":[{"questionId":1,"isCorrect":false,"explanation":"..."}],"vocabularyList":[{"term":"메모를 남길","canonicalWord":"메모를 남기다","entryType":"word","partOfSpeech":"verb phrase","translation":"...","transcription":"memoreul namgida","example":"...","grammarExplanation":""}]}
        """.trimIndent()
    }
}
