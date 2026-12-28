package com.ujwal.focusgram.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val IOSBg: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFF000000) else Color(0xFFF2F2F7)

val IOSGroupBg: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)

val IOSDivider: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)

val IOSTextPrimary: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFFFFFFFF) else Color(0xFF000000)

private object DynamicIconCache {
    private val cache = android.util.LruCache<String, androidx.compose.ui.graphics.ImageBitmap>(32)

    fun get(url: String): androidx.compose.ui.graphics.ImageBitmap? = cache.get(url)

    fun put(url: String, bitmap: androidx.compose.ui.graphics.ImageBitmap) {
        cache.put(url, bitmap)
    }
}

/**
 * Loads project and brand icons from remote URLs to keep base APK install size low.
 */
@Composable
fun DynamicNetworkIcon(
    imageUrl: String,
    fallbackIcon: ImageVector,
    iconBgColor: Color,
    modifier: Modifier = Modifier,
    tint: Color = Color.White
) {
    var bitmap by remember(imageUrl) {
        mutableStateOf(if (imageUrl.isNotBlank()) DynamicIconCache.get(imageUrl) else null)
    }

    LaunchedEffect(imageUrl) {
        if (bitmap == null && imageUrl.isNotBlank()) {
            val loaded = withContext(Dispatchers.IO) {
                var conn: java.net.HttpURLConnection? = null
                try {
                    conn = (java.net.URL(imageUrl).openConnection() as java.net.HttpURLConnection).apply {
                        connectTimeout = 5000
                        readTimeout = 5000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "FocusGram/1.0")
                    }
                    if (conn.responseCode == java.net.HttpURLConnection.HTTP_OK) {
                        conn.inputStream.use { stream ->
                            val bytes = stream.readBytes()
                            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                            var sample = 1
                            while (bounds.outWidth / sample > 128 || bounds.outHeight / sample > 128) {
                                sample *= 2
                            }
                            val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
                        }
                    } else {
                        null
                    }
                } catch (_: Exception) {
                    null
                } finally {
                    conn?.disconnect()
                }
            }
            if (loaded != null) {
                DynamicIconCache.put(imageUrl, loaded)
                bitmap = loaded
            }
        }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = null,
            modifier = modifier
                .size(30.dp)
                .clip(RoundedCornerShape(7.dp)),
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = modifier
                .size(30.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(iconBgColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = fallbackIcon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
val IOSTextSecondary: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFF8E8E93) else Color(0xFF6C6C70)

val IOSTextSection: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFF8E8E93) else Color(0xFF6C6C70)

val IOSGreen = Color(0xFF34C759)
val IOSBlue = Color(0xFF007AFF)
val IOSPurple = Color(0xFFAF52DE)
val IOSOrange = Color(0xFFFF9500)
val IOSRed = Color(0xFFFF3B30)
val IOSTeal = Color(0xFF5AC8FA)

/**
 * Section label rendered in uppercase small caps above grouped settings containers.
 */
@Composable
fun IOSSectionTitle(title: String) {
    Text(
        text = title,
        color = IOSTextSection,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.5.sp,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp)
    )
}

/**
 * Grouped rounded-corner container for settings rows with subtle liquid glass styling.
 */
@Composable
fun IOSGroupedCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val shape = remember { RoundedCornerShape(14.dp) }
    val glassBorderBrush = remember(isDark) {
        Brush.verticalGradient(
            colors = if (isDark) {
                listOf(
                    Color(0x2DFFFFFF),
                    Color(0x0DFFFFFF)
                )
            } else {
                listOf(
                    Color(0x1F000000),
                    Color(0x0D000000)
                )
            }
        )
    }
    val glassBgBrush = remember(isDark) {
        Brush.verticalGradient(
            colors = if (isDark) {
                listOf(
                    Color(0xF01E1E22),
                    Color(0xE0161619)
                )
            } else {
                listOf(
                    Color(0xFFFFFFFF),
                    Color(0xFFFAFAFC)
                )
            }
        )
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .border(BorderStroke(1.dp, glassBorderBrush), shape)
            .background(glassBgBrush)
    ) {
        content()
    }
}

/**
 * Sliding toggle switch styled with smooth thumb offset animation.
 */
