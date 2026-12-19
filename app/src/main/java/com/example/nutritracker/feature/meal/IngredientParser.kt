package com.example.nutritracker.feature.meal

import com.example.nutritracker.data.entity.Meal
import com.example.nutritracker.util.UnitCalc
import java.text.Normalizer
import kotlin.math.roundToInt

data class IngredientDraft(
    val name: String, val grams: String, val energy: String, val kj: Boolean = false,
    val whole: Boolean = false, val note: String = "", val food: Meal? = null, val dish:String = "", val volume:Boolean = false
) {
    val amount get() = grams.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 && it <= 100000 }
    val per100: Double? get() {
        val raw = energy.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 } ?: return null
        val kcal = if (kj) UnitCalc.kjToKcal(raw) else raw
        val result = if (whole) kcal * 100 / (amount ?: return null) else kcal
        return result.takeIf { it.isFinite() && it <= 1000 }
    }
    val total: Double? get() = if (name.isBlank()) null else per100?.let { it * (amount ?: return null) / 100 }

    fun toggleKj(): IngredientDraft {
        val nextKj = !kj
        val raw = energy.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
        val converted = raw?.let {
            val v = if (nextKj) UnitCalc.kcalToKj(it) else UnitCalc.kjToKcal(it)
            IngredientParser.fmt((v * 10.0).roundToInt() / 10.0)
        } ?: energy
        return copy(energy = converted, kj = nextKj, note = "手动标注")
    }
}

data class ParsedInput(
    val dishName: String = "",
    val rows: List<IngredientDraft> = emptyList(),
    val isStructured: Boolean = false
)

object IngredientParser {
    const val example = "100g香菇 内酯豆腐200g每百克223千焦 娃娃菜180g 姜丝适量 小葱25g 虾仁50g每百克194千焦 白玉菇80g 鸡蛋两个 盐胡椒粉适量 酱油醋8ml"
    private const val number = """\d+(?:\.\d+)?"""
    private val label = Regex("""(每(?:百|100)\s*(?:克|g|ml)|总计|共|整份|热量)?\s*[:：]?\s*($number)\s*(千焦|千卡|大卡|kcal|kj)(?:\s*/\s*(?:100\s*(?:克|g|ml)|百克|克|g))?""", RegexOption.IGNORE_CASE)
    private val perHundredHint = Regex("""(?:每\s*(?:百|100)\s*(?:克|g|ml)|/\s*100\s*(?:g|克|ml)|kcal\s*/\s*100\s*g|kj\s*/\s*100\s*g)""", RegexOption.IGNORE_CASE)
    private val perSingleGramHint = Regex("""($number)\s*(千焦|千卡|大卡|kcal|kj)\s*/\s*(?:g|克)""", RegexOption.IGNORE_CASE)
    private val qty = Regex("""适量|若干|少许|($number|[一二两三四五六七八九十半]+)\s*(公斤|千克|kg|毫升|ml|克|g|个|枚|只|颗|片|勺|碗|份|杯|袋|瓶|升|l|斤|两)""",RegexOption.IGNORE_CASE)
    private val chinese = mapOf("半" to .5,"两" to 2.0) + "一二三四五六七八九十".mapIndexed { i,c -> c.toString() to (i+1).toDouble() }
    private val dishHeaderRegex = Regex("""^(?:菜名|菜品|菜谱|名称)\s*[：:]\s*(.+)$""")
    private val metaLineRegex = Regex("""^(?:食材(?:及对应热量|清单|列表)?|配料|原料|用料|主料|辅料|调料|做法|步骤|整道菜总热量|总热量|热量总计|合计|总计|小计|数据来源|参考来源|营养来源|备注|说明|提示|温馨提示|注意)\s*[：:]?.*$""")
    private val bulletPrefixRegex = Regex("""^(?:[·•\-*—]+|\d+[.、)）])\s*""")
    private val explicitDishPrefixRegex = Regex("""^([^：:\n]{1,24})[：:]""")
    // Approximate raw / cooked reference foods, editable before logging.
    private fun ref(name:String,kcal:Double,p:Double,c:Double,f:Double) =
        Meal(name=name, energyKcal100=kcal, proteins100=p, carbohydrates100=c, fat100=f)
    val pantry = listOf(
        ref("鸡蛋",143.0,12.6,.7,9.5), ref("香菇",34.0,2.2,6.8,.5),
        ref("娃娃菜",16.0,1.2,3.2,.2), ref("小葱",32.0,1.8,7.3,.2),
        ref("白玉菇",27.0,2.7,4.7,.2), ref("姜丝",80.0,1.8,17.8,.8),
        ref("米饭",116.0,2.6,25.9,.3), ref("西兰花",34.0,2.8,6.6,.4),
        ref("番茄",18.0,.9,3.9,.2), ref("西红柿",18.0,.9,3.9,.2),
        ref("黄瓜",15.0,.7,3.6,.1), ref("香蕉",89.0,1.1,22.8,.3),
        ref("苹果",52.0,.3,13.8,.2)
    )
    fun fmt(v: Double) = v.toString().removeSuffix(".0")

