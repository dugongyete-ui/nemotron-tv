package com.nemotron.tv.ui

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nemotron.tv.data.SettingsStore
import com.nemotron.tv.data.repo.EpgRepository

/** Worker refresh EPG tiap 6 jam + manual pull-to-refresh (Section 4.9). */
class EpgWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            EpgRepository.refresh(applicationContext, SettingsStore.customEpgUrl)
            Result.success()
        } catch (e: Exception) {
            Result.success()
        }
    }
}
