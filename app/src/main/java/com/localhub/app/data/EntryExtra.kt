package com.localhub.app.data

import org.json.JSONArray
import org.json.JSONObject

/** `extra` 字段的稳定读写层。旧版本没有 JSON 或格式损坏时一律回退为空，不影响条目本身。 */
object EntryExtra {
    private fun objectOf(raw: String): JSONObject = runCatching {
        if (raw.isBlank()) JSONObject() else JSONObject(raw)
    }.getOrDefault(JSONObject())

    fun customFields(raw: String): List<Pair<String, String>> {
        val array = runCatching { objectOf(raw).optJSONArray("customFields") }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val key = item.optString("key").trim()
                val value = item.optString("value").trim()
                if (key.isNotEmpty() || value.isNotEmpty()) add(key to value)
            }
        }
    }

    fun withCustomFields(raw: String, fields: List<Pair<String, String>>): String {
        val obj = objectOf(raw)
        val array = JSONArray()
        fields.forEach { (key, value) ->
            if (key.isNotBlank() || value.isNotBlank()) {
                array.put(JSONObject().put("key", key.trim()).put("value", value.trim()))
            }
        }
        obj.put("customFields", array)
        return obj.toString()
    }

    fun groupIds(raw: String): List<Long> {
        val array = runCatching { objectOf(raw).optJSONArray("groupIds") }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val id = array.optLong(i, -1L)
                if (id > 0L) add(id)
            }
        }
    }

    fun withGroupIds(raw: String, ids: List<Long>): String {
        val obj = objectOf(raw)
        val array = JSONArray()
        ids.filter { it > 0L }.distinct().forEach { array.put(it) }
        obj.put("groupIds", array)
        return obj.toString()
    }

    fun coverPath(raw: String): String? = objectOf(raw).optString("coverPath").trim().takeIf { it.isNotEmpty() }

    fun iconKey(raw: String): String? = objectOf(raw).optString("iconKey").trim().takeIf { it.isNotEmpty() }

    fun withIconKey(raw: String, key: String?): String {
        val obj = objectOf(raw)
        if (key.isNullOrBlank()) obj.remove("iconKey") else obj.put("iconKey", key)
        return obj.toString()
    }

    fun withCoverPath(raw: String, path: String?): String {
        val obj = objectOf(raw)
        if (path.isNullOrBlank()) obj.remove("coverPath") else obj.put("coverPath", path)
        return obj.toString()
    }
}
