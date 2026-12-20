package com.pop.fox

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

internal data class PopScenario(
    var id: String = UUID.randomUUID().toString(),
    var name: String = "N5CR4",
    var targetUrl: String = "",
    var count: Int = 8,
    var messageMode: Int = 0,
    var messages: List<String> = listOf("ماذا يحدث هنا؟", "تنبيه!", "هل أنت متأكد؟", "انتظر قليلاً..."),
    var repeatMessage: String = "😂 لن تنتهي بهذه السرعة!",
    var pauseSeconds: Int = 2,
    var imageFileName: String = "",
    var favorite: Boolean = false,
    var createdAt: Long = System.currentTimeMillis(),
    var updatedAt: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("targetUrl", targetUrl)
        .put("count", count)
        .put("messageMode", messageMode)
        .put("messages", JSONArray(messages))
        .put("repeatMessage", repeatMessage)
        .put("pauseSeconds", pauseSeconds)
        .put("imageFileName", imageFileName)
        .put("favorite", favorite)
        .put("createdAt", createdAt)
        .put("updatedAt", updatedAt)

    fun deepCopy(): PopScenario = fromJson(toJson())

    companion object {
        fun fromJson(json: JSONObject): PopScenario {
            val messagesJson = json.optJSONArray("messages") ?: JSONArray()
            val messages = buildList {
                for (index in 0 until messagesJson.length()) {
                    val value = messagesJson.optString(index).trim()
                    if (value.isNotEmpty()) add(value)
                }
            }
            return PopScenario(
                id = json.optString("id").ifBlank { UUID.randomUUID().toString() },
                name = json.optString("name", "N5CR4").ifBlank { "N5CR4" },
                targetUrl = json.optString("targetUrl", ""),
                count = json.optInt("count", 8).coerceIn(0, 1_000_000),
                messageMode = json.optInt("messageMode", 0).coerceIn(0, 1),
                messages = messages,
                repeatMessage = json.optString("repeatMessage", "تنبيه!"),
                pauseSeconds = json.optInt("pauseSeconds", 2).coerceIn(0, 5),
                imageFileName = json.optString("imageFileName", ""),
                favorite = json.optBoolean("favorite", false),
                createdAt = json.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = json.optLong("updatedAt", System.currentTimeMillis())
            )
        }
    }
}

internal data class LinkHistoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val scenarioId: String,
    val name: String,
    val url: String,
    val favorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("scenarioId", scenarioId)
        .put("name", name)
        .put("url", url)
        .put("favorite", favorite)
        .put("createdAt", createdAt)

    companion object {
        fun fromJson(json: JSONObject) = LinkHistoryEntry(
            id = json.optString("id").ifBlank { UUID.randomUUID().toString() },
            scenarioId = json.optString("scenarioId"),
            name = json.optString("name", "N5CR4"),
            url = json.optString("url"),
            favorite = json.optBoolean("favorite", false),
            createdAt = json.optLong("createdAt", System.currentTimeMillis())
        )
    }
}

internal data class ScenarioVersion(
    val id: String = UUID.randomUUID().toString(),
    val scenarioId: String,
    val snapshot: String,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("scenarioId", scenarioId)
        .put("snapshot", snapshot)
        .put("createdAt", createdAt)

    companion object {
        fun fromJson(json: JSONObject) = ScenarioVersion(
            id = json.optString("id").ifBlank { UUID.randomUUID().toString() },
            scenarioId = json.optString("scenarioId"),
            snapshot = json.optString("snapshot"),
            createdAt = json.optLong("createdAt", System.currentTimeMillis())
        )
    }
}

internal class ScenarioStore(context: Context) {
    private val preferences = context.getSharedPreferences("n5cr4_popup_store", Context.MODE_PRIVATE)
    private val imageDirectory = File(context.filesDir, "scenario_images").apply { mkdirs() }

