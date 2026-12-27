package com.kriova.store.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.kriova.store.R
import com.kriova.store.core.StoreApp
import kotlin.math.abs

@Composable
fun Ic(@DrawableRes id: Int, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current, size: Dp = 24.dp, label: String? = null) {
    Icon(painterResource(id), contentDescription = label, tint = tint, modifier = modifier.size(size))
}

@Composable
fun IconBtn(@DrawableRes id: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Color.White) {
    Box(modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Ic(id, tint = tint, size = 23.dp, label = label)
    }
}

/** Ketuk = mengecil sedikit lalu membal (dari Mivio). */
fun Modifier.bounceClick(onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "bounce",
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }.clickable(interactionSource = source, indication = null, onClick = onClick)
}

/** Ikon aplikasi; huruf awal di atas warna faset bila gambar tidak ada atau belum termuat. */
@Composable
fun AppIcon(url: String?, name: String, size: Dp, modifier: Modifier = Modifier) {
    val colors = listOf(K.Purple, K.Indigo, K.Plum, K.Blue)
    val color = colors[abs(name.hashCode() % colors.size)]
    val shape = RoundedCornerShape(size * 0.23f)
    Box(modifier.size(size).clip(shape).background(color), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), style = T.section, color = Color.White)
        if (url != null) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

/** Latar faset datar, motif dari ikon aplikasi. Warna ditentukan oleh [seed]. */
@Composable
fun FacetBackdrop(seed: String, modifier: Modifier = Modifier) {
    val sets = listOf(
        listOf(K.Indigo, K.Purple, K.Plum),
        listOf(K.Plum, K.Magenta, K.Indigo),
        listOf(K.Indigo, K.Blue, K.Purple),
    )
    val c = sets[abs(seed.hashCode() % sets.size)]
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        fun face(color: Color, points: List<Offset>) {
            val path = Path().apply {
                moveTo(points[0].x, points[0].y)
                points.drop(1).forEach { lineTo(it.x, it.y) }
                close()
            }
            drawPath(path, color)
        }
        drawRect(c[0])
        face(c[1], listOf(Offset(w * 0.48f, 0f), Offset(w, 0f), Offset(w, h * 0.62f), Offset(w * 0.7f, h * 0.4f)))
        face(c[2], listOf(Offset(w * 0.7f, h * 0.4f), Offset(w, h * 0.62f), Offset(w, h), Offset(w * 0.55f, h)))
        face(c[1].copy(alpha = 0.45f), listOf(Offset(0f, h * 0.35f), Offset(w * 0.3f, h), Offset(0f, h)))
    }
}

@Composable
fun SectionHeader(title: String, onMore: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (onMore != null) Modifier.clickable(onClick = onMore) else Modifier)
            .padding(start = 20.dp, end = 14.dp, top = 22.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = T.section, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (onMore != null) Ic(R.drawable.ic_chevron_right, tint = K.Sub, size = 22.dp, label = "Lihat semua")
    }
}

@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(10.dp))
            .background(if (selected) K.Violet else K.Surface2)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(label, style = T.small, color = if (selected) Color.White else K.Sub, maxLines = 1)
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = K.Violet, content: Color = Color.White) {
    Box(
        modifier.height(46.dp).clip(RoundedCornerShape(12.dp)).background(color).clickable(onClick = onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = T.button, color = content, maxLines = 1)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    PrimaryButton(text, onClick, modifier, color = K.Surface2, content = Color.White)

/** Baris daftar standar: ikon, nama, keterangan, dan isi opsional di kanan. */
@Composable
fun AppRow(app: StoreApp, onClick: () -> Unit, modifier: Modifier = Modifier, rank: Int? = null, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (rank != null) Text("$rank", style = T.title, color = K.Muted, modifier = Modifier.width(26.dp))
        AppIcon(app.iconUrl, app.name, 58.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(app.name, style = T.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(app.summary.ifBlank { app.author }, style = T.small, color = K.Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(metaLine(app), style = T.tiny, color = K.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        }
    }
}

fun metaLine(app: StoreApp): String = listOfNotNull(
    app.sourceLabel,
    app.release?.files?.firstOrNull()?.size?.takeIf { it > 0 }?.let(::formatBytes),
    app.stars.takeIf { it > 0 }?.let { "★ " + if (it >= 1000) "%.1f rb".format(it / 1000.0) else "$it" },
    app.price.ifBlank { null },
).joinToString("  ·  ")

fun formatBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / (1L shl 20).toDouble())
    bytes > 0 -> "%d KB".format(maxOf(1L, bytes / 1024))
    else -> "-"
}

fun formatDate(ms: Long): String =
    if (ms <= 0) "-" else java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.forLanguageTag("id-ID")).format(java.util.Date(ms))
