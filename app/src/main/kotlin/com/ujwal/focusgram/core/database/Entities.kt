package com.ujwal.focusgram.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Daily on-device screen time total and Reel consumption count.
 */
@Entity(tableName = "screen_time_records")
data class ScreenTimeRecord(
    @PrimaryKey
    val date: String, // ISO date string: YYYY-MM-DD
    val seconds: Int,
    val reelsSeconds: Int = 0,
    val reelsWatched: Int = 0,
    val lastUpdated: Long = System.currentTimeMillis()
)

/**
 * Metadata record for a viewed Reel. Stores only title and author URL;
 * raw video streams are never persisted.
 */
@Entity(tableName = "reels_history")
data class ReelsHistoryItem(
    @PrimaryKey
    val id: String,
    val url: String,
    val title: String,
    val thumbnailUrl: String = "",
    val visitedAt: Long = System.currentTimeMillis(),
    val durationSeconds: Int = 0,
    val adsWatchedInSession: Int = 0
)

/**
 * Timestamped session boundary recording elapsed usage intervals.
 */
@Entity(tableName = "session_records")
data class SessionRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val sessionType: String, // "INSTAGRAM", "REELS", "ADSTERRA"
    val startTime: Long,
    val endTime: Long = 0,
    val durationSeconds: Int = 0,
    val completed: Boolean = true
)

/**
 * A tracked Instagram account + list type ("followers" or "following") for local Follow Insights.
 */
@Entity(tableName = "tracked_follow_targets")
data class TrackedFollowTargetEntity(
    @PrimaryKey
    val targetKey: String,
    val username: String,
    val listType: String, // "followers" or "following"
    val targetIgId: String = "",
    val lastCheckedAt: Long = 0L,
    val lastTotalCount: Int = 0,
    val lastAddedCount: Int = 0,
    val lastRemovedCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Saved user entry in the latest baseline snapshot for a [TrackedFollowTargetEntity].
 * Keyed by immutable [userId] (Instagram numeric pk) so username renames do not cause false diffs.
 */
@Entity(
    tableName = "follow_snapshot_users",
    primaryKeys = ["targetKey", "userId"],
    indices = [Index(value = ["targetKey"])]
)
data class FollowSnapshotUserEntity(
    val targetKey: String,
    val userId: String,
    val username: String,
    val fullName: String,
    val profilePicUrl: String,
    val isVerified: Boolean = false
)

/**
 * Stores the most recent diff report (JSON payload) for a tracked target so users
 * can revisit who was added or removed from Follow Insights at any time.
 */
@Entity(tableName = "follow_check_logs")
data class FollowCheckLogEntity(
    @PrimaryKey
    val targetKey: String,
    val checkedAt: Long,
    val previousCheckedAt: Long? = null,
    val previousTotal: Int,
    val currentTotal: Int,
    val diffJson: String
)

