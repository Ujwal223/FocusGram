package com.ujwal.focusgram.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Room SQLite database for screen time intervals, reels history, and sessions.
 */
@Database(
    entities = [
        ScreenTimeRecord::class,
        ReelsHistoryItem::class,
        SessionRecord::class,
        TrackedFollowTargetEntity::class,
        FollowSnapshotUserEntity::class,
        FollowCheckLogEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class FocusGramDatabase : RoomDatabase() {

    abstract fun screenTimeDao(): ScreenTimeDao
    abstract fun reelsHistoryDao(): ReelsHistoryDao
    abstract fun sessionRecordDao(): SessionRecordDao
    abstract fun followTrackerDao(): FollowTrackerDao

    companion object {
        private const val DB_NAME = "focusgram_master.db"

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS saved_snapshots")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tracked_follow_targets` (`targetKey` TEXT NOT NULL, `username` TEXT NOT NULL, `listType` TEXT NOT NULL, `targetIgId` TEXT NOT NULL, `lastCheckedAt` INTEGER NOT NULL, `lastTotalCount` INTEGER NOT NULL, `lastAddedCount` INTEGER NOT NULL, `lastRemovedCount` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`targetKey`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `follow_snapshot_users` (`targetKey` TEXT NOT NULL, `userId` TEXT NOT NULL, `username` TEXT NOT NULL, `fullName` TEXT NOT NULL, `profilePicUrl` TEXT NOT NULL, `isVerified` INTEGER NOT NULL, PRIMARY KEY(`targetKey`, `userId`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_follow_snapshot_users_targetKey` ON `follow_snapshot_users` (`targetKey`)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `follow_check_logs` (`targetKey` TEXT NOT NULL, `checkedAt` INTEGER NOT NULL, `previousCheckedAt` INTEGER, `previousTotal` INTEGER NOT NULL, `currentTotal` INTEGER NOT NULL, `diffJson` TEXT NOT NULL, PRIMARY KEY(`targetKey`))"
                )
            }
        }

        @Volatile
        private var instance: FocusGramDatabase? = null

        fun getInstance(context: Context): FocusGramDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    FocusGramDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(MIGRATION_3_4, MIGRATION_4_5)
                    // Drops and recreates tables on version bump if no migration matches; historical tables are ephemeral local caches
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
        }
    }
}
