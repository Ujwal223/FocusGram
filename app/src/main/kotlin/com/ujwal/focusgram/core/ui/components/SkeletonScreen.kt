package com.ujwal.focusgram.core.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ujwal.focusgram.core.ui.theme.DarkCard
import com.ujwal.focusgram.core.ui.theme.DarkCardElevated
import com.ujwal.focusgram.core.ui.theme.PureBlack
import com.ujwal.focusgram.core.ui.theme.PureWhite

enum class SkeletonType {
    FEED, REELS, EXPLORE, MESSAGES, PROFILE, GENERIC
}

fun getSkeletonTypeFromUrl(url: String): SkeletonType {
    val lower = url.lowercase()
    return when {
        lower.contains("/reels") || lower.contains("/reel") -> SkeletonType.REELS
        lower.contains("/explore") -> SkeletonType.EXPLORE
        lower.contains("/direct") || lower.contains("/messages") || lower.contains("/inbox") -> SkeletonType.MESSAGES
        lower.contains("/accounts") -> SkeletonType.GENERIC
        else -> SkeletonType.FEED
    }
}

private fun Modifier.shimmerBackground(
    translateState: State<Float>,
    baseColor: Color,
    highlightColor: Color
): Modifier = drawBehind {
    val shift = translateState.value
    val brush = Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, baseColor),
        start = Offset(shift - 500f, shift - 500f),
        end = Offset(shift, shift)
    )
    drawRect(brush = brush)
}

/**
 * Placeholder shimmer layout rendered while the web session loads the initial document.
 *
 * Reads the animation state solely inside [drawBehind] so frames advance on the GPU
 * without triggering per-frame Compose recompositions.
 */
@Composable
fun SkeletonScreen(
    modifier: Modifier = Modifier,
    type: SkeletonType = SkeletonType.FEED
) {
    val isDark = isSystemInDarkTheme()
    val baseColor = if (isDark) DarkCard else Color(0xFFE5E5EA)
    val highlightColor = if (isDark) DarkCardElevated else Color(0xFFF2F2F7)
    val transition = rememberInfiniteTransition(label = "shimmerTransition")
    val translateAnim = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerTranslate"
    )
    val shimmerMod = remember(translateAnim, baseColor, highlightColor) {
        Modifier.shimmerBackground(translateAnim, baseColor, highlightColor)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (isDark) PureBlack else PureWhite)
            .padding(top = 16.dp)
    ) {
        when (type) {
            SkeletonType.FEED -> FeedSkeleton(shimmerMod)
            SkeletonType.REELS -> ReelsSkeleton(shimmerMod)
            SkeletonType.EXPLORE -> ExploreSkeleton(shimmerMod)
            SkeletonType.MESSAGES -> MessagesSkeleton(shimmerMod)
            SkeletonType.PROFILE -> ProfileSkeleton(shimmerMod)
            SkeletonType.GENERIC -> FeedSkeleton(shimmerMod)
        }
    }
}

@Composable
private fun FeedSkeleton(shimmerModifier: Modifier) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            repeat(5) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(end = 16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .then(shimmerModifier)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .then(shimmerModifier)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        PostSkeleton(shimmerModifier)
    }
}

@Composable
private fun PostSkeleton(shimmerModifier: Modifier) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .then(shimmerModifier)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .width(100.dp)
                    .height(12.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .then(shimmerModifier)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .then(shimmerModifier)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .padding(end = 16.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .then(shimmerModifier)
                )
            }
        }
    }
}

@Composable
private fun ReelsSkeleton(shimmerModifier: Modifier) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .width(160.dp)
                    .height(260.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .then(shimmerModifier)
            )
            Spacer(modifier = Modifier.height(20.dp))
            Box(
                modifier = Modifier
                    .width(140.dp)
                    .height(14.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .then(shimmerModifier)
            )
        }
    }
}

@Composable
private fun ExploreSkeleton(shimmerModifier: Modifier) {
    Column(modifier = Modifier.fillMaxSize()) {
        repeat(3) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp)
            ) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(130.dp)
                            .padding(horizontal = 1.dp)
                            .then(shimmerModifier)
                    )
                }
            }
        }
    }
}

@Composable
private fun MessagesSkeleton(shimmerModifier: Modifier) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        repeat(6) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .then(shimmerModifier)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .width(120.dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .then(shimmerModifier)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .width(180.dp)
                            .height(10.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .then(shimmerModifier)
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileSkeleton(shimmerModifier: Modifier) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(86.dp)
                .clip(CircleShape)
                .then(shimmerModifier)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .width(140.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(4.dp))
                .then(shimmerModifier)
        )
        Spacer(modifier = Modifier.height(24.dp))
        ExploreSkeleton(shimmerModifier)
    }
}
