package com.nemotron.tv.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.preference.EditTextPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreferenceCompat
import androidx.lifecycle.lifecycleScope
import com.nemotron.tv.BuildConfig
import com.nemotron.tv.MainActivity
import com.nemotron.tv.R
import com.nemotron.tv.data.SettingsStore
import com.nemotron.tv.data.repo.EpgRepository
import com.nemotron.tv.data.repo.SourceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Layar pengaturan (Section 6.4.6):
 * Mode Adult, PIP, EPG Custom URL, Sumber Xtream, Muat Ulang Data, Versi.
 * Nilai toggle ditampilkan teks AKTIF/MATI.
 */
class SettingsFragment : PreferenceFragmentCompat() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.settings, rootKey)
        val activity = activity as? MainActivity ?: return

        findPreference<SwitchPreferenceCompat>("adult_mode_enabled")?.apply {
            setOnPreferenceChangeListener { _, newValue ->
                val on = newValue as Boolean
                summary = if (on) getString(R.string.on) else getString(R.string.off)
                SettingsStore.adultModeEnabled = on
                true
            }
            summary = if (SettingsStore.adultModeEnabled) getString(R.string.on) else getString(R.string.off)
        }

        findPreference<SwitchPreferenceCompat>("pip_mode_enabled")?.apply {
            setOnPreferenceChangeListener { _, newValue ->
                val on = newValue as Boolean
                summary = if (on) getString(R.string.on) else getString(R.string.off)
                SettingsStore.pipModeEnabled = on
                true
            }
            summary = if (SettingsStore.pipModeEnabled) getString(R.string.on) else getString(R.string.off)
        }

        findPreference<EditTextPreference>("custom_epg_url")?.apply {
            setOnPreferenceChangeListener { _, newValue ->
                SettingsStore.customEpgUrl = newValue as String
                // Refresh EPG manual dengan URL baru
                viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                    EpgRepository.refresh(activity, SettingsStore.customEpgUrl)
                }
                true
            }
            text = SettingsStore.customEpgUrl
        }

        findPreference<EditTextPreference>("custom_m3u_list")?.apply {
            setOnPreferenceChangeListener { _, newValue ->
                val text = (newValue as String).lines().map { it.trim() }.filter { it.isNotEmpty() }
                SettingsStore.customM3uUrls = text.toMutableList()
                true
            }
            text = SettingsStore.customM3uUrls.joinToString("\n")
        }

        findPreference<EditTextPreference>("local_m3u_content")?.apply {
            setOnPreferenceChangeListener { _, newValue ->
                SettingsStore.localM3uContent = newValue as String
                true
            }
            text = SettingsStore.localM3uContent
        }

        findPreference<Preference>("pref_xtream")?.setOnPreferenceClickListener {
            activity.openXtreamLogin()
            true
        }

        findPreference<Preference>("pref_reload")?.setOnPreferenceClickListener {
            viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                try {
                    SourceManager.get(activity).refreshAll()
                } catch (e: Exception) {
                }
            }
            true
        }

        findPreference<Preference>("pref_version")?.apply {
            summary = "v${BuildConfig.VERSION_NAME} (vc${BuildConfig.VERSION_CODE})"
            isEnabled = false
        }
    }
}
