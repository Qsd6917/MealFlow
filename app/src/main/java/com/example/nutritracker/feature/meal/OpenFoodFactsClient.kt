package com.example.nutritracker.feature.meal

import com.example.nutritracker.data.entity.Meal
import com.example.nutritracker.data.entity.MealSource
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

object OpenFoodFactsClient {
    private const val SEARCH_URL = "https://search.openfoodfacts.org/search"
    private const val USER_AGENT = "MealFlow/1.5 (Android)"
    private const val FIELDS = "product_name,product_name_zh,brands,code,nutriments"

    fun search(
        http: OkHttpClient,
        query: String,
        limit: Int = 20
    ): List<Meal> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()

        val url = SEARCH_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", trimmed)
            .addQueryParameter("page_size", limit.coerceIn(1, 30).toString())
            .addQueryParameter("fields", FIELDS)
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }
            val body = response.body?.string().orEmpty()
            return parseSearchResponse(body)
        }
    }

    private const val BARCODE_URL = "https://world.openfoodfacts.org/api/v2/product"

    fun lookupBarcode(http: OkHttpClient, barcode: String): Meal? {
        val code = barcode.trim().filter { it.isDigit() }
        if (code.length < 8) return null
        val url = "$BARCODE_URL/$code.json".toHttpUrl().newBuilder()
            .addQueryParameter("fields", FIELDS)
            .build()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        http.newCall(request).execute().use { response ->
            if (response.code == 404) return null
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body?.string().orEmpty()
            return parseBarcodeResponse(body)
        }
    }

    internal fun parseBarcodeResponse(json: String): Meal? {
        if (json.isBlank()) return null
        val root = runCatching { JsonParser.parseString(json).asJsonObject }.getOrNull() ?: return null
        val status = root.get("status")?.asFlexibleDouble()?.toInt() ?: 0
        if (status != 1) return null
        val obj = root.get("product")?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        return parseProductObject(obj)
    }

    internal fun parseSearchResponse(json: String): List<Meal> {
        if (json.isBlank()) return emptyList()
        val root = runCatching { JsonParser.parseString(json).asJsonObject }.getOrNull() ?: return emptyList()
        val products = root.getAsJsonArray("hits") ?: root.getAsJsonArray("products") ?: return emptyList()

        val results = mutableListOf<Meal>()
        val seenNames = HashSet<String>()

        for (element in products) {
            if (!element.isJsonObject) continue
            val meal = parseProductObject(element.asJsonObject) ?: continue
            val dedupeKey = meal.name.lowercase()
            if (!seenNames.add(dedupeKey)) continue
            results.add(meal)
        }
        return results
    }

    private fun parseProductObject(obj: JsonObject): Meal? {
        val zhName = obj.stringOrNull("product_name_zh")
        val rawName = zhName ?: obj.stringOrNull("product_name") ?: return null
        val brand = obj.firstBrandOrNull()

        val displayName = if (brand != null && !rawName.contains(brand, ignoreCase = true)) {
            "$brand · $rawName"
        } else {
            rawName
        }

        val nutriments = obj.get("nutriments")?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val kcal = nutriments.doubleOrNull("energy-kcal_100g")
            ?: nutriments.doubleOrNull("energy-kj_100g")?.let { it / 4.184 }
            ?: nutriments.doubleOrNull("energy_100g")?.let { it / 4.184 }
            ?: return null
        if (kcal < 0.0 || kcal > 1200.0) return null

        val carbs = (nutriments.doubleOrNull("carbohydrates_100g") ?: 0.0).coerceAtLeast(0.0)
        val fat = (nutriments.doubleOrNull("fat_100g") ?: 0.0).coerceAtLeast(0.0)
        val proteins = (nutriments.doubleOrNull("proteins_100g") ?: 0.0).coerceAtLeast(0.0)
        val sugars = nutriments.doubleOrNull("sugars_100g")?.takeIf { it >= 0.0 }
        val satFat = nutriments.doubleOrNull("saturated-fat_100g")?.takeIf { it >= 0.0 }
        val fiber = nutriments.doubleOrNull("fiber_100g")?.takeIf { it >= 0.0 }
        val sodiumMg = nutriments.doubleOrNull("sodium_100g")?.takeIf { it >= 0.0 }?.times(1000.0)
            ?: nutriments.doubleOrNull("salt_100g")?.takeIf { it >= 0.0 }?.times(393.4)

        return Meal(
            name = displayName,
            source = MealSource.MANUAL,
            energyKcal100 = kcal,
            carbohydrates100 = carbs,
            fat100 = fat,
            proteins100 = proteins,
            sugars100 = sugars,
            saturatedFat100 = satFat,
            fiber100 = fiber,
            sodium100 = sodiumMg
        )
    }

    private fun JsonObject.firstBrandOrNull(): String? {
        val el = get("brands") ?: return null
        val raw = when {
            el.isJsonArray -> el.asJsonArray.firstOrNull { it.isJsonPrimitive }?.asString
            el.isJsonPrimitive -> el.asString.split(",").firstOrNull()
            else -> null
        } ?: return null
        return raw.trim()
            .replace(Regex("^[a-z]{2}:"), "")
            .trim()
            .takeIf { it.isNotEmpty() }
    }

    private fun JsonObject.stringOrNull(key: String): String? {
        val el = get(key) ?: return null
        if (el.isJsonNull || !el.isJsonPrimitive) return null
        return el.asString.trim().takeIf { it.isNotEmpty() }
    }

    private fun JsonObject.doubleOrNull(key: String): Double? =
        get(key)?.asFlexibleDouble()

    private fun JsonElement.asFlexibleDouble(): Double? {
        if (isJsonNull || !isJsonPrimitive) return null
        val p = asJsonPrimitive
        return when {
            p.isNumber -> p.asDouble.takeIf { it.isFinite() }
            p.isString -> p.asString.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
            else -> null
        }
    }
}
