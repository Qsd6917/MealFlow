package com.example.nutritracker.feature.meal

import android.content.Context
import com.example.nutritracker.data.entity.Meal
import com.example.nutritracker.data.entity.MealSource
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.InputStreamReader

data class FoodRefEntry(
    @SerializedName("n") val n: String = "",
    @SerializedName("c") val c: String = "",
    @SerializedName("k") val k: Double = 0.0,
    @SerializedName("p") val p: Double = 0.0,
    @SerializedName("f") val f: Double = 0.0,
    @SerializedName("ch") val ch: Double = 0.0,
    @SerializedName("fb") val fb: Double? = null,
    @SerializedName("na") val na: Double? = null,
    @SerializedName("cl") val cl: Double? = null,
    @SerializedName("b") val b: String? = null,
    @SerializedName("a") val a: List<String>? = null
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

    internal fun reload(context: Context) = synchronized(this) {
        loaded = false
        load(context)
    }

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

    fun exportCustomJson(context: Context): String? {
        load(context)
        val file = File(context.filesDir, CUSTOM_FILE_NAME)
        return synchronized(this) {
            when {
                customEntries.isNotEmpty() -> Gson().toJson(customEntries)
                file.exists() -> runCatching { file.readText(Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotBlank() }
                else -> null
            }
        }
    }

    fun importCustomJson(context: Context, json: String, merge: Boolean = true): Int {
        load(context)
        val parsed = runCatching { parseJsonEntries(json) }.getOrDefault(emptyList())
        if (parsed.isEmpty()) return 0
        synchronized(this) {
            val map = LinkedHashMap<String, FoodRefEntry>()
            if (merge) {
                customEntries.forEach { if (it.n.isNotBlank()) map[it.n] = it }
                parsed.forEach { if (it.n.isNotBlank() && it.n !in map) map[it.n] = it }
            } else {
                customEntries.forEach { if (it.n.isNotBlank()) map[it.n] = it }
                parsed.forEach { if (it.n.isNotBlank()) map[it.n] = it }
            }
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

    private val aliasGroups: List<List<String>> = listOf(
        listOf("鸡胸脯肉", "鸡胸肉", "鸡大胸", "鸡胸"),
        listOf("番茄", "西红柿", "洋柿子"),
        listOf("马铃薯", "土豆", "洋芋", "山药蛋"),
        listOf("西兰花", "绿花菜", "青花菜", "绿花椰菜"),
        listOf("香菇", "冬菇", "花菇"),
        listOf("黑木耳", "木耳", "云耳"),
        listOf("小白菜", "青菜", "上海青", "油菜"),
        listOf("黄瓜", "青瓜"),
        listOf("甘薯", "红薯", "地瓜", "番薯"),
        listOf("花生仁", "花生米", "花生"),
        listOf("鸡蛋", "土鸡蛋", "草鸡蛋", "鲜鸡蛋"),
        listOf("小葱", "香葱", "细葱"),
        listOf("大蒜", "蒜瓣", "蒜头"),
        listOf("豆腐", "老豆腐", "北豆腐"),
        listOf("内酯豆腐", "嫩豆腐", "南豆腐"),
        listOf("菠菜", "波棱菜"),
        listOf("包菜", "卷心菜", "圆白菜", "甘蓝"),
        listOf("生菜", "叶用莴苣"),
        listOf("茄子", "长茄子", "圆茄子"),
        listOf("玉米", "甜玉米", "棒子"),
        listOf("牛奶", "纯牛奶", "鲜牛奶"),
        listOf("牛肉", "瘦牛肉", "黄牛肉"),
        listOf("猪肉", "猪瘦肉", "里脊肉")
    )

    private val aliasIndex: Map<String, List<String>> = buildMap {
        aliasGroups.forEach { group ->
            group.forEach { term ->
                put(term, group)
            }
        }
    }

    private val highVarianceKeywords: Set<String> = setOf(
        "香菇", "木耳", "银耳", "虾仁", "腐竹", "海带", "粉丝", "粉条", "竹笋", "紫菜", "黄花菜"
    )

    private val pinyinHints: Map<String, List<String>> = mapOf(
        "jxr" to listOf("鸡胸脯肉", "鸡胸肉"), "jixiongrou" to listOf("鸡胸脯肉", "鸡胸肉"), "jixiongpurou" to listOf("鸡胸脯肉"),
        "xhs" to listOf("番茄", "西红柿"), "xihongshi" to listOf("番茄", "西红柿"), "fq" to listOf("番茄"), "fanqie" to listOf("番茄"),
        "xlh" to listOf("西兰花"), "xilanhua" to listOf("西兰花"),
        "td" to listOf("马铃薯", "土豆"), "tudou" to listOf("马铃薯", "土豆"), "malingshu" to listOf("马铃薯"),
        "xg" to listOf("香菇"), "xianggu" to listOf("香菇"),
        "me" to listOf("黑木耳", "木耳"), "muer" to listOf("黑木耳", "木耳"),
        "jd" to listOf("鸡蛋"), "jidan" to listOf("鸡蛋"),
        "nn" to listOf("牛奶"), "niunai" to listOf("牛奶"),
        "mf" to listOf("米饭"), "mifan" to listOf("米饭"),
        "df" to listOf("豆腐", "内酯豆腐"), "doufu" to listOf("豆腐", "内酯豆腐"), "nzdf" to listOf("内酯豆腐"), "neizhidoufu" to listOf("内酯豆腐"),
        "xr" to listOf("虾仁"), "xiaren" to listOf("虾仁"),
        "pg" to listOf("苹果"), "pingguo" to listOf("苹果"),
        "xj" to listOf("香蕉"), "xiangjiao" to listOf("香蕉"),
        "nr" to listOf("牛肉"), "niurou" to listOf("牛肉"),
        "zr" to listOf("猪肉"), "zhurou" to listOf("猪肉"),
        "bc" to listOf("菠菜"), "bocai" to listOf("菠菜"),
        "hg" to listOf("黄瓜"), "huanggua" to listOf("黄瓜"),
        "ym" to listOf("玉米"), "yumi" to listOf("玉米"),
        "hs" to listOf("甘薯", "红薯"), "hongshu" to listOf("甘薯", "红薯"),
        "wwc" to listOf("娃娃菜"), "wawacai" to listOf("娃娃菜"),
        "dj" to listOf("豆浆"), "doujiang" to listOf("豆浆"),
        "mt" to listOf("馒头"), "mantou" to listOf("馒头"),
        "bz" to listOf("包子"), "baozi" to listOf("包子"),
        "jz" to listOf("饺子"), "jiaozi" to listOf("饺子"),
        "byg" to listOf("白玉菇"), "baiyugu" to listOf("白玉菇")
    )

    fun expandAliases(query: String): List<String> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val lower = q.lowercase()
        val pinyinExpanded = pinyinHints[lower]
            ?: if (lower.length >= 2 && lower.all { it in 'a'..'z' }) {
                pinyinHints.filterKeys { it.startsWith(lower) }.values.flatten()
            } else emptyList()
        val seed = (listOf(q) + pinyinExpanded).distinct()
        return buildList {
            seed.forEach { term ->
                add(term)
                aliasIndex[term]?.forEach { alias -> add(alias) }
            }
        }.distinct()
    }

    fun isHighVarianceFood(name: String): Boolean {
        val n = name.trim()
        return highVarianceKeywords.any { n.contains(it) }
    }

    fun findExactOrBest(query: String): Meal? {
        val q = query.trim()
        if (q.isEmpty() || entries.isEmpty()) return null
        val terms = expandAliases(q)

        for (term in terms) {
            entries.firstOrNull { it.n == term }?.let { return it.toMeal() }
        }
        for (term in terms) {
            val baseMatches = entries.filter { it.b == term }
            if (baseMatches.isNotEmpty()) {
                return pickPreferred(baseMatches).toMeal()
            }
        }
        for (term in terms) {
            val aliasMatches = entries.filter { it.a?.any { alias -> alias == term } == true }
            if (aliasMatches.isNotEmpty()) {
                return pickPreferred(aliasMatches).toMeal()
            }
        }

        return null
    }

    fun findAmbiguityCandidates(name: String, limit: Int = 5): List<Meal> {
        val q = name.trim()
        if (q.isEmpty() || !isHighVarianceFood(q)) return emptyList()
        val hits = search(q, limit = limit)
        if (hits.size < 2) return emptyList()
        val minKcal = hits.minOf { it.energyKcal100 }
        val maxKcal = hits.maxOf { it.energyKcal100 }
        return if (maxKcal - minKcal >= 40.0) hits else emptyList()
    }

    private val traditionalCategoryMap: Map<String, String> = mapOf(
        "魚貝類" to "鱼贝类",
        "加工調理食品及其他類" to "加工调理食品及其他类",
        "蔬菜類" to "蔬菜类",
        "水果類" to "水果类",
        "肉類" to "肉类",
        "調味料及香辛料類" to "调味料及香辛料类",
        "糕餅點心類" to "糕饼点心类",
        "穀物類" to "谷物类",
        "乳品類" to "乳品类",
        "蛋類" to "蛋类",
        "飲料類" to "饮料类",
        "菇類" to "菇类",
        "澱粉類" to "淀粉类",
        "豆類" to "豆类",
        "堅果及種子類" to "坚果及种子类",
        "油脂類" to "油脂类"
    )

    private fun normalizeCategory(raw: String): String {
        val trimmed = raw.trim().ifEmpty { "其他" }
        return traditionalCategoryMap[trimmed] ?: trimmed
    }

    fun categories(limit: Int = 20): List<Pair<String, Int>> {
        if (entries.isEmpty()) return emptyList()
        return entries
            .groupBy { normalizeCategory(it.c) }
            .map { (cat, list) -> cat to list.size }
            .sortedByDescending { it.second }
            .take(limit)
    }

    fun browseByCategory(category: String?, query: String, limit: Int = 80): List<Meal> {
        if (entries.isEmpty()) return emptyList()
        val cat = category?.trim().orEmpty()
        val pool = if (cat.isEmpty()) entries else entries.filter { normalizeCategory(it.c) == cat }
        val q = query.trim()
        if (q.isEmpty()) {
            return pool.take(limit).map { it.toMeal() }
        }
        val terms = expandAliases(q)
        return pool.mapNotNull { e ->
            val bestScore = terms.mapIndexed { idx, term ->
                val raw = matchScore(e, term)
                if (raw <= 0) 0 else if (idx == 0) raw else (raw - 5).coerceAtLeast(1)
            }.maxOrNull() ?: 0
            if (bestScore > 0) e to bestScore else null
        }
            .sortedWith(compareByDescending<Pair<FoodRefEntry, Int>> { it.second }.thenBy { it.first.n.length })
            .take(limit)
            .map { it.first.toMeal() }
    }

    fun search(query: String, limit: Int = 20): List<Meal> {
        val q = query.trim()
        if (q.isEmpty() || entries.isEmpty()) return emptyList()
        val terms = expandAliases(q)
        val matched = entries.mapNotNull { e ->
            val bestScore = terms.mapIndexed { idx, term ->
                val raw = matchScore(e, term)
                if (raw <= 0) 0 else if (idx == 0) raw else (raw - 5).coerceAtLeast(1)
            }.maxOrNull() ?: 0
            if (bestScore > 0) e to bestScore else null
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
            ?: list.filterNot { it.n.contains("（干）") || it.n.contains("干制") }.minByOrNull { it.n.length }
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

