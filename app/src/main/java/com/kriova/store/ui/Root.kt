package com.kriova.store.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.kriova.store.R
import com.kriova.store.core.StoreApp
import com.kriova.store.glass.GlassState
import com.kriova.store.glass.glassRoot

enum class Tab(val label: String, val icon: Int, val iconActive: Int) {
    GAMES("Game", R.drawable.ic_gamepad, R.drawable.ic_gamepad_fill),
    APPS("Aplikasi", R.drawable.ic_apps, R.drawable.ic_apps_fill),
    SEARCH("Cari", R.drawable.ic_search, R.drawable.ic_search_fill),
    YOU("Kamu", R.drawable.ic_user, R.drawable.ic_user_fill),
}

sealed interface Route {
    data class Detail(val key: String) : Route
    data class Listing(val title: String, val apps: List<StoreApp>) : Route
    data class Browser(val url: String, val app: StoreApp?) : Route
}

/** Perpindahan layar, dipegang oleh layar akar. */
class Navigator(
    val open: (Route) -> Unit,
    val back: () -> Unit,
    val tab: (Tab) -> Unit,
) {
    fun detail(app: StoreApp) = open(Route.Detail(app.key))
}

@Composable
fun KriovaRoot() {
    var tab by rememberSaveable { mutableStateOf(Tab.GAMES) }
    val stack = remember { mutableStateListOf<Route>() }
    var splash by rememberSaveable { mutableStateOf(true) }
    val glass = remember { GlassState() }
    val nav = remember {
        Navigator(
            open = { stack.add(it) },
            back = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) },
            tab = {
                stack.clear()
                tab = it
            },
        )
    }

    BackHandler(enabled = stack.isEmpty() && tab != Tab.GAMES) { tab = Tab.GAMES }
    BackHandler(enabled = stack.isNotEmpty()) { nav.back() }

    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val tabPadding = PaddingValues(top = top, bottom = bottom + 96.dp)
    val pagePadding = PaddingValues(top = top, bottom = bottom + 24.dp)

    Box(Modifier.fillMaxSize().background(K.Bg)) {
        Box(Modifier.fillMaxSize().glassRoot(glass)) {
            KeepAliveTabs(tab, keep = { true }, modifier = Modifier.fillMaxSize()) { current ->
                when (current) {
                    Tab.GAMES -> StoreScreen(games = true, padding = tabPadding, nav = nav)
                    Tab.APPS -> StoreScreen(games = false, padding = tabPadding, nav = nav)
                    Tab.SEARCH -> SearchScreen(tabPadding, nav)
                    Tab.YOU -> YouScreen(tabPadding, nav)
                }
            }
        }
        if (stack.isEmpty()) {
            // isi memudar ke arah navigasi ponsel
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(bottom + 40.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, K.Bg))),
            )
            if (!splash) {
                KriovaNav(
                    items = Tab.entries.map { NavSpec(it.label, it.icon, it.iconActive) },
                    selected = tab.ordinal,
                    glassState = glass,
                    onSelect = { tab = Tab.entries[it] },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
        AnimatedContent(
            targetState = stack.lastOrNull(),
            transitionSpec = {
                val enter = slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 4 } + fadeIn(tween(280))
                val exit = slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 4 } + fadeOut(tween(200))
                if (targetState != null) enter togetherWith fadeOut(tween(120)) else fadeIn(tween(120)) togetherWith exit
            },
            label = "routes",
        ) { route ->
            if (route == null) {
                Box(Modifier)
            } else {
                Box(
                    Modifier.fillMaxSize().background(K.Bg)
                        .clickable(remember { MutableInteractionSource() }, indication = null) {},
                ) {
                    when (route) {
                        is Route.Detail -> DetailScreen(route.key, pagePadding, nav)
                        is Route.Listing -> ListScreen(route.title, route.apps, pagePadding, nav)
                        is Route.Browser -> BrowserScreen(route.url, route.app, nav)
                    }
                }
            }
        }
        ScanSheet()
        if (splash) Splash { splash = false }
    }
}
