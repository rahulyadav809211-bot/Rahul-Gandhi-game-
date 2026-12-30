package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "VideoMediaExtractor"
private const val MAX_INLINE_VIDEO_BYTES = 12L * 1024L * 1024L // 12 MB ceiling to stay well under 20 MB limit
private const val MAX_KEYFRAME_DIMENSION = 768

object VideoMediaExtractor {

    suspend fun inspectVideo(
        context: Context,
        uri: Uri,
        frameCount: Int = 5
    ): VideoInfo = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var displayName = "selected_video.mp4"
        var fileSizeBytes = 0L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        fileSizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }

        val mimeType = resolver.getType(uri) ?: "video/mp4"
        var durationMs = 0L
        var width = 0
        var height = 0
        var bitrateBps = 0L
        val thumbnails = mutableListOf<Bitmap>()

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            bitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toLongOrNull() ?: 0L

            if (rotation == 90 || rotation == 270) {
                width = rawH
                height = rawW
            } else {
                width = rawW
                height = rawH
            }

            if (durationMs > 0L) {
                val safeCount = frameCount.coerceIn(1, 6)
                for (i in 0 until safeCount) {
                    val fraction = if (safeCount == 1) 0.2 else 0.08 + (0.84 * i / (safeCount - 1))
                    val timeUs = (durationMs * 1000L * fraction).toLong()
                    val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    if (frame != null) {
                        thumbnails.add(scaleDownBitmap(frame, 360))
                    }
                }
            } else {
                retriever.getFrameAtTime(0L)?.let { thumbnails.add(scaleDownBitmap(it, 360)) }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to inspect video metadata for $uri", e)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        VideoInfo(
            uriString = uri.toString(),
            displayName = displayName,
            durationMs = durationMs,
            width = width,
            height = height,
            fileSizeBytes = fileSizeBytes,
            mimeType = mimeType,
            bitrateBps = bitrateBps,
            frameThumbnails = thumbnails
        )
    }

    /**
     * Reads raw video bytes if the clip is <= 12 MB so Gemini can analyze full motion and audio.
     * Returns null when the clip is larger so the engine seamlessly falls back to high-res keyframes.
     */
    suspend fun readCompactVideoBytesOrNull(
        context: Context,
        uri: Uri,
        knownSizeBytes: Long
    ): ByteArray? = withContext(Dispatchers.IO) {
        if (knownSizeBytes > MAX_INLINE_VIDEO_BYTES) {
            return@withContext null
        }
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(chunk)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_INLINE_VIDEO_BYTES) {
                        return@withContext null
                    }
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray().takeIf { it.isNotEmpty() }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read raw video bytes; falling back to keyframes", e)
            null
        }
    }

    suspend fun extractAnalysisKeyframes(
        context: Context,
        uri: Uri,
        durationMs: Long,
        count: Int = 5
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val frames = mutableListOf<Bitmap>()
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            if (durationMs > 0L) {
                val safeCount = count.coerceIn(1, 6)
                for (i in 0 until safeCount) {
                    val fraction = if (safeCount == 1) 0.2 else 0.05 + (0.90 * i / (safeCount - 1))
                    val timeUs = (durationMs * 1000L * fraction).toLong()
                    val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    if (frame != null) {
                        frames.add(scaleDownBitmap(frame, MAX_KEYFRAME_DIMENSION))
                    }
                }
            } else {
                retriever.getFrameAtTime(0L)?.let { frames.add(scaleDownBitmap(it, MAX_KEYFRAME_DIMENSION)) }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed extracting analysis keyframes", e)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
        frames
    }

    private fun scaleDownBitmap(source: Bitmap, maxDim: Int): Bitmap {
        val largest = max(source.width, source.height)
        if (largest <= maxDim || largest <= 0) return source
        val scale = maxDim.toFloat() / largest.toFloat()
        val newW = (source.width * scale).roundToInt().coerceAtLeast(1)
        val newH = (source.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, newW, newH, true)
    }
}
