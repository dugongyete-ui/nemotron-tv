package com.nemotron.tv.update

import android.app.Activity
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.core.content.FileProvider
import java.io.File

/**
 * Installer: unduh APK via DownloadManager lalu install via FileProvider
 * (Section 4.10, membutuhkan REQUEST_INSTALL_PACKAGES).
 */
object Installer {

    private const val DOWNLOAD_ID_KEY = "nemotron_update_download_id"

    fun downloadAndInstall(activity: Activity, url: String) {
        val dm = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val request = DownloadManager.Request(Uri.parse(url)).apply {
            setTitle("Nemotron TV APK")
            setDescription("Mengunduh pembaruan Nemotron TV")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalFilesDir(activity, Environment.DIRECTORY_DOWNLOADS, "nemotron-tv-update.apk")
            setAllowedOverMetered(true)
            setAllowedOverRoaming(true)
        }
        val id = dm.enqueue(request)
        activity.getSharedPreferences("nemotron_settings", Context.MODE_PRIVATE)
            .edit().putLong(DOWNLOAD_ID_KEY, id).apply()

        val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val doneId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
                if (doneId == id) {
                    context.unregisterReceiver(this)
                    install(context, doneId)
                }
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(
            activity.applicationContext,
            receiver,
            filter,
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    private fun install(context: Context, downloadId: Long) {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val query = DownloadManager.Query().setFilterById(downloadId)
        val cursor = dm.query(query)
        if (cursor == null || !cursor.moveToFirst()) {
            cursor?.close()
            return
        }
        val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
        if (status != DownloadManager.STATUS_SUCCESSFUL) {
            cursor.close()
            return
        }
        val uriIndex = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI)
        val localUri = if (uriIndex >= 0) cursor.getString(uriIndex) else null
        cursor.close()

        val file = localUri?.let { Uri.parse(it).path?.let { p -> File(p) } }
        if (file == null || !file.exists()) return

        val contentUri: Uri = if (Build.VERSION.SDK_INT >= 24) {
            FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        } else {
            Uri.fromFile(file)
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            // izin install belum diberikan: Android akan menampilkan dialog sistem
            try {
                context.startActivity(
                    Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                        .setData(Uri.parse("package:" + context.packageName))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (ignored: Exception) {
            }
        }
    }
}
