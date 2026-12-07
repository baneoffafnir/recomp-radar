package app.radar.ui.feed

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.radar.data.Category
import app.radar.data.Item
import app.radar.data.Kind
import app.radar.ui.components.Dot
import app.radar.ui.components.Pill
import app.radar.ui.components.Thumb
import app.radar.ui.components.ago
import app.radar.ui.components.categoryIcon
import app.radar.ui.components.compactNumber
import app.radar.ui.components.focusRing
import app.radar.ui.components.kindLabel
import app.radar.ui.theme.Brand
import app.radar.ui.theme.categoryColor

/** Everything a card needs to know besides the item itself. */
data class CardInfo(val category: Category?, val read: Boolean, val isNew: Boolean, val saved: Boolean, val selected: Boolean = false)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.cardClick(onClick: () -> Unit, onLongClick: () -> Unit, shape: androidx.compose.ui.graphics.Shape): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    return this
        .focusRing(shape, pressed)
        .clip(shape)
        .combinedClickable(
            interactionSource = source,
            onClick = onClick,
            onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() },
        )
}

@Composable
private fun MetaLine(item: Item, info: CardInfo, color: Color, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (info.isNew) Dot(Brand, 6.dp) else Dot(color, 6.dp)
        Text(
            item.sourceName.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Text("·", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(ago(item.published), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        kindLabel(item.kind)?.takeIf { item.kind != Kind.Video }?.let { Pill(it, color) }
        if (info.isNew) Pill("NEW", Brand)
        if (info.saved) Icon(Icons.Rounded.Bookmark, "Saved", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
    }
}

private fun titleAlpha(read: Boolean) = if (read) 0.55f else 1f

/** Large picture card for the top story. */
@Composable
fun HeroCard(item: Item, info: CardInfo, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = categoryColor(info.category?.color ?: "#2EE6A6")
    val shape = MaterialTheme.shapes.large
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(16f / 10f)
            .cardClick(onClick, onLongClick, shape)
    ) {
        Thumb(item.image, color, categoryIcon(info.category?.icon ?: ""), Modifier.fillMaxSize(), shape, 48.dp)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.10f), 0.22f to Color.Transparent, 0.48f to Color.Black.copy(alpha = 0.58f), 1f to Color.Black.copy(alpha = 0.96f))
            )
        )
        Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill((info.category?.title ?: "").uppercase(), color, filled = true)
                if (info.isNew) Pill("NEW", Brand, filled = true)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                item.title,
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White.copy(alpha = titleAlpha(info.read)),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "${item.sourceName} · ${ago(item.published)}",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.72f),
            )
        }
        if (item.kind == Kind.Video) PlayBadge(Modifier.align(Alignment.Center))
    }
}

/** Default list row: text left, square picture right. */
@Composable
fun ArticleRow(item: Item, info: CardInfo, compact: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = categoryColor(info.category?.color ?: "#2EE6A6")
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier
            .fillMaxWidth()
            .cardClick(onClick, onLongClick, shape)
            .then(if (info.selected) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)) else Modifier)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            MetaLine(item, info, color)
            Spacer(Modifier.height(6.dp))
            Text(
                item.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = titleAlpha(info.read)),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (!compact && item.kind == Kind.Repo && item.summary != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    item.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (item.stars != null) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Star, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(compactNumber(item.stars), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (!compact) {
            Spacer(Modifier.width(14.dp))
            val thumbMod = if (item.kind == Kind.Repo || item.kind == Kind.Video) Modifier.width(128.dp).height(72.dp) else Modifier.size(84.dp)
            Box {
                Thumb(item.image, color, categoryIcon(info.category?.icon ?: ""), thumbMod, MaterialTheme.shapes.small)
                if (item.kind == Kind.Video) PlayBadge(Modifier.align(Alignment.Center), small = true)
            }
        }
    }
}

/** Wide card for videos in the Videos category. */
@Composable
fun VideoCard(item: Item, info: CardInfo, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = categoryColor(info.category?.color ?: "#F472B6")
    val shape = MaterialTheme.shapes.large
    Column(modifier.fillMaxWidth().cardClick(onClick, onLongClick, shape).padding(bottom = 6.dp)) {
        Box {
            Thumb(item.image, color, categoryIcon("play"), Modifier.fillMaxWidth().aspectRatio(16f / 9f), shape, 40.dp)
            PlayBadge(Modifier.align(Alignment.Center))
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.padding(horizontal = 4.dp)) {
            Text(
                item.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = titleAlpha(info.read)),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            MetaLine(item, info, color)
        }
    }
}

/** Small tile for the "Latest releases" shelf. */
@Composable
fun ReleaseTile(item: Item, info: CardInfo, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = categoryColor(info.category?.color ?: "#34D399")
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier
            .width(176.dp)
            .cardClick(onClick, onLongClick, shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) { Icon(categoryIcon("release"), null, tint = color, modifier = Modifier.size(17.dp)) }
            Spacer(Modifier.width(8.dp))
            Text(
                item.sourceName,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (info.isNew) Dot(Brand, 7.dp)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            item.title.removePrefix(item.sourceName).trim().ifEmpty { item.title },
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = titleAlpha(info.read)),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.height(40.dp),
        )
        Text(ago(item.published), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun PlayBadge(modifier: Modifier = Modifier, small: Boolean = false) {
    Box(
        modifier
            .size(if (small) 28.dp else 52.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.6f)),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(if (small) 18.dp else 32.dp)) }
}

/** Grey placeholder rows shown while the very first refresh runs. */
@Composable
fun SkeletonRow(alpha: Float, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha)
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp)) {
        Column(Modifier.weight(1f)) {
            Box(Modifier.width(110.dp).height(10.dp).clip(RoundedCornerShape(4.dp)).background(c))
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(4.dp)).background(c))
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth(0.7f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(c))
        }
        Spacer(Modifier.width(14.dp))
        Box(Modifier.size(84.dp).clip(MaterialTheme.shapes.small).background(c))
    }
}
