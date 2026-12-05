package com.example.ui.saved

import com.example.domain.model.Vocabulary

/**
 * RFC 4180 compliant UTF-8 CSV formatter for vocabulary export.
 */
object CsvExporter {
    const val DEFAULT_DELIMITER: Char = ','
    const val UTF8_BOM: Char = '\uFEFF'
    val HEADER_COLUMNS: List<String> = listOf(
        "Word",
        "Translation",
        "Transcription",
        "Example",
        "ExampleTranslation"
    )

    /**
     * Formats [words] into RFC 4180 CSV rows prefixed with a UTF-8 BOM (`\uFEFF`)
     * and header row using [delimiter] (comma `,` by default) for Excel/Anki compatibility.
     *
     * Columns per row:
     * Word, Translation, Transcription, Example, ExampleTranslation
     *
     * Preserves all words, translations, comma-separated synonyms, line breaks,
     * quotes, and whitespace without truncation or distortion.
     */
    fun formatVocabularyCsv(
        words: List<Vocabulary>,
        delimiter: Char = DEFAULT_DELIMITER
    ): String {
        if (words.isEmpty()) return ""
        val sb = StringBuilder(words.size * 64 + 64)
        sb.append(UTF8_BOM)
        appendRow(
            sb = sb,
            cells = HEADER_COLUMNS,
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

    fun formatCell(
        value: String,
        delimiter: Char = DEFAULT_DELIMITER
    ): String {
        val needsQuoting = value.any { ch ->
            ch == delimiter || ch == '"' || ch == '\n' || ch == '\r'
        } || (value.isNotEmpty() && (value.first().isWhitespace() || value.last().isWhitespace()))

        if (!needsQuoting) return value

        val sb = StringBuilder(value.length + 4)
        sb.append('"')
        for (ch in value) {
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
        sb.append('\n')
    }
}
