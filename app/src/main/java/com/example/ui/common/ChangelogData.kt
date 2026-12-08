package com.example.ui.common

import androidx.compose.runtime.Immutable
import com.example.BuildConfig
import com.example.data.local.AppLanguage

@Immutable
data class ChangelogEntry(
    val versionName: String,
    val bulletsEn: List<String>,
    val bulletsRu: List<String>
) {
    fun bulletsFor(language: AppLanguage): List<String> = when (language) {
        AppLanguage.ENGLISH -> bulletsEn
        AppLanguage.RUSSIAN -> bulletsRu
    }
}

/**
 * Shared release notes source used by both the one-time "What's New" update modal on HomeScreen
 * and the "Changelog" section on AboutScreen.
 */
object ChangelogData {

    val entries: List<ChangelogEntry> = listOf(
        ChangelogEntry(
            versionName = "2.1",
            bulletsEn = listOf(
                "New Cookie Economy: earn cookies for quiz accuracy, exam pace, and reviewing mistakes—plus 3-article weekly stamps, Rabbit Level Gates, and Golden Carrots.",
                "Two Themes: Festive Crisp Cream (monochrome icon accents) and Winter Night Warm Charcoal (snow & snowdrift).",
                "Smarter 2-Agent AI: multi-model fallback, dictionary base-form word translation, and offline review recovery in History.",
                "Vocabulary editing (Korean & translation), S/M/L text size, 2-column Anki CSV export, and Merge JSON backup."
            ),
            bulletsRu = listOf(
                "Новая экономика печенек: награды за точность, темп и разбор ошибок, недельный штемпель за 3 статьи, уровневые гейты кролика и Золотые морковки.",
                "Две темы: светлая Crisp Cream с монохромным декором и ночная Warm Charcoal со снегом и сугробом.",
                "Умные 2 агента: авто-переключение моделей, начальные формы слов в словаре и дозагрузка разбора из Истории.",
                "Редактирование словаря (корейский и перевод), размер текста S/M/L, экспорт в 2-колоночный CSV и Merge-бэкап."
            )
        )
    )

    fun entryForVersion(versionName: String = BuildConfig.VERSION_NAME): ChangelogEntry {
        return entries.firstOrNull { it.versionName == versionName } ?: entries.first()
    }
}
