package com.ujwal.focusgram.features.session

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ujwal.focusgram.core.ui.components.CupertinoWheelPicker
import com.ujwal.focusgram.core.ui.theme.PureBlack
import com.ujwal.focusgram.core.ui.theme.PureWhite
import com.ujwal.focusgram.core.utils.TimeFormatters

/**
 * Shared limits and capacity math for independent Reels sessions.
 *
 * Reels limits are strictly bounded by the remaining main app session time,
 * assuming [SECONDS_PER_REEL] seconds per reel when estimating count-based limits.
 */
object ReelsSessionLimits {
    const val SECONDS_PER_REEL = 40
    const val TIME_EXTENSION_MINUTES = 5
    const val COUNT_EXTENSION_REELS = 8
    const val MAX_EXTENSIONS = 1

    fun maxTimeMinutes(appRemainingSeconds: Int): Int {
        return (appRemainingSeconds / 60).coerceAtLeast(0)
    }

    fun maxReelsCount(appRemainingSeconds: Int): Int {
        return (appRemainingSeconds / SECONDS_PER_REEL).coerceAtLeast(0)
    }

    fun timeExtensionSeconds(appRemainingSeconds: Int): Int {
        return minOf(TIME_EXTENSION_MINUTES * 60, appRemainingSeconds).coerceAtLeast(0)
    }

    fun countExtensionReels(appRemainingSeconds: Int): Int {
        return minOf(COUNT_EXTENSION_REELS, maxReelsCount(appRemainingSeconds)).coerceAtLeast(0)
    }
}

/**
 * Modal popup shown before entering Reels to choose either a time-based or reel-count limit.
 */
@Composable
fun ReelsSessionPicker(
    appRemainingSeconds: Int,
    onStartTimeSession: (minutes: Int) -> Unit,
    onStartCountSession: (reelsCount: Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = true) {
        onDismiss()
    }

    val isDark = isSystemInDarkTheme()
    val maxMinutes = ReelsSessionLimits.maxTimeMinutes(appRemainingSeconds)
    val maxReels = ReelsSessionLimits.maxReelsCount(appRemainingSeconds)

    var selectedMode by remember {
        mutableStateOf(if (maxMinutes >= 1) "time" else "count")
    }
    val isTimeMode = selectedMode == "time"

    val timeOptions = remember(maxMinutes) {
        if (maxMinutes >= 1) (1..maxMinutes).toList() else emptyList()
    }
    val countOptions = remember(maxReels) {
        if (maxReels >= 1) (1..maxReels).toList() else emptyList()
    }

    val activeOptions = if (isTimeMode) timeOptions else countOptions
    var selectedTimeIndex by remember(maxMinutes) {
        mutableIntStateOf((minOf(5, maxMinutes) - 1).coerceAtLeast(0))
    }
    var selectedCountIndex by remember(maxReels) {
        mutableIntStateOf((minOf(8, maxReels) - 1).coerceAtLeast(0))
    }

    val selectedIndex = if (isTimeMode) {
        selectedTimeIndex.coerceIn(0, (timeOptions.size - 1).coerceAtLeast(0))
    } else {
        selectedCountIndex.coerceIn(0, (countOptions.size - 1).coerceAtLeast(0))
    }
    val selectedValue = activeOptions.getOrNull(selectedIndex) ?: 0

    val cardBg = if (isDark) Color(0xFF141418) else PureWhite
    val cardBorder = if (isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
    val pillBg = if (isDark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7)
    val primaryText = if (isDark) Color.White else Color(0xFF111115)
    val secondaryText = if (isDark) Color(0xFF8E8E93) else Color(0xFF6C6C70)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(cardBg)
                .border(1.dp, cardBorder, RoundedCornerShape(26.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(pillBg)
                        .border(0.5.dp, cardBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayCircle,
                        contentDescription = null,
                        tint = primaryText,
                        modifier = Modifier.size(22.dp)
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(pillBg)
                        .border(0.5.dp, cardBorder, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = primaryText,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Reels Session",
                color = primaryText,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "How long will you watch reels this session?",
                color = secondaryText,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(pillBg)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ModeToggleChip(
                    label = "Time",
                    selected = isTimeMode,
                    isDark = isDark,
                    onClick = { selectedMode = "time" },
                    modifier = Modifier.weight(1f)
                )
                ModeToggleChip(
                    label = "Reels Count",
                    selected = !isTimeMode,
                    isDark = isDark,
                    onClick = { selectedMode = "count" },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (activeOptions.isNotEmpty()) {
                key(selectedMode, activeOptions.size) {
                    CupertinoWheelPicker(
                        items = activeOptions,
                        selectedIndex = selectedIndex,
                        onItemSelected = { idx ->
                            if (isTimeMode) selectedTimeIndex = idx
                            else selectedCountIndex = idx
                        },
                        label = if (isTimeMode) "min" else if (selectedValue == 1) "reel" else "reels",
                        itemHeight = 44.dp,
                        visibleItemsCount = 3,
                        showGradientShadows = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                val detailText = if (isTimeMode) {
                    "Max ${maxMinutes}m · ${TimeFormatters.formatSeconds(appRemainingSeconds)} left in app session"
                } else {
                    "Max $maxReels ${if (maxReels == 1) "reel" else "reels"}"
                }

                Text(
                    text = detailText,
                    color = secondaryText,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        if (isTimeMode) {
                            onStartTimeSession(selectedValue)
                        } else {
                            onStartCountSession(selectedValue)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(25.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isDark) Color.White else PureBlack,
                        contentColor = if (isDark) Color.Black else PureWhite
                    )
                ) {
                    val buttonText = if (isTimeMode) {
                        "Start $selectedValue-Minute Reels"
                    } else {
                        "Watch $selectedValue ${if (selectedValue == 1) "Reel" else "Reels"}"
                    }
                    Text(
                        text = buttonText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = if (isTimeMode && maxReels > 0) {
                        "Less than 1 minute left in your app session. Switch to Reels Count to watch up to $maxReels ${if (maxReels == 1) "reel" else "reels"}."
                    } else {
                        "Not enough time left in your current app session (${TimeFormatters.formatSeconds(appRemainingSeconds)} remaining)."
                    },
                    color = secondaryText,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isDark) Color.White else PureBlack,
                        contentColor = if (isDark) Color.Black else PureWhite
                    )
                ) {
                    Text(
                        text = "Close",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeToggleChip(
    label: String,
    selected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = when {
        selected && isDark -> Color(0xFF2C2C2E)
        selected && !isDark -> PureWhite
        else -> Color.Transparent
    }
    val textColor = when {
        selected && isDark -> Color.White
        selected && !isDark -> PureBlack
        else -> Color(0xFF8E8E93)
    }

    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}
