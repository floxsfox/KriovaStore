package com.kriova.store.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.kriova.store.KriovaApp
import com.kriova.store.data.Stage
import com.kriova.store.scan.Level

/** Hasil pemeriksaan keamanan sebuah berkas, dengan pilihan memasang atau membuang. */
@Composable
fun ScanSheet() {
    val store = KriovaApp.instance
    val context = LocalContext.current
    val key by store.downloads.review.collectAsState()
    val tasks by store.downloads.tasks.collectAsState()
    val current = key ?: return
    val task = tasks[current] ?: return
    var insist by remember(current) { mutableStateOf(false) }

    BackHandler { store.downloads.closeReport() }
    val rise = remember(current) { Animatable(1f) }
    LaunchedEffect(current) { rise.animateTo(0f, tween(260, easing = FastOutSlowInEasing)) }

    Box(Modifier.fillMaxSize()) {
        // tirai gelap; ketuk untuk menutup
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f))
                .pointerInput(Unit) { detectTapGestures { store.downloads.closeReport() } },
        )
        Column(
            Modifier.align(Alignment.BottomCenter)
                .statusBarsPadding()
                .fillMaxWidth()
                .graphicsLayer { translationY = size.height * rise.value }
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(K.Surface)
                // menelan ketukan supaya tidak tembus ke tirai
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(start = 22.dp, end = 22.dp, top = 22.dp)
                .navigationBarsPadding(),
        ) {
            val report = task.report
            if (report == null) {
                Row(Modifier.padding(vertical = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (task.stage == Stage.FAILED) {
                        Text(task.message, color = K.Danger)
                    } else {
                        CircularProgressIndicator(Modifier.size(26.dp), color = K.Violet, strokeWidth = 3.dp)
                        Spacer(Modifier.width(16.dp))
                        Text("Memeriksa ${task.app.name}", style = T.title)
                    }
                }
                return@Column
            }
            val (title, color) = when (report.level) {
                Level.SAFE -> "Tidak ada temuan mencurigakan" to K.Safe
                Level.CAUTION -> "Perlu diperhatikan" to K.Warn
                Level.DANGER -> "Berbahaya" to K.Danger
            }
            Text(title, style = T.screen.copy(fontSize = T.section.fontSize * 1.15f), color = color)
            Text(
                listOfNotNull(task.app.name, report.versionName.ifBlank { null }, report.packageName).joinToString("  ·  "),
                style = T.small, color = K.Sub,
            )
            Spacer(Modifier.height(14.dp))
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                report.findings.forEach { f ->
                    Row {
                        Box(
                            Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape)
                                .background(if (f.level >= 2) K.Danger else if (f.level == 1) K.Warn else K.Muted),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(f.title, style = T.title)
                            Text(f.detail, style = T.small, color = K.Sub)
                        }
                    }
                }
                Column(Modifier.clip(RoundedCornerShape(10.dp)).background(K.Surface2).fillMaxWidth().padding(12.dp)) {
                    Text("SHA-256", style = T.tiny, color = K.Muted)
                    SelectionContainer { Text(report.sha256, style = T.tiny.copy(fontFamily = FontFamily.Monospace)) }
                }
                Text("Pemeriksaan ini mencari tanda bahaya yang umum. Hasil bersih bukan jaminan aplikasinya aman.", style = T.tiny, color = K.Muted)
            }
            if (task.message.isNotBlank()) Text(task.message, style = T.small, color = K.Warn, modifier = Modifier.padding(top = 10.dp))

            fun discard() = store.downloads.cancel(current)
            fun approve() {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
                } else {
                    store.downloads.approve(current)
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    report.blocked -> PrimaryButton("Hapus berkas", ::discard, Modifier.weight(1f), color = K.Danger)
                    report.level == Level.DANGER -> {
                        SecondaryButton("Tetap pasang", { insist = true }, Modifier.weight(1f))
                        PrimaryButton("Hapus berkas", ::discard, Modifier.weight(1f), color = K.Danger)
                    }
                    else -> {
                        SecondaryButton(if (task.scanOnly) "Hapus" else "Batal", ::discard, Modifier.weight(1f))
                        PrimaryButton("Pasang", ::approve, Modifier.weight(1f))
                    }
                }
            }
            if (insist) {
                AlertDialog(
                    onDismissRequest = { insist = false },
                    title = { Text("Yakin memasang?") },
                    text = { Text("Berkas ini ditandai berbahaya. Aplikasi seperti ini bisa mencuri data atau uang.") },
                    confirmButton = { TextButton({ insist = false; approve() }) { Text("Saya tanggung risikonya", color = K.Danger) } },
                    dismissButton = { TextButton({ insist = false }) { Text("Batal") } },
                )
            }
        }
    }
}
