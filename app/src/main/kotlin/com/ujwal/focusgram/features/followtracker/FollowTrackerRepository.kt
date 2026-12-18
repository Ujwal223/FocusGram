package com.ujwal.focusgram.features.followtracker

import com.ujwal.focusgram.core.database.FollowCheckLogEntity
import com.ujwal.focusgram.core.database.FollowSnapshotUserEntity
import com.ujwal.focusgram.core.database.FollowTrackerDao
import com.ujwal.focusgram.core.database.TrackedFollowTargetEntity
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Coordinates local storage, URL parsing, and ID-based diffing for Follow Insights.
 *
 * All snapshots and diff logs remain strictly on-device in Room SQLite.
 */
class FollowTrackerRepository(private val dao: FollowTrackerDao) {

    fun observeTargets(): Flow<List<TrackedFollowTargetEntity>> = dao.getAllTargets()

    fun observeCheckLogs(): Flow<List<FollowCheckLogEntity>> = dao.getAllCheckLogs()

    suspend fun getTarget(targetKey: String): TrackedFollowTargetEntity? = dao.getTarget(targetKey)

    suspend fun ensureTracked(username: String, listType: FollowListType): TrackedFollowTargetEntity? {
        val cleanUsername = sanitizeUsername(username) ?: return null
        val key = targetKeyFor(cleanUsername, listType)
        val existing = dao.getTarget(key)
        if (existing != null) return existing
        val created = TrackedFollowTargetEntity(
            targetKey = key,
            username = cleanUsername,
            listType = listType.pathSegment
        )
        dao.upsertTarget(created)
        return created
    }

    suspend fun removeTarget(targetKey: String) {
        dao.deleteTargetAndData(targetKey)
    }

    suspend fun getSavedReport(targetKey: String): FollowDiffResult? {
        val target = dao.getTarget(targetKey) ?: return null
        val log = dao.getCheckLog(targetKey) ?: return null
        val listType = FollowListType.fromRaw(target.listType) ?: return null
        return decodeDiffJson(
            targetKey = targetKey,
            targetUsername = target.username,
            listType = listType,
            checkedAt = log.checkedAt,
            previousCheckedAt = log.previousCheckedAt,
            previousTotal = log.previousTotal,
            currentTotal = log.currentTotal,
            diffJson = log.diffJson
        )
    }

    /**
     * Compares [scannedUsers] against the stored snapshot for ([username], [listType]),
     * replaces the stored snapshot with [scannedUsers], and records the latest diff report.
     */
    suspend fun saveAndCompareScan(
        username: String,
        listType: FollowListType,
        targetIgId: String,
        scannedUsers: List<FollowUserSnapshot>,
        nowMillis: Long = System.currentTimeMillis()
    ): FollowDiffResult {
        val cleanUsername = sanitizeUsername(username) ?: username.trim().lowercase().removePrefix("@")
        val key = targetKeyFor(cleanUsername, listType)
        val existingTarget = dao.getTarget(key)
        val oldSnapshot = dao.getSnapshotUsers(key).map {
            FollowUserSnapshot(
                userId = it.userId,
                username = it.username,
                fullName = it.fullName,
                profilePicUrl = it.profilePicUrl,
                isVerified = it.isVerified
            )
        }
        val deduplicatedNew = deduplicateByUserId(scannedUsers)
        val hasPreviousBaseline = existingTarget != null && (existingTarget.lastCheckedAt > 0L || oldSnapshot.isNotEmpty())

        val diff = if (!hasPreviousBaseline) {
            FollowDiffResult(
                targetKey = key,
                targetUsername = cleanUsername,
                listType = listType,
                checkedAt = nowMillis,
                previousCheckedAt = null,
                previousTotal = 0,
                currentTotal = deduplicatedNew.size,
                addedUsers = emptyList(),
                removedUsers = emptyList(),
                renamedUsers = emptyList(),
                isInitialBaseline = true
            )
        } else {
            computeDiff(
                targetKey = key,
                targetUsername = cleanUsername,
                listType = listType,
                oldUsers = oldSnapshot,
                newUsers = deduplicatedNew,
                checkedAt = nowMillis,
                previousCheckedAt = existingTarget?.lastCheckedAt?.takeIf { it > 0L }
            )
        }

        val updatedTarget = TrackedFollowTargetEntity(
            targetKey = key,
            username = cleanUsername,
            listType = listType.pathSegment,
            targetIgId = targetIgId.ifBlank { existingTarget?.targetIgId ?: "" },
            lastCheckedAt = nowMillis,
            lastTotalCount = deduplicatedNew.size,
            lastAddedCount = diff.addedUsers.size,
            lastRemovedCount = diff.removedUsers.size,
            createdAt = existingTarget?.createdAt ?: nowMillis
        )
        val userEntities = deduplicatedNew.map { user ->
            FollowSnapshotUserEntity(
                targetKey = key,
                userId = user.userId,
                username = user.username,
                fullName = user.fullName,
                profilePicUrl = user.profilePicUrl,
                isVerified = user.isVerified
            )
        }
        val logEntity = FollowCheckLogEntity(
            targetKey = key,
            checkedAt = nowMillis,
            previousCheckedAt = diff.previousCheckedAt,
            previousTotal = diff.previousTotal,
            currentTotal = diff.currentTotal,
            diffJson = encodeDiffJson(diff)
        )
        dao.replaceSnapshotForTarget(updatedTarget, userEntities, logEntity)
        return diff
    }

