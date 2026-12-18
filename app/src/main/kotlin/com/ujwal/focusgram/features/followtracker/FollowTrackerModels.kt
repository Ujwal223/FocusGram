package com.ujwal.focusgram.features.followtracker

/**
 * List category tracked by Follow Insights.
 */
enum class FollowListType(val pathSegment: String, val displayLabel: String) {
    FOLLOWERS("followers", "Followers"),
    FOLLOWING("following", "Following");

    companion object {
        fun fromRaw(raw: String?): FollowListType? {
            return when (raw?.trim()?.lowercase()) {
                "followers" -> FOLLOWERS
                "following" -> FOLLOWING
                else -> null
            }
        }
    }
}

/**
 * Normalized Instagram account entry captured from a followers/following list payload.
 * Keyed by immutable [userId] (numeric Instagram pk) across scans.
 */
data class FollowUserSnapshot(
    val userId: String,
    val username: String,
    val fullName: String = "",
    val profilePicUrl: String = "",
    val isVerified: Boolean = false,
    val previousUsername: String? = null,
    val avatarData: String = ""
)

/**
 * Comparison summary between a newly captured list and the previous saved baseline.
 */
data class FollowDiffResult(
    val targetKey: String,
    val targetUsername: String,
    val listType: FollowListType,
    val checkedAt: Long,
    val previousCheckedAt: Long?,
    val previousTotal: Int,
    val currentTotal: Int,
    val addedUsers: List<FollowUserSnapshot>,
    val removedUsers: List<FollowUserSnapshot>,
    val renamedUsers: List<FollowUserSnapshot>,
    val isInitialBaseline: Boolean
)

/**
 * Parsed route information when the user is viewing an Instagram followers or following page.
 */
data class ParsedFollowRoute(
    val username: String,
    val listType: FollowListType
) {
    val targetKey: String
        get() = "${username.lowercase()}_${listType.pathSegment}"
}

/**
 * Lightweight UI state for the active followers/following list scan bar.
 * User objects themselves live in an O(1) mutable buffer until the user taps Done.
 */
data class ActiveFollowScanState(
    val targetKey: String,
    val username: String,
    val listType: FollowListType,
    val targetIgId: String = "",
    val capturedCount: Int = 0,
    val hasMore: Boolean = true,
    val pagesCaptured: Int = 0,
    val needsRefreshPrompt: Boolean = false,
    val isDismissedForVisit: Boolean = false
) {
    val hasReachedEnd: Boolean get() = pagesCaptured > 0 && !hasMore
}
