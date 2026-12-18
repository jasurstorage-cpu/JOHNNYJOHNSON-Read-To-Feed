package com.example.domain.model

/**
 * Curated, distinct Korean TOPIK II topic pools for Offline Pack batch generation.
 */
object OfflinePackTopics {

    private val level3Topics = listOf(
        "일상생활과 여가 활동",
        "건강한 식습관과 운동",
        "대중교통과 도시 생활",
        "한국의 계절과 명절 문화",
        "스마트폰 사용과 소통 방식",
        "지역 도서관과 독서 습관",
        "재활용과 생활 속 환경 보호",
        "여행 경험과 문화 교류",
        "직장 예절과 시간 관리",
        "반려동물과 함께하는 삶",
        "전통 시장과 현대 소비",
        "취미 활동과 스트레스 해소"
    )

    private val level4Topics = listOf(
        "현대 사회와 기술 발전",
        "도시 녹지와 환경 보호",
        "원격 근무와 일과 삶의 균형",
        "고령화 사회와 세대 간 소통",
        "온라인 교육의 장점과 한계",
        "플라스틱 감소와 지속 가능한 소비",
        "지역 사회 봉사와 공동체 의식",
        "인공지능과 일상생활의 변화",
        "수면 건강과 현대인의 피로",
        "문화유산 보존과 관광 산업",
        "공유 경제와 주거 형태 변화",
        "청소년의 미디어 이용 습관"
    )

    private val level56Topics = listOf(
        "기후 변화 대응과 탄소 중립 정책",
        "디지털 전환 시대의 개인정보 보호",
        "저출산·고령화 구조와 노동 시장 재편",
        "도시 재생 사업과 지역 정체성 보존",
        "알고리즘 추천과 정보 편향성 문제",
        "글로벌 공급망 변화와 지역 경제 자립",
        "생명윤리 논쟁과 첨단 의료 기술",
        "언론의 공공성과 사실 검증 문화",
        "전통 가치의 재해석과 현대 미학",
        "자원 순환 경제와 기업의 사회적 책임",
        "교육 격차 해소와 평생학습 체계",
        "다문화 사회의 통합과 상호 이해"
    )

    fun poolFor(level: TopikLevel): List<String> = when (level) {
        TopikLevel.LEVEL_3 -> level3Topics
        TopikLevel.LEVEL_4 -> level4Topics
        TopikLevel.LEVEL_5_6 -> level56Topics
    }

    /**
     * Selects [count] distinct Korean topics for [level].
     * If [userTopic] is non-blank, it occupies the first slot and the remaining slots avoid duplicates.
     * Any topics present in [recentTopics] are deprioritized so repeated packs feel fresh.
     */
    fun selectTopics(
        level: TopikLevel,
        count: Int,
        userTopic: String,
        recentTopics: Set<String> = emptySet(),
        shuffle: Boolean = true
    ): List<String> {
        val safeCount = count.coerceAtLeast(1)
        val result = ArrayList<String>(safeCount)
        val used = LinkedHashSet<String>()

        val trimmedUser = userTopic.trim()
        if (trimmedUser.isNotEmpty()) {
            result.add(trimmedUser)
            used.add(trimmedUser)
        }

        val normalizedRecent = recentTopics.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val basePool = poolFor(level)
        val fresh = basePool.filter { it !in normalizedRecent }.let { if (shuffle) it.shuffled() else it }
        val older = basePool.filter { it in normalizedRecent }.let { if (shuffle) it.shuffled() else it }
        val orderedPool = fresh + older

        for (candidate in orderedPool) {
            if (result.size >= safeCount) break
            if (used.add(candidate)) {
                result.add(candidate)
            }
        }

        var fallbackIndex = 1
        while (result.size < safeCount) {
            val fallback = "${basePool.first()} ($fallbackIndex)"
            fallbackIndex++
            if (used.add(fallback)) {
                result.add(fallback)
            }
        }

        return result
    }
}
