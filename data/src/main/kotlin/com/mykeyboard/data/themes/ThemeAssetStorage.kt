package com.mykeyboard.data.themes

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.mykeyboard.core.coroutines.DispatcherProvider
import com.mykeyboard.core.model.ImportedFontItem
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class ImportedBackgroundResult(
    val relativePath: String,
    val isLightImage: Boolean
)

/**
 * Manages app-private storage for user-imported theme backgrounds and fonts.
 * Performs downsampling, scaling, and validation strictly off the main thread.
 */
class ThemeAssetStorage(
    context: Context,
    private val dispatchers: DispatcherProvider
) {
    private val appContext = context.applicationContext
    private val backgroundsDir: File
        get() = File(appContext.filesDir, "themes/backgrounds").apply { mkdirs() }
    private val fontsDir: File
        get() = File(appContext.filesDir, "themes/fonts").apply { mkdirs() }

    suspend fun importBackgroundFromUri(sourceUri: Uri): Result<ImportedBackgroundResult> =
        withContext(dispatchers.io) {
            runCatching {
                val resolver = appContext.contentResolver
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(sourceUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                } ?: error("Unable to open selected image stream")

                if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
                    error("Selected file is not a valid image")
                }

                val sampleSize = calculateInSampleSize(
                    rawWidth = boundsOpts.outWidth,
                    rawHeight = boundsOpts.outHeight,
                    reqWidth = MAX_BG_WIDTH,
                    reqHeight = MAX_BG_HEIGHT
                )
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = resolver.openInputStream(sourceUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: error("Failed to decode image")

                val scaled = scaleDownIfNeeded(decoded, MAX_BG_WIDTH, MAX_BG_HEIGHT)
                if (scaled !== decoded) {
                    decoded.recycle()
                }

                val isLight = estimateIsLightBitmap(scaled)
                val fileName = "${UUID.randomUUID()}.webp"
                val destFile = File(backgroundsDir, fileName)
                FileOutputStream(destFile).use { out ->
                    val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                    val ok = scaled.compress(format, 84, out)
                    if (!ok) error("Failed to save processed background image")
                }
                scaled.recycle()

                ImportedBackgroundResult(
                    relativePath = "themes/backgrounds/$fileName",
                    isLightImage = isLight
                )
            }
        }

    suspend fun importFontFromUri(sourceUri: Uri): Result<String> =
        withContext(dispatchers.io) {
            runCatching {
                val resolver = appContext.contentResolver
                val rawDisplayName = queryDisplayName(sourceUri) ?: "Custom Font"
                val isOtf = rawDisplayName.endsWith(".otf", ignoreCase = true)
                val ext = if (isOtf) "otf" else "ttf"
                val baseName = rawDisplayName
                    .substringBeforeLast('.')
                    .replace(Regex("[^A-Za-z0-9._-]"), "_")
                    .trim('_', '.', '-')
                    .take(40)
                    .ifBlank { "CustomFont" }
                val fileName = "${UUID.randomUUID().toString().take(8)}__${baseName}.$ext"
                val destFile = File(fontsDir, fileName)
                resolver.openInputStream(sourceUri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        val bytesCopied = input.copyTo(output)
                        if (bytesCopied <= 0L || bytesCopied > MAX_FONT_BYTES) {
                            error("Font file is empty or exceeds 8 MB limit")
                        }
                    }
                } ?: error("Unable to open selected font file")

                // Verify font parses cleanly before accepting it
                val verified = runCatching { Typeface.createFromFile(destFile) }.getOrNull()
                if (verified == null || verified == Typeface.DEFAULT) {
                    destFile.delete()
                    error("Selected file is not a valid TTF/OTF font")
                }

                "themes/fonts/$fileName"
            }
        }

    fun listCustomFonts(): List<ImportedFontItem> {
        val dir = fontsDir
        val files = dir.listFiles() ?: return emptyList()
        return files
            .filter { it.isFile && it.length() > 0L }
            .sortedByDescending { it.lastModified() }
            .map { file ->
                val raw = file.nameWithoutExtension
                val cleanName = if ("__" in raw) {
                    raw.substringAfter("__").replace('_', ' ')
                } else {
                    "Custom Font (${raw.take(6)})"
                }
                ImportedFontItem(
                    relativePath = "themes/fonts/${file.name}",
                    displayName = cleanName
                )
            }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    fun resolveAssetFile(relativePath: String?): File? {
        if (relativePath.isNullOrBlank()) return null
        val file = File(appContext.filesDir, relativePath)
        return if (file.exists() && file.isFile && file.length() > 0L) file else null
    }

    fun deleteAsset(relativePath: String?) {
        if (relativePath.isNullOrBlank()) return
        runCatching {
            File(appContext.filesDir, relativePath).delete()
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxW: Int, maxH: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxW && h <= maxH) return bitmap
        val ratio = minOf(maxW.toFloat() / w, maxH.toFloat() / h)
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun calculateInSampleSize(
        rawWidth: Int,
        rawHeight: Int,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        var inSampleSize = 1
        if (rawHeight > reqHeight || rawWidth > reqWidth) {
            val halfH = rawHeight / 2
            val halfW = rawWidth / 2
            while ((halfH / inSampleSize) >= reqHeight && (halfW / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun estimateIsLightBitmap(bitmap: Bitmap): Boolean {
        val stepX = (bitmap.width / 12).coerceAtLeast(1)
        val stepY = (bitmap.height / 8).coerceAtLeast(1)
        var luminanceSum = 0.0
        var samples = 0
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                val r = ((pixel ushr 16) and 0xFF) / 255.0
                val g = ((pixel ushr 8) and 0xFF) / 255.0
                val b = (pixel and 0xFF) / 255.0
                luminanceSum += (0.2126 * r + 0.7152 * g + 0.0722 * b)
                samples++
                x += stepX
            }
            y += stepY
        }
        return samples > 0 && (luminanceSum / samples) > 0.55
    }

    private companion object {
        const val MAX_BG_WIDTH = 1080
        const val MAX_BG_HEIGHT = 720
        const val MAX_FONT_BYTES = 8L * 1024L * 1024L
    }
}
