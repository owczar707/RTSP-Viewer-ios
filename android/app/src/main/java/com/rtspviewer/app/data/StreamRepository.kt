package com.rtspviewer.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Collections

/** A saved RTSP stream. The password is kept encrypted on disk, see [SecretBox]. */
data class StreamItem(
    val id: String,
    val name: String,
    val url: String,
    val username: String,
    val password: String,
)

/** Saved streams, in display order, persisted as JSON in private SharedPreferences. */
class StreamRepository(context: Context) {
    private val prefs = context.getSharedPreferences("streams", Context.MODE_PRIVATE)
    private val _streams = MutableStateFlow(load())
    val streams: StateFlow<List<StreamItem>> = _streams.asStateFlow()

    fun upsert(item: StreamItem) {
        val list = _streams.value.toMutableList()
        val index = list.indexOfFirst { it.id == item.id }
        if (index >= 0) list[index] = item else list.add(item)
        save(list)
    }

    fun delete(id: String) = save(_streams.value.filterNot { it.id == id })

    /** Moves a stream one place up (-1) or down (+1). */
    fun move(id: String, delta: Int) {
        val list = _streams.value.toMutableList()
        val from = list.indexOfFirst { it.id == id }
        val to = from + delta
        if (from < 0 || to !in list.indices) return
        Collections.swap(list, from, to)
        save(list)
    }

    private fun load(): List<StreamItem> {
        val json = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(json)
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                val sealed = item.optString("password")
                StreamItem(
                    id = item.getString("id"),
                    name = item.optString("name"),
                    url = item.optString("url"),
                    username = item.optString("username"),
                    password = if (sealed.isEmpty()) "" else SecretBox.decrypt(sealed).orEmpty(),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun save(list: List<StreamItem>) {
        val array = JSONArray()
        list.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("url", item.url)
                    .put("username", item.username)
                    .put("password", if (item.password.isEmpty()) "" else SecretBox.encrypt(item.password)),
            )
        }
        prefs.edit().putString(KEY, array.toString()).apply()
        _streams.value = list
    }

    private companion object {
        const val KEY = "list"
    }
}
