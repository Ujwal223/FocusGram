package com.ujwal.focusgram.features.followtracker

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ujwal.focusgram.core.ui.theme.FocusGreen
import com.ujwal.focusgram.core.ui.theme.InstagramBlue
import com.ujwal.focusgram.core.ui.theme.PureBlack
import com.ujwal.focusgram.core.ui.theme.PureWhite

/**
 * Floating Instagram-styled HUD bar shown over followers/following routes.
 *
 * When the active profile/list is untracked, offers a one-tap opt-in pill.
 * When tracked, guides the user to refresh, scroll to the bottom, and tap Done.
 */
@Composable
fun FollowTrackerBar(
    visible: Boolean,
    route: ParsedFollowRoute?,
    isTracked: Boolean,
    hasBaseline: Boolean,
    scanState: ActiveFollowScanState?,
    instagramTheme: String,
    onStartTracking: () -> Unit,
    onDismissForVisit: () -> Unit,
    onRefreshClick: () -> Unit,
    onDoneClick: () -> Unit,
    onOpenInsights: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSystemDark = isSystemInDarkTheme()
    val isLight = when (instagramTheme.lowercase()) {
        "light" -> true
        "dark" -> false
        else -> !isSystemDark
    }

    val chipShape = remember { RoundedCornerShape(22.dp) }
    val glassBg = if (isLight) Color(0xC8FFFFFF) else Color(0xA8181820)
    val glassBorderBrush = remember(isLight) {
        Brush.verticalGradient(
            colors = if (isLight) {
                listOf(Color(0x99FFFFFF), Color(0x24000000))
            } else {
                listOf(Color(0x66FFFFFF), Color(0x18FFFFFF))
            }
        )
    }
    val glassSheenBrush = remember(isLight) {
        Brush.verticalGradient(
            colors = if (isLight) {
                listOf(Color(0x45FFFFFF), Color(0x14FFFFFF), Color.Transparent)
            } else {
                listOf(Color(0x2BFFFFFF), Color(0x0AFFFFFF), Color.Transparent)
            }
        )
    }
    val actionBtnBg = if (isLight) Color(0x99EFEFF4) else Color(0x33FFFFFF)
    val actionBtnBorder = if (isLight) Color(0x22000000) else Color(0x3DFFFFFF)
    val primaryText = if (isLight) PureBlack else PureWhite
    val secondaryText = if (isLight) Color(0xFF636366) else Color(0xFFB0B0B8)

    AnimatedVisibility(
        visible = visible && route != null && !(scanState?.isDismissedForVisit == true),
        enter = slideInVertically { it / 2 } + fadeIn(),
        exit = slideOutVertically { it / 2 } + fadeOut(),
        modifier = modifier
    ) {
        if (route == null) return@AnimatedVisibility

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .shadow(
                    elevation = if (isLight) 12.dp else 8.dp,
                    shape = chipShape,
                    spotColor = if (isLight) Color(0x33000000) else Color(0x66000000)
                )
                .clip(chipShape)
                .border(BorderStroke(1.dp, glassBorderBrush), chipShape)
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .blur(20.dp)
                    .background(glassBg)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(glassSheenBrush)
            )

            if (!isTracked) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(InstagramBlue.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PersonAdd,
                            contentDescription = null,
                            tint = InstagramBlue,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Track ${route.listType.displayLabel}",
                            color = primaryText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "@${route.username} · Local Follow Insights",
                            color = secondaryText,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onStartTracking,
                        shape = RoundedCornerShape(18.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = InstagramBlue,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text("Track", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(
                        onClick = onDismissForVisit,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Hide tracker prompt",
                            tint = secondaryText,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            } else {
                val count = scanState?.capturedCount ?: 0
                val pages = scanState?.pagesCaptured ?: 0
                val hasReachedEnd = scanState?.hasReachedEnd == true
                val needsRefresh = scanState?.needsRefreshPrompt == true

                val statusText = when {
                    needsRefresh && pages == 0 ->
                        "Refresh page, scroll to bottom, then tap Done"
                    pages == 0 ->
                        "Tap Refresh & scroll to bottom to capture"
                    hasReachedEnd ->
                        "End reached ($count loaded) · Tap Done"
                    else ->
                        "Scroll to bottom ($count loaded) · Tap Done"
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenInsights)
                            .padding(vertical = 2.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Group,
                                contentDescription = null,
                                tint = InstagramBlue,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "@${route.username} · ${route.listType.displayLabel}" +
                                    if (!hasBaseline) " (First scan)" else "",
                                color = primaryText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = statusText,
                            color = if (hasReachedEnd) FocusGreen else secondaryText,
                            fontSize = 11.sp,
                            fontWeight = if (hasReachedEnd) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(actionBtnBg)
                                .border(0.75.dp, actionBtnBorder, CircleShape)
                                .clickable(onClick = onRefreshClick),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh list",
                                tint = primaryText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Button(
                            onClick = onDoneClick,
                            shape = RoundedCornerShape(18.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (hasReachedEnd) FocusGreen else InstagramBlue,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Text("Done", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
