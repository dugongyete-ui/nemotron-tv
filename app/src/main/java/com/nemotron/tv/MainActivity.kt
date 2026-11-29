package com.nemotron.tv

import android.app.UiModeManager
import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.Fragment
import com.nemotron.tv.player.PlayerManager
import com.nemotron.tv.ui.HomeFragment
import com.nemotron.tv.ui.PlayerFragment
import com.nemotron.tv.ui.SearchFragment
import com.nemotron.tv.ui.SplashFragment
import com.nemotron.tv.ui.SettingsFragment
import com.nemotron.tv.ui.EventFragment
import com.nemotron.tv.ui.XtreamLoginFragment
import com.nemotron.tv.data.model.Channel
import com.nemotron.tv.update.UpdateChecker

/**
 * Single Activity: orientasi dikontrol runtime (Section 5).
 * configChanges lengkap agar rotasi TIDAK me-restart stream.
 */
class MainActivity : AppCompatActivity() {

    companion object {
        @Volatile
        var instance: MainActivity? = null
            private set
    }

    private var isFullscreenNow = false
    private var playerChannel: Channel? = null

    fun isTv(): Boolean {
        val uiModeManager = getSystemService(UI_MODE_SERVICE) as UiModeManager
        return uiModeManager.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        instance = this
        WindowCompat.setDecorFitsSystemWindows(window, true)
        if (isTv()) {
            requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.activity_main)

        if (savedInstanceState == null) {
            showFragment(SplashFragment(), tag = "splash")
        }
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun showFragment(fragment: Fragment, tag: String, addToBackStack: Boolean = false) {
        val ft = supportFragmentManager.beginTransaction()
            .replace(R.id.main_container, fragment, tag)
        if (addToBackStack) ft.addToBackStack(tag)
        ft.commitAllowingStateLoss()
    }

    fun showHome() {
        isFullscreenNow = false
        exitFullscreenVisuals()
        showFragment(HomeFragment(), "home")
    }

    fun openPlayerFullscreen(channel: Channel) {
        playerChannel = channel
        isFullscreenNow = true
        if (isTv()) {
            showFragment(PlayerFragment(), "player", addToBackStack = true)
        } else {
            requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            showFragment(PlayerFragment(), "player", addToBackStack = true)
        }
    }

    fun exitFullscreenPlayer() {
        isFullscreenNow = false
        playerChannel = null
        exitFullscreenVisuals()
        supportFragmentManager.findFragmentByTag("player")?.let {
            supportFragmentManager.beginTransaction().remove(it).commitAllowingStateLoss()
        }
        // Kembali ke portrait dan tampilkan UI browse
        if (!isTv()) {
            requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
        }
        val home = supportFragmentManager.findFragmentByTag("home")
        if (home == null) showHome()
    }

    fun exitFullscreenVisuals() {
        WindowCompat.setDecorFitsSystemWindows(window, true)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.show(WindowInsetsCompat.Type.systemBars())
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    fun openSearch() = showFragment(SearchFragment(), "search", true)
    fun openSettings() = showFragment(SettingsFragment(), "settings", true)
    fun openEvents() = showFragment(EventFragment(), "events", true)
    fun openXtreamLogin() = showFragment(XtreamLoginFragment(), "xtream", true)

    fun enterPip() {
        if (android.os.Build.VERSION.SDK_INT < 26) return
        if (!com.nemotron.tv.data.SettingsStore.pipModeEnabled) return
        if (!PlayerManager.isPlaying()) return
        try {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        } catch (e: Exception) {
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isFullscreenNow) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (!isInPictureInPictureMode && PlayerManager.player == null) {
            // keluar PIP tanpa stream: kembali normal
        }
    }

    override fun onBackPressed() {
        if (isFullscreenNow) {
            exitFullscreenPlayer()
        } else {
            super.onBackPressed()
        }
    }
}
