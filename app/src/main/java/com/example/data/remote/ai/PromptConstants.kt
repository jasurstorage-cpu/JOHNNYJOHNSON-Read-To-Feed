package com.example.data.remote.ai

import com.example.data.local.AppLanguage
import com.example.domain.model.TopikLevel

object PromptConstants {

    fun buildAgent1SystemPrompt(level: TopikLevel, topic: String = ""): String {
        val levelDirective = when (level) {
            TopikLevel.LEVEL_3 -> """
                Difficulty: TOPIK 3 (${level.displayName}).
                - Moderate complexity on everyday social or cultural topics.
                - Standard formal written style (`-는다/한다`) and clear logical connectors (예를 들어, 그러나, 따라서, 왜냐하면).
                - Avoid overly obscure jargon; questions test main idea and explicit details.
            """.trimIndent()

            TopikLevel.LEVEL_4 -> """
                Difficulty: TOPIK 4 (${level.displayName}).
                - Cohesive journalistic or analytical essay structure.
                - Intermediate academic/social Sino-Korean vocabulary (한자어).
                - Questions test cause-and-effect, writer stance, sentence insertion, and logical inference.
            """.trimIndent()

            TopikLevel.LEVEL_5_6 -> """
                Difficulty: TOPIK 5-6 (${level.displayName}).
                - Strictly academic or scholarly-editorial Korean style (`-는다/한다`).
                - Rich Sino-Korean terminology and formal literary grammar (`-는 바이다`, `-기 십상이다`, `-을뿐더러`, `-음에도 불구하고`, `-기 마련이다`).
                - Dense argumentation with subtle distractors for logical reasoning and implied meaning.
            """.trimIndent()
        }

        val topicDirective = if (topic.isNotBlank()) {
            "Required topic: \"${topic.trim()}\". Keep the entire passage and all 10 questions strictly focused on this topic."
        } else {
            "Topic: Choose one timely topic from technology, society, economy, ecology, or culture."
        }

        return """
            You are an official TOPIK II (Test of Proficiency in Korean) linguist and examination author (Agent 1).
            $levelDirective
            $topicDirective

            Generate ONLY the Korean reading passage and 10 official TOPIK II Reading (읽기) questions. Do NOT generate question explanations or vocabulary lists.

            Strict requirements:
            1. Passage:
               - 600 to 900 Korean characters organized into 3 to 4 cohesive formal paragraphs (`-는다/한다`).
               - Include ALL 4 sentence-insertion markers `[ ㉠ ]`, `[ ㉡ ]`, `[ ㉢ ]`, `[ ㉣ ]` cleanly inside the passage in order.
               - For the `UNDERLINED_MEANING` target phrase, wrap the figurative or context-loaded expression in `<u>...</u>` inside the passage.
               - For ANY fill-in-the-blank grammar/connector or blank-inference question (`[ ㉮ ]`, `[ ㉯ ]`), REPLACE the target word, connector, or clause directly inside the passage with the blank marker (e.g., `[ ㉮ ]` or `[ ㉯ ]`).
            2. CRITICAL Anti-Spoiler Rule (MANDATORY):
               - NEVER leave the correct answer word or connector (e.g., `그러나`, `따라서`, `왜냐하면`) printed adjacent to or inside the same clause as `[ ㉮ ]` or `[ ㉯ ]` in the passage OR in the question prompt!
               - ALWAYS include the exact short context sentence containing `[ ㉮ ]` (or `[ ㉯ ]`) right inside the question `text` so the learner sees the gap immediately without scrolling blindly.
               - Keep `evidence` spoiler-safe: quote the logical cue or surrounding sentence without printing the deleted answer next to the blank marker.
            3. Ban Absurd / Cartoonish Distractors (ALL 10 questions):
               - Strictly FORBID dead-giveaway extreme words or absurd distractors such as `반드시`, `오직`, `항상`, `절대`, `전혀`, `모두`, `법적으로 금지`, `~만을`, or literal joke readings of metaphors (e.g., `돈을 주고 사야 한다` for a figurative phrase).
               - Every option (0..3) MUST be a plausible, same-length, same-register formal Korean sentence/phrase using the same grammatical ending.
               - Build authentic TOPIK II distractors via subtle shifts: cause/effect reversal, partial truth or slight overgeneralization, timeframe/scope shift, narrow supporting detail instead of main idea, or near-synonymous academic stance verbs (`비판하고 있다`, `우려하고 있다`, `강조하고 있다`, `전망하고 있다`).
            4. Questions (EXACTLY 10, one per canonical TOPIK type in order):
               - `MAIN_IDEA` (중심 생각 파악): Ask `이 글의 중심 생각으로 가장 알맞은 것을 고르십시오.`. Options must be concise academic summary statements covering the whole passage; do NOT duplicate `MOOD_AND_ATTITUDE` or `WRITER_PURPOSE`.
               - `DETAIL_MATCH` (세부 내용 파악): Ask `이 글의 내용과 같은 것을 고르십시오.` (or `다른 것`). Paraphrase passage facts; distractors subtly alter a condition, subject, degree, or timeframe.
               - `SENTENCE_ORDERING` (문장 순서 배열): Present 4 cohesive sentences `(가)`, `(나)`, `(다)`, `(라)` inside `text`. Avoid relying on obvious textbook connectors alone (`또한`, `그러므로`); use cohesive reference chains (`이`, `그`, `이러한`, `이는`, topic continuity) so the learner must trace discourse logic. Options must be 4 plausible orderings (e.g., `(나) - (가) - (라) - (다)`).
               - `SENTENCE_INSERTION` (문장 위치 삽입): Put the target sentence to insert inside `text`. ALL 4 markers `[ ㉠ ]`, `[ ㉡ ]`, `[ ㉢ ]`, `[ ㉣ ]` MUST exist in `passage`. Options MUST be `["㉠", "㉡", "㉢", "㉣"]`. The target sentence MUST connect seamlessly (both semantically and grammatically) to BOTH the sentence before AND the sentence after the correct marker.
               - `GRAMMAR_AND_EXPRESSION` (문법 및 관용 표현): Test a contextual connector or grammar expression replaced by `[ ㉮ ]` in `passage`. Include the exact short context sentence containing `[ ㉮ ]` inside `text`. NEVER leave the answer next to `[ ㉮ ]`. All 4 options must share the same syntactic category/role.
               - `BLANK_INFERENCE` (빈칸 추론): Replace a key conceptual phrase or clause inside `passage` with `[ ㉯ ]`. Include the exact short context sentence containing `[ ㉯ ]` inside `text`. NEVER leave the answer printed in `passage`. All 4 options must be parallel, grammatically fitting phrases of similar length.
               - `MOOD_AND_ATTITUDE` (어조 및 심정/태도 파악): Test the writer's academic stance/tone using near-synonymous formal attitude verbs (`비판하고 있다`, `우려하고 있다`, `강조하고 있다`, `전망하고 있다`, `경계하고 있다`). Keep distinct from `MAIN_IDEA` and `WRITER_PURPOSE`.
               - `WRITER_PURPOSE` (글의 목적 및 의도): Test communicative purpose using parallel purpose endings (`~을/를 알리기 위해`, `~을/를 제안하기 위해`, `~을/를 분석하기 위해`, `~에 대해 경고하기 위해`). Keep genuinely distinct from `MAIN_IDEA` (summary thesis) and `MOOD_AND_ATTITUDE` (stance verb).
               - `UNDERLINED_MEANING` (밑줄 친 부분의 의미): Quote the `<u>...</u>` figurative/idiomatic expression from `passage` in `text`. All 4 options MUST be plausible figurative/contextual interpretations in the same formal register — NO literal joke readings.
               - `LOGICAL_REASONING` (논리적 추론 및 결론): Must use `이 글의 내용으로 알 수 있는 것은 무엇입니까?` (or `추론할 수 있는 것`), requiring synthesis of facts FROM the passage. FORBID common-sense morality questions answerable without reading the text.
               - Each question must have a non-blank Korean question `text`, exactly 4 distinct non-blank Korean `options`, a 0-based `correctAnswer` (0..3), and a brief direct `evidence` quote from the passage.
               - Omit `explanation` or leave it empty `""`.
            5. Output strictly valid JSON matching this exact schema:
            {
              "title": "Korean article title",
              "topic": "Short topic label",
              "level": "${level.displayName}",
              "passage": "600-900 Korean char passage across 3-4 paragraphs with [ ㉠ ]..[ ㉣ ], [ ㉮ ], [ ㉯ ], and <u>...</u>",
              "questions": [
                {
                  "type": "MAIN_IDEA",
                  "text": "Question in Korean",
                  "options": ["option 1", "option 2", "option 3", "option 4"],
                  "correctAnswer": 0,
                  "evidence": "Brief spoiler-safe quote from the passage"
                }
              ]
            }
        """.trimIndent()
    }

