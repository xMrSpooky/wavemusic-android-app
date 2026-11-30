package com.example.wavemusicapp.ui.theme

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.wavemusicapp.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

data class AdaptivePastelColors(
    val primaryAura: Color,
    val secondaryAura: Color,
    val waveAccent: Color
)

@Composable
fun rememberAdaptivePastelPalette(albumArtUri: String?): AdaptivePastelColors {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val fallbackPrimary = MaterialTheme.colorScheme.primaryContainer
    val fallbackSecondary = MaterialTheme.colorScheme.secondaryContainer
    val fallbackAccent = MaterialTheme.colorScheme.primary

    var targetColors by remember(isDark) {
        mutableStateOf(
            AdaptivePastelColors(
                primaryAura = fallbackPrimary,
                secondaryAura = fallbackSecondary,
                waveAccent = fallbackAccent
            )
        )
    }

    LaunchedEffect(albumArtUri, isDark) {
        val extracted = extractPastelColorsFromArt(
            context = context,
            albumArtUri = albumArtUri,
            isDark = isDark,
            fallbackPrimary = fallbackPrimary,
            fallbackSecondary = fallbackSecondary,
            fallbackAccent = fallbackAccent
        )
        targetColors = extracted
    }

    val primaryAnimated by animateColorAsState(
        targetValue = targetColors.primaryAura,
        animationSpec = tween(durationMillis = 650),
        label = "adaptive_primary_aura"
    )
    val secondaryAnimated by animateColorAsState(
        targetValue = targetColors.secondaryAura,
        animationSpec = tween(durationMillis = 650),
        label = "adaptive_secondary_aura"
    )
    val accentAnimated by animateColorAsState(
        targetValue = targetColors.waveAccent,
        animationSpec = tween(durationMillis = 650),
        label = "adaptive_wave_accent"
    )

    return AdaptivePastelColors(
        primaryAura = primaryAnimated,
        secondaryAura = secondaryAnimated,
        waveAccent = accentAnimated
    )
}

private suspend fun extractPastelColorsFromArt(
    context: android.content.Context,
    albumArtUri: String?,
    isDark: Boolean,
    fallbackPrimary: Color,
    fallbackSecondary: Color,
    fallbackAccent: Color
): AdaptivePastelColors = withContext(Dispatchers.IO) {
    val model: Any = albumArtUri?.takeIf { it.isNotBlank() } ?: R.drawable.img_default_cover
    val bitmap: Bitmap? = runCatching {
        val request = ImageRequest.Builder(context)
            .data(model)
            .size(64, 64)
            .allowHardware(false)
            .build()
        val result = context.imageLoader.execute(request)
        if (result is SuccessResult) {
            (result.drawable as? BitmapDrawable)?.bitmap
        } else {
            null
        }
    }.getOrNull()

    if (bitmap == null) {
        return@withContext AdaptivePastelColors(fallbackPrimary, fallbackSecondary, fallbackAccent)
    }

    val hueBuckets = IntArray(12)
    val bucketColorSum = Array(12) { FloatArray(3) } // hue, sat, count
    val hsl = FloatArray(3)

    val w = bitmap.width
    val h = bitmap.height
    val stepX = (w / 16).coerceAtLeast(1)
    val stepY = (h / 16).coerceAtLeast(1)

    for (y in 0 until h step stepY) {
        for (x in 0 until w step stepX) {
            val pixel = bitmap.getPixel(x, y)
            ColorUtils.colorToHSL(pixel, hsl)
            val sat = hsl[1]
            val light = hsl[2]
            if (sat > 0.14f && light in 0.12f..0.88f) {
                val bucket = ((hsl[0] / 30f).toInt()).coerceIn(0, 11)
                hueBuckets[bucket]++
                bucketColorSum[bucket][0] += hsl[0]
                bucketColorSum[bucket][1] += sat
                bucketColorSum[bucket][2] += 1f
            }
        }
    }

    val rankedBuckets = hueBuckets.indices
        .filter { hueBuckets[it] > 0 }
        .sortedByDescending { hueBuckets[it] }

    if (rankedBuckets.isEmpty()) {
        return@withContext AdaptivePastelColors(fallbackPrimary, fallbackSecondary, fallbackAccent)
    }

    val primaryBucket = rankedBuckets.first()
    val primaryHue = bucketColorSum[primaryBucket][0] / bucketColorSum[primaryBucket][2]

    val secondaryBucket = rankedBuckets.firstOrNull { candidate ->
        val candidateHue = bucketColorSum[candidate][0] / bucketColorSum[candidate][2]
        val diff = abs(candidateHue - primaryHue)
        val circularDiff = minOf(diff, 360f - diff)
        circularDiff >= 35f
    } ?: primaryBucket

    val secondaryHue = if (secondaryBucket != primaryBucket) {
        bucketColorSum[secondaryBucket][0] / bucketColorSum[secondaryBucket][2]
    } else {
        (primaryHue + 42f) % 360f
    }

    val primaryPastel = toPastelColor(primaryHue, isDark, isPrimary = true)
    val secondaryPastel = toPastelColor(secondaryHue, isDark, isPrimary = false)
    val waveAccent = toWaveAccentColor(primaryHue, isDark)

    AdaptivePastelColors(
        primaryAura = primaryPastel,
        secondaryAura = secondaryPastel,
        waveAccent = waveAccent
    )
}

private fun toPastelColor(hue: Float, isDark: Boolean, isPrimary: Boolean): Color {
    val hsl = if (isDark) {
        floatArrayOf(hue, if (isPrimary) 0.36f else 0.32f, if (isPrimary) 0.25f else 0.19f)
    } else {
        floatArrayOf(hue, if (isPrimary) 0.56f else 0.48f, if (isPrimary) 0.87f else 0.90f)
    }
    return Color(ColorUtils.HSLToColor(hsl))
}

private fun toWaveAccentColor(hue: Float, isDark: Boolean): Color {
    val hsl = if (isDark) {
        floatArrayOf(hue, 0.58f, 0.74f)
    } else {
        floatArrayOf(hue, 0.46f, 0.52f)
    }
    return Color(ColorUtils.HSLToColor(hsl))
}