    /**
     * Merges locally hydrated GeckoView thumbnail data URIs into the stored diff log
     * so "Last Report" remains complete offline even after Instagram CDN URLs expire.
     */
    suspend fun updateDiffAvatars(
        targetKey: String,
        checkedAt: Long,
        avatarsByUserId: Map<String, String>
    ): FollowDiffResult? {
        if (avatarsByUserId.isEmpty()) return null
        val target = dao.getTarget(targetKey) ?: return null
        val log = dao.getCheckLog(targetKey) ?: return null
        if (checkedAt > 0L && log.checkedAt != checkedAt) return null
        val listType = FollowListType.fromRaw(target.listType) ?: return null
        val current = decodeDiffJson(
            targetKey = targetKey,
            targetUsername = target.username,
            listType = listType,
            checkedAt = log.checkedAt,
            previousCheckedAt = log.previousCheckedAt,
            previousTotal = log.previousTotal,
            currentTotal = log.currentTotal,
            diffJson = log.diffJson
        ) ?: return null

        val applyAvatars: (List<FollowUserSnapshot>) -> List<FollowUserSnapshot> = { list ->
            list.map { user ->
                val dataUri = avatarsByUserId[user.userId]
                if (!dataUri.isNullOrBlank()) user.copy(avatarData = dataUri) else user
            }
        }
        val updated = current.copy(
            addedUsers = applyAvatars(current.addedUsers),
            removedUsers = applyAvatars(current.removedUsers),
            renamedUsers = applyAvatars(current.renamedUsers)
        )
        dao.upsertCheckLog(log.copy(diffJson = encodeDiffJson(updated)))
        return updated
    }

