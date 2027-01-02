package com.ujwal.focusgram.features.session

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ujwal.focusgram.BuildConfig
import com.ujwal.focusgram.core.ui.theme.PureBlack
import com.ujwal.focusgram.core.ui.theme.PureWhite
import com.ujwal.focusgram.core.utils.TimeFormatters

/**
 * Popup shown when the user tries to open Reels after their independent Reels session has ended.
 *
 * Offers a single rewarded-ad extension matching the chosen mode:
 * +5 minutes for time-based sessions or +8 reels for count-based sessions, capped by
 * the remaining main app session duration.
 */
@Composable
fun ReelsSessionExhaustedDialog(
    mode: String,
    limitMinutes: Int,
    limitCount: Int,
    extensionsRemaining: Int,
    appRemainingSeconds: Int,
    adRewardsEnabled: Boolean,
    onDismiss: () -> Unit,
    onWatchAdToExtend: () -> Unit,
    modifier: Modifier = Modifier,
    onDebugBypass: (() -> Unit)? = null
) {
    BackHandler(enabled = true) {
        onDismiss()
    }

    val isDark = isSystemInDarkTheme()
    val isTimeMode = mode == "time"
    val grantSeconds = ReelsSessionLimits.timeExtensionSeconds(appRemainingSeconds)
    val grantReels = ReelsSessionLimits.countExtensionReels(appRemainingSeconds)
    val canGrantExtension = if (isTimeMode) grantSeconds > 0 else grantReels > 0

    val cardBg = if (isDark) Color(0xFF141418) else PureWhite
    val cardBorder = if (isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
    val innerCardBg = if (isDark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7)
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
                .padding(horizontal = 20.dp, vertical = 22.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(innerCardBg)
                    .border(0.5.dp, cardBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.HourglassTop,
                    contentDescription = null,
                    tint = primaryText,
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Reels Are Over",
                color = primaryText,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Reels are over for this session.\nStay focused on the rest of your app session.",
                color = secondaryText,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp
            )

            Spacer(modifier = Modifier.height(18.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(innerCardBg)
                    .border(0.5.dp, cardBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isTimeMode) "Reels Time Limit" else "Reels Limit",
                            color = secondaryText,
                            fontSize = 13.sp
                        )
                        Text(
                            text = if (isTimeMode) {
                                "${TimeFormatters.formatMinutes(limitMinutes)} completed"
                            } else {
                                "$limitCount ${if (limitCount == 1) "reel" else "reels"} watched"
                            },
                            color = primaryText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (adRewardsEnabled) {
                        HorizontalDivider(
                            color = cardBorder,
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Extension Available",
                                color = secondaryText,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "$extensionsRemaining / ${ReelsSessionLimits.MAX_EXTENSIONS} remaining",
                                color = if (extensionsRemaining > 0) primaryText else Color(0xFFFF453A),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(25.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDark) Color.White else PureBlack,
                    contentColor = if (isDark) Color.Black else PureWhite
                )
            ) {
                Text(
                    text = "Back to Home",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (adRewardsEnabled && extensionsRemaining > 0 && canGrantExtension) {
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onWatchAdToExtend,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(25.dp),
                    border = BorderStroke(1.dp, cardBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = innerCardBg,
                        contentColor = primaryText
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = primaryText,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        val extendLabel = if (isTimeMode) {
                            if (grantSeconds >= 60) "Watch Ad to Extend (+${grantSeconds / 60} min)"
                            else "Watch Ad to Extend (+${grantSeconds}s)"
                        } else {
                            "Watch Ad to Extend (+$grantReels reels)"
                        }
                        Text(
                            text = extendLabel,
                            color = primaryText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else if (adRewardsEnabled && extensionsRemaining > 0 && !canGrantExtension) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Not enough app session time left to extend Reels.",
                    color = secondaryText,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }

            if (BuildConfig.DEBUG && onDebugBypass != null) {
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = onDebugBypass) {
                    Text(
                        text = "Skip Reels Limit (Debug)",
                        color = Color(0xFFFF9800),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
