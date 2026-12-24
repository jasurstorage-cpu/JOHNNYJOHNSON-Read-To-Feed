package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.converter.RoomTypeConverters
import com.example.data.local.dao.FlashcardDao
import com.example.data.local.dao.QuestionDao
import com.example.data.local.dao.ReadingDao
import com.example.data.local.dao.StudyStatsDao
import com.example.data.local.dao.UserProgressDao
import com.example.data.local.dao.VocabularyDao
import com.example.data.local.entity.FlashcardEntity
import com.example.data.local.entity.ImportedBackupEntity
import com.example.data.local.entity.QualifiedStudyDayEntity
import com.example.data.local.entity.QuestionEntity
import com.example.data.local.entity.ReadingEntity
import com.example.data.local.entity.ReviewLogEntity
import com.example.data.local.entity.StudyStatsEntity
import com.example.data.local.entity.UserProgressEntity
import com.example.data.local.entity.VocabularyEntity

@Database(
    entities = [
        ReadingEntity::class,
        QuestionEntity::class,
        VocabularyEntity::class,
        UserProgressEntity::class,
        StudyStatsEntity::class,
        QualifiedStudyDayEntity::class,
        ImportedBackupEntity::class,
        FlashcardEntity::class,
        ReviewLogEntity::class
    ],
    version = 10,
    exportSchema = false
)
@TypeConverters(RoomTypeConverters::class)
abstract class TopikDatabase : RoomDatabase() {

    abstract fun readingDao(): ReadingDao
    abstract fun questionDao(): QuestionDao
    abstract fun vocabularyDao(): VocabularyDao
    abstract fun userProgressDao(): UserProgressDao
    abstract fun studyStatsDao(): StudyStatsDao
    abstract fun flashcardDao(): FlashcardDao

