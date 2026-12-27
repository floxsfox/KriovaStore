package com.kriova.store.glass

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Titik sambung untuk kode kaca (diambil dari Mochy Music lewat Mivio). */
object GlassShims {
    const val noBlur = false
    const val elementBlur = true
    /** Di ponsel RAM kecil blur dimatikan supaya gulir tetap lancar. Diisi saat aplikasi mulai. */
    var lowPower = false
    val lineColor: Color? get() = null
    val outline: Dp get() = 0.dp
    val square: Boolean get() = false
}

class ChromePill(val rect: Rect, val shown: Float, val lift: Float)
