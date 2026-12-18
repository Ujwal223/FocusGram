package com.ujwal.focusgram.pages.follow_insights

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ujwal.focusgram.core.database.TrackedFollowTargetEntity
import com.ujwal.focusgram.core.datastore.SettingsRepository
import com.ujwal.focusgram.core.model.FocusSettings
import com.ujwal.focusgram.features.followtracker.FollowDiffResult
import com.ujwal.focusgram.features.followtracker.FollowListType
import com.ujwal.focusgram.features.followtracker.FollowTrackerRepository
import com.ujwal.focusgram.core.ui.components.FocusGramTopBar
import com.ujwal.focusgram.core.ui.components.IOSBg
import com.ujwal.focusgram.core.ui.components.IOSBlue
import com.ujwal.focusgram.core.ui.components.IOSGroupedCard
import com.ujwal.focusgram.core.ui.components.IOSSectionTitle
import com.ujwal.focusgram.core.ui.components.IOSSettingsRow
import com.ujwal.focusgram.core.ui.components.IOSTextPrimary
import com.ujwal.focusgram.core.ui.components.IOSTextSecondary
import com.ujwal.focusgram.core.ui.theme.AlertRed
import com.ujwal.focusgram.core.ui.theme.DarkBorder
import com.ujwal.focusgram.core.ui.theme.DarkCardElevated
import com.ujwal.focusgram.core.ui.theme.FocusGreen
import com.ujwal.focusgram.core.ui.theme.InstagramBlue
import com.ujwal.focusgram.core.ui.theme.LightBorder
import com.ujwal.focusgram.core.ui.theme.PureBlack
import com.ujwal.focusgram.core.ui.theme.PureWhite
import com.ujwal.focusgram.core.ui.theme.TextMuted
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Settings & dashboard screen for Follow Insights (Follower & Following Tracker).
 *
 * Lets the user toggle the optional feature, add any Instagram username (including their own)
 * to auto-open its followers/following page, review previous reports, or remove tracked lists.
 */
