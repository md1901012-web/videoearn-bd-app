package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserProfileEntity::class,
        CreatorEntity::class,
        VideoPostEntity::class,
        VideoCommentEntity::class,
        WalletTransactionEntity::class,
        WithdrawalRequestEntity::class,
        RewardConfigEntity::class,
        FraudLogEntity::class,
        WatchedRewardEntity::class,
        ReferralRecordEntity::class,
        ContentAppealEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class VideoEarnDatabase : RoomDatabase() {
    abstract fun dao(): VideoEarnDao

    companion object {
        @Volatile
        private var INSTANCE: VideoEarnDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE video_posts ADD COLUMN visibility TEXT NOT NULL DEFAULT 'PUBLIC'")
                db.execSQL("ALTER TABLE video_posts ADD COLUMN storageMode TEXT NOT NULL DEFAULT 'LOCAL_DEVICE'")
                db.execSQL("ALTER TABLE video_posts ADD COLUMN fileSizeBytes INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_profile ADD COLUMN strikeCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN accountStatus TEXT NOT NULL DEFAULT 'ACTIVE'")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN suspendedUntilMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN statusReason TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE video_posts ADD COLUMN mediaType TEXT NOT NULL DEFAULT 'VIDEO'")
                db.execSQL("ALTER TABLE video_posts ADD COLUMN moderationStatus TEXT NOT NULL DEFAULT 'APPROVED'")
                db.execSQL("ALTER TABLE video_posts ADD COLUMN moderationReason TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE video_posts ADD COLUMN moderationCategory TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS content_appeals (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        userId TEXT NOT NULL,
                        userHandle TEXT NOT NULL,
                        targetType TEXT NOT NULL,
                        postId INTEGER,
                        originalReason TEXT NOT NULL,
                        userMessage TEXT NOT NULL,
                        status TEXT NOT NULL,
                        adminNote TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE withdrawal_requests ADD COLUMN trxId TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): VideoEarnDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VideoEarnDatabase::class.java,
                    "videoearn_bd.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).fallbackToDestructiveMigration(true).build().also { INSTANCE = it }
            }
        }
    }
}
