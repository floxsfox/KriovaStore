package com.kriova.store.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.kriova.store.KriovaApp
import com.kriova.store.R
import com.kriova.store.core.Forges
import com.kriova.store.core.Release
import com.kriova.store.core.Rules
import com.kriova.store.core.SourceId
import com.kriova.store.core.StoreApp
import com.kriova.store.data.Stage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val antiFeatureNames = mapOf(
    "Ads" to "Menampilkan iklan",
    "Tracking" to "Melacak atau mengirim data aktivitas",
    "NonFreeNet" to "Bergantung pada layanan jaringan tertutup",
    "NonFreeAdd" to "Menawarkan tambahan tidak bebas",
    "NonFreeDep" to "Butuh komponen tidak bebas",
    "NonFreeAssets" to "Berisi aset tidak bebas",
    "UpstreamNonFree" to "Versi asli mengandung bagian tidak bebas",
    "KnownVuln" to "Punya celah keamanan yang diketahui",
    "NoSourceSince" to "Kode sumber tidak lagi tersedia",
    "DisabledAlgorithm" to "Memakai tanda tangan lama yang lemah",
    "NSFW" to "Konten dewasa",
)

fun openUrl(context: Context, url: String) {
    if (url.startsWith("https://") || url.startsWith("http://")) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { Toast.makeText(context, "Tidak ada aplikasi untuk membuka tautan", Toast.LENGTH_SHORT).show() }
    }
}

@Composable
fun DetailScreen(key: String, padding: PaddingValues, nav: Navigator) {
    val store = KriovaApp.instance
    val context = LocalContext.current
    var app by remember(key) { mutableStateOf(store.catalog.find(key)) }
    var release by remember(key) { mutableStateOf(app?.release) }
    var error by remember(key) { mutableStateOf<String?>(null) }
    var loading by remember(key) { mutableStateOf(false) }
    var attempt by remember(key) { mutableIntStateOf(0) }

    LaunchedEffect(key, attempt) {
        val source = SourceId.entries.firstOrNull { it.name.equals(key.substringBefore(':'), true) }
        if (source != SourceId.GITHUB && source != SourceId.GITLAB && source != SourceId.CODEBERG) return@LaunchedEffect
        loading = true
        error = null
        val path = key.substringAfter(':')
        val token = store.prefs.value.githubToken
        withContext(Dispatchers.IO) {
            runCatching {
                // entri redaksi belum punya bintang dan lisensi, jadi lengkapi dari API
                if (app == null || app?.stars == 0) {
                    Forges.repo(source, path, token)?.let { fresh ->
                        val old = app
                        app = if (old == null) fresh else fresh.copy(
                            name = old.name, summary = old.summary, isGame = old.isGame,
                            iconUrl = old.iconUrl ?: fresh.iconUrl,
                        )
                        app?.let { store.catalog.remember(listOf(it)) }
                    }
                }
                release = Forges.latestRelease(source, path, token)
            }.onFailure { error = it.message ?: "Gagal memuat" }
        }
        loading = false
    }

    val current = app
    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(R.drawable.ic_chevron_left, "Kembali", nav.back)
            Spacer(Modifier.weight(1f))
            if (current != null && current.pageUrl.isNotBlank()) {
                IconBtn(R.drawable.ic_share, "Bagikan", {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, current.pageUrl)
                    context.startActivity(Intent.createChooser(send, current.name))
                })
                IconBtn(R.drawable.ic_external, "Buka halaman sumber", { openUrl(context, current.pageUrl) })
            }
        }
        if (current == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (loading) CircularProgressIndicator(color = K.Violet)
                else Text(error ?: "Aplikasi tidak ditemukan", color = K.Sub, textAlign = TextAlign.Center, modifier = Modifier.padding(32.dp))
            }
            return@Column
        }
        DetailBody(current, release, loading, error, { attempt++ }, padding.calculateBottomPadding(), nav)
    }
}

