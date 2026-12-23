package com.example.nutritracker.util

import java.io.File
import java.util.Locale

data class OrphanPhotoScanResult(
    val files: List<File>,
    val totalBytes: Long
)

object OrphanPhotoCleaner {
    const val DEFAULT_GRACE_PERIOD_MS = 60_000L

    fun scanOrphanFiles(
        thumbnailDir: File,
        referencedPaths: Set<String>,
        nowMs: Long = System.currentTimeMillis(),
        gracePeriodMs: Long = DEFAULT_GRACE_PERIOD_MS
    ): OrphanPhotoScanResult {
        if (!thumbnailDir.exists() || !thumbnailDir.isDirectory) {
            return OrphanPhotoScanResult(emptyList(), 0L)
        }
        val normalizedRefs = referencedPaths
            .filter { it.isNotBlank() }
            .mapNotNull { runCatching { File(it).canonicalPath }.getOrNull() }
            .toSet()

        val candidates = thumbnailDir.listFiles().orEmpty()
            .filter { file ->
                if (!file.isFile) return@filter false
                val canonical = runCatching { file.canonicalPath }.getOrNull() ?: return@filter false
                if (canonical in normalizedRefs) return@filter false
                if (nowMs - file.lastModified() < gracePeriodMs) return@filter false
                true
            }
        return OrphanPhotoScanResult(
            files = candidates,
            totalBytes = candidates.sumOf { it.length() }
        )
    }

    fun deleteOrphanFiles(
        thumbnailDir: File,
        files: List<File>
    ): Pair<Int, Long> {
        val canonicalRoot = runCatching { thumbnailDir.canonicalFile }.getOrNull() ?: return 0 to 0L
        var deletedCount = 0
        var freedBytes = 0L
        for (file in files) {
            val canonicalFile = runCatching { file.canonicalFile }.getOrNull() ?: continue
            if (canonicalFile.parentFile != canonicalRoot || !canonicalFile.isFile) continue
            val size = canonicalFile.length()
            if (canonicalFile.delete()) {
                deletedCount++
                freedBytes += size
            }
        }
        return deletedCount to freedBytes
    }

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }
}
