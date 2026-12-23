package com.example.nutritracker.data

import android.content.Context
import com.example.nutritracker.feature.meal.DishTemplates
import com.example.nutritracker.feature.meal.FoodReferenceDb
import com.example.nutritracker.feature.meal.PersonalBarcodes
import com.example.nutritracker.feature.meal.PersonalPortions
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.util.zip.ZipInputStream

/** Stage bounded entries on the same filesystem. Only promote files inside the Room transaction. */
internal class RestoreFiles(private val images: File) {
    private val dir = Files.createTempDirectory(images.absoluteFile.parentFile!!.toPath(), ".restore-").toFile()
    private val staged = mutableMapOf<String, File>()
    private val undo = mutableListOf<() -> Unit>()
    private val extras = setOf("custom_food_ref.json", "personal_portions.json", "personal_barcodes.json", "dish_templates.json")
    var imported = 0
    var skipped = 0

    fun unpack(input: InputStream, diet: Boolean): File {
        val buffer = ByteArray(32768)
        var total = 0L
        var count = 0
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                val image = name.startsWith("images/") && name.substringAfter('/').let {
                    it.isNotBlank() && it != "." && it != ".." && '/' !in it && '\\' !in it
                }
                val keep = !entry.isDirectory && (name == "data.json" || diet && (image || name in extras))
                val limit = if (name in extras) 8L shl 20 else 32L shl 20
                if (++count > 50000) throw IOException("Too many backup entries")
                val output: OutputStream? = if (keep) {
                    if (name in staged) throw IOException("Duplicate backup entry")
                    val file = File(dir, count.toString())
                    staged[name] = file
                    file.outputStream()
                } else null
                output.use {
                    var size = 0L
                    while (true) {
                        val n = zip.read(buffer)
                        if (n < 0) break
                        size += n
                        total += n
                        if (size > limit || total > (4L shl 30)) throw IOException("Backup size limit exceeded")
                        it?.write(buffer, 0, n)
                    }
                }
            }
        }
        return staged["data.json"] ?: throw IOException("ZIP 中未找到 data.json")
    }

    fun apply(context: Context?, merge: Boolean): Int {
        var refs = 0
        if (context != null) for (name in extras) {
            val source = staged[name] ?: continue
            val json = source.readText()
            val array = com.google.gson.JsonParser.parseString(json).asJsonArray
            if (array.size() == 0) continue
            val target = File(context.filesDir, name)
            val old = if (target.exists()) target.copyTo(File(dir, name)) else null
            undo += {
                if (old != null) old.copyTo(target, overwrite = true) else Files.deleteIfExists(target.toPath())
                when (name) {
                    "custom_food_ref.json" -> FoodReferenceDb.reload(context)
                    "personal_portions.json" -> PersonalPortions.reload(context)
                    "dish_templates.json" -> DishTemplates.reload(context)
                    else -> PersonalBarcodes.reload(context)
                }
            }
            val n = when (name) {
                "custom_food_ref.json" -> FoodReferenceDb.importCustomJson(context, json, merge).also { refs = it }
                "personal_portions.json" -> PersonalPortions.importJson(context, json, merge)
                "dish_templates.json" -> DishTemplates.importJson(context, json, merge)
                else -> PersonalBarcodes.importJson(context, json, merge)
            }
            if (n == 0) throw IOException("Invalid $name")
        }
        for ((name, source) in staged) {
            if (!name.startsWith("images/")) continue
            if (images.mkdirs()) undo += { images.delete() }
            val file = File(images, name.substringAfter('/'))
            if (file.exists()) {
                skipped++
                continue
            }
            Files.move(source.toPath(), file.toPath())
            undo += { Files.deleteIfExists(file.toPath()) }
            imported++
        }
        return refs
    }

    fun rollback(error: Throwable) {
        undo.asReversed().forEach { runCatching(it).onFailure(error::addSuppressed) }
    }

    fun close() { dir.deleteRecursively() }
}
