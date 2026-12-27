package pushkar.chorus.music.ui.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Two-tier static cache with failsafe fallback for precomputed artwork meshes,
 * blurred backdrops, and shader-derived color grids.
 *
 * Lookup order:
 *  1. In-memory [LruCache] (instant, zero I/O)
 *  2. Disk file cache under `cacheDir/static_gpu_cache/` (survives restarts; promoted to RAM)
 *  3. [produce] fallback (computed once and written atomically to disk)
 *
 * Any corrupt file, decode failure, or OOM is safely caught: the bad entry is
 * marked obsolete and deleted from disk so the UI never crashes or loops.
 */
object FailsafeCacheHandler {

    private const val CACHE_DIR_NAME = "static_gpu_cache"
    private const val MAX_DISK_BYTES = 24L * 1024L * 1024L // 24 MB cap
    private const val MAX_MEM_KB = 8 * 1024 // 8 MB RAM cap for cached mesh/backdrop bitmaps

    private val memoryCache = object : LruCache<String, Bitmap>(MAX_MEM_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

    @Volatile
    private var lastPruneMs: Long = 0L
    private const val PRUNE_INTERVAL_MS = 5 * 60_000L

    private fun cacheDir(context: Context): File =
        File(context.cacheDir, CACHE_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    private fun fileForKey(context: Context, key: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(32)
        return File(cacheDir(context), "$digest.webp")
    }

    /** Returns cached bitmap from memory or disk, or null on miss/corruption. */
    fun getBitmap(context: Context, key: String): Bitmap? {
        memoryCache.get(key)?.let { bmp ->
            if (!bmp.isRecycled) return bmp
            memoryCache.remove(key)
        }
        val file = fileForKey(context, key)
        if (!file.exists() || file.length() <= 0L) return null
        return try {
            val decoded = BitmapFactory.decodeFile(file.absolutePath)
            if (decoded != null) {
                file.setLastModified(System.currentTimeMillis())
                memoryCache.put(key, decoded)
                decoded
            } else {
                markObsoleteAndDelete(file)
                null
            }
        } catch (_: Throwable) {
            markObsoleteAndDelete(file)
            null
        }
    }

    /**
     * Resolves a bitmap through memory → disk → [produce], persisting newly
     * generated bitmaps atomically to disk.
     */
    fun getOrCreateBitmap(
        context: Context,
        key: String,
        produce: () -> Bitmap?,
    ): Bitmap? {
        getBitmap(context, key)?.let { return it }
        val generated = try {
            produce()
        } catch (_: Throwable) {
            null
        } ?: return null
        putBitmap(context, key, generated)
        return generated
    }

    fun putBitmap(context: Context, key: String, bitmap: Bitmap) {
        if (bitmap.isRecycled) return
        memoryCache.put(key, bitmap)
        val target = fileForKey(context, key)
        val tmp = File(target.parentFile, "${target.name}.tmp")
        try {
            FileOutputStream(tmp).use { out ->
                val format = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    Bitmap.CompressFormat.PNG
                }
                bitmap.compress(format, 82, out)
                out.fd.sync()
            }
            if (target.exists() && !target.delete()) {
                tmp.delete()
                return
            }
            if (!tmp.renameTo(target)) {
                tmp.delete()
            }
            pruneIfNeeded(context)
        } catch (_: Throwable) {
            tmp.delete()
            markObsoleteAndDelete(target)
        }
    }

    fun trimMemory() {
        memoryCache.evictAll()
    }

    fun clearAll(context: Context) {
        memoryCache.evictAll()
        try {
            cacheDir(context).listFiles()?.forEach { it.delete() }
        } catch (_: Throwable) {
        }
    }

    private fun markObsoleteAndDelete(file: File) {
        try {
            if (file.exists()) file.delete()
        } catch (_: Throwable) {
        }
    }

    private fun pruneIfNeeded(context: Context) {
        val now = System.currentTimeMillis()
        if (now - lastPruneMs < PRUNE_INTERVAL_MS) return
        lastPruneMs = now
        try {
            val files = cacheDir(context).listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") } ?: return
            var total = files.sumOf { it.length() }
            if (total <= MAX_DISK_BYTES) return
            val sorted = files.sortedBy { it.lastModified() }
            for (f in sorted) {
                if (total <= MAX_DISK_BYTES * 3 / 4) break
                val len = f.length()
                if (f.delete()) total -= len
            }
        } catch (_: Throwable) {
        }
    }
}