@Composable
fun FollowInsightsScreen(
    settings: FocusSettings,
    settingsRepository: SettingsRepository,
    repository: FollowTrackerRepository,
    onBack: () -> Unit,
    onOpenFollowList: (username: String, listType: FollowListType) -> Unit,
    onOpenReport: (FollowDiffResult) -> Unit,
    onOpenReports: (List<FollowDiffResult>) -> Unit = {},
    onWatchAdWithReward: ((suspend () -> Unit) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val isDark = isSystemInDarkTheme()

    val targets by repository.observeTargets().collectAsState(initial = emptyList())
    val targetGroups = remember(targets) {
        targets.groupBy { it.username.trim().lowercase().removePrefix("@") }
            .map { (username, groupTargets) ->
                username to groupTargets.sortedBy { target ->
                    FollowListType.fromRaw(target.listType)?.ordinal ?: 0
                }
            }
    }
    var usernameInput by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(FollowListType.FOLLOWERS) }
    var inputError by remember { mutableStateOf<String?>(null) }

    var pendingDeleteTargets by remember { mutableStateOf<List<TrackedFollowTargetEntity>?>(null) }

    val submitAdd: () -> Unit = {
        val clean = FollowTrackerRepository.sanitizeUsername(usernameInput)
        if (clean == null) {
            inputError = "Enter a valid Instagram username (without @)"
        } else {
            inputError = null
            keyboardController?.hide()
            val addAction: suspend () -> Unit = {
                if (!settings.followTrackerEnabled) {
                    settingsRepository.setFollowTrackerEnabled(true)
                }
                repository.ensureTracked(clean, selectedType)
                usernameInput = ""
                onOpenFollowList(clean, selectedType)
            }

            if (targets.isEmpty() && onWatchAdWithReward != null) {
                onWatchAdWithReward(addAction)
            } else {
                scope.launch { addAction() }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IOSBg)
            .padding(WindowInsets.statusBars.asPaddingValues())
    ) {
        FocusGramTopBar(
            title = "Follow Insights",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            item {
                IOSSectionTitle(title = "FOLLOWER & FOLLOWING TRACKER")
                IOSGroupedCard {
                    IOSSettingsRow(
                        title = "Show List Tracker Chip",
                        subtitle = "Display floating tracker controls on followers & following pages",
                        icon = Icons.Default.Group,
                        iconBgColor = IOSBlue,
                        checked = settings.followTrackerEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && onWatchAdWithReward != null) {
                                onWatchAdWithReward {
                                    settingsRepository.setFollowTrackerEnabled(true)
                                }
                            } else {
                                scope.launch { settingsRepository.setFollowTrackerEnabled(enabled) }
                            }
                        },
                        showDivider = false
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(14.dp))
                IOSGroupedCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = InstagramBlue,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                text = "How Follow Insights Works",
                                color = IOSTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "• Enter an Instagram username (Without @) below to track followers or following (Including your own.).",
                                color = IOSTextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                            Text(
                                text = "• Does not work if you are blocked by the user, if their profile is private and you don't follow them, or if you cannot view their list.",
                                color = IOSTextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                            Text(
                                text = "• 100% on-device & username changes won't cause false alerts.",
                                color = IOSTextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }

            item {
                IOSSectionTitle(title = "ADD ACCOUNT TO TRACK")
                IOSGroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        OutlinedTextField(
                            value = usernameInput,
                            onValueChange = {
                                usernameInput = it
                                if (inputError != null) inputError = null
                            },
                            label = { Text("Instagram username (without @)") },
                            placeholder = { Text("e.g. your_username") },
                            leadingIcon = {
                                Icon(Icons.Default.PersonAdd, contentDescription = null, tint = InstagramBlue)
                            },
                            singleLine = true,
                            isError = inputError != null,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submitAdd() }),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = if (isDark) DarkCardElevated else Color(0xFFF2F2F7),
                                unfocusedContainerColor = if (isDark) DarkCardElevated else Color(0xFFF2F2F7),
                                focusedBorderColor = InstagramBlue,
                                unfocusedBorderColor = if (isDark) DarkBorder else LightBorder,
                                focusedTextColor = IOSTextPrimary,
                                unfocusedTextColor = IOSTextPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (inputError != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = inputError!!,
                                color = AlertRed,
                                fontSize = 12.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isDark) DarkCardElevated else Color(0xFFEFEFF4))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FollowListType.entries.forEach { option ->
                                val selected = selectedType == option
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (selected) {
                                                if (isDark) Color(0xFF3A3A3C) else PureWhite
                                            } else Color.Transparent
                                        )
                                        .clickable { selectedType = option }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = option.displayLabel,
                                        color = if (selected) IOSTextPrimary else IOSTextSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Button(
                            onClick = submitAdd,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = InstagramBlue,
                                contentColor = Color.White
                            )
                        ) {
                            Text(
                                text = "Open ${selectedType.displayLabel} List & Scan",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }

            item {
                IOSSectionTitle(title = "TRACKED LISTS (${targetGroups.size})")
            }

            if (targets.isEmpty()) {
                item {
                    IOSGroupedCard {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No accounts tracked yet. Add a username above or tap \"Track\" directly on any followers or following page.",
                                color = IOSTextSecondary,
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            } else {
                items(targetGroups, key = { it.first }) { (username, groupTargets) ->
                    val target = groupTargets.first()
                    Spacer(modifier = Modifier.height(8.dp))
                    IOSGroupedCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "@${target.username}",
                                            color = IOSTextPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            groupTargets.forEach { groupedTarget ->
                                                val groupedType = FollowListType.fromRaw(groupedTarget.listType)
                                                if (groupedType != null) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(InstagramBlue.copy(alpha = 0.14f))
                                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                                    ) {
                                                        Text(
                                                            text = groupedType.displayLabel,
                                                            color = InstagramBlue,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    if (target.lastCheckedAt > 0L) {
                                        val dateText = SimpleDateFormat("MMM d, h:mm a", Locale.US)
                                            .format(Date(target.lastCheckedAt))
                                        Text(
                                            text = "${target.lastTotalCount} saved · Last scan $dateText",
                                            color = IOSTextSecondary,
                                            fontSize = 12.sp
                                        )
                                        if (target.lastAddedCount > 0 || target.lastRemovedCount > 0) {
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                if (target.lastAddedCount > 0) {
                                                    Text(
                                                        text = "+${target.lastAddedCount} new",
                                                        color = FocusGreen,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                }
                                                if (target.lastRemovedCount > 0) {
                                                    Text(
                                                        text = "-${target.lastRemovedCount} removed",
                                                        color = AlertRed,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        Text(
                                            text = "No baseline scanned yet — tap Check Now",
                                            color = TextMuted,
                                            fontSize = 12.sp
                                        )
                                    }
                                }

                                IconButton(onClick = { pendingDeleteTargets = groupTargets }) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Remove tracked target",
                                        tint = AlertRed,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                groupTargets.forEach { groupedTarget ->
                                    val groupedType = FollowListType.fromRaw(groupedTarget.listType)
                                    if (groupedType != null) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Button(
                                                onClick = { onOpenFollowList(groupedTarget.username, groupedType) },
                                                modifier = Modifier.fillMaxWidth().height(38.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = InstagramBlue,
                                                    contentColor = Color.White
                                                )
                                            ) {
                                                Text("Check ${groupedType.displayLabel}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }

                            if (groupTargets.any { it.lastCheckedAt > 0L }) {
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            val reports = groupTargets
                                                .filter { it.lastCheckedAt > 0L }
                                                .mapNotNull { repository.getSavedReport(it.targetKey) }
                                            if (reports.size == 1) {
                                                onOpenReport(reports.single())
                                            } else if (reports.size > 1) {
                                                onOpenReports(reports)
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().height(38.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Text(
                                        text = if (groupTargets.count { it.lastCheckedAt > 0L } > 1) "See Following & Followers Reports" else "See Report",
                                        color = IOSTextPrimary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteTargets?.let { targetsToDelete ->
        val firstTarget = targetsToDelete.first()
        AlertDialog(
            onDismissRequest = { pendingDeleteTargets = null },
            containerColor = if (isDark) Color(0xFF1C1C1E) else PureWhite,
            title = {
                Text(
                    text = "Stop Tracking @${firstTarget.username}?",
                    color = if (isDark) PureWhite else PureBlack,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "This removes all saved Follower/Following snapshots and diff history for @${firstTarget.username} from this device.",
                    color = IOSTextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val toDelete = targetsToDelete.map { it.targetKey }
                        pendingDeleteTargets = null
                        scope.launch {
                            toDelete.forEach { repository.removeTarget(it) }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed, contentColor = Color.White)
                ) {
                    Text("Remove", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTargets = null }) {
                    Text("Cancel", color = IOSTextSecondary)
                }
            }
        )
    }
}
