package com.nemotron.tv.data.repo

import android.content.Context
import android.util.Xml
import com.nemotron.tv.data.db.AppDatabase
import com.nemotron.tv.data.model.EpgProgramme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * EPG XMLTV gzip (Section 4.9).
 * Unduh, decompress GZIPInputStream, parse channel/programme, simpan Room.
 */
object EpgRepository {

    data class EpgChannel(val id: String, val displayName: String)

    @Volatile
    private var channelNames: Map<String, String> = emptyMap()

    suspend fun refresh(context: Context, epgUrl: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val cacheFile = File(context.cacheDir, "epg.xml.gz")
            val bytes = PlaylistFetcher.download(Secrets.generalClient(), epgUrl, maxBytes = 10L * 1024 * 1024)
            if (bytes == null) {
                // pakai cache lama bila ada
                if (!cacheFile.exists()) return@withContext false
            } else {
                val tmp = File(context.cacheDir, "epg.xml.gz.tmp")
                tmp.outputStream().use { it.write(bytes) }
                cacheFile.delete()
                tmp.renameTo(cacheFile)
            }
            if (cacheFile.length() > 10L * 1024 * 1024) {
                cacheFile.delete()
                return@withContext false
            }

            val (channels, programmes) = parse(cacheFile)
            channelNames = channels.associate { it.displayName.lowercase() to it.id }
            val dao = AppDatabase.get(context).epgDao()
            dao.clear()
            programmes.chunked(500).forEach { chunk -> dao.insertAll(chunk) }
            true
        } catch (e: Exception) {
            false
        }
    }

    fun parse(file: File): Pair<List<EpgChannel>, List<EpgProgramme>> {
        val channels = mutableListOf<EpgChannel>()
        val programmes = mutableListOf<EpgProgramme>()
        try {
            GZIPInputStream(file.inputStream()).use { gzip ->
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(gzip, null)

                var currentChannel: EpgChannel? = null
                var currentProgramme: EpgProgramme? = null
                var textTarget: String? = null
                val textBuf = StringBuilder()

                var eventType = parser.eventType
                while (eventType != XmlPullParser.END_DOCUMENT) {
                    when (eventType) {
                        XmlPullParser.START_TAG -> when (parser.name) {
                            "channel" -> {
                                currentChannel = EpgChannel(
                                    parser.getAttributeValue(null, "id") ?: "",
                                    ""
                                )
                            }
                            "display-name" -> {
                                textTarget = "display-name"
                                textBuf.clear()
                            }
                            "programme" -> {
                                val start = parseXmltvTime(parser.getAttributeValue(null, "start") ?: "")
                                val end = parseXmltvTime(parser.getAttributeValue(null, "end") ?: "")
                                if (start > 0 && end > 0) {
                                    currentProgramme = EpgProgramme(
                                        channelId = parser.getAttributeValue(null, "channel") ?: "",
                                        startMs = start,
                                        endMs = end
                                    )
                                }
                            }
                            "title" -> {
                                textTarget = "title"
                                textBuf.clear()
                            }
                            "desc" -> {
                                textTarget = "desc"
                                textBuf.clear()
                            }
                        }
                        XmlPullParser.TEXT -> {
                            if (textTarget != null) textBuf.append(parser.text)
                        }
                        XmlPullParser.END_TAG -> when (parser.name) {
                            "display-name" -> {
                                if (textTarget == "display-name") {
                                    val dn = textBuf.toString().trim()
                                    if (dn.isNotBlank() && currentChannel?.displayName.isNullOrBlank()) {
                                        currentChannel = currentChannel?.copy(displayName = dn)
                                    }
                                }
                                textTarget = null
                            }
                            "channel" -> {
                                currentChannel?.let { if (it.id.isNotBlank()) channels.add(it) }
                                currentChannel = null
                            }
                            "title" -> {
                                if (textTarget == "title") {
                                    currentProgramme = currentProgramme?.copy(title = textBuf.toString().trim())
                                }
                                textTarget = null
                            }
                            "desc" -> {
                                if (textTarget == "desc") {
                                    currentProgramme = currentProgramme?.copy(desc = textBuf.toString().trim())
                                }
                                textTarget = null
                            }
                            "programme" -> {
                                currentProgramme?.let { if (it.title.isNotBlank()) programmes.add(it) }
                                currentProgramme = null
                            }
                        }
                    }
                    eventType = parser.next()
                }
            }
        } catch (e: Exception) {
            // EPG korup: kembalikan apa yang terkumpul
        }
        return channels to programmes
    }

    private fun parseXmltvTime(value: String): Long {
        // format: 20260101120000 +0700
        return try {
            val clean = value.trim()
            if (clean.length < 14) return 0
            val year = clean.substring(0, 4).toInt()
            val month = clean.substring(4, 6).toInt()
            val day = clean.substring(6, 8).toInt()
            val hour = clean.substring(8, 10).toInt()
            val minute = clean.substring(10, 12).toInt()
            val second = clean.substring(12, 14).toInt()
            val cal = java.util.Calendar.getInstance()
            cal.clear()
            cal.set(year, month - 1, day, hour, minute, second)
            var ms = cal.timeInMillis
            val tzPart = clean.substring(14).trim()
            if (tzPart.startsWith("+") || tzPart.startsWith("-")) {
                val sign = if (tzPart.startsWith("+")) 1 else -1
                val hh = tzPart.drop(1).take(2).toIntOrNull() ?: 0
                val mm = tzPart.drop(1).drop(2).take(2).toIntOrNull() ?: 0
                // XMLTV times are UTC; convert offset to UTC then to local display
                ms -= sign.toLong() * (hh * 3600L + mm * 60L) * 1000L
            }
            ms
        } catch (e: Exception) {
            0
        }
    }

    /** Match EPG id untuk channel via tvg-id atau nama sama (case-insensitive). */
    fun channelIdFor(channel: com.nemotron.tv.data.model.Channel): String? {
        channel.tvgId?.takeIf { it.isNotBlank() }?.let { return it }
        val byName = channelNames[channel.name.lowercase()]
        if (byName != null) return byName
        val bySort = channelNames[channel.sortName.lowercase()]
        if (bySort != null) return bySort
        return null
    }
}