@Composable
private fun DetailBody(
    app: StoreApp,
    release: Release?,
    loading: Boolean,
    error: String?,
    retry: () -> Unit,
    bottom: androidx.compose.ui.unit.Dp,
    nav: Navigator,
) {
    val context = LocalContext.current
    val file = remember(release) { release?.let { Rules.pickFile(it.files, Build.SUPPORTED_ABIS.toList()) } }
    var expanded by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom)) {
        item {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app.iconUrl, app.name, 84.dp)
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(app.name, style = T.screen.copy(fontSize = T.section.fontSize * 1.2f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(app.author.ifBlank { app.sourceLabel }, style = T.title, color = K.Sky, maxLines = 1)
                    Text(if (app.isGame) "Game" else "Aplikasi", style = T.small, color = K.Muted)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Stat("Sumber", app.sourceLabel)
                Line()
                Stat("Ukuran", file?.size?.let(::formatBytes) ?: "-")
                Line()
                Stat("Versi", release?.version.orEmpty().ifBlank { "-" })
                Line()
                if (app.stars > 0) Stat("Bintang", app.stars.toString()) else Stat("Lisensi", app.license.ifBlank { "-" })
            }
        }
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Actions(app, release, nav)
                if (loading) {
                    Text("Mencari rilis terbaru", style = T.small, color = K.Sub, modifier = Modifier.padding(top = 8.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp), color = K.Violet, trackColor = K.Surface2)
                }
                if (error != null) {
                    Text(error, style = T.small, color = K.Warn, modifier = Modifier.clickable(onClick = retry).padding(vertical = 8.dp))
                }
                if (!loading && error == null && app.isForge && file == null) {
                    Text("Tidak ada APK yang cocok di rilis proyek ini.", style = T.small, color = K.Sub, modifier = Modifier.padding(top = 8.dp))
                }
                if (release?.prerelease == true) {
                    Text("Ini versi pra-rilis.", style = T.small, color = K.Warn, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        if (app.screenshots.isNotEmpty() || app.source == SourceId.ITCH) {
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(app.screenshots.ifEmpty { listOfNotNull(app.bannerUrl) }) { url ->
                        AsyncImage(
                            model = url, contentDescription = null, contentScale = ContentScale.Fit,
                            modifier = Modifier.height(if (app.source == SourceId.ITCH) 220.dp else 340.dp)
                                .clip(RoundedCornerShape(12.dp)).background(K.Surface),
                        )
                    }
                }
            }
        }
        if (app.description.isNotBlank() || app.summary.isNotBlank()) {
            item {
                SectionHeader("Tentang")
                Column(Modifier.padding(horizontal = 20.dp).animateContentSize().clickable { expanded = !expanded }) {
                    Text(
                        app.description.ifBlank { app.summary }, style = T.body, color = K.Sub,
                        maxLines = if (expanded) Int.MAX_VALUE else 5, overflow = TextOverflow.Ellipsis,
                    )
                    Text(if (expanded) "Ringkas" else "Selengkapnya", style = T.small, color = K.Violet, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        if (!release?.notes.isNullOrBlank()) {
            item {
                SectionHeader("Yang baru")
                Text(
                    release?.notes.orEmpty(), style = T.body, color = K.Sub, maxLines = 10, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
        item {
            SectionHeader("Keamanan")
            SafetyCard(app, file?.sha256, file?.signers.orEmpty())
        }
        item {
            SectionHeader("Rincian")
            Column(Modifier.padding(horizontal = 20.dp)) {
                app.packageName?.let { Info("Paket", it) }
                Info("Lisensi", app.license.ifBlank { "Tidak disebutkan" })
                Info("Diperbarui", formatDate(release?.date?.takeIf { it > 0 } ?: app.updated))
                if (app.categories.isNotEmpty()) Info("Kategori", app.categories.joinToString { categoryLabel(it) })
                if (app.sourceUrl.isNotBlank()) {
                    Text("Lihat kode sumber", style = T.title, color = K.Violet, modifier = Modifier.clickable { openUrl(context, app.sourceUrl) }.padding(vertical = 12.dp))
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Stat(label: String, value: String) {
    Column(Modifier.weight(1f).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = T.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = T.tiny, color = K.Muted)
    }
}

@Composable
private fun Line() = Box(Modifier.width(1.dp).height(26.dp).background(K.Divider))

@Composable
private fun Info(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, style = T.body, color = K.Muted, modifier = Modifier.width(104.dp))
        Text(value, style = T.body, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun Actions(app: StoreApp, release: Release?, nav: Navigator) {
    val store = KriovaApp.instance
    val context = LocalContext.current
    val tasks by store.downloads.tasks.collectAsState()
    val tick by store.installed.tick.collectAsState()
    val records by store.installed.records.collectAsState()
    val task = tasks[app.key]
    val file = release?.let { Rules.pickFile(it.files, Build.SUPPORTED_ABIS.toList()) }
    val pkg = app.packageName ?: records.firstOrNull { it.key == app.key }?.packageName
    val installed = remember(pkg, tick) { store.installed.info(pkg) }
    val record = records.firstOrNull { it.key == app.key }

    val hasUpdate = installed != null && release != null && when {
        release.versionCode > 0 -> release.versionCode > installed.longVersionCode
        record != null -> Rules.compareVersions(release.version, record.version) > 0
        else -> false
    }

    fun start() {
        if (release != null && file != null) store.downloads.install(app, release, file)
    }

    when {
        task != null && (task.stage == Stage.DOWNLOADING || task.stage == Stage.SCANNING || task.stage == Stage.INSTALLING) -> {
            val text = when (task.stage) {
                Stage.DOWNLOADING -> if (task.progress >= 0) "Mengunduh ${(task.progress * 100).toInt()}%" else "Mengunduh"
                Stage.SCANNING -> "Memeriksa keamanan"
                else -> "Memasang"
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(text, style = T.title)
                    Spacer(Modifier.height(8.dp))
                    if (task.progress >= 0) {
                        LinearProgressIndicator({ task.progress }, Modifier.fillMaxWidth(), color = K.Violet, trackColor = K.Surface2)
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth(), color = K.Sky, trackColor = K.Surface2)
                    }
                }
                if (task.stage != Stage.INSTALLING) IconBtn(R.drawable.ic_close, "Batalkan", { store.downloads.cancel(app.key) })
            }
        }
        task?.stage == Stage.REVIEW -> PrimaryButton("Lihat hasil pemeriksaan", { store.downloads.showReport(app.key) }, Modifier.fillMaxWidth())
        task?.stage == Stage.CONFIRM -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Batal", { store.downloads.cancel(app.key) }, Modifier.weight(1f))
            PrimaryButton("Konfirmasi pasang", { store.downloads.openConfirm(app.key) }, Modifier.weight(1f))
        }
        else -> Column {
            if (task?.stage == Stage.FAILED) {
                Text(task.message, style = T.small, color = K.Danger, modifier = Modifier.padding(bottom = 8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (installed != null) {
                    SecondaryButton("Copot", {
                        context.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${installed.packageName}")))
                    }, Modifier.weight(1f))
                    if (hasUpdate && file != null) {
                        PrimaryButton("Perbarui", ::start, Modifier.weight(1f))
                    } else {
                        PrimaryButton("Buka", {
                            val launch = context.packageManager.getLaunchIntentForPackage(installed.packageName)
                            if (launch != null) context.startActivity(launch)
                            else Toast.makeText(context, "Aplikasi ini tidak punya layar utama", Toast.LENGTH_SHORT).show()
                        }, Modifier.weight(1f))
                    }
                } else if (app.source == SourceId.ITCH) {
                    PrimaryButton(
                        if (app.price.isBlank()) "Unduh di itch.io" else "Beli di itch.io (${app.price})",
                        { nav.open(Route.Browser(app.pageUrl, app)) }, Modifier.weight(1f),
                    )
                } else if (file != null) {
                    PrimaryButton("Pasang", ::start, Modifier.weight(1f))
                } else if (app.pageUrl.isNotBlank()) {
                    SecondaryButton("Buka halaman proyek", { openUrl(context, app.pageUrl) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SafetyCard(app: StoreApp, sha256: String?, signers: List<String>) {
    var all by remember { mutableStateOf(false) }
    Column(
        Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(K.Surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ic(R.drawable.ic_shield, tint = K.Sky, size = 22.dp)
            Spacer(Modifier.width(10.dp))
            Text("Setiap unduhan dipindai sebelum dipasang", style = T.title)
        }
        Text(
            when (app.source) {
                SourceId.FDROID -> "Dibangun dari kode sumber dan dicatat di indeks F-Droid yang tanda tangannya sudah diperiksa."
                SourceId.REPO -> "Berasal dari repo bertanda tangan. Pembuat repo ini yang menjamin isinya, bukan F-Droid."
                SourceId.ITCH -> "Diunggah langsung oleh pembuat game. itch.io tidak selalu memeriksa berkasnya."
                else -> "Diunggah oleh pemilik proyek di halaman rilis. Kriova tidak membangunnya dari kode sumber."
            },
            style = T.small, color = K.Sub,
        )
        app.antiFeatures.forEach { Text("• " + (antiFeatureNames[it] ?: it), style = T.small, color = K.Warn) }
        if (sha256 != null) Text("Sidik jari berkas tersedia untuk dicocokkan", style = T.small, color = K.Safe)
        signers.firstOrNull()?.let { Text("Penanda tangan ${it.take(16)}…", style = T.tiny, color = K.Muted) }
        if (app.permissions.isNotEmpty()) {
            val names = app.permissions.map { it.substringAfterLast('.').replace('_', ' ').lowercase() }.distinct()
            Text("${names.size} izin diminta", style = T.title, modifier = Modifier.clickable { all = !all }.padding(top = 4.dp))
            Text(
                names.joinToString(", "), style = T.small, color = K.Muted,
                maxLines = if (all) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { all = !all },
            )
        }
    }
}
