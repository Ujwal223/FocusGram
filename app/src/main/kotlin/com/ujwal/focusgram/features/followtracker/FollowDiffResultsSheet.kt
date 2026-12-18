package com.ujwal.focusgram.features.followtracker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ujwal.focusgram.core.ui.theme.AlertRed
import com.ujwal.focusgram.core.ui.theme.DarkBorder
import com.ujwal.focusgram.core.ui.theme.DarkCard
import com.ujwal.focusgram.core.ui.theme.DarkCardElevated
import com.ujwal.focusgram.core.ui.theme.FocusGreen
import com.ujwal.focusgram.core.ui.theme.InstagramBlue
import com.ujwal.focusgram.core.ui.theme.LightBorder
import com.ujwal.focusgram.core.ui.theme.PureBlack
import com.ujwal.focusgram.core.ui.theme.PureWhite
import com.ujwal.focusgram.core.ui.theme.TextMuted
import com.ujwal.focusgram.core.ui.theme.TextPrimary
import com.ujwal.focusgram.core.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Instagram-styled modal sheet displaying added, removed, and renamed accounts
 * after comparing a freshly captured list with the previous local snapshot.
 */
@Composable
fun FollowDiffResultsSheet(
    result: FollowDiffResult,
    onDismiss: () -> Unit,
    onOpenUserProfile: (String) -> Unit
) {
    FollowDiffResultsSheet(
        results = listOf(result),
        onDismiss = onDismiss,
        onOpenUserProfile = onOpenUserProfile
    )
}