    fun parseStructured(text: String, library: List<Meal> = emptyList()): ParsedInput {
        val normalizedText = Normalizer.normalize(text, Normalizer.Form.NFKC).trim()
        if (normalizedText.isBlank()) return ParsedInput()

        val rawLines = normalizedText.lines().map { it.trim() }.filter { it.isNotBlank() }
        var dishName = ""
        val contentLines = mutableListOf<String>()

        for (line in rawLines) {
            val dishMatch = dishHeaderRegex.matchEntire(line)
            if (dishMatch != null) {
                if (dishName.isBlank()) dishName = dishMatch.groupValues[1].trim()
                continue
            }
            if (metaLineRegex.matches(line)) {
                continue
            }
            contentLines.add(line)
        }

        val hasBulletedOrColonLines = contentLines.size > 1 && contentLines.any {
            bulletPrefixRegex.containsMatchIn(it) || it.contains('：') || it.contains(':')
        }

        if (hasBulletedOrColonLines) {
            val rows = contentLines.mapNotNull { line ->
                parseStructuredLine(line, library, dishName)
            }
            if (rows.isNotEmpty()) {
                return ParsedInput(dishName = dishName, rows = rows, isStructured = true)
            }
        }

        val joined = contentLines.joinToString(" ")
        var body = joined
        if (dishName.isBlank()) {
            val prefix = explicitDishPrefixRegex.find(joined)
            if (prefix != null) {
                val candidate = prefix.groupValues[1].trim()
                val afterColon = joined.substring(prefix.range.last + 1).trim()
                val looksLikeSingleIngredient = qty.containsMatchIn(afterColon) &&
                    !afterColon.contains(Regex("""[\s,，、;；]"""))
                if (candidate.isNotBlank() && !metaLineRegex.matches("$candidate:") && !looksLikeSingleIngredient) {
                    dishName = candidate
                    body = afterColon
                }
            }
        }
        val rows = parse(body, library).map { it.copy(dish = dishName) }
        return ParsedInput(dishName = dishName, rows = rows, isStructured = false)
    }

