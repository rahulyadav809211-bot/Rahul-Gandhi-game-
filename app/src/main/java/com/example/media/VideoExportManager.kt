package com.example.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.example.data.ExportUiState
import com.example.data.VideoEditParams
import com.example.data.VideoInfo
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "VideoExportManager"

@OptIn(UnstableApi::class)
class VideoExportManager(
    private val context: Context
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeTransformer: Transformer? = null
    private var progressRunnable: Runnable? = null
    private var currentOutputFile: File? = null

    fun startExport(
        videoInfo: VideoInfo,
        params: VideoEditParams,
        onStateChange: (ExportUiState) -> Unit
    ) {
        cancel()

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "ClipPrompt_$timestamp.mp4"
        val outFile = File(exportDir, fileName)
        if (outFile.exists()) outFile.delete()
        currentOutputFile = outFile

        // Build input MediaItem with optional trim range
        val mediaItemBuilder = MediaItem.Builder().setUri(Uri.parse(videoInfo.uriString))
        val safeEndMs = when {
            params.trimEndMs > params.trimStartMs + 300L -> params.trimEndMs
            videoInfo.durationMs > 0L -> videoInfo.durationMs
            else -> 0L
        }
        if (params.trimStartMs > 0L || (videoInfo.durationMs > 0L && safeEndMs < videoInfo.durationMs - 200L)) {
            val clipBuilder = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(params.trimStartMs.coerceAtLeast(0L))
            if (safeEndMs > params.trimStartMs) {
                clipBuilder.setEndPositionMs(safeEndMs)
            }
            mediaItemBuilder.setClippingConfiguration(clipBuilder.build())
        }

        val effects = VideoEffectsBuilder.buildExportEffects(params)
        val editedMediaItem = EditedMediaItem.Builder(mediaItemBuilder.build())
            .setEffects(effects)
            .setRemoveAudio(params.muteAudio)
            .build()

        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(
                VideoEncoderSettings.Builder()
                    .setBitrate(params.exportQuality.bitrateMbps * 1_000_000)
                    .build()
            )
            .build()

        onStateChange(
            ExportUiState.Exporting(
                progressPercent = 1,
                statusLabel = "${params.exportQuality.label} MP4 render shuru..."
            )
        )

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(encoderFactory)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    stopPolling()
                    activeTransformer = null
                    handleExportSuccess(
                        tempFile = outFile,
                        fileName = fileName,
                        exportResult = exportResult,
                        qualityLabel = params.exportQuality.label,
                        onStateChange = onStateChange
                    )
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    stopPolling()
                    activeTransformer = null
                    Log.e(TAG, "Media3 Transformer export failed", exportException)
                    onStateChange(
                        ExportUiState.Error(
                            "Export fail hua (${exportException.errorCodeName}). Original/1080p quality try karein."
                        )
                    )
                }
            })
            .build()

        activeTransformer = transformer
        try {
            transformer.start(editedMediaItem, outFile.absolutePath)
            startPolling(transformer, params.exportQuality.label, onStateChange)
        } catch (e: Exception) {
            stopPolling()
            activeTransformer = null
            Log.e(TAG, "Failed to start export", e)
            onStateChange(
                ExportUiState.Error(e.localizedMessage ?: "Export start nahi ho paya.")
            )
        }
    }

    private fun startPolling(
        transformer: Transformer,
        qualityLabel: String,
        onStateChange: (ExportUiState) -> Unit
    ) {
        val holder = ProgressHolder()
        val runnable = object : Runnable {
            override fun run() {
                if (activeTransformer !== transformer) return
                val state = transformer.getProgress(holder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    val pct = holder.progress.coerceIn(1, 99)
                    onStateChange(
                        ExportUiState.Exporting(
                            progressPercent = pct,
                            statusLabel = "Rendering $qualityLabel MP4 • $pct%"
                        )
                    )
                }
                if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                    mainHandler.postDelayed(this, 250L)
                }
            }
        }
        progressRunnable = runnable
        mainHandler.postDelayed(runnable, 250L)
    }

    private fun stopPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    private fun handleExportSuccess(
        tempFile: File,
        fileName: String,
        exportResult: ExportResult,
        qualityLabel: String,
        onStateChange: (ExportUiState) -> Unit
    ) {
        val resLabel = if (exportResult.width > 0 && exportResult.height > 0) {
            "${exportResult.width}×${exportResult.height}"
        } else {
            qualityLabel
        }

        // Persist to Movies/ClipPrompt/ via MediaStore on API 29+ (zero permission needed)
        val savedResult = saveToGalleryOrAppDir(tempFile, fileName)
        onStateChange(
            ExportUiState.Completed(
                outputUriString = savedResult.first.toString(),
                displayLocation = savedResult.second,
                fileSizeBytes = if (exportResult.fileSizeBytes > 0) exportResult.fileSizeBytes else tempFile.length(),
                durationMs = exportResult.durationMs,
                resolutionLabel = resLabel,
                usedQualityLabel = qualityLabel
            )
        )
    }

    private fun saveToGalleryOrAppDir(tempFile: File, fileName: String): Pair<Uri, String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ClipPrompt")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val targetUri = resolver.insert(collection, values)
                if (targetUri != null) {
                    resolver.openOutputStream(targetUri)?.use { out ->
                        FileInputStream(tempFile).use { input ->
                            input.copyTo(out)
                        }
                    }
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(targetUri, values, null, null)
                    tempFile.delete()
                    return targetUri to "Gallery: Movies/ClipPrompt/$fileName"
                }
            } catch (e: Exception) {
                Log.w(TAG, "MediaStore save failed; falling back to app Movies folder", e)
            }
        }

        val appMoviesDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "ClipPrompt")
            .apply { mkdirs() }
        val finalFile = File(appMoviesDir, fileName)
        tempFile.copyTo(finalFile, overwrite = true)
        tempFile.delete()
        val providerUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            finalFile
        )
        return providerUri to "Saved: Movies/ClipPrompt/$fileName"
    }

    fun cancel() {
        stopPolling()
        try {
            activeTransformer?.cancel()
        } catch (_: Exception) {
        }
        activeTransformer = null
        currentOutputFile?.let { file ->
            if (file.exists()) file.delete()
        }
        currentOutputFile = null
    }
}
