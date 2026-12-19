package com.example.nutritracker.feature.meal

import android.content.Context
import com.example.nutritracker.data.entity.Meal
import com.example.nutritracker.data.entity.MealSource
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.InputStreamReader

data class FoodRefEntry(
    val n: String = "",
    val c: String = "",
    val k: Double = 0.0,
    val p: Double = 0.0,
    val f: Double = 0.0,
    val ch: Double = 0.0,
    val fb: Double? = null,
    val na: Double? = null,
    val cl: Double? = null,
    val b: String? = null,
    val a: List<String>? = null
) {
    fun toMeal(): Meal = Meal(
        name = n,
        source = MealSource.MANUAL,
        energyKcal100 = k,
        proteins100 = p,
        fat100 = f,
        carbohydrates100 = ch,
        fiber100 = fb,
        sodium100 = na,
        cholesterol100 = cl
    )
}

object FoodReferenceDb {
    private const val CUSTOM_FILE_NAME = "custom_food_ref.json"

    @Volatile
    private var builtInEntries: List<FoodRefEntry> = emptyList()

    @Volatile
    private var customEntries: List<FoodRefEntry> = emptyList()

    @Volatile
    private var entries: List<FoodRefEntry> = emptyList()

    @Volatile
    private var loaded: Boolean = false

    val size: Int get() = entries.size
    val builtInSize: Int get() = builtInEntries.size
    val customSize: Int get() = customEntries.size

