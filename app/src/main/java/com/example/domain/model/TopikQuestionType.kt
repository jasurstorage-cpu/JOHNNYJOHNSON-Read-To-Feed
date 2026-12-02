package com.example.domain.model

/**
 * Strictly typed 10 canonical TOPIK reading question categories.
 */
enum class TopikQuestionType(
    val categoryNameRu: String,
    val categoryNameKo: String,
    val description: String
) {
    /** 1. Определение главной мысли / эвристика */
    MAIN_IDEA(
        categoryNameRu = "Определение главной мысли",
        categoryNameKo = "중심 생각 파악",
        description = "Выбор предложения, наиболее точно выражающего основную идею текста."
    ),

    /** 2. Поиск конкретной информации и проверка соответствия */
    DETAIL_MATCH(
        categoryNameRu = "Поиск информации",
        categoryNameKo = "세부 내용 파악 (일치/불일치)",
        description = "Проверка фактов и совпадений содержания текста с вариантами ответа."
    ),

    /** 3. Порядок следования предложений */
    SENTENCE_ORDERING(
        categoryNameRu = "Порядок предложений",
        categoryNameKo = "문장 순서 배열",
        description = "Расстановка предложений (가, 나, 다, 라) в логической последовательности."
    ),

    /** 4. Вставка предложения в текст */
    SENTENCE_INSERTION(
        categoryNameRu = "Вставка предложения",
        categoryNameKo = "문장 위치 삽입",
        description = "Определение правильного места (㉠, ㉡, ㉢, ㉣) для вставки заданного предложения."
    ),

    /** 5. Грамматика и фразеологизмы */
    GRAMMAR_AND_EXPRESSION(
        categoryNameRu = "Грамматика и выражения",
        categoryNameKo = "문법 및 관용 표현",
        description = "Проверка грамматических конструкций, идиом и пословиц в контексте."
    ),

    /** 6. Контекстное заполнение пропусков */
    BLANK_INFERENCE(
        categoryNameRu = "Заполнение пропусков",
        categoryNameKo = "빈칸 추론",
        description = "Подбор подходящего слова, словосочетания или фразы в пропуск ( 괄호 )."
    ),

    /** 7. Настроение, эмоции и отношение автора */
    MOOD_AND_ATTITUDE(
        categoryNameRu = "Настроение и отношение",
        categoryNameKo = "어조 및 심정/태도 파악",
        description = "Определение тональности текста, переживаний или позиции автора."
    ),

    /** 8. Цель и замысел автора */
    WRITER_PURPOSE(
        categoryNameRu = "Цель написания",
        categoryNameKo = "글의 목적 및 의도",
        description = "Определение причины написания текста (информирование, критика, призыв к действию)."
    ),

    /** 9. Смысл подчеркнутого фрагмента */
    UNDERLINED_MEANING(
        categoryNameRu = "Смысл фрагмента",
        categoryNameKo = "밑줄 친 부분의 의미",
        description = "Интерпретация переносного или глубинного смысла выделенной фразы."
    ),

    /** 10. Логический вывод и умозаключение */
    LOGICAL_REASONING(
        categoryNameRu = "Логический вывод",
        categoryNameKo = "논리적 추론 및 결론",
        description = "Эвристический вывод на основе скрытых предпосылок и аргументации текста."
    );

    companion object {
        fun fromString(value: String): TopikQuestionType {
            val normalized = value.trim().uppercase()
            return entries.firstOrNull { 
                it.name.equals(normalized, ignoreCase = true) ||
                it.categoryNameRu.equals(value.trim(), ignoreCase = true) ||
                it.categoryNameKo.contains(value.trim(), ignoreCase = true)
            } ?: MAIN_IDEA
        }
    }
}
