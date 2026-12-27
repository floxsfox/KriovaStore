package com.kriova.store.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.kriova.store.KriovaApp
import com.kriova.store.R
import com.kriova.store.core.Curated
import com.kriova.store.core.Itch
import com.kriova.store.core.SourceId
import com.kriova.store.core.StoreApp

private val categoryNames = mapOf(
    "Action Game" to "Aksi", "Board Game" to "Papan", "Card Game" to "Kartu", "Casual Game" to "Santai",
    "Educational Game" to "Edukasi", "Party Game" to "Pesta", "Platformer Game" to "Platformer",
    "Puzzle Game" to "Teka-teki", "Role-playing Game" to "RPG", "Shooter Game" to "Tembak",
    "Sport Game" to "Olahraga", "Strategy Game" to "Strategi", "Visual Novel" to "Novel visual",
    "Word Game" to "Kata", "Games" to "Game lain", "Internet" to "Internet", "Multimedia" to "Multimedia",
    "System" to "Sistem", "Security" to "Keamanan", "Writing" to "Menulis", "Navigation" to "Navigasi",
    "Science & Education" to "Sains & belajar", "Money" to "Keuangan", "Theming" to "Tema",
    "Messaging" to "Pesan", "Browser" to "Peramban", "File Manager" to "Berkas", "Weather" to "Cuaca",
)

fun categoryLabel(name: String): String = categoryNames[name] ?: name

@Composable
fun StoreTopBar(onSearch: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 6.dp)
            .clip(RoundedCornerShape(16.dp)).background(K.Surface2).clickable(onClick = onSearch)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ic(R.drawable.ic_logo, tint = Color.Unspecified, size = 28.dp)
        Spacer(Modifier.width(12.dp))
        Text("Cari di Kriova Store", style = T.body, color = K.Sub, modifier = Modifier.weight(1f))
        Ic(R.drawable.ic_search, tint = K.Sub, size = 22.dp)
    }
}

@Composable
fun StoreScreen(games: Boolean, padding: PaddingValues, nav: Navigator) {
    val app = KriovaApp.instance
    val state by app.catalog.state.collectAsState()
    var category by rememberSaveable { mutableStateOf("") }

    val mine = remember(state.repoApps, games) { state.repoApps.filter { it.isGame == games } }
    val categories = remember(mine, games) {
        mine.flatMap { it.categories }
            .filter { !games || com.kriova.store.core.Rules.isGameCategory(it) }
            .groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }
    }
    val updated = remember(mine) { mine.sortedByDescending { it.updated }.take(18) }
    val added = remember(mine) { mine.sortedByDescending { it.added }.take(18) }
    val curated = if (games) Curated.games else Curated.apps
    val featured = remember(mine, state.itch) {
        val banners = mine.filter { it.bannerUrl != null }.sortedByDescending { it.updated }.take(6)
        val itch = if (games) state.itch[Itch.Feed.POPULAR].orEmpty().filter { it.bannerUrl != null }.take(4) else emptyList()
        // selang-seling supaya kedua sumber terlihat
        (0 until maxOf(banners.size, itch.size)).flatMap { listOfNotNull(banners.getOrNull(it), itch.getOrNull(it)) }
            .ifEmpty { curated.take(4) }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item { StoreTopBar { nav.tab(Tab.SEARCH) } }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Chip("Untukmu", category.isEmpty()) { category = "" } }
                items(categories) { c -> Chip(categoryLabel(c), category == c) { category = c } }
            }
        }
        state.busy?.let { busy ->
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                    Text(busy, style = T.small, color = K.Sub)
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = K.Violet, trackColor = K.Surface2)
                }
            }
        }
        if (state.problems.isNotEmpty()) {
            item {
                Column(
                    Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp)).background(K.Surface).clickable { app.catalog.refresh(true) }.padding(14.dp),
                ) {
                    Text("Sebagian sumber gagal dimuat", style = T.title, color = K.Warn)
                    state.problems.forEach { Text(it, style = T.small, color = K.Sub) }
                    Text("Ketuk untuk coba lagi", style = T.small, color = K.Violet, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }

        if (category.isNotEmpty()) {
            val inCategory = mine.filter { category in it.categories }.sortedByDescending { it.updated }
            items(inCategory, key = { it.key }) { AppRow(it, { nav.detail(it) }) }
        } else {
            item { Featured(featured, nav) }
            item { SectionHeader("Pilihan dari GitHub") { nav.open(Route.Listing("Pilihan dari GitHub", curated)) } }
            item { IconShelf(curated, nav) }

            if (updated.isNotEmpty()) {
                item {
                    SectionHeader("Baru diperbarui") {
                        nav.open(Route.Listing("Baru diperbarui", mine.sortedByDescending { it.updated }.take(100)))
                    }
                }
                item { RankedColumns(updated, nav) }
            }
            if (games) {
                Itch.Feed.entries.forEach { feed ->
                    val list = state.itch[feed].orEmpty()
                    if (list.isNotEmpty()) {
                        item(key = "h-${feed.name}") { SectionHeader(feed.title) { nav.open(Route.Listing(feed.title, list)) } }
                        item(key = "s-${feed.name}") { CoverShelf(list, nav) }
                    }
                }
            }
            if (added.isNotEmpty()) {
                item {
                    SectionHeader("Baru masuk katalog") {
                        nav.open(Route.Listing("Baru masuk katalog", mine.sortedByDescending { it.added }.take(100)))
                    }
                }
                item { IconShelf(added, nav) }
            }
            items(categories.take(6), key = { "c-$it" }) { c ->
                val list = remember(mine, c) { mine.filter { c in it.categories }.sortedByDescending { it.updated } }
                SectionHeader(categoryLabel(c)) { nav.open(Route.Listing(categoryLabel(c), list)) }
                IconShelf(list.take(15), nav)
            }
            if (mine.isEmpty() && state.busy == null) {
                item {
                    Text(
                        "Katalog F-Droid belum termuat. Unduhan pertama cukup besar, sebaiknya pakai WiFi.",
                        style = T.body, color = K.Sub,
                        modifier = Modifier.padding(20.dp).clickable { app.catalog.refresh(true) },
                    )
                }
            }
        }
    }
}

