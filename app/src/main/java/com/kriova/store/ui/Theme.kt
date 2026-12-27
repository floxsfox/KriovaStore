package com.kriova.store.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.kriova.store.R

/** Warna diambil dari faset ikon Kriova. */
object K {
    val Bg = Color(0xFF050407)
    val Surface = Color(0xFF0F0E16)
    val Surface2 = Color(0xFF191724)
    val Surface3 = Color(0xFF262336)
    val Sub = Color(0xFFBDB9CC)
    val Muted = Color(0xFF807B93)
    val Divider = Color(0xFF211F2E)

    val Violet = Color(0xFF8549FB)
    val Purple = Color(0xFF811DE5)
    val Plum = Color(0xFF72059C)
    val Magenta = Color(0xFFE018E2)
    val Indigo = Color(0xFF201CAE)
    val Blue = Color(0xFF288CFC)
    val Sky = Color(0xFF63CEFC)

    val Safe = Color(0xFF4CD39A)
    val Warn = Color(0xFFFFC24B)
    val Danger = Color(0xFFFF5D6C)
}

private val Figtree = FontFamily(
    Font(R.font.figtree_regular, FontWeight.Normal),
    Font(R.font.figtree_medium, FontWeight.Medium),
    Font(R.font.figtree_semibold, FontWeight.SemiBold),
    Font(R.font.figtree_bold, FontWeight.Bold),
)

object T {
    val screen = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Bold, fontSize = 27.sp, letterSpacing = (-0.4).sp)
    val section = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Bold, fontSize = 19.sp, letterSpacing = (-0.2).sp)
    val title = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    val body = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp)
    val small = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 12.5f.sp)
    val tiny = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 11.sp)
    val button = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Bold, fontSize = 15.sp)
}

@Composable
fun KriovaTheme(content: @Composable () -> Unit) {
    val colors = darkColorScheme(
        primary = K.Violet,
        onPrimary = Color.White,
        background = K.Bg,
        onBackground = Color.White,
        surface = K.Surface,
        onSurface = Color.White,
        surfaceVariant = K.Surface2,
        onSurfaceVariant = K.Sub,
        surfaceContainerLow = K.Surface,
        surfaceContainerHigh = K.Surface2,
        outline = K.Muted,
        outlineVariant = K.Divider,
        error = K.Danger,
    )
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalContentColor provides Color.White, LocalTextStyle provides T.body, content = content)
    }
}
