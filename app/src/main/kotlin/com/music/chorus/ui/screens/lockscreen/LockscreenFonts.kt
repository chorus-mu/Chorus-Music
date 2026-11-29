package pushkar.chorus.music.ui.screens.lockscreen

import android.content.Context
import android.graphics.Typeface as AndroidTypeface
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Typeface as ComposeTypeface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.LockscreenClockFontFamily
import pushkar.chorus.music.constants.LockscreenClockFontStyle
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class ImportedLockscreenFont(
    val id: String,
    val displayName: String,
    val filePath: String,
)

object LockscreenFontRegistry {
    private val cache = mutableMapOf<LockscreenClockFontFamily, FontFamily>()

    fun fontFamilyFor(entry: LockscreenClockFontFamily): FontFamily {
        return cache.getOrPut(entry) {
            when (entry) {
                LockscreenClockFontFamily.SYSTEM -> FontFamily.Default
                LockscreenClockFontFamily.INTER -> singleTtfFamily(R.font.font_inter)
                LockscreenClockFontFamily.SPACE_GROTESK -> singleTtfFamily(R.font.font_space_grotesk)
                LockscreenClockFontFamily.PLUS_JAKARTA_SANS -> singleTtfFamily(R.font.font_plus_jakarta_sans)
                LockscreenClockFontFamily.OUTFIT -> singleTtfFamily(R.font.font_outfit)
                LockscreenClockFontFamily.SYNE -> singleTtfFamily(R.font.font_syne)
                LockscreenClockFontFamily.JETBRAINS_MONO -> singleTtfFamily(R.font.font_jetbrains_mono)
                LockscreenClockFontFamily.SPACE_MONO -> singleTtfFamily(R.font.font_space_mono)
                LockscreenClockFontFamily.SILKSCREEN -> singleTtfFamily(R.font.font_silkscreen)
                LockscreenClockFontFamily.PRESS_START_2P -> singleTtfFamily(R.font.font_press_start_2p)
                LockscreenClockFontFamily.BEBAS_NEUE -> singleTtfFamily(R.font.font_bebas_neue)
                LockscreenClockFontFamily.OSWALD -> singleTtfFamily(R.font.font_oswald)
                LockscreenClockFontFamily.ANTON -> singleTtfFamily(R.font.font_anton)
                LockscreenClockFontFamily.PLAYFAIR_DISPLAY -> singleTtfFamily(R.font.font_playfair_display)
                LockscreenClockFontFamily.MERRIWEATHER -> singleTtfFamily(R.font.font_merriweather)
                LockscreenClockFontFamily.CINZEL -> singleTtfFamily(R.font.font_cinzel)
                LockscreenClockFontFamily.DANCING_SCRIPT -> singleTtfFamily(R.font.font_dancing_script)
                LockscreenClockFontFamily.PACIFICO -> singleTtfFamily(R.font.font_pacifico)
                LockscreenClockFontFamily.RUBIK_BUBBLES -> singleTtfFamily(R.font.font_rubik_bubbles)
                LockscreenClockFontFamily.CODYSTAR -> singleTtfFamily(R.font.font_codystar)
                LockscreenClockFontFamily.DOTGOTHIC16 -> singleTtfFamily(R.font.font_dotgothic16)
            }
        }
    }

    private fun singleTtfFamily(resId: Int): FontFamily = FontFamily(
        Font(resId = resId, weight = FontWeight.Thin),
        Font(resId = resId, weight = FontWeight.Light),
        Font(resId = resId, weight = FontWeight.Normal),
        Font(resId = resId, weight = FontWeight.Medium),
        Font(resId = resId, weight = FontWeight.SemiBold),
        Font(resId = resId, weight = FontWeight.Bold),
        Font(resId = resId, weight = FontWeight.ExtraBold),
    )
}

object LockscreenCustomFontStore {
    const val BASE_BUNDLED_FONT_COUNT = 20
    private const val CUSTOM_FONTS_DIR = "custom_fonts"
    private const val MIN_TTF_BYTES = 1024L
    private const val MAX_TTF_BYTES = 20L * 1024L * 1024L

    private val importedFontCache = ConcurrentHashMap<String, FontFamily>()

    fun parseImportedFonts(rawJson: String?): List<ImportedLockscreenFont> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(rawJson)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("displayName").takeIf { it.isNotBlank() } ?: "Custom Font"
                    val path = obj.optString("filePath").takeIf { it.isNotBlank() } ?: continue
                    add(ImportedLockscreenFont(id = id, displayName = name, filePath = path))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun serializeImportedFonts(fonts: List<ImportedLockscreenFont>): String {
        val array = JSONArray()
        fonts.forEach { font ->
            array.put(
                JSONObject().apply {
                    put("id", font.id)
                    put("displayName", font.displayName)
                    put("filePath", font.filePath)
                }
            )
        }
        return array.toString()
    }