@Composable
private fun Featured(list: List<StoreApp>, nav: Navigator) {
    if (list.isEmpty()) return
    val pager = rememberPagerState { list.size }
    HorizontalPager(pager, contentPadding = PaddingValues(horizontal = 20.dp), pageSpacing = 12.dp, modifier = Modifier.padding(top = 8.dp)) { page ->
        val item = list[page]
        Column(Modifier.bounceClick { nav.detail(item) }) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(18.dp))) {
                FacetBackdrop(item.name, Modifier.fillMaxSize())
                if (item.bannerUrl != null) {
                    AsyncImage(model = item.bannerUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    AppIcon(item.iconUrl, item.name, 88.dp, Modifier.align(Alignment.Center))
                }
            }
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(item.iconUrl, item.name, 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.name, style = T.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(item.summary.ifBlank { item.sourceLabel }, style = T.small, color = K.Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun IconShelf(list: List<StoreApp>, nav: Navigator, icon: Dp = 92.dp) {
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(list, key = { it.key }) { item ->
            Column(Modifier.width(icon).bounceClick { nav.detail(item) }) {
                AppIcon(item.iconUrl, item.name, icon)
                Spacer(Modifier.height(8.dp))
                Text(item.name, style = T.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val size = item.release?.files?.firstOrNull()?.size ?: 0L
                Text(if (size > 0) formatBytes(size) else item.sourceLabel, style = T.tiny, color = K.Muted, maxLines = 1)
            }
        }
    }
}

/** Daftar bernomor tiga baris per kolom, digeser ke samping. */
@Composable
private fun RankedColumns(list: List<StoreApp>, nav: Navigator) {
    val columns = remember(list) { list.chunked(3) }
    val pager = rememberPagerState { columns.size }
    HorizontalPager(pager, pageSize = PageSize.Fill, contentPadding = PaddingValues(end = 36.dp), verticalAlignment = Alignment.Top) { page ->
        Column {
            columns[page].forEachIndexed { i, item -> AppRow(item, { nav.detail(item) }, rank = page * 3 + i + 1) }
        }
    }
}

/** Sampul lebar untuk game itch.io. */
@Composable
private fun CoverShelf(list: List<StoreApp>, nav: Navigator) {
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(list, key = { it.key }) { item ->
            Column(Modifier.width(208.dp).bounceClick { nav.detail(item) }) {
                Box(Modifier.fillMaxWidth().aspectRatio(315f / 250f).clip(RoundedCornerShape(14.dp))) {
                    FacetBackdrop(item.name, Modifier.fillMaxSize())
                    AsyncImage(model = item.bannerUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Text(item.name, style = T.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                Text(
                    item.categories.firstOrNull() ?: item.author,
                    style = T.tiny, color = K.Muted, maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun ListScreen(title: String, apps: List<StoreApp>, padding: PaddingValues, nav: Navigator) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(R.drawable.ic_chevron_left, "Kembali", nav.back)
                Text(title, style = T.section, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val ranked = apps.none { it.source == SourceId.ITCH }
        itemsIndexed(apps, key = { _, it -> it.key }) { i, item ->
            AppRow(item, { nav.detail(item) }, rank = if (ranked) i + 1 else null)
        }
    }
}