    fun load(context: Context, assetName: String = "food_ref.json") {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val gson = Gson()
            val type = object : TypeToken<List<FoodRefEntry>>() {}.type
            builtInEntries = runCatching {
                context.assets.open(assetName).use { stream ->
                    InputStreamReader(stream, Charsets.UTF_8).use { reader ->
                        gson.fromJson<List<FoodRefEntry>>(reader, type) ?: emptyList()
                    }
                }
            }.getOrDefault(emptyList())
            val customFile = File(context.filesDir, CUSTOM_FILE_NAME)
            customEntries = if (customFile.exists()) {
                runCatching {
                    customFile.inputStream().use { stream ->
                        InputStreamReader(stream, Charsets.UTF_8).use { reader ->
                            gson.fromJson<List<FoodRefEntry>>(reader, type) ?: emptyList()
                        }
                    }
                }.getOrDefault(emptyList())
            } else emptyList()
            rebuildMerged()
            loaded = true
        }
    }

    private fun rebuildMerged() {
        val byName = LinkedHashMap<String, FoodRefEntry>()
        builtInEntries.forEach { if (it.n.isNotBlank()) byName[it.n] = it }
        customEntries.forEach { if (it.n.isNotBlank()) byName[it.n] = it }
        entries = byName.values.toList()
    }

    fun parseImportText(text: String): List<FoodRefEntry> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        return if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            parseJsonEntries(trimmed)
        } else {
            parseCsvEntries(trimmed)
        }
    }

    private fun parseJsonEntries(raw: String): List<FoodRefEntry> {
        val root = JsonParser.parseString(raw)
        val arr = when {
            root.isJsonArray -> root.asJsonArray
            root.isJsonObject && root.asJsonObject.has("foods") -> root.asJsonObject.getAsJsonArray("foods")
            else -> return emptyList()
        }
        return arr.mapNotNull { el ->
            if (!el.isJsonObject) return@mapNotNull null
            val o = el.asJsonObject
            fun str(vararg keys: String): String? = keys.firstNotNullOfOrNull { k ->
                o.get(k)?.takeIf { !it.isJsonNull }?.asString?.trim()?.takeIf { it.isNotEmpty() }
            }
            fun num(vararg keys: String): Double? = keys.firstNotNullOfOrNull { k ->
                val v = o.get(k)?.takeIf { !it.isJsonNull }?.asString?.trim() ?: return@firstNotNullOfOrNull null
                v.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
            }
            val name = str("n", "foodName", "name") ?: return@mapNotNull null
            val kcal = num("k", "energyKCal", "energyKcal", "kcal", "calories") ?: return@mapNotNull null
            val aliases = o.get("a")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull {
                it.takeIf { e -> !e.isJsonNull }?.asString?.trim()?.takeIf { s -> s.isNotEmpty() }
            }
            FoodRefEntry(
                n = name,
                c = str("c", "category") ?: "自定义",
                k = kcal,
                p = num("p", "protein", "proteins100") ?: 0.0,
                f = num("f", "fat", "fat100") ?: 0.0,
                ch = num("ch", "CHO", "carbs", "carbohydrates100") ?: 0.0,
                fb = num("fb", "dietaryFiber", "fiber"),
                na = num("na", "Na", "sodium"),
                cl = num("cl", "cholesterol"),
                b = str("b", "baseName"),
                a = aliases
            )
        }
    }

    private fun parseCsvEntries(raw: String): List<FoodRefEntry> {
        val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return emptyList()
        val firstCols = lines.first().split(',', '\t', '，').map { it.trim().lowercase() }
        val hasHeader = firstCols.any { it in listOf("name", "foodname", "食物", "名称", "热量", "kcal", "energykcal") }
        val dataLines = if (hasHeader) lines.drop(1) else lines
        return dataLines.mapNotNull { line ->
            val cols = line.split(',', '\t', '，').map { it.trim() }
            if (cols.size < 2) return@mapNotNull null
            val name = cols[0]
            val kcal = cols[1].toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: return@mapNotNull null
            FoodRefEntry(
                n = name,
                c = "自定义",
                k = kcal,
                p = cols.getOrNull(2)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                f = cols.getOrNull(3)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                ch = cols.getOrNull(4)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            )
        }
    }

    fun importFromText(context: Context, text: String): Int {
        load(context)
        val parsed = parseImportText(text)
        if (parsed.isEmpty()) return 0
        synchronized(this) {
            val map = LinkedHashMap<String, FoodRefEntry>()
            customEntries.forEach { map[it.n] = it }
            parsed.forEach { map[it.n] = it }
            customEntries = map.values.toList()
            File(context.filesDir, CUSTOM_FILE_NAME).writeText(Gson().toJson(customEntries), Charsets.UTF_8)
            rebuildMerged()
        }
        return parsed.size
    }

    fun clearCustom(context: Context) {
        synchronized(this) {
            customEntries = emptyList()
            File(context.filesDir, CUSTOM_FILE_NAME).delete()
            rebuildMerged()
        }
    }

    internal fun setForTest(items: List<FoodRefEntry>) {
        builtInEntries = items
        customEntries = emptyList()
        rebuildMerged()
        loaded = true
    }

    fun findExactOrBest(query: String): Meal? {
        val q = query.trim()
        if (q.isEmpty() || entries.isEmpty()) return null

        entries.firstOrNull { it.n == q }?.let { return it.toMeal() }

        val baseMatches = entries.filter { it.b == q }
        if (baseMatches.isNotEmpty()) {
            return pickPreferred(baseMatches).toMeal()
        }

        val aliasMatches = entries.filter { it.a?.any { alias -> alias == q } == true }
        if (aliasMatches.isNotEmpty()) {
            return pickPreferred(aliasMatches).toMeal()
        }

        return null
    }

    fun search(query: String, limit: Int = 20): List<Meal> {
        val q = query.trim()
        if (q.isEmpty() || entries.isEmpty()) return emptyList()
        val matched = entries.mapNotNull { e ->
            val score = matchScore(e, q)
            if (score > 0) e to score else null
        }
        return matched
            .sortedWith(compareByDescending<Pair<FoodRefEntry, Int>> { it.second }.thenBy { it.first.n.length })
            .take(limit)
            .map { it.first.toMeal() }
    }

    private fun pickPreferred(list: List<FoodRefEntry>): FoodRefEntry {
        return list.firstOrNull { it.n.contains("代表值") }
            ?: list.firstOrNull { it.n.contains("（鲜）") || it.n.contains("鲜") }
            ?: list.firstOrNull { it.n.contains("蒸") || it.n.contains("熟") }
            ?: list.minBy { it.n.length }
    }

    private fun matchScore(e: FoodRefEntry, q: String): Int {
        return when {
            e.n == q -> 100
            e.b == q -> 90
            e.a?.any { it == q } == true -> 85
            e.n.startsWith(q) -> if (e.n.contains("代表值")) 80 else 70
            e.b?.startsWith(q) == true -> 65
            e.n.contains(q, ignoreCase = true) -> if (e.n.contains("代表值")) 55 else 45
            e.a?.any { it.contains(q, ignoreCase = true) } == true -> 40
            else -> 0
        }
    }
}

