package com.nemotron.tv.update

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ScrollView
import com.google.gson.Gson
import com.nemotron.tv.BuildConfig
import com.nemotron.tv.data.SettingsStore
import com.nemotron.tv.data.model.UpdateInfo
import com.nemotron.tv.data.repo.PlaylistFetcher
import com.nemotron.tv.data.repo.Secrets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Update checker & kill switch (Section 4.10):
 * 1. show_maintenance -> layar maintenance penuh
 * 2. version_code > VERSION_CODE -> dialog update (forceUpdate menyembunyikan tombol tutup)
 * 3. show_notice -> dialog informasi sekali per version_code
 */
object UpdateChecker {

    private val gson = Gson()

    suspend fun fetch(): UpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val res = PlaylistFetcher.fetch(
                Secrets.generalClient(),
                BuildConfig.NEMOTRON_UPDATE_URL,
                PlaylistFetcher.DESKTOP_UA
            )
            if (res.ok) gson.fromJson(res.body, UpdateInfo::class.java) else null
        } catch (e: Exception) {
            null
        }
    }

    suspend fun fetchAndStore(): UpdateInfo? {
        val info = fetch()
        info?.let { SettingsStore.lastUpdateJson = gson.toJson(it) }
        return info
    }

    fun stored(context: Context): UpdateInfo? = try {
        SettingsStore.lastUpdateJson?.let { gson.fromJson(it, UpdateInfo::class.java) }
    } catch (e: Exception) {
        null
    }

    /** Tampilkan dialog sesuai prioritas. Return true bila maintenance tampil. */
    fun handle(activity: Activity, info: UpdateInfo?): Boolean {
        if (info == null) return false

        // 1. Maintenance
        if (info.showMaintenance) {
            showMaintenance(activity, info)
            return true
        }

        // 2. Update
        if (info.versionCode > BuildConfig.VERSION_CODE && !info.downloadUrl.isNullOrBlank()) {
            showUpdate(activity, info)
            return false
        }

        // 3. Notice sekali per version_code
        if (info.showNotice && SettingsStore.noticeShownVc != BuildConfig.VERSION_CODE) {
            showNotice(activity, info)
            SettingsStore.noticeShownVc = BuildConfig.VERSION_CODE
        }
        return false
    }

    private fun dialogContainer(activity: Activity): ViewGroup {
        return android.widget.FrameLayout(activity).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
    }

    private fun showMaintenance(activity: Activity, info: UpdateInfo) {
        val container = dialogContainer(activity)
        val layout = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 24), dp(activity, 24), dp(activity, 24), dp(activity, 16))
        }
        val title = TextView(activity).apply {
            text = info.maintenanceTitle ?: "Aplikasi Dalam Perbaikan"
            textSize = 22f
            setTextColor(0xFFFFFFFF.toInt())
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val message = TextView(activity).apply {
            text = info.maintenanceMessage ?: "Aplikasi sedang dalam pemeliharaan rutin. Silakan coba beberapa saat lagi."
            textSize = 15f
            setTextColor(0xFFA3A3A3.toInt())
            setPadding(0, dp(activity, 12), 0, 0)
        }
        val btn = Button(activity).apply {
            text = "KELUAR"
            background = null
            setTextColor(0xFFFFFFFF.toInt())
            gravity = android.view.Gravity.CENTER
            setOnClickListener {
                activity.finishAffinity()
            }
        }
        layout.addView(title)
        layout.addView(message)
        layout.addView(btn, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 48)).apply {
            topMargin = dp(activity, 24)
        })
        container.addView(layout)

        val dialog = androidx.appcompat.app.AlertDialog.Builder(activity, com.nemotron.tv.R.style.DialogTheme)
            .setView(container)
            .setCancelable(false)
            .create()
        dialog.show()
        dialog.window?.setLayout(dp(activity, 320), ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun showUpdate(activity: Activity, info: UpdateInfo) {
        val container = dialogContainer(activity)
        val layout = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 24), dp(activity, 24), dp(activity, 24), dp(activity, 16))
        }
        val title = TextView(activity).apply {
            text = info.message ?: "Pembaruan tersedia"
            textSize = 22f
            setTextColor(0xFFFFFFFF.toInt())
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val version = TextView(activity).apply {
            text = "Versi baru: ${info.versionName ?: "-"}"
            textSize = 15f
            setTextColor(0xFFA3A3A3.toInt())
            setPadding(0, dp(activity, 12), 0, 0)
        }
        val btnUpdate = Button(activity).apply {
            text = "PERBARUI SEKARANG"
            background = null
            setTextColor(0xFFFFFFFF.toInt())
            gravity = android.view.Gravity.CENTER
            setOnClickListener {
                Installer.downloadAndInstall(activity, info.downloadUrl!!)
            }
        }
        layout.addView(title)
        layout.addView(version)
        layout.addView(btnUpdate, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 48)).apply {
            topMargin = dp(activity, 16)
        })
        container.addView(layout)

        val builder = androidx.appcompat.app.AlertDialog.Builder(activity, com.nemotron.tv.R.style.DialogTheme)
            .setView(container)
            .setCancelable(!info.forceUpdate)
        if (!info.forceUpdate) {
            builder.setNegativeButton("TUTUP", null)
        }
        builder.create().show()
    }

    private fun showNotice(activity: Activity, info: UpdateInfo) {
        val container = dialogContainer(activity)
        val layout = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 24), dp(activity, 24), dp(activity, 24), dp(activity, 16))
        }
        val title = TextView(activity).apply {
            text = info.noticeTitle ?: "Peringatan"
            textSize = 22f
            setTextColor(0xFFFFFFFF.toInt())
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val message = TextView(activity).apply {
            text = info.noticeMessage ?: ""
            textSize = 15f
            setTextColor(0xFFA3A3A3.toInt())
            setPadding(0, dp(activity, 12), 0, 0)
        }
        layout.addView(title)
        if (message.text.isNotBlank()) layout.addView(message)
        val btn = Button(activity).apply {
            text = "OKE"
            background = null
            setTextColor(0xFFFFFFFF.toInt())
            gravity = android.view.Gravity.CENTER
        }
        layout.addView(btn, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 48)).apply {
            topMargin = dp(activity, 24)
        })
        container.addView(layout)

        val dialog = androidx.appcompat.app.AlertDialog.Builder(activity, com.nemotron.tv.R.style.DialogTheme)
            .setView(container)
            .setCancelable(false)
            .create()
        btn.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun dp(context: Context, v: Int): Int =
        (v * context.resources.displayMetrics.density).toInt()
}