    companion object {
        private val RESERVED_PATH_SEGMENTS = setOf(
            "accounts", "explore", "reels", "reel", "direct", "stories", "create",
            "p", "tv", "about", "legal", "privacy", "developer", "api", "graphql",
            "challenge", "login", "signup", "two_factor", "onetap", "notifications",
            "activity", "settings", "your_activity", "nametag", "directory", "session"
        )

        private val USERNAME_REGEX = Regex("^[a-zA-Z0-9._]{1,30}$")

        fun targetKeyFor(username: String, listType: FollowListType): String {
            val clean = username.trim().lowercase().removePrefix("@")
            return "${clean}_${listType.pathSegment}"
        }

        /**
         * Normalizes user input (handles `@handle`, full Instagram profile/list URLs, or bare username).
         * Returns null if empty, reserved, or syntactically invalid.
         */
        fun sanitizeUsername(raw: String): String? {
            var cleaned = raw.trim()
            if (cleaned.isEmpty()) return null

            val lower = cleaned.lowercase()
            if (lower.contains("instagram.com/")) {
                cleaned = cleaned.substringAfter("instagram.com/")
                    .substringBefore("?")
                    .substringBefore("#")
                    .trim('/')
                    .substringBefore("/")
            }

            cleaned = cleaned.removePrefix("@").trim().lowercase()
            if (cleaned.isEmpty() || cleaned in RESERVED_PATH_SEGMENTS) return null
            if (!USERNAME_REGEX.matches(cleaned)) return null
            return cleaned
        }

        fun buildListUrl(username: String, listType: FollowListType): String {
            val clean = sanitizeUsername(username) ?: username.trim().lowercase().removePrefix("@")
            return "https://www.instagram.com/$clean/${listType.pathSegment}/"
        }

        /**
         * Extracts ([username], [FollowListType]) from URLs such as:
         * `https://www.instagram.com/{username}/following/` or `/{username}/followers`.
         *
         * Uses string splitting rather than android.net.Uri so it can be unit-tested on JVM.
         */
        fun parseFollowListUrl(url: String?): ParsedFollowRoute? {
            if (url.isNullOrBlank()) return null
            val trimmed = url.trim()
            val lower = trimmed.lowercase()
            if (lower.contains("://")) {
                val host = lower.substringAfter("://").substringBefore("/").substringBefore(":")
                if (host != "instagram.com" && host != "www.instagram.com" && host != "m.instagram.com") {
                    return null
                }
            }
            val withoutScheme = if (lower.contains("://")) lower.substringAfter("://") else lower
            val pathOnly = if (withoutScheme.contains("/")) {
                "/" + withoutScheme.substringAfter("/")
            } else {
                return null
            }
            val cleanPath = pathOnly.substringBefore("?").substringBefore("#").trim('/')
            if (cleanPath.isEmpty()) return null

            val segments = cleanPath.split('/').filter { it.isNotEmpty() }
            if (segments.size != 2) return null

            val username = sanitizeUsername(segments[0]) ?: return null
            val listType = FollowListType.fromRaw(segments[1]) ?: return null
            return ParsedFollowRoute(username = username, listType = listType)
        }

        fun deduplicateByUserId(users: List<FollowUserSnapshot>): List<FollowUserSnapshot> {
            if (users.isEmpty()) return emptyList()
            val map = LinkedHashMap<String, FollowUserSnapshot>(users.size)
            for (u in users) {
                val id = u.userId.trim()
                if (id.isEmpty()) continue
                val existing = map[id]
                if (existing == null) {
                    map[id] = u.copy(userId = id)
                } else {
                    map[id] = existing.copy(
                        username = u.username.ifBlank { existing.username },
                        fullName = u.fullName.ifBlank { existing.fullName },
                        profilePicUrl = u.profilePicUrl.ifBlank { existing.profilePicUrl },
                        isVerified = u.isVerified || existing.isVerified,
                        avatarData = u.avatarData.ifBlank { existing.avatarData }
                    )
                }
            }
            return map.values.toList()
        }

        /**
         * Computes added, removed, and renamed accounts strictly by immutable [FollowUserSnapshot.userId].
         */
        fun computeDiff(
            targetKey: String,
            targetUsername: String,
            listType: FollowListType,
            oldUsers: List<FollowUserSnapshot>,
            newUsers: List<FollowUserSnapshot>,
            checkedAt: Long = System.currentTimeMillis(),
            previousCheckedAt: Long? = null
        ): FollowDiffResult {
            val oldById = deduplicateByUserId(oldUsers).associateBy { it.userId }
            val newById = deduplicateByUserId(newUsers).associateBy { it.userId }

            val added = ArrayList<FollowUserSnapshot>()
            val renamed = ArrayList<FollowUserSnapshot>()
            for ((id, newUser) in newById) {
                val prev = oldById[id]
                if (prev == null) {
                    added.add(newUser)
                } else if (prev.username.isNotBlank() &&
                    newUser.username.isNotBlank() &&
                    !prev.username.equals(newUser.username, ignoreCase = true)
                ) {
                    renamed.add(newUser.copy(previousUsername = prev.username))
                }
            }

            val removed = ArrayList<FollowUserSnapshot>()
            for ((id, oldUser) in oldById) {
                if (!newById.containsKey(id)) {
                    removed.add(oldUser)
                }
            }

            return FollowDiffResult(
                targetKey = targetKey,
                targetUsername = targetUsername,
                listType = listType,
                checkedAt = checkedAt,
                previousCheckedAt = previousCheckedAt,
                previousTotal = oldById.size,
                currentTotal = newById.size,
                addedUsers = added,
                removedUsers = removed,
                renamedUsers = renamed,
                isInitialBaseline = false
            )
        }

        fun encodeDiffJson(diff: FollowDiffResult): String {
            return JSONObject().apply {
                put("isInitialBaseline", diff.isInitialBaseline)
                put("added", encodeUsersArray(diff.addedUsers))
                put("removed", encodeUsersArray(diff.removedUsers))
                put("renamed", encodeUsersArray(diff.renamedUsers))
            }.toString()
        }

        fun decodeDiffJson(
            targetKey: String,
            targetUsername: String,
            listType: FollowListType,
            checkedAt: Long,
            previousCheckedAt: Long?,
            previousTotal: Int,
            currentTotal: Int,
            diffJson: String
        ): FollowDiffResult? {
            return try {
                val obj = JSONObject(diffJson)
                FollowDiffResult(
                    targetKey = targetKey,
                    targetUsername = targetUsername,
                    listType = listType,
                    checkedAt = checkedAt,
                    previousCheckedAt = previousCheckedAt,
                    previousTotal = previousTotal,
                    currentTotal = currentTotal,
                    addedUsers = decodeUsersArray(obj.optJSONArray("added")),
                    removedUsers = decodeUsersArray(obj.optJSONArray("removed")),
                    renamedUsers = decodeUsersArray(obj.optJSONArray("renamed")),
                    isInitialBaseline = obj.optBoolean("isInitialBaseline", false)
                )
            } catch (_: Exception) {
                null
            }
        }

        private fun encodeUsersArray(users: List<FollowUserSnapshot>): JSONArray {
            val arr = JSONArray()
            for (u in users) {
                arr.put(JSONObject().apply {
                    put("userId", u.userId)
                    put("username", u.username)
                    put("fullName", u.fullName)
                    put("profilePicUrl", u.profilePicUrl)
                    put("isVerified", u.isVerified)
                    if (!u.previousUsername.isNullOrBlank()) {
                        put("previousUsername", u.previousUsername)
                    }
                    if (u.avatarData.isNotBlank()) {
                        put("avatarData", u.avatarData)
                    }
                })
            }
            return arr
        }

        private fun decodeUsersArray(arr: JSONArray?): List<FollowUserSnapshot> {
            if (arr == null) return emptyList()
            val list = ArrayList<FollowUserSnapshot>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("userId", "")
                if (id.isBlank()) continue
                list.add(
                    FollowUserSnapshot(
                        userId = id,
                        username = o.optString("username", ""),
                        fullName = o.optString("fullName", ""),
                        profilePicUrl = o.optString("profilePicUrl", ""),
                        isVerified = o.optBoolean("isVerified", false),
                        previousUsername = o.optString("previousUsername", "").takeIf { it.isNotBlank() },
                        avatarData = o.optString("avatarData", "")
                    )
                )
            }
            return list
        }
    }
}
