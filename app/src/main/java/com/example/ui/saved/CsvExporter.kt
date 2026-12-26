package com.example.ui.saved

import com.example.data.local.AppLanguage
import com.example.domain.model.Vocabulary

/**
 * RFC 4180 compliant UTF-8 CSV formatter for 2-column vocabulary export.
 *
 * Strictly exports 2 columns in order:
 * 1. Translation (`vocabulary.translation`)
 * 2. Korean (`vocabulary.word`)
 */
object CsvExporter {
    const val DEFAULT_DELIMITER: Char = ','
    const val UTF8_BOM: Char = '\uFEFF'

    val HEADER_COLUMNS_EN: List<String> = listOf("Translation", "Korean")
    val HEADER_COLUMNS_RU: List<String> = listOf("Перевод", "Корейский")
    val HEADER_COLUMNS: List<String> = HEADER_COLUMNS_EN

    val HEADER_COLUMNS_WITH_EXAMPLES_EN: List<String> = listOf(
        "Korean",
        "Translation",
        "Transcription",
        "Example",
        "Example Translation"
    )
    val HEADER_COLUMNS_WITH_EXAMPLES_RU: List<String> = listOf(
        "Корейский",
        "Перевод",
        "Транскрипция",
        "Пример",
        "Перевод примера"
    )

    fun headerColumnsFor(language: AppLanguage): List<String> = when (language) {
        AppLanguage.ENGLISH -> HEADER_COLUMNS_EN
        AppLanguage.RUSSIAN -> HEADER_COLUMNS_RU
    }

    fun headerColumnsWithExamplesFor(language: AppLanguage): List<String> = when (language) {
        AppLanguage.ENGLISH -> HEADER_COLUMNS_WITH_EXAMPLES_EN
        AppLanguage.RUSSIAN -> HEADER_COLUMNS_WITH_EXAMPLES_RU
    }

    /**
     * Formats [words] into RFC 4180 CSV rows prefixed with a UTF-8 BOM (`\uFEFF`)
     * and a localized 2-column header row using [delimiter] (comma `,` by default).
     *
     * Columns per row (strictly 2 columns):
     * Translation, Korean
     */
    fun formatVocabularyCsv(
        words: List<Vocabulary>,
        delimiter: Char = DEFAULT_DELIMITER,
        headerColumns: List<String> = HEADER_COLUMNS
    ): String {
        val effectiveHeader = if (headerColumns.size == 2) headerColumns else HEADER_COLUMNS
        val sb = StringBuilder(words.size * 48 + 32)
        sb.append(UTF8_BOM)
        appendRow(
            sb = sb,
            cells = effectiveHeader,
            delimiter = delimiter
        )
        for (item in words) {
            appendRow(
                sb = sb,
                cells = listOf(
                    item.translation,
                    item.word
                ),
                delimiter = delimiter
            )
        }
        return sb.toString()
    }

    fun formatVocabularyCsv(
        words: List<Vocabulary>,
        language: AppLanguage,
        delimiter: Char = DEFAULT_DELIMITER
    ): String = formatVocabularyCsv(
        words = words,
        delimiter = delimiter,
        headerColumns = headerColumnsFor(language)
    )

    /**
     * Formats [words] into RFC 4180 UTF-8 CSV prefixed with BOM (`\uFEFF`) including examples,
     * ready for AnkiDroid and Excel.
     */
    fun formatVocabularyWithExamplesCsv(
        words: List<Vocabulary>,
        delimiter: Char = DEFAULT_DELIMITER,
        headerColumns: List<String> = HEADER_COLUMNS_WITH_EXAMPLES_EN
    ): String {
        val effectiveHeader = if (headerColumns.size == 5) {
            headerColumns
        } else {
            HEADER_COLUMNS_WITH_EXAMPLES_EN
        }
        val sb = StringBuilder(words.size * 96 + 64)
        sb.append(UTF8_BOM)
        appendRow(
            sb = sb,
            cells = effectiveHeader,
            delimiter = delimiter
        )
        for (item in words) {
            appendRow(
                sb = sb,
                cells = listOf(
                    item.word,
                    item.translation,
                    item.transcription,
                    item.example,
                    item.exampleTranslation
                ),
                delimiter = delimiter
            )
        }
        return sb.toString()
    }

    fun formatVocabularyWithExamplesCsv(
        words: List<Vocabulary>,
        language: AppLanguage,
        delimiter: Char = DEFAULT_DELIMITER
    ): String = formatVocabularyWithExamplesCsv(
        words = words,
        delimiter = delimiter,
        headerColumns = headerColumnsWithExamplesFor(language)
    )

    private val FORMULA_TRIGGER_CHARS = setOf('=', '+', '-', '@', '\t', '\r', '\n')

    fun sanitizeFormulaCell(value: String): String {
        if (value.isEmpty()) return value
        val firstChar = value[0]
        val firstNonWhitespace = value.firstOrNull { !it.isWhitespace() }
        return if (firstChar in FORMULA_TRIGGER_CHARS ||
            (firstNonWhitespace != null && firstNonWhitespace in FORMULA_TRIGGER_CHARS)
        ) {
            "'$value"
        } else {
            value
        }
    }

    fun formatCell(
        value: String,
        delimiter: Char = DEFAULT_DELIMITER
    ): String {
        val safeValue = sanitizeFormulaCell(value)
        val needsQuoting = safeValue.any { ch ->
            ch == delimiter || ch == '"' || ch == '\n' || ch == '\r'
        } || (safeValue.isNotEmpty() && (safeValue.first().isWhitespace() || safeValue.last().isWhitespace()))

        if (!needsQuoting) return safeValue

        val sb = StringBuilder(safeValue.length + 4)
        sb.append('"')
        for (ch in safeValue) {
            if (ch == '"') {
                sb.append("\"\"")
            } else {
                sb.append(ch)
            }
        }
        sb.append('"')
        return sb.toString()
    }

    private fun appendRow(
        sb: StringBuilder,
        cells: List<String>,
        delimiter: Char
    ) {
        cells.forEachIndexed { index, cell ->
            if (index > 0) sb.append(delimiter)
            sb.append(formatCell(cell, delimiter))
        }
        sb.append("\r\n")
    }
}
