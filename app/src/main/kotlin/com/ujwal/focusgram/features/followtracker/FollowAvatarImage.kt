package com.ujwal.focusgram.features.followtracker

import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private object FollowAvatarCache {
    private val cache = object : LruCache<String, ImageBitmap>(160) {}

    fun get(key: String): ImageBitmap? = cache.get(key)

    fun put(key: String, bitmap: ImageBitmap) {
        cache.put(key, bitmap)
    }

    fun decodeDataUri(dataUri: String): ImageBitmap? {
        if (!dataUri.startsWith("data:image/", ignoreCase = true)) return null
        val commaIdx = dataUri.indexOf(',')
        if (commaIdx <= 0 || commaIdx >= dataUri.length - 1) return null
        val header = dataUri.substring(0, commaIdx)
        if (!header.contains(";base64", ignoreCase = true)) return null
        return try {
            val encoded = dataUri.substring(commaIdx + 1)
            val bytes = Base64.decode(encoded, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }
}

private val InstagramRingGradient = Brush.linearGradient(
    colors = listOf(
        Color(0xFFFEDA75),
        Color(0xFFFA7E1E),
        Color(0xFFD62976),
        Color(0xFF962FBF),
        Color(0xFF4F5BD5)
    )
)

/**
 * Displays an Instagram-style circular profile avatar from a GeckoView-hydrated data URI,
 * falling back to a gradient-ring monogram when unavailable or offline.
 *
 * Makes zero Kotlin-side HTTP requests so all network traffic remains strictly inside GeckoView.
 */
@Composable
fun FollowAvatarImage(
    avatarData: String,
    username: String,
    fullName: String,
    size: Dp = 46.dp,
    modifier: Modifier = Modifier
) {
    val cacheKey = remember(username, avatarData) {
        if (avatarData.isNotBlank()) "${username}_${avatarData.hashCode()}" else ""
    }
    var bitmap by remember(cacheKey) {
        mutableStateOf(if (cacheKey.isNotEmpty()) FollowAvatarCache.get(cacheKey) else null)
    }

    LaunchedEffect(cacheKey) {
        if (bitmap == null && avatarData.isNotBlank() && cacheKey.isNotEmpty()) {
            val decoded = withContext(Dispatchers.Default) {
                FollowAvatarCache.decodeDataUri(avatarData)
            }
            if (decoded != null) {
                FollowAvatarCache.put(cacheKey, decoded)
                bitmap = decoded
            }
        }
    }

    val initial = remember(username, fullName) {
        val source = username.ifBlank { fullName }.trim().removePrefix("@")
        source.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .border(width = 1.5.dp, brush = InstagramRingGradient, shape = CircleShape)
            .padding(2.dp)
            .clip(CircleShape)
            .background(Color(0xFF262629)),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            androidx.compose.foundation.Image(
                bitmap = bitmap!!,
                contentDescription = "@$username profile picture",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = initial,
                color = Color.White,
                fontSize = (size.value * 0.36f).sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