    fun loadCustomFontFamily(font: ImportedLockscreenFont): FontFamily? {
        val cacheKey = "${font.id}|${font.filePath}"
        importedFontCache[cacheKey]?.let { return it }

        val file = File(font.filePath)
        if (!file.isFile || file.length() < MIN_TTF_BYTES) return null

        return try {
            val nativeTypeface = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                AndroidTypeface.Builder(file).build()
            } else {
                AndroidTypeface.createFromFile(file)
            } ?: return null

            val family = FontFamily(ComposeTypeface(nativeTypeface))
            importedFontCache[cacheKey] = family
            family
        } catch (_: Exception) {
            null
        }
    }

    fun resolveClockFontFamily(
        bundledFamily: LockscreenClockFontFamily,
        selectedCustomFontId: String,
        importedFonts: List<ImportedLockscreenFont>,
        customFontStyle: LockscreenClockFontStyle = LockscreenClockFontStyle.BOLD,
    ): FontFamily {
        if (selectedCustomFontId.isNotBlank()) {
            val imported = importedFonts.firstOrNull { it.id == selectedCustomFontId }
            if (imported != null) {
                loadCustomFontFamily(imported)?.let { return it }
            }
        }
        return when {
            bundledFamily != LockscreenClockFontFamily.SYSTEM ->
                LockscreenFontRegistry.fontFamilyFor(bundledFamily)
            customFontStyle == LockscreenClockFontStyle.DOTTED ->
                LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.DOTGOTHIC16)
            customFontStyle == LockscreenClockFontStyle.CONDENSED ->
                LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OSWALD)
            else -> FontFamily.Default
        }
    }

    suspend fun importTtfFromUri(
        context: Context,
        uri: Uri,
    ): Result<ImportedLockscreenFont> = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        try {
            val resolver = context.contentResolver
            val rawName = queryDisplayName(context, uri)
            if (!rawName.isNullOrBlank()) {
                val lower = rawName.lowercase(Locale.ROOT)
                val dotIndex = lower.lastIndexOf('.')
                if (dotIndex != -1 && lower.substring(dotIndex) != ".ttf") {
                    return@withContext Result.failure(
                        IllegalArgumentException("Only TrueType (.ttf) font files are supported.")
                    )
                }
            }

            val dir = File(context.filesDir, CUSTOM_FONTS_DIR).apply { mkdirs() }
            val fontId = UUID.randomUUID().toString()
            tempFile = File(dir, "$fontId.tmp")

            var totalBytes = 0L
            val input = resolver.openInputStream(uri)
                ?: return@withContext Result.failure(IllegalArgumentException("Unable to read selected font file."))

            input.use { stream ->
                FileOutputStream(tempFile).use { out ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > MAX_TTF_BYTES) {
                            return@withContext Result.failure(
                                IllegalArgumentException("Font file exceeds 20 MB limit.")
                            )
                        }
                        out.write(buffer, 0, read)
                    }
                }
            }

            if (totalBytes < MIN_TTF_BYTES || !hasValidTrueTypeHeader(tempFile)) {
                return@withContext Result.failure(
                    IllegalArgumentException("Selected file is not a valid TrueType (.ttf) font.")
                )
            }

            val builtTypeface = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                AndroidTypeface.Builder(tempFile).build()
            } else {
                AndroidTypeface.createFromFile(tempFile)
            }
            if (builtTypeface == null) {
                return@withContext Result.failure(
                    IllegalArgumentException("Android could not decode this .ttf font file.")
                )
            }

            val finalFile = File(dir, "$fontId.ttf")
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }
            tempFile = null

            val displayName = formatFontDisplayName(rawName)
            val record = ImportedLockscreenFont(
                id = fontId,
                displayName = displayName,
                filePath = finalFile.absolutePath,
            )
            // Warm cache immediately on import
            loadCustomFontFamily(record)
            Result.success(record)
        } catch (e: Exception) {
            Result.failure(
                IllegalArgumentException(e.message ?: "Failed to import .ttf font file.")
            )
        } finally {
            tempFile?.takeIf { it.exists() }?.delete()
        }
    }

    fun deleteImportedFontFile(context: Context, font: ImportedLockscreenFont) {
        importedFontCache.remove("${font.id}|${font.filePath}")
        try {
            val baseDir = File(context.filesDir, CUSTOM_FONTS_DIR).canonicalFile
            val target = File(font.filePath).canonicalFile
            if (target.path.startsWith(baseDir.path) && target.isFile) {
                target.delete()
            }
        } catch (_: Exception) {
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                } ?: uri.lastPathSegment
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }

    private fun hasValidTrueTypeHeader(file: File): Boolean {
        return try {
            val header = ByteArray(4)
            file.inputStream().use { if (it.read(header) < 4) return false }
            val isSfnt = header[0] == 0x00.toByte() &&
                header[1] == 0x01.toByte() &&
                header[2] == 0x00.toByte() &&
                header[3] == 0x00.toByte()
            val isTrue = header[0] == 't'.code.toByte() &&
                header[1] == 'r'.code.toByte() &&
                header[2] == 'u'.code.toByte() &&
                header[3] == 'e'.code.toByte()
            val isTtcf = header[0] == 't'.code.toByte() &&
                header[1] == 't'.code.toByte() &&
                header[2] == 'c'.code.toByte() &&
                header[3] == 'f'.code.toByte()
            isSfnt || isTrue || isTtcf
        } catch (_: Exception) {
            false
        }
    }

    private fun formatFontDisplayName(rawName: String?): String {
        val cleaned = rawName
            ?.substringAfterLast('/')
            ?.substringBeforeLast('.')
            ?.replace('_', ' ')
            ?.replace('-', ' ')
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: return "Custom Font"
        return cleaned.take(28)
    }
}
