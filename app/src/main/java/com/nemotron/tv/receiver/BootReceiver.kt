package com.nemotron.tv.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.nemotron.tv.update.UpdateWorker

/** BootReceiver opsional: cek update setelah boot (Section 10). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            try {
                WorkManager.getInstance(context).enqueueUniqueWork(
                    "nemotron_update_boot_check",
                    ExistingWorkPolicy.KEEP,
                    OneTimeWorkRequestBuilder<UpdateWorker>().build()
                )
            } catch (e: Exception) {
                // WorkManager belum siap: abaikan
            }
        }
    }
}