@Composable
fun FollowDiffResultsSheet(
    results: List<FollowDiffResult>,
    onDismiss: () -> Unit,
    onOpenUserProfile: (String) -> Unit
) {
    val orderedResults = remember(results) {
        results.sortedBy { if (it.listType == FollowListType.FOLLOWING) 0 else 1 }
    }
    if (orderedResults.isEmpty()) return
    val selectionKey = orderedResults.joinToString("|") { "${it.targetKey}:${it.checkedAt}" }
    var selectedReportIndex by remember(selectionKey) { mutableIntStateOf(0) }
    val result = orderedResults.getOrNull(selectedReportIndex.coerceIn(0, orderedResults.lastIndex))
        ?: return

    val isDark = isSystemInDarkTheme()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetBg = if (isDark) Color(0xFF121214) else PureWhite
    val primaryText = if (isDark) TextPrimary else PureBlack
    val secondaryText = if (isDark) TextSecondary else Color(0xFF6C6C70)

    val hasRenamed = result.renamedUsers.isNotEmpty()
    var selectedTab by remember(result.targetKey, result.checkedAt) {
        mutableIntStateOf(
            when {
                result.removedUsers.isNotEmpty() -> 0
                result.addedUsers.isNotEmpty() -> 1
                else -> 0
            }
        )
    }
    var searchQuery by remember(result.targetKey, result.checkedAt) { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        contentColor = primaryText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "@${result.targetUsername} · ${result.listType.displayLabel}",
                        color = primaryText,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val subtitle = if (result.isInitialBaseline) {
                        "Initial baseline saved"
                    } else if (result.previousCheckedAt != null) {
                        "Compared with ${formatDiffRelativeTime(result.previousCheckedAt)}"
                    } else {
                        "Comparison complete"
                    }
                    Text(
                        text = subtitle,
                        color = secondaryText,
                        fontSize = 12.sp
                    )
                }
            }

            if (orderedResults.size > 1) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isDark) DarkCard else Color(0xFFF2F2F7))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    orderedResults.forEachIndexed { index, report ->
                        val selected = selectedReportIndex == index
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (selected) {
                                        if (isDark) DarkCardElevated else PureWhite
                                    } else Color.Transparent
                                )
                                .clickable { selectedReportIndex = index }
                                .padding(horizontal = 8.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${report.listType.displayLabel} · ${report.currentTotal}",
                                color = if (selected) primaryText else secondaryText,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Summary metrics strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryStatChip(
                    label = "Total",
                    value = "${result.currentTotal}",
                    accentColor = InstagramBlue,
                    modifier = Modifier.weight(1f)
                )
                if (!result.isInitialBaseline) {
                    SummaryStatChip(
                        label = "New",
                        value = "+${result.addedUsers.size}",
                        accentColor = FocusGreen,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryStatChip(
                        label = "Removed",
                        value = "-${result.removedUsers.size}",
                        accentColor = AlertRed,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (result.isInitialBaseline) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isDark) DarkCard else Color(0xFFF5F5F7))
                        .border(
                            1.dp,
                            if (isDark) DarkBorder else LightBorder,
                            RoundedCornerShape(14.dp)
                        )
                        .padding(16.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = FocusGreen,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Baseline Saved (${result.currentTotal} accounts)",
                            color = primaryText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Revisit @${result.targetUsername}'s ${result.listType.displayLabel.lowercase()} list anytime, scroll to the bottom, and tap Done to see who was added or removed.",
                            color = secondaryText,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = InstagramBlue,
                        contentColor = Color.White
                    )
                ) {
                    Text("Done", fontWeight = FontWeight.SemiBold)
                }
            } else {
                // Instagram-style underline tabs: Removed | New | (Renamed)
                val tabs = buildList {
                    add("Removed (${result.removedUsers.size})" to AlertRed)
                    add("New (${result.addedUsers.size})" to FocusGreen)
                    if (hasRenamed) {
                        add("Renamed (${result.renamedUsers.size})" to InstagramBlue)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    tabs.forEachIndexed { index, (label, accent) ->
                        val isSelected = selectedTab == index
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedTab = index }
                                .padding(top = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = label,
                                color = if (isSelected) primaryText else secondaryText,
                                fontSize = 14.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .background(if (isSelected) accent else Color.Transparent)
                            )
                        }
                    }
                }
                HorizontalDivider(color = if (isDark) DarkBorder else LightBorder, thickness = 0.5.dp)

                val activeList = when (selectedTab) {
                    0 -> result.removedUsers
                    1 -> result.addedUsers
                    else -> result.renamedUsers
                }
                val badgeLabel = when (selectedTab) {
                    0 -> if (result.listType == FollowListType.FOLLOWERS) "Unfollowed" else "Removed"
                    1 -> "New"
                    else -> "Renamed"
                }
                val badgeColor = when (selectedTab) {
                    0 -> AlertRed
                    1 -> FocusGreen
                    else -> InstagramBlue
                }

                if (activeList.size > 8) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search username or name...", color = TextMuted, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear", tint = TextMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = if (isDark) DarkCardElevated else Color(0xFFF2F2F7),
                            unfocusedContainerColor = if (isDark) DarkCardElevated else Color(0xFFF2F2F7),
                            focusedBorderColor = InstagramBlue,
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = primaryText,
                            unfocusedTextColor = primaryText
                        )
                    )
                }

                val filteredUsers = remember(activeList, searchQuery) {
                    if (searchQuery.isBlank()) activeList
                    else {
                        val q = searchQuery.trim().lowercase()
                        activeList.filter {
                            it.username.lowercase().contains(q) ||
                                it.fullName.lowercase().contains(q) ||
                                (it.previousUsername?.lowercase()?.contains(q) == true)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (filteredUsers.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val emptyText = when {
                            searchQuery.isNotBlank() -> "No matching accounts"
                            result.addedUsers.isEmpty() && result.removedUsers.isEmpty() ->
                                "No changes since the last check"
                            selectedTab == 0 -> "No accounts removed"
                            selectedTab == 1 -> "No new accounts added"
                            else -> "No renamed accounts"
                        }
                        Text(
                            text = emptyText,
                            color = secondaryText,
                            fontSize = 14.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                    ) {
                        items(filteredUsers, key = { "${selectedTab}_${it.userId}" }) { user ->
                            InstagramDiffUserRow(
                                user = user,
                                badgeLabel = badgeLabel,
                                badgeColor = badgeColor,
                                isDark = isDark,
                                onClick = {
                                    if (user.username.isNotBlank()) {
                                        onOpenUserProfile(user.username)
                                    }
                                }
                            )
                            HorizontalDivider(
                                color = (if (isDark) DarkBorder else LightBorder).copy(alpha = 0.55f),
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(start = 62.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStatChip(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (isDark) DarkCard else Color(0xFFF2F2F7))
            .border(0.5.dp, if (isDark) DarkBorder else LightBorder, RoundedCornerShape(12.dp))
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            color = accentColor,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            color = if (isDark) TextSecondary else Color(0xFF6C6C70),
            fontSize = 11.sp
        )
    }
}

@Composable
private fun InstagramDiffUserRow(
    user: FollowUserSnapshot,
    badgeLabel: String,
    badgeColor: Color,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val primaryText = if (isDark) TextPrimary else PureBlack
    val secondaryText = if (isDark) TextSecondary else Color(0xFF6C6C70)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FollowAvatarImage(
            avatarData = user.avatarData,
            username = user.username,
            fullName = user.fullName,
            size = 46.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = user.username.ifBlank { user.userId },
                    color = primaryText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (user.isVerified) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = "Verified",
                        tint = InstagramBlue,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            if (user.fullName.isNotBlank()) {
                Text(
                    text = user.fullName,
                    color = secondaryText,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!user.previousUsername.isNullOrBlank()) {
                Text(
                    text = "Previously @${user.previousUsername}",
                    color = InstagramBlue,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(badgeColor.copy(alpha = 0.14f))
                .padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Text(
                text = badgeLabel,
                color = badgeColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = secondaryText.copy(alpha = 0.7f),
            modifier = Modifier.size(18.dp)
        )
    }
}

private fun formatDiffRelativeTime(timestamp: Long): String {
    val diff = (System.currentTimeMillis() - timestamp).coerceAtLeast(0L)
    val minutes = diff / 60_000L
    val hours = minutes / 60L
    val days = hours / 24L
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        hours < 24 -> "${hours}h ago"
        days < 7 -> "${days}d ago"
        else -> SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(timestamp))
    }
}
