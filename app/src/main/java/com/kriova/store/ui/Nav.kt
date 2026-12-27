package com.kriova.store.ui

import android.view.View
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.kriova.store.glass.ChromeShadow
import com.kriova.store.glass.FrostedChromeGlass
import com.kriova.store.glass.GlassState
import com.kriova.store.glass.drawChromeOutline
import com.kriova.store.glass.pill.KriovaPillBar

class NavSpec(val label: String, @DrawableRes val icon: Int, @DrawableRes val iconActive: Int)

/**
 * Bar navigasi kaca dari Mivio: badan kaca beku (Compose) dan lensa aktif (OpenGL).
 * Bila OpenGL gagal di perangkat, ikon biasa dipakai.
 */
@Composable
internal fun KriovaNav(items: List<NavSpec>, selected: Int, glassState: GlassState, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    var glFailed by remember { mutableStateOf(false) }
    val pick by rememberUpdatedState(onSelect)
    val tabs = remember(items) { items.map { KriovaPillBar.Tab(it.icon, it.iconActive) } }
    val shape = RoundedCornerShape(50)
    Box(modifier.navigationBarsPadding()) {
        Box(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .align(Alignment.TopCenter)
                .height(64.dp)
                .dropShadow(shape, ChromeShadow)
                .clip(shape)
                .drawWithContent {
                    drawContent()
                    drawChromeOutline(Offset.Zero, size, cornerRadius = size.height / 2f)
                },
        ) {
            FrostedChromeGlass(state = glassState, pureBlack = false, accentWash = null, modifier = Modifier.fillMaxSize())
            Row(Modifier.fillMaxSize().padding(horizontal = KriovaPillBar.PADDING.dp)) {
                items.forEachIndexed { i, item ->
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics(mergeDescendants = true) {
                                contentDescription = item.label
                                role = Role.Tab
                                onClick(label = item.label) {
                                    pick(i)
                                    true
                                }
                            }
                            .then(if (glFailed) Modifier.bounceClick { pick(i) } else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (glFailed) {
                            Ic(
                                if (i == selected) item.iconActive else item.icon,
                                tint = Color.White.copy(alpha = if (i == selected) 1f else 0.7f),
                            )
                        }
                    }
                }
            }
        }
        if (!glFailed) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                    .padding(horizontal = 24.dp)
                    .align(Alignment.TopCenter)
                    .height(80.dp),
                contentAlignment = Alignment.Center,
            ) {
                AndroidView(
                    factory = { ctx -> KriovaPillBar(ctx) },
                    modifier = Modifier.fillMaxWidth().requiredHeight(96.dp),
                    update = { v ->
                        v.saatDipilih = { i -> pick(i) }
                        v.saatGagal = { glFailed = true }
                        v.pasangTab(tabs)
                        v.aturAktif(selected)
                        v.visibility = View.VISIBLE
                    },
                )
            }
        }
    }
}
