package dev.serephus.tova.data

import android.content.Context
import androidx.core.content.edit
import dev.serephus.tova.model.Item
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Persists the task/group tree as JSON in shared preferences. */
class TaskStore(context: Context) {

    private val preferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): List<Item> {
        val current = preferences.getString(KEY_ITEMS, null)
        if (current != null) {
            runCatching { readItems(JSONArray(current)) }.getOrNull()?.let { return it }
        }

        // Migrate the old nested-task format: any task that had children
        // becomes a group. Leaf tasks keep their completion state.
        val legacy = preferences.getString(KEY_LEGACY_TASKS, null) ?: return emptyList()
        val items = runCatching { readItems(JSONArray(legacy)) }.getOrDefault(emptyList())
        if (items.isNotEmpty()) {
            save(items)
        }
        return items
    }

    fun save(items: List<Item>) {
        preferences.edit {
            putString(KEY_ITEMS, writeItems(items).toString())
        }
    }

    private fun writeItems(items: List<Item>): JSONArray = JSONArray().apply {
        for (item in items) {
            put(
                JSONObject().apply {
                    put("kind", if (item is Item.Group) "group" else "task")
                    put("id", item.id)
                    put("title", item.title)
                    when (item) {
                        is Item.Task -> put("done", item.done)
                        is Item.Group -> put("children", writeItems(item.children))
                    }
                },
            )
        }
    }

    private fun readItems(array: JSONArray): List<Item> = buildList {
        for (index in 0 until array.length()) {
            val json = array.optJSONObject(index) ?: continue
            val title = json.optString("title").takeIf { it.isNotBlank() } ?: continue
            val id = json.optString("id").takeIf { it.isNotBlank() }
                ?: UUID.randomUUID().toString()
            val kind = json.optString("kind")
            val childrenJson = json.optJSONArray("children")
            // Old data has no "kind", so a non-empty children array identifies
            // a former parent task. Empty children arrays belong to old leaves.
            val isGroup = kind == "group" ||
                (kind.isEmpty() && childrenJson != null && childrenJson.length() > 0)

            if (isGroup) {
                add(
                    Item.Group(
                        id = id,
                        title = title,
                        children = readItems(childrenJson ?: JSONArray()),
                    ),
                )
            } else {
                add(
                    Item.Task(
                        id = id,
                        title = title,
                        done = json.optBoolean("done", false),
                    ),
                )
            }
        }
    }

    private companion object {
        const val PREFS_NAME = "tova.tasks"
        const val KEY_ITEMS = "items.v2"
        const val KEY_LEGACY_TASKS = "tasks.v1"
    }
}
