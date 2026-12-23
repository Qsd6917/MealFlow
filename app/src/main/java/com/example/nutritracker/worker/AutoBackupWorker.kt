package com.example.nutritracker.worker

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.*
import com.example.nutritracker.data.DataExportManager
import com.example.nutritracker.data.repository.SettingsRepository
import com.example.nutritracker.util.LocaleHelper
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AutoBackupEntryPoint {
    fun dataExportManager(): DataExportManager
    fun settingsRepository(): SettingsRepository
}

object AutoBackupRunner {
    const val AUTO_BACKUP_PREFIX = "MealFlow_auto_"
    val AUTO_BACKUP_REGEX = Regex("""^MealFlow_auto_\d{8}_\d{6}\.zip$""")
    private val TIMESTAMP_FMT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

    fun selectFilesToPrune(fileNames: List<String>, keepCount: Int): List<String> {
        val safeKeep = keepCount.coerceAtLeast(1)
        val matched = fileNames
            .filter { AUTO_BACKUP_REGEX.matches(it) }
            .sortedDescending()
        return if (matched.size <= safeKeep) emptyList() else matched.drop(safeKeep)
    }

    suspend fun runBackup(
        context: Context,
        exportManager: DataExportManager,
        settingsRepo: SettingsRepository
    ): Result<String> = withContext(Dispatchers.IO) {
        val isZh = LocaleHelper.isChinese(context)
        val keepCount = settingsRepo.autoBackupKeepCount.first().coerceIn(1, 30)
        val treeUriStr = settingsRepo.autoBackupTreeUri.first().trim()
        val thumbnailDir = File(context.filesDir, "meal_thumbnails")
        val fileName = "${AUTO_BACKUP_PREFIX}${LocalDateTime.now().format(TIMESTAMP_FMT)}.zip"
        val nowMs = System.currentTimeMillis()

        val result = runCatching {
            if (treeUriStr.isNotEmpty()) {
                val treeUri = Uri.parse(treeUriStr)
                val dirDoc = DocumentFile.fromTreeUri(context, treeUri)
                    ?: throw IOException(LocaleHelper.tr(isZh, "无法访问所选备份目录", "Cannot access selected folder"))
                if (!dirDoc.exists() || !dirDoc.canWrite()) {
                    throw IOException(LocaleHelper.tr(isZh, "备份目录不可写，请重新选择", "Backup folder is not writable"))
                }
                val outDoc = dirDoc.createFile("application/zip", fileName)
                    ?: throw IOException(LocaleHelper.tr(isZh, "创建备份文件失败", "Failed to create backup file"))
                try {
                    val out = context.contentResolver.openOutputStream(outDoc.uri)
                        ?: throw IOException(LocaleHelper.tr(isZh, "无法写入备份文件", "Cannot open backup output stream"))
                    out.use { exportManager.exportToStream(it, thumbnailDir) }
                } catch (e: Throwable) {
                    runCatching { outDoc.delete() }
                    throw e
                }
                val existingDocs = dirDoc.listFiles().filter { it.isFile && it.name != null }
                val toDelete = selectFilesToPrune(existingDocs.mapNotNull { it.name }, keepCount).toSet()
                existingDocs.filter { it.name in toDelete }.forEach { runCatching { it.delete() } }
                LocaleHelper.tr(isZh, "已备份至所选目录：$fileName", "Saved to selected folder: $fileName")
            } else {
                val backupDir = context.getExternalFilesDir("auto_backups")
                    ?: File(context.filesDir, "auto_backups")
                if (!backupDir.exists() && !backupDir.mkdirs()) {
                    throw IOException(LocaleHelper.tr(isZh, "无法创建默认备份目录", "Cannot create default backup folder"))
                }
                val tmpFile = File(backupDir, "$fileName.tmp")
                val finalFile = File(backupDir, fileName)
                try {
                    tmpFile.outputStream().use { exportManager.exportToStream(it, thumbnailDir) }
                    if (!tmpFile.renameTo(finalFile)) {
                        tmpFile.copyTo(finalFile, overwrite = true)
                        tmpFile.delete()
                    }
                } catch (e: Throwable) {
                    runCatching { tmpFile.delete() }
                    throw e
                }
                val existingFiles = backupDir.listFiles().orEmpty().filter { it.isFile }
                val toDelete = selectFilesToPrune(existingFiles.map { it.name }, keepCount).toSet()
                existingFiles.filter { it.name in toDelete }.forEach { runCatching { it.delete() } }
                LocaleHelper.tr(isZh, "已备份至应用目录：$fileName", "Saved to app folder: $fileName")
            }
        }

        val statusText = result.getOrElse { err ->
            LocaleHelper.tr(
                isZh,
                "备份失败：${err.message ?: "未知错误"}",
                "Backup failed: ${err.message ?: "Unknown error"}"
            )
        }
        runCatching { settingsRepo.setAutoBackupLastResult(nowMs, statusText) }
        result
    }
}

class AutoBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val ep = EntryPointAccessors.fromApplication(applicationContext, AutoBackupEntryPoint::class.java)
        val settings = ep.settingsRepository()
        if (!settings.autoBackupEnabled.first()) return Result.success()
        val res = AutoBackupRunner.runBackup(applicationContext, ep.dataExportManager(), settings)
        return if (res.isSuccess) Result.success() else Result.retry()
    }
}

object AutoBackupScheduler {
    private const val UNIQUE_WORK_NAME = "mealflow_auto_backup"

    fun sync(context: Context, enabled: Boolean, intervalDays: Int) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }
        val safeDays = intervalDays.coerceIn(1, 30).toLong()
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(safeDays, TimeUnit.DAYS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .setRequiresStorageNotLow(true)
                    .build()
            )
            .build()
        wm.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
