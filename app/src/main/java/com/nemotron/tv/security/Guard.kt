package com.nemotron.tv.security

import android.app.Activity
import android.os.Build
import com.nemotron.tv.data.SettingsStore

/**
 * Anti-tamper ringan (Section 8): debugger, root, Frida, Xposed.
 * Bila terdeteksi: dialog peringatan + matikan sumber adult. Tidak crash.
 */
object Guard {

    @Volatile
    var unsafeDetected: Boolean = false
        private set

    fun check(): Boolean {
        val detected = isDebuggerAttached() || isRooted() || isFridaOrXposedPresent()
        if (detected) {
            unsafeDetected = true
            SettingsStore.adultModeEnabled = false
        }
        return detected
    }

    fun isDebuggerAttached(): Boolean {
        return android.os.Debug.isDebuggerConnected() || android.os.Debug.waitingForDebugger()
    }

    fun isRooted(): Boolean {
        return try {
            val paths = listOf(
                "/system/bin/su", "/system/xbin/su", "/sbin/su", "/system/sd/xbin/su",
                "/data/local/xbin/su", "/data/local/bin/su", "/data/local/su",
                "/system/bin/.ext/.su", "/system/usr/we-need-root/su", "/su/bin/su",
                "/system/etc/init.d/99SuperSUDaemon", "/dev/com.koushikdutta.superuser.daemon",
                "/system/xbin/busybox", "/system/bin/magisk", "/sbin/magisk",
                "/data/adb/magisk", "/data/magisk", "/system/app/Magisk.apk"
            )
            paths.any { java.io.File(it).exists() } ||
                Build.TAGS?.contains("test-keys") == true
        } catch (e: Exception) {
            false
        }
    }

    fun isFridaOrXposedPresent(): Boolean {
        val frida = try {
            java.net.Socket().use { socket ->
                socket.connect(java.net.InetSocketAddress("127.0.0.1", 27042), 300)
                true
            }
        } catch (e: Exception) {
            false
        }
        val xposed = try {
            Class.forName("de.robv.android.xposed.XposedBridge")
            true
        } catch (e: Throwable) {
            false
        }
        val proc = try {
            java.io.File("/proc/self/cmdline").readText().contains("frida")
        } catch (e: Exception) {
            false
        }
        return frida || xposed || proc
    }

    fun report(activity: Activity) {
        try {
            val layout = android.widget.LinearLayout(activity).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setPadding(dp(activity, 24), dp(activity, 24), dp(activity, 24), dp(activity, 16))
            }
            val title = android.widget.TextView(activity).apply {
                text = "Peringatan keamanan"
                textSize = 22f
                setTextColor(0xFFFFFFFF.toInt())
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }
            val msg = android.widget.TextView(activity).apply {
                text = "Aplikasi berjalan di lingkungan tidak aman. Sebagian fitur dimatikan untuk melindungi perangkatmu."
                textSize = 15f
                setTextColor(0xFFA3A3A3.toInt())
                setPadding(0, dp(activity, 12), 0, 0)
            }
            layout.addView(title)
            layout.addView(msg)
            val dialog = androidx.appcompat.app.AlertDialog.Builder(activity, com.nemotron.tv.R.style.DialogTheme)
                .setView(layout)
                .setPositiveButton("OKE", null)
                .setCancelable(false)
                .create()
            dialog.show()
        } catch (e: Exception) {
            // UI tidak tersedia: hentikan saja adult
        }
    }

    private fun dp(activity: Activity, v: Int): Int =
        (v * activity.resources.displayMetrics.density).toInt()
}