    companion object {
        @Volatile
        private var INSTANCE: TopikDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `study_stats` (
                        `id` INTEGER NOT NULL,
                        `totalStudySeconds` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `readings` ADD COLUMN `quizBonusClaimed` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `study_stats` ADD COLUMN `totalCookies` INTEGER NOT NULL DEFAULT 5")
                db.execSQL("ALTER TABLE `study_stats` ADD COLUMN `pendingSeconds` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `study_stats` ADD COLUMN `weeklyCookies` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `study_stats` ADD COLUMN `articlesReadCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `study_stats` ADD COLUMN `currentStreakDays` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `study_stats` ADD COLUMN `bestStreakDays` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `study_stats` ADD COLUMN `todayActiveSeconds` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `study_stats` ADD COLUMN `lastStreakDate` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `study_stats` ADD COLUMN `lastQualifiedStreakDate` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `study_stats` ADD COLUMN `lastResetWeekId` TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    UPDATE `study_stats`
                    SET `totalCookies` = CASE
                            WHEN `totalStudySeconds` >= 60 THEN `totalStudySeconds` / 60
                            ELSE 5
                        END,
                        `pendingSeconds` = MAX(`totalStudySeconds`, 0) % 60
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `qualified_study_days` (
                        `date` TEXT NOT NULL,
                        PRIMARY KEY(`date`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `qualified_study_days` (`date`)
                    SELECT `lastQualifiedStreakDate`
                    FROM `study_stats`
                    WHERE `lastQualifiedStreakDate` != ''
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `readings` ADD COLUMN `studySeconds` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `study_stats` ADD COLUMN `lastFirstBiteDate` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `readings` ADD COLUMN `reviewBonusClaimed` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `readings` ADD COLUMN `reviewActiveSeconds` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `study_stats` ADD COLUMN `maxObservedEpochMillis` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `study_stats` ADD COLUMN `topik3BonusesToday` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `study_stats` ADD COLUMN `lastTopik3BonusDate` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `study_stats` ADD COLUMN `weeklyValidArticlesCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `study_stats` ADD COLUMN `weeklySealClaimed` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `study_stats` ADD COLUMN `weeklyStreakCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `study_stats` ADD COLUMN `spareCarrotsCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `study_stats` ADD COLUMN `completedLevel4PlusCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `study_stats` ADD COLUMN `completedLevel56Count` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `study_stats` (`id`, `totalStudySeconds`, `totalCookies`, `updatedAt`)
                    SELECT 1, 0, 5, 0
                    WHERE NOT EXISTS (SELECT 1 FROM `study_stats` WHERE `id` = 1)
                      AND EXISTS (
                          SELECT 1
                          FROM `readings` r
                          INNER JOIN `user_progress` p ON p.`readingId` = r.`id`
                          WHERE r.`quizBonusClaimed` = 1
                            AND p.`score` >= 6
                            AND r.`level` IN ('4급', 'LEVEL_4', '5–6급', '5-6급', 'LEVEL_5_6')
                      )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    UPDATE `study_stats`
                    SET `completedLevel4PlusCount` = COALESCE((
                            SELECT COUNT(*)
                            FROM `readings` r
                            INNER JOIN `user_progress` p ON p.`readingId` = r.`id`
                            WHERE r.`quizBonusClaimed` = 1
                              AND p.`score` >= 6
                              AND r.`level` IN ('4급', 'LEVEL_4', '5–6급', '5-6급', 'LEVEL_5_6')
                        ), 0),
                        `completedLevel56Count` = COALESCE((
                            SELECT COUNT(*)
                            FROM `readings` r
                            INNER JOIN `user_progress` p ON p.`readingId` = r.`id`
                            WHERE r.`quizBonusClaimed` = 1
                              AND p.`score` >= 6
                              AND r.`level` IN ('5–6급', '5-6급', 'LEVEL_5_6')
                        ), 0)
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `imported_backups` (
                        `backupKey` TEXT NOT NULL,
                        `importedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`backupKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `readings` ADD COLUMN `isPinned` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_readings_isPinned_createdAt` ON `readings` (`isPinned`, `createdAt`)")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `flashcards` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `headword` TEXT NOT NULL,
                        `normalizedKey` TEXT NOT NULL,
                        `pronunciation` TEXT,
                        `hanja` TEXT,
                        `levelTag` TEXT,
                        `meaningRu` TEXT NOT NULL,
                        `meaningEn` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `seenCount` INTEGER NOT NULL,
                        `sourceArticleIdsJson` TEXT NOT NULL,
                        `examplesJson` TEXT NOT NULL,
                        `note` TEXT,
                        `isLeech` INTEGER NOT NULL,
                        `createdAtEpochMs` INTEGER NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        `priorityBoost` INTEGER NOT NULL,
                        `cardState` TEXT NOT NULL,
                        `stabilityLong` REAL NOT NULL,
                        `stabilityShort` REAL NOT NULL,
                        `difficulty` REAL NOT NULL,
                        `reps` INTEGER NOT NULL,
                        `lapses` INTEGER NOT NULL,
                        `lastReviewEpochMs` INTEGER,
                        `dueEpochMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_flashcards_normalizedKey` ON `flashcards` (`normalizedKey`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_flashcards_status_priorityBoost_dueEpochMs` ON `flashcards` (`status`, `priorityBoost`, `dueEpochMs`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `review_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `cardId` INTEGER NOT NULL,
                        `rating` INTEGER NOT NULL,
                        `reviewedAtEpochMs` INTEGER NOT NULL,
                        `studyDayKey` TEXT NOT NULL,
                        `prevState` TEXT NOT NULL,
                        `prevStabilityLong` REAL NOT NULL,
                        `prevStabilityShort` REAL NOT NULL,
                        `prevDifficulty` REAL NOT NULL,
                        `prevReps` INTEGER NOT NULL,
                        `prevLapses` INTEGER NOT NULL,
                        `prevLastReviewEpochMs` INTEGER,
                        `prevDueEpochMs` INTEGER NOT NULL,
                        `prevIsLeech` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_review_logs_cardId` ON `review_logs` (`cardId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_review_logs_studyDayKey` ON `review_logs` (`studyDayKey`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_review_logs_reviewedAtEpochMs` ON `review_logs` (`reviewedAtEpochMs`)"
                )
            }
        }

        fun getInstance(context: Context): TopikDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TopikDatabase::class.java,
                    "topik_database.db"
                )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10
                )
                .build()
                .also { INSTANCE = it }
            }
        }
    }
}
