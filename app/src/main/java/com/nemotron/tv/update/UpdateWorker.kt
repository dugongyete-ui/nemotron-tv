package com.nemotron.tv.update

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nemotron.tv.data.SettingsStore

/** Worker cek update tiap 12 jam + saat app start (Section 4.10). */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            UpdateChecker.fetchAndStore()
            Result.success()
        } catch (e: Exception) {
            Result.success()
        }
    }
}