    @Synchronized
    fun loadScenarios(): MutableList<PopScenario> = readArray("scenarios") { PopScenario.fromJson(it) }
        .sortedByDescending { it.updatedAt }.toMutableList()

    @Synchronized
    fun saveScenario(scenario: PopScenario) {
        val scenarios = loadScenarios()
        val index = scenarios.indexOfFirst { it.id == scenario.id }
        scenario.updatedAt = System.currentTimeMillis()
        if (index >= 0) scenarios[index] = scenario.deepCopy() else scenarios.add(scenario.deepCopy())
        writeArray("scenarios", JSONArray().apply { scenarios.forEach { put(it.toJson()) } })
    }

    @Synchronized
    fun deleteScenario(id: String) {
        val scenarios = loadScenarios().filterNot { it.id == id }
        writeArray("scenarios", JSONArray().apply { scenarios.forEach { put(it.toJson()) } })
    }

    @Synchronized
    fun loadHistory(): MutableList<LinkHistoryEntry> = readArray("history") { LinkHistoryEntry.fromJson(it) }
        .sortedByDescending { it.createdAt }.toMutableList()

    @Synchronized
    fun addHistory(entry: LinkHistoryEntry) {
        val history = loadHistory()
        history.add(0, entry)
        writeArray("history", JSONArray().apply { history.take(150).forEach { put(it.toJson()) } })
    }

    @Synchronized
    fun toggleHistoryFavorite(id: String) {
        val history = loadHistory()
        val updated = history.map { if (it.id == id) it.copy(favorite = !it.favorite) else it }
        writeArray("history", JSONArray().apply { updated.forEach { put(it.toJson()) } })
    }

    @Synchronized
    fun deleteHistory(id: String) {
        val history = loadHistory().filterNot { it.id == id }
        writeArray("history", JSONArray().apply { history.forEach { put(it.toJson()) } })
    }

    @Synchronized
    fun saveVersion(scenario: PopScenario) {
        val versions = readArray("versions") { ScenarioVersion.fromJson(it) }
        versions.add(0, ScenarioVersion(scenarioId = scenario.id, snapshot = scenario.toJson().toString()))
        writeArray("versions", JSONArray().apply { versions.take(200).forEach { put(it.toJson()) } })
    }

    @Synchronized
    fun loadVersions(scenarioId: String): List<ScenarioVersion> =
        readArray("versions") { ScenarioVersion.fromJson(it) }
            .filter { it.scenarioId == scenarioId }
            .sortedByDescending { it.createdAt }

    fun imageFile(name: String): File = File(imageDirectory, safeFileName(name))

    fun saveImage(bytes: ByteArray, preferredName: String = "image.jpg"): String {
        require(bytes.isNotEmpty()) { "الصورة فارغة" }
        val fileName = "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}_${safeFileName(preferredName)}"
        val destination = imageFile(fileName)
        destination.outputStream().use { it.write(bytes) }
        return fileName
    }

    fun listImages(): List<File> = imageDirectory.listFiles()
        ?.filter { it.isFile && it.length() > 0L && it.extension.lowercase() in setOf("jpg", "jpeg") }
        ?.sortedByDescending { it.lastModified() }
        ?: emptyList()

    fun deleteImage(fileName: String) {
        if (fileName.isNotBlank()) imageFile(fileName).delete()
    }

    private fun safeFileName(value: String): String {
        val cleaned = value.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)
        return cleaned.ifBlank { "image.jpg" }
    }

    private inline fun <T> readArray(key: String, mapper: (JSONObject) -> T): MutableList<T> {
        val raw = preferences.getString(key, "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    runCatching { mapper(item) }.getOrNull()?.let { add(it) }
                }
            }.toMutableList()
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    private fun writeArray(key: String, value: JSONArray) {
        check(preferences.edit().putString(key, value.toString()).commit()) {
            "تعذر حفظ البيانات محلياً"
        }
    }
}
