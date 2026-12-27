package com.kriova.store

import android.app.ActivityManager
import android.app.Application
import com.kriova.store.data.Catalog
import com.kriova.store.data.Downloads
import com.kriova.store.data.Installed
import com.kriova.store.data.Prefs
import com.kriova.store.glass.GlassShims
import com.kriova.store.install.InstallReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class KriovaApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    lateinit var prefs: Prefs
        private set
    lateinit var catalog: Catalog
        private set
    lateinit var installed: Installed
        private set
    lateinit var downloads: Downloads
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        val memory = ActivityManager.MemoryInfo()
        getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
        GlassShims.lowPower = memory.totalMem < 3_500_000_000L

        prefs = Prefs(this)
        installed = Installed(this)
        downloads = Downloads(this, prefs, installed, scope)
        downloads.cleanUp()
        InstallReceiver.listener = downloads
        catalog = Catalog(this, prefs, scope)
        scope.launch(Dispatchers.IO) { installed.checkForges(catalog, prefs.value.githubToken) }
    }

    companion object {
        lateinit var instance: KriovaApp
            private set
    }
}
