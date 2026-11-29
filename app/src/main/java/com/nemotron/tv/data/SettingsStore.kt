package com.nemotron.tv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.nemotron.tv.BuildConfig

object SettingsStore {
    private const val PREFS = "nemotron_settings"
    private lateinit var prefs: SharedPreferences
    private val gson = Gson()

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    var adultModeEnabled: Boolean
        get() = prefs.getBoolean("adult_mode_enabled", false)
        set(value) = prefs.edit().putBoolean("adult_mode_enabled", value).apply()

    var pipModeEnabled: Boolean
        get() = prefs.getBoolean("pip_mode_enabled", false)
        set(value) = prefs.edit().putBoolean("pip_mode_enabled", value).apply()

    var customEpgUrl: String
        get() = prefs.getString("custom_epg_url", BuildConfig.EPG_DEFAULT_URL) ?: BuildConfig.EPG_DEFAULT_URL
        set(value) = prefs.edit().putString("custom_epg_url", value).apply()

    var autoLiveSourceIndex: Int
        get() = prefs.getInt("auto_live_source_index", 0)
        set(value) = prefs.edit().putInt("auto_live_source_index", value).apply()

    var noticeShownVc: Int
        get() = prefs.getInt("notice_shown_vc", -1)
        set(value) = prefs.edit().putInt("notice_shown_vc", value).apply()

    var lastUpdateJson: String?
        get() = prefs.getString("last_update_json", null)
        set(value) = prefs.edit().putString("last_update_json", value).apply()

    private fun stringList(key: String): MutableList<String> = try {
        gson.fromJson(prefs.getString(key, "[]"), object : TypeToken<MutableList<String>>() {}.type)
            ?: mutableListOf()
    } catch (e: Exception) {
        mutableListOf()
    }

    private fun putStringList(key: String, values: List<String>) =
        prefs.edit().putString(key, gson.toJson(values)).apply()

    var xtreamListJson: String
        get() = prefs.getString("xtream_list_json", "[]") ?: "[]"
        set(value) = prefs.edit().putString("xtream_list_json", value).apply()

    var customM3uUrls: MutableList<String>
        get() = stringList("custom_m3u_list_json")
        set(value) = putStringList("custom_m3u_list_json", value)

    var localM3uContent: String
        get() = prefs.getString("local_m3u_content", "") ?: ""
        set(value) = prefs.edit().putString("local_m3u_content", value).apply()

    // Xtream credentials list: JSON [{base,username,password}]
    data class XtreamCredential(val base: String, val username: String, val password: String)

    fun getXtreamCredentials(): List<XtreamCredential> = try {
        gson.fromJson(xtreamListJson, object : TypeToken<List<XtreamCredential>>() {}.type)
            ?: emptyList()
    } catch (e: Exception) {
        emptyList()
    }

    fun saveXtreamCredentials(list: List<XtreamCredential>) {
        xtreamListJson = gson.toJson(list)
    }
}
