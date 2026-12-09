package com.example

import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.example.data.local.AppLanguage
import com.example.data.remote.ai.Agent2VocabularyDto
import com.example.data.remote.ai.PromptConstants
import com.example.ui.common.parseEditorialMarkup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EditorialMarkupAndLemmatizationTest {

    @Test
    fun `parseEditorialMarkup converts underline tags and strips raw html`() {
        val raw = "[ ㉣ <u>보물처럼 여기며</u> ] 살아간다."
        val parsed = parseEditorialMarkup(raw)

        assertEquals("[ ㉣ 보물처럼 여기며 ] 살아간다.", parsed.text)
        assertFalse(parsed.text.contains("<u>"))
        assertFalse(parsed.text.contains("</u>"))

        val underlineSpan = parsed.spanStyles.firstOrNull {
            it.item.textDecoration == TextDecoration.Underline
        }
        assertTrue(underlineSpan != null)
        assertEquals("보물처럼 여기며", parsed.text.substring(underlineSpan!!.start, underlineSpan.end))
    }

    @Test
    fun `parseEditorialMarkup handles nested tags, br newlines, and stray tags`() {
        val raw = "첫 줄<br/><b>굵고 <u>밑줄</u></b> 그리고 <i>기울임</i> <u>닫히지않음 </u></b>"
        val parsed = parseEditorialMarkup(raw)

        assertEquals("첫 줄\n굵고 밑줄 그리고 기울임 닫히지않음 ", parsed.text)
        assertTrue(parsed.spanStyles.any { it.item.fontWeight == FontWeight.Bold })
        assertTrue(parsed.spanStyles.any { it.item.textDecoration == TextDecoration.Underline })
        assertTrue(parsed.spanStyles.any { it.item.fontStyle == FontStyle.Italic })
    }

    @Test
    fun `parseEditorialMarkup keeps plain text untouched`() {
        val raw = "밑줄 없는 일반 한국어 문장입니다."
        val parsed = parseEditorialMarkup(raw)

        assertEquals(raw, parsed.text)
        assertTrue(parsed.spanStyles.isEmpty())
    }

    @Test
    fun `parseEditorialMarkup caches parsed markup strings in LruCache`() {
        val raw = "<u>반복 호출</u> 테스트 <b>캐시</b>"
        val first = parseEditorialMarkup(raw)
        val second = parseEditorialMarkup(raw)

        assertTrue(first === second)
    }

    @Test
    fun `Agent2VocabularyDto resolves canonicalWord over normalizedTerm and term`() {
        val withCanonical = Agent2VocabularyDto(
            term = "메모를 남길",
            canonicalWord = "메모를 남기다",
            normalizedTerm = "남기다",
            entryType = "word",
            translation = "to leave a note"
        )
        assertEquals("메모를 남기다", withCanonical.resolvedWord("메모를 남길"))

        val withNormalized = Agent2VocabularyDto(
            term = "공책만의",
            normalizedTerm = "공책",
            entryType = "word",
            translation = "notebook"
        )
        assertEquals("공책", withNormalized.resolvedWord("공책만의"))

        val legacyOnly = Agent2VocabularyDto(
            term = "녹지",
            translation = "green space"
        )
        assertEquals("녹지", legacyOnly.resolvedWord("녹지"))

        val grammarPayload = Agent2VocabularyDto(
            term = "기 때문에",
            canonicalWord = "-기 때문에",
            entryType = "grammar",
            translation = "because"
        )
        assertEquals("-기 때문에", grammarPayload.resolvedWord("기 때문에"))
    }

    @Test
    fun `Agent2 prompt instructs contextual lemmatization and grammar recognition`() {
        val ruPrompt = PromptConstants.buildAgent2SystemPrompt(AppLanguage.RUSSIAN)
        assertTrue(ruPrompt.contains("Russian"))
        assertTrue(ruPrompt.contains("canonicalWord"))
        assertTrue(ruPrompt.contains("contextSentence"))
        assertTrue(ruPrompt.contains("entryType"))
        assertTrue(ruPrompt.contains("grammar"))
        assertTrue(ruPrompt.contains("STRICT GROUNDING RULE"))
        assertTrue(ruPrompt.contains("사용하여"))
        assertTrue(ruPrompt.contains("컴퓨터나"))
        assertTrue(ruPrompt.contains("사용하다"))
        assertTrue(ruPrompt.contains("-아/여"))
        assertTrue(ruPrompt.contains("-(이)나"))
    }
}
