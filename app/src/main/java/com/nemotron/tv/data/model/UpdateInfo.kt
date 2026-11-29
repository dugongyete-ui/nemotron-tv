package com.nemotron.tv.data.model

import com.google.gson.annotations.SerializedName

data class UpdateInfo(
    @SerializedName("version_code") val versionCode: Int = 0,
    @SerializedName("version_name") val versionName: String? = null,
    @SerializedName("download_url") val downloadUrl: String? = null,
    @SerializedName("forceUpdate") val forceUpdate: Boolean = false,
    @SerializedName("message") val message: String? = null,
    @SerializedName("show_notice") val showNotice: Boolean = false,
    @SerializedName("notice_title") val noticeTitle: String? = null,
    @SerializedName("notice_message") val noticeMessage: String? = null,
    @SerializedName("show_maintenance") val showMaintenance: Boolean = false,
    @SerializedName("maintenance_title") val maintenanceTitle: String? = null,
    @SerializedName("maintenance_message") val maintenanceMessage: String? = null
)
