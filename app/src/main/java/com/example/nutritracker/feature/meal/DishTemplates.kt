package com.example.nutritracker.feature.meal

import android.content.Context
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.InputStreamReader

data class DishTemplateEntry(
    @SerializedName("name") val name: String = "",
    @SerializedName("pinned") val pinned: Boolean = false,
    @SerializedName("hidden") val hidden: Boolean = false,
    @SerializedName("alias") val alias: String? = null
) {
    fun displayName(): String = alias?.trim()?.takeIf { it.isNotEmpty() } ?: name
    fun isDefault(): Boolean = !pinned && !hidden && alias.isNullOrBlank()
}

object DishTemplates {
    private const val FILE_NAME = "dish_templates.json"

    @Volatile
    private var entries: Map<String, DishTemplateEntry> = emptyMap()

    @Volatile
    private var loaded: Boolean = false

    internal fun reload(context: Context) = synchronized(this) {
        loaded = false
        load(context)
    }

    fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val file = File(context.filesDir, FILE_NAME)
            entries = if (file.exists()) {
                runCatching {
                    val type = object : TypeToken<List<DishTemplateEntry>>() {}.type
                    file.inputStream().use { stream ->
                        InputStreamReader(stream, Charsets.UTF_8).use { reader ->
                            (Gson().fromJson<List<DishTemplateEntry>>(reader, type) ?: emptyList())
                                .filter { it.name.isNotBlank() && !it.isDefault() }
                                .associateBy { it.name }
                        }
                    }
                }.getOrDefault(emptyMap())
            } else {
                emptyMap()
            }
            loaded = true
        }
    }

    fun snapshot(): Map<String, DishTemplateEntry> = entries

    fun togglePin(context: Context, dishName: String): Map<String, DishTemplateEntry> {
        load(context)
        return synchronized(this) {
            val next = applyTogglePin(entries, dishName)
            saveInternal(context, next)
            entries = next
            next
        }
    }

    fun toggleHidden(context: Context, dishName: String): Map<String, DishTemplateEntry> {
        load(context)
        return synchronized(this) {
            val next = applyToggleHidden(entries, dishName)
            saveInternal(context, next)
            entries = next
            next
        }
    }

    fun setAlias(context: Context, dishName: String, alias: String): Map<String, DishTemplateEntry> {
        load(context)
        return synchronized(this) {
            val next = applySetAlias(entries, dishName, alias)
            saveInternal(context, next)
            entries = next
            next
        }
    }

    fun exportJson(context: Context): String? {
        load(context)
        return synchronized(this) {
            exportJsonFrom(entries)
        }
    }

    fun importJson(context: Context, json: String, merge: Boolean): Int {
        load(context)
        return synchronized(this) {
            val (next, count) = importJsonInto(entries, json, merge)
            if (count > 0) {
                saveInternal(context, next)
                entries = next
            }
            count
        }
    }

    fun applyTogglePin(
        current: Map<String, DishTemplateEntry>,
        dishName: String
    ): Map<String, DishTemplateEntry> {
        val key = dishName.trim()
        if (key.isEmpty()) return current
        val prev = current[key] ?: DishTemplateEntry(name = key)
        val updated = prev.copy(name = key, pinned = !prev.pinned, hidden = if (!prev.pinned) false else prev.hidden)
        return putOrPrune(current, updated)
    }

    fun applyToggleHidden(
        current: Map<String, DishTemplateEntry>,
        dishName: String
    ): Map<String, DishTemplateEntry> {
        val key = dishName.trim()
        if (key.isEmpty()) return current
        val prev = current[key] ?: DishTemplateEntry(name = key)
        val updated = prev.copy(name = key, hidden = !prev.hidden, pinned = if (!prev.hidden) false else prev.pinned)
        return putOrPrune(current, updated)
    }

    fun applySetAlias(
        current: Map<String, DishTemplateEntry>,
        dishName: String,
        alias: String
    ): Map<String, DishTemplateEntry> {
        val key = dishName.trim()
        if (key.isEmpty()) return current
        val cleaned = alias.trim().takeIf { it.isNotEmpty() && it != key }
        val prev = current[key] ?: DishTemplateEntry(name = key)
        val updated = prev.copy(name = key, alias = cleaned)
        return putOrPrune(current, updated)
    }

    private fun putOrPrune(
        current: Map<String, DishTemplateEntry>,
        entry: DishTemplateEntry
    ): Map<String, DishTemplateEntry> {
        val next = current.toMutableMap()
        if (entry.isDefault()) next.remove(entry.name) else next[entry.name] = entry
        return next
    }

    fun exportJsonFrom(current: Map<String, DishTemplateEntry>): String? {
        val list = current.values.filter { it.name.isNotBlank() && !it.isDefault() }
        return if (list.isEmpty()) null else Gson().toJson(list)
    }

    fun importJsonInto(
        current: Map<String, DishTemplateEntry>,
        json: String,
        merge: Boolean
    ): Pair<Map<String, DishTemplateEntry>, Int> {
        val type = object : TypeToken<List<DishTemplateEntry>>() {}.type
        val parsed = runCatching { Gson().fromJson<List<DishTemplateEntry>>(json, type) ?: emptyList() }
            .getOrElse { return current to 0 }
        val valid = parsed.filter { it.name.isNotBlank() && !it.isDefault() }
        if (valid.isEmpty()) return current to 0
        val next = if (merge) current.toMutableMap() else mutableMapOf()
        for (item in valid) {
            if (merge && item.name in next) continue
            next[item.name] = item
        }
        return next to valid.size
    }

    internal fun setForTest(list: List<DishTemplateEntry>) {
        entries = list.filter { it.name.isNotBlank() && !it.isDefault() }.associateBy { it.name }
        loaded = true
    }

    private fun saveInternal(context: Context, map: Map<String, DishTemplateEntry>) {
        val list = map.values.filter { it.name.isNotBlank() && !it.isDefault() }
        val file = File(context.filesDir, FILE_NAME)
        if (list.isEmpty()) {
            file.delete()
        } else {
            file.writeText(Gson().toJson(list), Charsets.UTF_8)
        }
    }
}
