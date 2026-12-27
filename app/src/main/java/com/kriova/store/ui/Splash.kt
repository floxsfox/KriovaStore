package com.kriova.store.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

// faset ikon dalam koordinat gambar asli (x 403..852, y 261..943)
private val facets: List<Pair<Color, List<Pair<Float, Float>>>> = listOf(
    K.Purple to listOf(629f to 261f, 403f to 539f, 545f to 616f),
    K.Violet to listOf(629f to 261f, 545f to 616f, 709f to 584f),
    K.Sky to listOf(629f to 261f, 709f to 584f, 852f to 539f),
    K.Plum to listOf(403f to 539f, 545f to 616f, 444f to 670f),
    K.Magenta to listOf(444f to 670f, 545f to 616f, 629f to 943f, 468f to 747f),
    K.Indigo to listOf(545f to 616f, 709f to 584f, 629f to 943f),
    K.Blue to listOf(709f to 584f, 852f to 539f, 789f to 747f, 629f to 943f),
)

/** Faset kristal datang dari arah masing-masing lalu menyatu. */
@Composable
fun Splash(onDone: () -> Unit) {
    val assemble = remember { Animatable(0f) }
    val leave = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        assemble.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
        delay(260)
        leave.animateTo(1f, tween(220))
        onDone()
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = 1f - leave.value }.background(K.Bg)
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(width = 112.dp, height = 170.dp)) {
            val scale = size.width / 449f
            val rest = 1f - assemble.value
            facets.forEach { (color, points) ->
                val cx = points.map { it.first }.average().toFloat() - 627f
                val cy = points.map { it.second }.average().toFloat() - 602f
                val path = Path()
                points.forEachIndexed { i, (x, y) ->
                    val px = (x - 403f + cx * rest * 1.4f) * scale
                    val py = (y - 261f + cy * rest * 1.4f) * scale
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                drawPath(path, color.copy(alpha = assemble.value))
            }
        }
    }
}
