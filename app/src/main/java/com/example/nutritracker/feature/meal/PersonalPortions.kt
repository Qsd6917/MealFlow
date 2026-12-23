package com.example.nutritracker.feature.meal

import android.content.Context
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.InputStreamReader

data class PersonalPortion(
    @SerializedName("foodName") val foodName: String = "",
    @SerializedName("unit") val unit: String = "",
    @SerializedName("amount") val amount: Double = 0.0,
    @SerializedName("isVolume") val isVolume: Boolean = false
)

object PersonalPortions {
    private const val FILE_NAME = "personal_portions.json"

    @Volatile
    private var entries: List<PersonalPortion> = emptyList()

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
                    val type = object : TypeToken<List<PersonalPortion>>() {}.type
                    file.inputStream().use { stream ->
                        InputStreamReader(stream, Charsets.UTF_8).use { reader ->
                            Gson().fromJson<List<PersonalPortion>>(reader, type) ?: emptyList()
                        }
                    }
                }.getOrDefault(emptyList())
            } else emptyList()
            loaded = true
        }
    }

    fun getAll(): List<PersonalPortion> = entries

    fun lookup(name: String, unit: String): PersonalPortion? {
        val u = unit.trim().lowercase()
        val terms = FoodReferenceDb.expandAliases(name)
        for (term in terms) {
            entries.firstOrNull {
                it.foodName.equals(term, ignoreCase = true) && it.unit.equals(u, ignoreCase = true) && it.amount > 0.0
            }?.let { return it }
        }
        return null
    }

    fun upsert(context: Context, entry: PersonalPortion) {
        if (entry.foodName.isBlank() || entry.unit.isBlank() || entry.amount <= 0.0 || !entry.amount.isFinite()) return
        load(context)
        synchronized(this) {
            val map = LinkedHashMap<String, PersonalPortion>()
            entries.forEach { map[keyOf(it)] = it }
            map[keyOf(entry)] = entry.copy(foodName = entry.foodName.trim(), unit = entry.unit.trim())
            entries = map.values.toList()
            persist(context)
        }
    }

    fun remove(context: Context, foodName: String, unit: String) {
        load(context)
        synchronized(this) {
            val key = "${foodName.trim().lowercase()}|${unit.trim().lowercase()}"
            entries = entries.filterNot { keyOf(it) == key }
            persist(context)
        }
    }

    fun exportJson(context: Context): String? {
        load(context)
        return synchronized(this) {
            if (entries.isEmpty()) null else Gson().toJson(entries)
        }
    }

    fun importJson(context: Context, json: String, merge: Boolean = true): Int {
        load(context)
        val type = object : TypeToken<List<PersonalPortion>>() {}.type
        val parsed = runCatching { Gson().fromJson<List<PersonalPortion>>(json, type) ?: emptyList() }
            .getOrDefault(emptyList())
            .filter { it.foodName.isNotBlank() && it.unit.isNotBlank() && it.amount > 0.0 && it.amount.isFinite() }
        if (parsed.isEmpty()) return 0
        synchronized(this) {
            val map = LinkedHashMap<String, PersonalPortion>()
            entries.forEach { map[keyOf(it)] = it }
            parsed.forEach { item ->
                val k = keyOf(item)
                if (!merge || k !in map) map[k] = item
            }
            entries = map.values.toList()
            persist(context)
        }
        return parsed.size
    }

    internal fun setForTest(items: List<PersonalPortion>) {
        entries = items
        loaded = true
    }

    private fun keyOf(item: PersonalPortion): String =
        "${item.foodName.trim().lowercase()}|${item.unit.trim().lowercase()}"

    private fun persist(context: Context) {
        File(context.filesDir, FILE_NAME).writeText(Gson().toJson(entries), Charsets.UTF_8)
    }
}