    private fun parseStructuredLine(line: String, library: List<Meal>, dishName: String): IngredientDraft? {
        var clean = bulletPrefixRegex.replace(line, "").trim()
        if (clean.isBlank() || metaLineRegex.matches(clean)) return null

        val colonIdx = clean.indexOfAny(charArrayOf('：', ':'))
        val explicitName: String
        val detail: String
        if (colonIdx > 0) {
            explicitName = clean.substring(0, colonIdx).trim()
            detail = clean.substring(colonIdx + 1).trim()
        } else {
            explicitName = ""
            detail = clean
        }

        val normalizedDetail = detail
            .replace("约", " ")
            .replace("大约", " ")
            .replace("左右", " ")
            .replace("每百毫升", "每100ml")
            .replace("每100毫升", "每100ml")
            .replace("整包", "整份")
            .replace("每份", "整份")
            .replace(Regex("""每[ \t]*(?:100|百)[ \t]*(?:克|g)[ \t]*""", RegexOption.IGNORE_CASE), "每百克")

        val perGramMatch = perSingleGramHint.find(normalizedDetail)
        val perHundredMatch = label.findAll(normalizedDetail).firstOrNull { perHundredHint.containsMatchIn(it.value) }
        val totalEnergyMatch = label.findAll(normalizedDetail).firstOrNull { !perHundredHint.containsMatchIn(it.value) && perSingleGramHint.find(it.value) == null }

        val chosenEnergyMatch = perHundredMatch ?: totalEnergyMatch
        val q = qty.findAll(normalizedDetail).firstOrNull { m ->
            val u = m.groupValues[2].lowercase()
            u in listOf("g", "克", "kg", "公斤", "千克", "斤", "两", "ml", "毫升", "升", "l")
        } ?: qty.find(normalizedDetail)

        val unit = q?.groupValues?.get(2)?.lowercase().orEmpty()
        val num = q?.groupValues?.get(1).orEmpty()
        val n = num.toDoubleOrNull() ?: chinese[num] ?: Regex("([一二三四五六七八九]?)十([一二三四五六七八九]?)").matchEntire(num)?.let {
            (chinese[it.groupValues[1]] ?: 1.0) * 10 + (chinese[it.groupValues[2]] ?: 0.0)
        }

        val fallbackName = (q?.let { normalizedDetail.removeRange(it.range) } ?: normalizedDetail)
            .replace(label, "")
            .replace(Regex("""[()（）,，热量]"""), " ")
            .trim()
        val name = explicitName.ifBlank { fallbackName }.trim()
        if (name.isBlank()) return null

        val known = library.firstOrNull { it.name == name && !it.isArchived }
        val food = known ?: pantry.find { it.name == name } ?: FoodReferenceDb.findExactOrBest(name)
        val multiplier = when (unit) {
            "g", "克" -> 1.0
            "ml", "毫升" -> if (normalizedDetail.contains("每100ml") || perHundredMatch != null || totalEnergyMatch != null) 1.0 else null
            "升", "l" -> if (normalizedDetail.contains("每100ml")) 1000.0 else null
            "kg", "公斤", "千克" -> 1000.0
            "斤" -> 500.0
            "两" -> 50.0
            "个", "枚" -> if (name == "鸡蛋") 50.0 else null
            "份" -> known?.portionGrams
            else -> null
        }
        val grams = if (n != null && multiplier != null) fmt(n * multiplier) else ""

        val energyStr: String
        val isKj: Boolean
        val isWhole: Boolean
        when {
            perHundredMatch != null -> {
                energyStr = perHundredMatch.groupValues[2]
                isKj = perHundredMatch.groupValues[3].lowercase() in listOf("千焦", "kj")
                isWhole = false
            }
            perGramMatch != null -> {
                val perG = perGramMatch.groupValues[1].toDoubleOrNull()
                energyStr = if (perG != null) fmt(perG * 100.0) else ""
                isKj = perGramMatch.groupValues[2].lowercase() in listOf("千焦", "kj")
                isWhole = false
            }
            totalEnergyMatch != null -> {
                energyStr = totalEnergyMatch.groupValues[2]
                isKj = totalEnergyMatch.groupValues[3].lowercase() in listOf("千焦", "kj")
                isWhole = true
            }
            food != null -> {
                energyStr = fmt(food.energyKcal100)
                isKj = false
                isWhole = false
            }
            else -> {
                energyStr = ""
                isKj = false
                isWhole = false
            }
        }

        val hasEnergy = energyStr.isNotBlank()
        val note = listOfNotNull(
            when {
                grams.isBlank() -> (q?.value ?: "未称重") + " · 请补克重"
                unit in listOf("个", "枚") -> "按每个约 50 g"
                else -> null
            },
            when {
                perHundredMatch != null || perGramMatch != null || totalEnergyMatch != null -> "输入标注"
                known != null -> "个人食物库"
                food != null -> "参考估算"
                !hasEnergy -> "请补热量"
                else -> null
            }
        ).joinToString(" · ")

        return IngredientDraft(
            name = name,
            grams = grams,
            energy = energyStr,
            kj = isKj,
            whole = isWhole,
            note = note,
            food = food,
            dish = dishName,
            volume = unit in listOf("毫升", "ml", "l", "升")
        )
    }