@Composable
fun IOSSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val isDark = isSystemInDarkTheme()
    val offTrackColor = if (isDark) Color(0xFF39393D) else Color(0xFFE5E5EA)
    val trackColor by animateColorAsState(
        targetValue = if (checked && enabled) IOSGreen else offTrackColor,
        animationSpec = tween(durationMillis = 200),
        label = "ios_switch_track"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 2.dp,
        animationSpec = tween(durationMillis = 200),
        label = "ios_switch_thumb"
    )

    Box(
        modifier = modifier
            .size(width = 51.dp, height = 31.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(trackColor)
            .then(
                if (enabled) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onCheckedChange(!checked) }
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer { translationX = thumbOffset.toPx() }
                .size(27.dp)
                .shadow(elevation = 2.dp, shape = CircleShape)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

/**
 * Grouped item row with icon, title, optional subtitle, and switch or navigation chevron.
 */
@Composable
fun IOSSettingsRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconUrl: String? = null,
    iconRes: Int? = null,
    iconBgColor: Color = IOSBlue,
    checked: Boolean? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    trailingText: String? = null,
    onClick: (() -> Unit)? = null,
    showDivider: Boolean = true,
    isDependent: Boolean = false,
    enabled: Boolean = true
) {
    val isDark = isSystemInDarkTheme()
    val baseModifier = if (isDependent) {
        Modifier.background(if (isDark) Color(0x0AFFFFFF) else Color(0x08000000))
    } else Modifier
    val rowModifier = if (enabled && onClick != null && checked == null) {
        Modifier
            .fillMaxWidth()
            .then(baseModifier)
            .clickable { onClick() }
    } else {
        Modifier
            .fillMaxWidth()
            .then(baseModifier)
    }

    Column(modifier = rowModifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (!enabled) Modifier.alpha(0.45f) else Modifier)
                .padding(
                    start = if (isDependent) 15.dp else 16.dp,
                    end = 16.dp,
                    top = if (isDependent) 10.dp else 12.dp,
                    bottom = if (isDependent) 10.dp else 12.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isDependent) {
                Box(
                    modifier = Modifier
                        .size(width = 16.dp, height = 20.dp)
                        .padding(end = 4.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = "↳",
                        color = Color(0xFF636366),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (iconRes != null) {
                Box(
                    modifier = Modifier
                        .size(if (isDependent) 24.dp else 30.dp)
                        .clip(RoundedCornerShape(if (isDependent) 6.dp else 7.dp))
                        .background(if (isDependent) iconBgColor.copy(alpha = 0.65f) else iconBgColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = androidx.compose.ui.res.painterResource(id = iconRes),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(if (isDependent) 16.dp else 20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(if (isDependent) 10.dp else 14.dp))
            } else if (iconUrl != null) {
                DynamicNetworkIcon(
                    imageUrl = iconUrl,
                    fallbackIcon = icon ?: Icons.Default.Info,
                    iconBgColor = if (isDependent) iconBgColor.copy(alpha = 0.65f) else iconBgColor,
                    modifier = Modifier.size(if (isDependent) 24.dp else 30.dp)
                )
                Spacer(modifier = Modifier.width(if (isDependent) 10.dp else 14.dp))
            } else if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(if (isDependent) 24.dp else 30.dp)
                        .clip(RoundedCornerShape(if (isDependent) 6.dp else 7.dp))
                        .background(if (isDependent) iconBgColor.copy(alpha = 0.65f) else iconBgColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isDependent) Color.White.copy(alpha = 0.85f) else Color.White,
                        modifier = Modifier.size(if (isDependent) 14.dp else 18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(if (isDependent) 10.dp else 14.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = if (isDependent) IOSTextPrimary.copy(alpha = 0.88f) else IOSTextPrimary,
                    fontSize = if (isDependent) 15.sp else 16.sp,
                    fontWeight = FontWeight.Normal
                )
                if (subtitle != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        color = if (isDependent) IOSTextSecondary.copy(alpha = 0.85f) else IOSTextSecondary,
                        fontSize = if (isDependent) 12.sp else 13.sp,
                        fontWeight = FontWeight.Normal,
                        lineHeight = if (isDependent) 16.sp else 17.sp
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            if (checked != null && onCheckedChange != null) {
                IOSSwitch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    enabled = enabled
                )
            } else if (trailingText != null || onClick != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (trailingText != null) {
                        Text(
                            text = trailingText,
                            color = IOSTextSecondary,
                            fontSize = if (isDependent) 14.sp else 15.sp,
                            fontWeight = FontWeight.Normal
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    if (onClick != null) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                            contentDescription = null,
                            tint = if (isDark) Color(0xFF636366) else Color(0xFFC7C7CC),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }

        if (showDivider) {
            HorizontalDivider(
                color = IOSDivider,
                thickness = 0.5.dp,
                modifier = Modifier.padding(
                    start = if (isDependent) {
                        if (icon != null || iconRes != null || iconUrl != null) 58.dp else 28.dp
                    } else {
                        if (icon != null || iconRes != null || iconUrl != null) 60.dp else 16.dp
                    }
                )
            )
        }
    }
}
