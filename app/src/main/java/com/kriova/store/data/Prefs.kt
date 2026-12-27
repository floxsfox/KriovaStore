package com.kriova.store.data

import android.content.Context
import com.kriova.store.core.DEFAULT_REPOS
import com.kriova.store.core.RepoConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Settings(
    val githubToken: String = "",
    val virusTotalKey: String = "",
    val itch: Boolean = true,
    val repos: List<RepoConfig> = DEFAULT_REPOS,
)

class Prefs(context: Context) {
    private val p = context.getSharedPreferences("kriova", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state = _state.asStateFlow()
    val value: Settings get() = _state.value

    private fun read(): Settings {
        val disabled = p.getStringSet("repoOff", emptySet()).orEmpty()
        val pins = DEFAULT_REPOS.map { it.copy(enabled = it.id !in disabled) }
        val custom = p.getString("repos", "").orEmpty().lines().mapNotNull { line ->
            val f = line.split('\t')
            if (f.size < 4) null else RepoConfig(f[0], f[1], f[2], p.getString("pin_${f[0]}", f[3]).orEmpty(), enabled = f[0] !in disabled)
        }
        return Settings(
            githubToken = p.getString("ghToken", "").orEmpty(),
            virusTotalKey = p.getString("vtKey", "").orEmpty(),
            itch = p.getBoolean("itch", true),
            repos = pins + custom,
        )
    }

    private fun save(edit: android.content.SharedPreferences.Editor.() -> Unit) {
        p.edit().apply(edit).apply()
        _state.value = read()
    }

    fun setTokens(github: String, virusTotal: String) = save {
        putString("ghToken", github.trim())
        putString("vtKey", virusTotal.trim())
    }

    fun setItch(on: Boolean) = save { putBoolean("itch", on) }

    fun setRepoEnabled(id: String, on: Boolean) = save {
        val off = p.getStringSet("repoOff", emptySet()).orEmpty().toMutableSet()
        if (on) off.remove(id) else off.add(id)
        putStringSet("repoOff", off)
    }

    /** Kunci sidik jari repo tambahan saat pertama kali dipakai. */
    fun pin(id: String, fingerprint: String) = save { putString("pin_$id", fingerprint) }

    /** Menerima alamat dengan atau tanpa ?fingerprint=... Mengembalikan false bila alamat tidak sah. */
    fun addRepo(input: String): Boolean {
        val url = input.trim().substringBefore('?').trimEnd('/')
        if (!url.startsWith("https://") || url.any { it.isWhitespace() }) return false
        if (value.repos.any { it.url == url }) return false
        val fingerprint = Regex("(?i)fingerprint=([0-9a-f]{64})").find(input)?.groupValues?.get(1)?.lowercase().orEmpty()
        val name = url.removePrefix("https://").substringBefore('/')
        val id = "c" + url.hashCode().toUInt().toString(16)
        val line = listOf(id, name, url, fingerprint).joinToString("\t")
        save { putString("repos", (p.getString("repos", "").orEmpty().lines().filter { it.isNotBlank() } + line).joinToString("\n")) }
        return true
    }

    fun removeRepo(id: String) = save {
        putString("repos", p.getString("repos", "").orEmpty().lines().filter { it.isNotBlank() && it.substringBefore('\t') != id }.joinToString("\n"))
        remove("pin_$id")
    }
}
