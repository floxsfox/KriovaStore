package com.kriova.store.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kriova.store.KriovaApp
import com.kriova.store.R
import com.kriova.store.core.Curated
import com.kriova.store.core.Forges
import com.kriova.store.core.Itch
import com.kriova.store.core.SourceId
import com.kriova.store.core.StoreApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val forgeSources = listOf(SourceId.GITHUB, SourceId.GITLAB, SourceId.CODEBERG)

@Composable
fun SearchScreen(padding: PaddingValues, nav: Navigator) {
    val app = KriovaApp.instance
    val state by app.catalog.state.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(0) } // 0 semua, 1 game, 2 aplikasi
    var remote by remember { mutableStateOf<List<StoreApp>>(emptyList()) }
    var searched by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var errors by remember { mutableStateOf<List<String>>(emptyList()) }
    var job by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current

    val q = query.trim()
    val local = remember(q, state.repoApps, state.itch) {
        if (q.length < 2) emptyList() else {
            (state.repoApps + Curated.apps + Curated.games + state.itch.values.flatten().distinctBy { it.key })
                .filter { it.name.contains(q, true) || it.summary.contains(q, true) || it.packageName?.contains(q, true) == true }
                .sortedBy {
                    when {
                        it.name.equals(q, true) -> 0
                        it.name.startsWith(q, true) -> 1
                        it.name.contains(q, true) -> 2
                        else -> 3
                    }
                }
                .take(60)
        }
    }
    val link = remember(q) { Forges.fromUrl(q) }

    fun searchForges() {
        if (q.length < 2) return
        focus.clearFocus()
        job?.cancel()
        searched = q
        busy = true
        errors = emptyList()
        remote = emptyList()
        job = scope.launch {
            val results = withContext(Dispatchers.IO) {
                coroutineScope {
                    forgeSources.map { source ->
                        async { source to runCatching { Forges.search(source, q, app.prefs.value.githubToken) } }
                    }.awaitAll()
                }
            }
            val found = results.flatMap { it.second.getOrDefault(emptyList()) }.sortedByDescending { it.stars }
            app.catalog.remember(found)
            remote = found
            errors = results.mapNotNull { (source, r) -> r.exceptionOrNull()?.let { "${source.label}: ${it.message}" } }
            busy = false
        }
    }

    fun visible(list: List<StoreApp>) = list.filter { kind == 0 || it.isGame == (kind == 1) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(16.dp)).background(K.Surface2).padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Ic(R.drawable.ic_search, tint = K.Sub, size = 22.dp)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
                    if (query.isEmpty()) Text("Nama, paket, atau tautan repo", color = K.Muted)
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = T.body.copy(color = androidx.compose.ui.graphics.Color.White),
                        cursorBrush = SolidColor(K.Violet),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { searchForges() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) IconBtn(R.drawable.ic_close, "Hapus", { query = ""; remote = emptyList(); searched = "" })
            }
        }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Chip("Semua", kind == 0) { kind = 0 } }
                item { Chip("Game", kind == 1) { kind = 1 } }
                item { Chip("Aplikasi", kind == 2) { kind = 2 } }
            }
        }
        if (link != null) {
            item {
                PrimaryButton("Buka ${link.second} di ${link.first.label}", {
                    nav.open(Route.Detail("${link.first.name.lowercase()}:${link.second}"))
                }, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp))
            }
        }
        if (q.length >= 2 && link == null) {
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (searched != q) PrimaryButton("Cari di GitHub, GitLab, Codeberg", { searchForges() }, Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton("Cari di itch.io", { nav.open(Route.Browser(Itch.searchUrl(q), null)) }, Modifier.weight(1f))
                        SecondaryButton("Buka Uptodown", { nav.open(Route.Browser(UPTODOWN_HOME, null)) }, Modifier.weight(1f))
                    }
                }
            }
        }
        val here = visible(local)
        if (here.isNotEmpty()) {
            item { SectionHeader("Di katalog") }
            items(here, key = { "l-" + it.key }) { AppRow(it, { nav.detail(it) }) }
        }
        if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(20.dp), color = K.Violet, trackColor = K.Surface2) }
        items(errors) { Text(it, style = T.small, color = K.Warn, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
        val there = if (searched == q) visible(remote) else emptyList()
        if (there.isNotEmpty()) {
            item { SectionHeader("Dari repositori kode") }
            items(there, key = { "r-" + it.key }) { AppRow(it, { nav.detail(it) }) }
        }
        if (q.isEmpty()) {
            item { SectionHeader("Sumber lain") }
            item {
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Jelajahi game Android di itch.io", { nav.open(Route.Browser("https://itch.io/games/platform-android", null)) }, Modifier.fillMaxWidth())
                    SecondaryButton("Jelajahi Uptodown", { nav.open(Route.Browser(UPTODOWN_HOME, null)) }, Modifier.fillMaxWidth())
                    Text(
                        "Uptodown berisi banyak aplikasi tertutup. Berkas dari sana tetap dipindai sebelum dipasang.",
                        style = T.small, color = K.Muted,
                    )
                }
            }
        }
    }
}

const val UPTODOWN_HOME = "https://id.uptodown.com/android"