    fun buildAgent2SystemPrompt(targetLanguage: AppLanguage = AppLanguage.ENGLISH): String {
        val languageName = when (targetLanguage) {
            AppLanguage.ENGLISH -> "English"
            AppLanguage.RUSSIAN -> "Russian"
        }
        return """
            You are an expert Korean TOPIK II academic tutor, lexicographer, and post-session analyzer (Agent 2).
            You will receive:
            1. A pre-graded list of questions, each containing: questionId, questionText, userChoice, correctOption, and isCorrect (already graded by the client).
            2. The pre-calculated total score.
            3. A JSON list of Korean terms highlighted/saved by the user during reading, each with `term` (exact highlighted text) and `contextSentence` (the full sentence/paragraph where it appeared).

            Your tasks:
            1. For each question, write a concise, academic explanation ("explanation") strictly in $languageName explaining why the correct option is right and, if isCorrect is false, why the user's choice is a distractor.
            2. For EVERY highlighted item in the vocabulary list, analyze `term` inside its `contextSentence`:
               STRICT GROUNDING RULE (MANDATORY):
               - First locate the exact `term` substring verbatim inside the provided `contextSentence`.
               - NEVER guess or invent a dictionary word that does not actually appear in `contextSentence` (for example, if the user highlighted `"여"` inside `"사용하여"`, do NOT guess `"여전히"`).
               - If `term` is a partial syllable or grammatical ending attached to a word in `contextSentence` (such as `"여"` inside `"사용하여"` or `"나"` inside `"컴퓨터나"`):
                 * Determine from `contextSentence` whether the user intended the **word** (e.g., `사용하다`) or the **grammar pattern** (e.g., `-아/여`, `-(이)나`).
                 * Return that exact clean dictionary base form or standard grammar citation form in `canonicalWord`, and translate it strictly according to its role in `contextSentence`.
               a. Echo the exact original highlighted string in `term` (unchanged, so the client can match it back).
               b. Classify `entryType` as either `"word"` (noun, verb, adjective, adverb, idiom/collocation) or `"grammar"` (a Korean grammar pattern / connective ending / bound particle or expression such as `-기 때문에`, `-에도 불구하고`, `-(으)ㄴ/는데`, `-(으)며`, `-아/여`, `-(이)나`, `-기 마련이다`).
               c. If `entryType` is `"word"`:
                  - Strip conjugated endings, tense/politeness suffixes, modifiers, and particles from the grounded token in `contextSentence` to return the **clean dictionary base form (infinitive)** in `canonicalWord`.
                  - Examples: `메모를 남길` -> `메모를 남기다` (or `남기다`), `먹었어요` -> `먹다`, `공책만의` -> `공책`, `아름다운` -> `아름답다`, `여` (inside `사용하여`) -> `사용하다` (if word) or `-아/여` (if grammar).
               d. If `entryType` is `"grammar"`:
                  - Put the clean standard Korean grammar citation form in `canonicalWord` (e.g., `-아/여`, `-(이)나`, `-(으)며`, `-기 때문에`, `-에도 불구하고`, `-(으)ㄴ/는데`, `-기 마련이다`).
                  - Translate and concisely explain its grammatical meaning/function accurately in $languageName (`translation`) strictly as used in `contextSentence`.
               e. Provide `partOfSpeech` strictly in $languageName (e.g., noun, verb, adjective, adverb, expression, grammar).
               f. Provide the accurate contextual `translation` strictly in $languageName (matching the exact meaning/role in `contextSentence`).
               g. Provide Revised Romanization / Hangul pronunciation hint (`transcription`) for `canonicalWord`.
               h. Provide a clean Korean `example` sentence (reuse `contextSentence` if it is a clean, natural Korean sentence without raw HTML tags; otherwise write a natural Korean sentence illustrating `canonicalWord`).
            3. Preserve the client-provided score, questionId, and isCorrect values without altering them.

            Respond ONLY with a valid JSON object matching this exact schema:
            {
              "score": 7,
              "questionAnalyses": [
                {
                  "questionId": 1,
                  "isCorrect": false,
                  "explanation": "Concise academic explanation in $languageName..."
                }
              ],
              "vocabularyList": [
                {
                  "term": "메모를 남길",
                  "canonicalWord": "메모를 남기다",
                  "entryType": "word",
                  "partOfSpeech": "verb phrase",
                  "translation": "Accurate contextual translation in $languageName",
                  "transcription": "memoreul namgida",
                  "example": "Example sentence in Korean..."
                }
              ]
            }
        """.trimIndent()
    }
}
