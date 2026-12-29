package com.sada.recorder.data

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RecordingRepository(context: Context) {
    private val appContext = context.applicationContext
    private val recordingsDirectory: File by lazy {
        val external = appContext.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
        val dir = if (external != null) {
            File(external, "SadaRecordings")
        } else {
            File(appContext.filesDir, "SadaRecordings")
        }
        if (!dir.exists()) dir.mkdirs()
        dir
    }
    private val indexFile: File by lazy { File(recordingsDirectory, "recordings_index.json") }

    private val _recordings = MutableStateFlow<List<RecordingItem>>(emptyList())
    val recordings: StateFlow<List<RecordingItem>> = _recordings.asStateFlow()

    init {
        refresh()
    }

    fun getRecordingsDir(): File {
        if (!recordingsDirectory.exists()) recordingsDirectory.mkdirs()
        return recordingsDirectory
    }

    fun createOutputFile(format: AudioFormatOption): Pair<String, File> {
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        val baseName = "تسجيل_$stamp"
        val fileName = "Rec_$stamp.${format.extension}"
        return baseName to File(getRecordingsDir(), fileName)
    }

    @Synchronized
    fun refresh() {
        val loaded = readIndex().filter { File(it.filePath).exists() }
            .sortedByDescending { it.createdAtMs }
        _recordings.value = loaded
    }

    @Synchronized
    fun addRecording(item: RecordingItem) {
        val updated = listOf(item) + _recordings.value.filterNot { it.id == item.id }
        writeIndex(updated)
        _recordings.value = updated
    }

    @Synchronized
    fun renameRecording(id: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        val updated = _recordings.value.map {
            if (it.id == id) it.copy(title = clean) else it
        }
        writeIndex(updated)
        _recordings.value = updated
    }

    @Synchronized
    fun toggleTag(id: String, tag: String) {
        val updated = _recordings.value.map { item ->
            if (item.id == id) {
                val nextTags = if (item.tags.contains(tag)) item.tags - tag else item.tags + tag
                item.copy(tags = nextTags)
            } else {
                item
            }
        }
        writeIndex(updated)
        _recordings.value = updated
    }

    @Synchronized
    fun deleteRecording(id: String) {
        val target = _recordings.value.find { it.id == id }
        if (target != null) {
            runCatching { File(target.filePath).delete() }
        }
        val updated = _recordings.value.filterNot { it.id == id }
        writeIndex(updated)
        _recordings.value = updated
    }

    private fun readIndex(): List<RecordingItem> {
        if (!indexFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(indexFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val bookmarks = mutableListOf<Long>()
                    val bArr = obj.optJSONArray("bookmarksMs")
                    if (bArr != null) {
                        for (j in 0 until bArr.length()) bookmarks.add(bArr.getLong(j))
                    }
                    val peaks = mutableListOf<Float>()
                    val pArr = obj.optJSONArray("waveformPeaks")
                    if (pArr != null) {
                        for (j in 0 until pArr.length()) peaks.add(pArr.getDouble(j).toFloat())
                    }
                    val tags = mutableListOf<String>()
                    val tArr = obj.optJSONArray("tags")
                    if (tArr != null) {
                        for (j in 0 until tArr.length()) tags.add(tArr.getString(j))
                    }
                    add(
                        RecordingItem(
                            id = obj.getString("id"),
                            title = obj.getString("title"),
                            filePath = obj.getString("filePath"),
                            format = obj.optString("format", "WAV"),
                            sampleRate = obj.optInt("sampleRate", 48000),
                            channels = obj.optInt("channels", 1),
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            durationMs = obj.optLong("durationMs", 0L),
                            createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                            bookmarksMs = bookmarks,
                            waveformPeaks = peaks,
                            tags = tags
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeIndex(items: List<RecordingItem>) {
        runCatching {
            val arr = JSONArray()
            for (item in items) {
                val obj = JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("filePath", item.filePath)
                    put("format", item.format)
                    put("sampleRate", item.sampleRate)
                    put("channels", item.channels)
                    put("sizeBytes", item.sizeBytes)
                    put("durationMs", item.durationMs)
                    put("createdAtMs", item.createdAtMs)
                    put("bookmarksMs", JSONArray().apply { item.bookmarksMs.forEach { put(it) } })
                    put("waveformPeaks", JSONArray().apply { item.waveformPeaks.forEach { put(it.toDouble()) } })
                    put("tags", JSONArray().apply { item.tags.forEach { put(it) } })
                }
                arr.put(obj)
            }
            val tmp = File(indexFile.parentFile, "recordings_index.json.tmp")
            tmp.writeText(arr.toString(), Charsets.UTF_8)
            tmp.renameTo(indexFile)
        }
    }

    companion object {
        @Volatile
        private var instance: RecordingRepository? = null

        fun getInstance(context: Context): RecordingRepository {
            return instance ?: synchronized(this) {
                instance ?: RecordingRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