    fun parse(text: String, library: List<Meal> = emptyList()): List<IngredientDraft> {
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFKC).replace("一个半","1.5个").replace("四分之一","0.25").replace("每百毫升","每100ml").replace("每100毫升","每100ml").replace("整包","整份").replace("每份","整份")
            .replace(Regex("""每[ \t]*(?:100|百)[ \t]*(?:克|g)[ \t]*""",RegexOption.IGNORE_CASE),"每百克")
            .replace(Regex("""(?<=\d)[ \t]+(?=kg|ml|g|克|毫升|千焦|千卡|kcal|kj)""",RegexOption.IGNORE_CASE),"")
            .replace(Regex("""[ \t]+(?=每(?:百|100)|总计|共\d|整份)"""),"")
            .replace(Regex("""(?<=每百克|每100克|每100g)[ \t]+"""),"")
            .replace(Regex("""(?<=[\p{IsHan}])[ \t]+(?=(?:$number|[一两二三四五六七八九十半])(?:克|g|ml|毫升|个|枚|千卡|千焦)(?:\s|$))"""),"")
        return normalized.split(Regex("""[\s,，、;；。]+""")).filter { it.isNotBlank() }.map { piece ->
            val e = label.find(piece)
            val plain = e?.let { piece.removeRange(it.range) } ?: piece
            val q = qty.find(plain)
            val name = (q?.let { plain.removeRange(it.range) } ?: plain).trim().trim(':')
            val unit = q?.groupValues?.get(2)?.lowercase().orEmpty()
            val num = q?.groupValues?.get(1).orEmpty()
            val n = num.toDoubleOrNull() ?: chinese[num] ?: Regex("([一二三四五六七八九]?)十([一二三四五六七八九]?)").matchEntire(num)?.let {
                (chinese[it.groupValues[1]] ?: 1.0) * 10 + (chinese[it.groupValues[2]] ?: 0.0)
            }
            val known = library.firstOrNull { it.name == name && !it.isArchived }
            val food = known ?: pantry.find { it.name == name } ?: FoodReferenceDb.findExactOrBest(name)
            val multiplier = when (unit) {
                "g","克" -> 1.0
                "ml","毫升" -> if (piece.contains("每100ml")) 1.0 else null
                "升","l" -> if (piece.contains("每100ml")) 1000.0 else null
                "kg","公斤","千克" -> 1000.0
                "斤" -> 500.0
                "两" -> 50.0
                "个","枚" -> if (name=="鸡蛋") 50.0 else null
                "份" -> known?.portionGrams
                else -> null
            }
            val grams = if (n!=null && multiplier!=null) fmt(n*multiplier) else ""
            val note = listOfNotNull(
                when {
                    grams.isBlank() -> (q?.value ?: "未称重")+" · 请补克重"
                    unit in listOf("个","枚") -> "按每个约 50 g"
                    else -> null
                },
                when {
                    e!=null -> "输入标注"
                    known!=null -> "个人食物库"
                    food!=null -> "参考估算"
                    else -> "请补热量"
                }
            ).joinToString(" · ")
            IngredientDraft(name,grams,e?.groupValues?.get(2) ?: food?.energyKcal100?.let(::fmt).orEmpty(),
                e?.groupValues?.get(3)?.lowercase() in listOf("千焦","kj"),
                e!=null && !e.value.startsWith("每"),note,food,volume=unit in listOf("毫升","ml","l","升"))
        }
    }
}
