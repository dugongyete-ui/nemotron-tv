package com.nemotron.tv

import android.app.Application
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.nemotron.tv.data.SettingsStore
import com.nemotron.tv.data.repo.LogoResolver
import com.nemotron.tv.player.StandbyManager
import com.nemotron.tv.update.UpdateWorker
import com.nemotron.tv.ui.EpgWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class App : Application() {

    override fun onCreate() {
        super.onCreate()
        SettingsStore.init(this)
        LogoResolver.loadIndex(this)

        // Preload video standby sekali (Section 4.11.4)
        CoroutineScope(Dispatchers.IO).launch {
            StandbyManager.preload(this@App)
        }

        scheduleWork()
    }

    private fun scheduleWork() {
        val wm = WorkManager.getInstance(this)

        // Cek update tiap 12 jam (Section 4.10)
        wm.enqueueUniquePeriodicWork(
            "nemotron_update_check",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<UpdateWorker>(12, TimeUnit.HOURS).build()
        )
        wm.enqueueUniqueWork(
            "nemotron_update_boot_check",
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<UpdateWorker>().build()
        )

        // Refresh EPG tiap 6 jam (Section 4.9)
        wm.enqueueUniquePeriodicWork(
            "nemotron_epg_refresh",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<EpgWorker>(6, TimeUnit.HOURS).build()
        )
    }
}
