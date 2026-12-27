package com.kriova.store.ui

import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kriova.store.BuildConfig
import com.kriova.store.KriovaApp
import com.kriova.store.R
import com.kriova.store.core.Forges
import com.kriova.store.core.Rules
import com.kriova.store.core.StoreApp
import com.kriova.store.data.Record
import com.kriova.store.data.Stage
import com.kriova.store.data.Update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun YouScreen(padding: PaddingValues, nav: Navigator) {
    val store = KriovaApp.instance
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by store.prefs.state.collectAsState()
    val catalog by store.catalog.state.collectAsState()
    val records by store.installed.records.collectAsState()
    val forgeUpdates by store.installed.forgeUpdates.collectAsState()
    val tick by store.installed.tick.collectAsState()
    val tasks by store.downloads.tasks.collectAsState()

    val repoUpdates by produceState(emptyList<Update>(), catalog.repoApps, tick) {
        value = withContext(Dispatchers.IO) { store.installed.repoUpdates(catalog.repoApps) }
    }
    val updates = (forgeUpdates + repoUpdates).distinctBy { it.app.packageName ?: it.app.key }

    var checking by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf("") }
    var repo by remember { mutableStateOf("") }
    var github by remember { mutableStateOf(settings.githubToken) }
    var virusTotal by remember { mutableStateOf(settings.virusTotalKey) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "berkas.apk"
            store.downloads.scanFile(uri, name)
        }
    }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    fun checkUpdates() {
        if (checking) return
        checking = true
        store.catalog.refresh(true)
        scope.launch {
            withContext(Dispatchers.IO) { store.installed.checkForges(store.catalog, settings.githubToken) }
            checking = false
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item { Text("Kamu", style = T.screen, modifier = Modifier.padding(start = 20.dp, top = 16.dp)) }

        item { SectionHeader("Pembaruan (${updates.size})") }
        items(updates, key = { "u-" + it.app.key }) { update ->
            val task = tasks[update.app.key]
            AppRow(update.app.copy(summary = "${update.installedVersion} → ${update.release.version}"), { nav.detail(update.app) }) {
                when {
                    task?.stage == Stage.DOWNLOADING -> Text(
                        if (task.progress >= 0) "${(task.progress * 100).toInt()}%" else "…", style = T.title, color = K.Violet,
                    )
                    task?.active == true -> Text("Proses", style = T.small, color = K.Sub)
                    else -> PrimaryButton("Perbarui", {
                        val file = Rules.pickFile(update.release.files, Build.SUPPORTED_ABIS.toList())
                        if (task?.stage == Stage.REVIEW) store.downloads.showReport(update.app.key)
                        else if (task?.stage == Stage.CONFIRM) store.downloads.openConfirm(update.app.key)
                        else if (file != null) store.downloads.install(update.app, update.release, file)
                    })
                }
            }
        }
        item {
            SecondaryButton(
                if (checking) "Memeriksa…" else "Cek pembaruan", ::checkUpdates,
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }

        item { SectionHeader("Periksa berkas APK") }
        item {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Pilih APK dari penyimpanan untuk dipindai sebelum kamu memasangnya.", style = T.small, color = K.Sub)
                PrimaryButton("Pilih berkas", { picker.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth())
            }
        }

        if (records.isNotEmpty()) {
            item { SectionHeader("Dipasang lewat Kriova (${records.size})") }
            items(records, key = { "i-" + it.key }) { record ->
                val app = store.catalog.find(record.key) ?: record.toApp()
                AppRow(app.copy(summary = "Versi ${record.version}"), { nav.detail(app) })
            }
        }

        item { SectionHeader("Tambah dari tautan") }
        item {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(link, { link = it }, "https://github.com/pemilik/proyek")
                SecondaryButton("Buka", {
                    val target = Forges.fromUrl(link)
                    if (target == null) toast("Tautan GitHub, GitLab, atau Codeberg saja")
                    else nav.open(Route.Detail("${target.first.name.lowercase()}:${target.second}"))
                }, Modifier.fillMaxWidth())
            }
        }

        item { SectionHeader("Sumber") }
        items(settings.repos, key = { "s-" + it.id }) { r ->
            Toggle(r.name, r.url, r.enabled, {
                store.prefs.setRepoEnabled(r.id, it)
                if (it) store.catalog.refresh(false) else store.catalog.forget(r.id)
            }) {
                if (!r.builtIn) IconBtn(R.drawable.ic_trash, "Hapus repo", {
                    store.prefs.removeRepo(r.id)
                    store.catalog.forget(r.id)
                })
            }
        }
        item {
            Toggle("itch.io", "Game Android dari umpan RSS", settings.itch, {
                store.prefs.setItch(it)
                if (it) store.catalog.refresh(false)
            })
        }
        item {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(repo, { repo = it }, "Alamat repo F-Droid tambahan")
                SecondaryButton("Tambah repo", {
                    if (store.prefs.addRepo(repo)) {
                        if (!repo.contains("fingerprint=", true)) toast("Sidik jari akan dikunci saat pertama dimuat")
                        repo = ""
                        store.catalog.refresh(false)
                    } else {
                        toast("Alamat harus https dan belum terdaftar")
                    }
                }, Modifier.fillMaxWidth())
            }
        }

        item { SectionHeader("Kunci (opsional)") }
        item {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Token GitHub menaikkan batas dari 60 permintaan per jam. Buat token tanpa izin apa pun.", style = T.small, color = K.Sub)
                Field(github, { github = it }, "Token GitHub", secret = true)
                Text("Kunci VirusTotal menambah pemeriksaan hash. Berkasmu tidak diunggah.", style = T.small, color = K.Sub)
                Field(virusTotal, { virusTotal = it }, "Kunci API VirusTotal", secret = true)
                SecondaryButton("Simpan", {
                    store.prefs.setTokens(github, virusTotal)
                    toast("Tersimpan")
                }, Modifier.fillMaxWidth())
            }
        }

        item { SectionHeader("Tentang") }
        item {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Kriova Store ${BuildConfig.VERSION_NAME}", style = T.title)
                Text("Perangkat lunak bebas, lisensi GPL-3.0.", style = T.small, color = K.Sub)
                Text("Navigasi kaca dari Mivio, Mochy Music, dan LiquidGlass. Font Figtree (OFL).", style = T.small, color = K.Muted)
                Text(
                    "Verifikasi developer Android akan meluas pada 2027. Aplikasi dari developer yang tidak terdaftar " +
                        "mungkin hanya bisa dipasang lewat \"advanced flow\" di Opsi Developer.",
                    style = T.small, color = K.Muted,
                )
                Text(
                    "Panduan verifikasi developer", style = T.small, color = K.Violet,
                    modifier = Modifier.clickable { openUrl(context, "https://developer.android.com/developer-verification") }.padding(vertical = 6.dp),
                )
            }
        }
    }
}

private fun Record.toApp() = StoreApp(
    key = key, source = source, name = name, iconUrl = iconUrl.ifBlank { null }, isGame = isGame, packageName = packageName,
)

@Composable
private fun Field(value: String, onChange: (String) -> Unit, hint: String, secret: Boolean = false) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(K.Surface2).padding(14.dp)) {
        if (value.isEmpty()) Text(hint, color = K.Muted, maxLines = 1)
        BasicTextField(
            value = value, onValueChange = onChange, singleLine = true,
            textStyle = T.body.copy(color = Color.White), cursorBrush = SolidColor(K.Violet),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Toggle(title: String, detail: String, on: Boolean, change: (Boolean) -> Unit, extra: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = T.title)
            Text(detail, style = T.tiny, color = K.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        extra()
        Spacer(Modifier.width(8.dp))
        Switch(on, change, colors = SwitchDefaults.colors(checkedTrackColor = K.Violet, uncheckedTrackColor = K.Surface2))
    }
}
