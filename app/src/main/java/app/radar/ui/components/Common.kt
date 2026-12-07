package app.radar.ui.components

import android.text.format.DateUtils
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.VideogameAsset
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.radar.data.Kind
import coil3.compose.SubcomposeAsyncImage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun categoryIcon(icon: String): ImageVector = when (icon) {
    "chip" -> Icons.Rounded.Memory
    "handheld" -> Icons.Rounded.SportsEsports
    "code" -> Icons.Rounded.Code
    "cartridge" -> Icons.Rounded.VideogameAsset
    "release" -> Icons.Rounded.NewReleases
    "play" -> Icons.Rounded.PlayArrow
    else -> Icons.Rounded.RssFeed
}

private val DAY = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)

/** "now", "12m", "3h", "2d", then "Dec 4". */
fun ago(time: Long, now: Long = System.currentTimeMillis()): String {
    val d = (now - time).coerceAtLeast(0)
    return when {
        d < DateUtils.MINUTE_IN_MILLIS -> "now"
        d < DateUtils.HOUR_IN_MILLIS -> "${d / DateUtils.MINUTE_IN_MILLIS}m"
        d < DateUtils.DAY_IN_MILLIS -> "${d / DateUtils.HOUR_IN_MILLIS}h"
        d < 7 * DateUtils.DAY_IN_MILLIS -> "${d / DateUtils.DAY_IN_MILLIS}d"
        else -> DAY.format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()))
    }
}

fun compactNumber(n: Int): String = when {
    n >= 10_000 -> "${n / 1000}k"
    n >= 1_000 -> String.format(Locale.ENGLISH, "%.1fk", n / 1000f)
    else -> n.toString()
}

/** Highlights the focused element for D-pad and controller navigation on handhelds, and adds a tactile press scale. */
fun Modifier.focusRing(shape: Shape, pressed: Boolean = false): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(stiffness = 900f), label = "press")
    val ring = MaterialTheme.colorScheme.primary
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .onFocusChanged { focused = it.isFocused }
        .then(if (focused) Modifier.border(2.dp, ring, shape) else Modifier)
}

/** Feed picture with a tinted, iconed placeholder for items without one. */
@Composable
fun Thumb(
    url: String?,
    tint: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    iconSize: Dp = 26.dp,
) {
    Box(modifier.clip(shape)) {
        val placeholder: @Composable () -> Unit = {
            Box(
                Modifier.matchParentSize().background(
                    Brush.linearGradient(listOf(tint.copy(alpha = 0.30f), tint.copy(alpha = 0.08f)))
                ),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = tint, modifier = Modifier.size(iconSize)) }
        }
        if (url == null) placeholder()
        else SubcomposeAsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
            loading = { Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.surfaceContainerHigh)) },
            error = { placeholder() },
        )
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier, filled: Boolean = false) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (filled) color else color.copy(alpha = 0.16f))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            text,
            color = if (filled) Color.Black else color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            maxLines = 1,
        )
    }
}

@Composable
fun Dot(color: Color, size: Dp = 7.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

fun kindLabel(kind: Kind) = when (kind) {
    Kind.Release -> "RELEASE"
    Kind.Repo -> "GITHUB"
    Kind.Video -> "VIDEO"
    Kind.Article -> null
}
