package com.example.nutritracker.feature.meal

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.nutritracker.data.entity.Meal
import com.example.nutritracker.data.entity.MealSource
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.InputStreamReader

data class BarcodeFoodEntry(
    @SerializedName("barcode") val barcode: String = "",
    @SerializedName("name") val name: String = "",
    @SerializedName("kcal100") val kcal100: Double = 0.0,
    @SerializedName("protein100") val protein100: Double = 0.0,
    @SerializedName("fat100") val fat100: Double = 0.0,
    @SerializedName("carbs100") val carbs100: Double = 0.0,
    @SerializedName("sodium100") val sodium100: Double? = null,
    @SerializedName("sugars100") val sugars100: Double? = null,
    @SerializedName("fiber100") val fiber100: Double? = null,
    @SerializedName("satFat100") val satFat100: Double? = null
) {
    fun toMeal(): Meal = Meal(
        name = name,
        source = MealSource.MANUAL,
        energyKcal100 = kcal100,
        proteins100 = protein100,
        fat100 = fat100,
        carbohydrates100 = carbs100,
        sodium100 = sodium100,
        sugars100 = sugars100,
        fiber100 = fiber100,
        saturatedFat100 = satFat100
    )

    companion object {
        fun fromMeal(barcode: String, meal: Meal): BarcodeFoodEntry = BarcodeFoodEntry(
            barcode = barcode.trim(),
            name = meal.name.trim(),
            kcal100 = meal.energyKcal100,
            protein100 = meal.proteins100,
            fat100 = meal.fat100,
            carbs100 = meal.carbohydrates100,
            sodium100 = meal.sodium100,
            sugars100 = meal.sugars100,
            fiber100 = meal.fiber100,
            satFat100 = meal.saturatedFat100
        )
    }
}

object PersonalBarcodes {
    private const val FILE_NAME = "personal_barcodes.json"

    @Volatile
    private var entries: Map<String, BarcodeFoodEntry> = emptyMap()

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
                    val type = object : TypeToken<List<BarcodeFoodEntry>>() {}.type
                    val list = file.inputStream().use { stream ->
                        InputStreamReader(stream, Charsets.UTF_8).use { reader ->
                            Gson().fromJson<List<BarcodeFoodEntry>>(reader, type) ?: emptyList()
                        }
                    }
                    list.filter { it.barcode.isNotBlank() && it.name.isNotBlank() }.associateBy { it.barcode }
                }.getOrDefault(emptyMap())
            } else emptyMap()
            loaded = true
        }
    }

    fun lookup(barcode: String): Meal? = entries[barcode.trim()]?.toMeal()

    suspend fun find(context: Context, barcode: String) = withContext(Dispatchers.IO) {
        load(context)
        lookup(barcode)
    }

    suspend fun save(context: Context, barcode: String, meal: Meal) = withContext(Dispatchers.IO) {
        val code = barcode.trim()
        if (code.isEmpty() || meal.name.isBlank()) return@withContext
        load(context)
        synchronized(this) {
            val map = LinkedHashMap(entries)
            map[code] = BarcodeFoodEntry.fromMeal(code, meal)
            persist(context, map)
            entries = map
        }
    }

    fun exportJson(context: Context): String? {
        load(context)
        return synchronized(this) {
            if (entries.isEmpty()) null else Gson().toJson(entries.values.toList())
        }
    }

    fun importJson(context: Context, json: String, merge: Boolean = true): Int {
        load(context)
        val type = object : TypeToken<List<BarcodeFoodEntry>>() {}.type
        val parsed = runCatching { Gson().fromJson<List<BarcodeFoodEntry>>(json, type) ?: emptyList() }
            .getOrDefault(emptyList())
            .filter { it.barcode.isNotBlank() && it.name.isNotBlank() }
        if (parsed.isEmpty()) return 0
        synchronized(this) {
            val map = LinkedHashMap(entries)
            parsed.forEach { item ->
                if (!merge || item.barcode !in map) map[item.barcode] = item
            }
            persist(context, map)
            entries = map
        }
        return parsed.size
    }

    internal fun setForTest(items: List<BarcodeFoodEntry>) {
        entries = items.associateBy { it.barcode }
        loaded = true
    }

    private fun persist(context: Context, entries: Map<String, BarcodeFoodEntry>) {
        File(context.filesDir, FILE_NAME).writeText(Gson().toJson(entries.values.toList()), Charsets.UTF_8)
    }
}
