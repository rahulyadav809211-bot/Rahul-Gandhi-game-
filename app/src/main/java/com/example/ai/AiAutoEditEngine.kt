package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.example.data.AiAutoEditSuggestion
import com.example.data.ExportQuality
import com.example.data.LookPreset
import com.example.data.VideoInfo
import com.example.data.VideoMediaExtractor
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiAutoEditEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

private val AUTO_EDIT_SYSTEM_PROMPT = """
You are ClipPrompt Auto-Edit, a colorist and video editor tuning real on-device video parameters in Android Media3.
The user uploads a video (or sends video frames) and writes in Hinglish how they want their video edited (brightness, contrast, color grading, warm/cool tone, crisp HD/4K quality, slow-motion, speed, cinematic look, black & white).

Output JSON matching the schema with safe, tasteful, realistic values:
- presetId: one of ["original", "hd_crisp", "cinema_gold", "vivid_pop", "cool_moody", "soft_glow", "bw_film"]
- brightness: -0.30 to 0.30
- contrast: -0.25 to 0.40
- saturation: -100 to 65 (-100 only for B&W)
- warmth: -0.22 to 0.22 (positive = golden warm, negative = cool teal)
- sharpnessBoost: 0.0 to 1.0 (higher for HD/4K crisp requests)
- speed: one of [0.5, 0.75, 1.0, 1.25, 1.5, 2.0]
- exportQuality: one of ["original", "720p", "1080p", "4k"]
- isGrayscale: boolean
- explanationHi: short friendly Hinglish explanation (1-2 sentences) of what real visual edits were just applied to the live preview.
- needsExternalAiPrompt: true ONLY if the user requested heavy generative AI edits that an on-device shader CANNOT do (like replacing a man with a cow, changing the physical background, erasing moving people, AI face swap).
- honestLimitNoteHi: empty string if needsExternalAiPrompt is false; otherwise 1 honest Hinglish sentence explaining that color/quality is applied live for MP4 export, while the object/BG swap needs the AI Prompt tab + Runway/Kling.
""".trimIndent()

class AiAutoEditEngine {

    private val schema = Schema.obj(
        properties = mapOf(
            "presetId" to Schema.enumeration(LookPreset.entries.map { it.id }),
            "brightness" to Schema.double(description = "Float from -0.30 to 0.30"),
            "contrast" to Schema.double(description = "Float from -0.25 to 0.40"),
            "saturation" to Schema.double(description = "Float from -100 to 65"),
            "warmth" to Schema.double(description = "Float from -0.22 to 0.22"),
            "sharpnessBoost" to Schema.double(description = "Float from 0.0 to 1.0"),
            "speed" to Schema.double(description = "One of 0.5, 0.75, 1.0, 1.25, 1.5, 2.0"),
            "exportQuality" to Schema.enumeration(ExportQuality.entries.map { it.id }),
            "isGrayscale" to Schema.boolean(),
            "explanationHi" to Schema.string(),
            "needsExternalAiPrompt" to Schema.boolean(),
            "honestLimitNoteHi" to Schema.string()
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(AUTO_EDIT_SYSTEM_PROMPT) }
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content { text(AUTO_EDIT_SYSTEM_PROMPT) }
        )
    }

    suspend fun suggestEdits(
        context: Context,
        videoInfo: VideoInfo,
        userHinglishRequest: String
    ): AiAutoEditSuggestion {
        val frames: List<Bitmap> = VideoMediaExtractor.extractAnalysisKeyframes(
            context = context,
            uri = Uri.parse(videoInfo.uriString),
            durationMs = videoInfo.durationMs,
            count = 3
        )

        val requestContent = content {
            frames.forEach { image(it) }
            text(
                """
                Video: ${videoInfo.displayName} (${videoInfo.resolutionLabel}, ${videoInfo.durationFormatted})
                User Hinglish Request: "$userHinglishRequest"
                Inspect the frames' lighting and colors and return exact tuned editor parameters.
                """.trimIndent()
            )
        }

        val jsonText = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(requestContent).collect { chunk ->
                chunk.text?.let { buffer.append(it) }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("AI ne khali jawab bheja. Dubara try karein.")
        }

        val json = JSONObject(jsonText)
        val rawSpeed = json.optDouble("speed", 1.0).toFloat()
        val snappedSpeed = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
            .minByOrNull { kotlin.math.abs(it - rawSpeed) } ?: 1.0f
        val qualityId = json.optString("exportQuality", ExportQuality.FULL_HD_1080.id)
        val quality = ExportQuality.entries.firstOrNull { it.id == qualityId } ?: ExportQuality.FULL_HD_1080

        return AiAutoEditSuggestion(
            presetId = json.optString("presetId", LookPreset.HD_CRISP.id),
            brightness = json.optDouble("brightness", 0.05).toFloat().coerceIn(-0.35f, 0.35f),
            contrast = json.optDouble("contrast", 0.16).toFloat().coerceIn(-0.35f, 0.45f),
            saturation = json.optDouble("saturation", 16.0).toFloat().coerceIn(-100f, 100f),
            warmth = json.optDouble("warmth", 0.02).toFloat().coerceIn(-0.25f, 0.25f),
            sharpnessBoost = json.optDouble("sharpnessBoost", 0.6).toFloat().coerceIn(0f, 1f),
            speed = snappedSpeed,
            exportQuality = quality,
            isGrayscale = json.optBoolean("isGrayscale", false),
            explanationHi = json.optString("explanationHi", "Video lighting aur crispness tune kar di gayi hai."),
            needsExternalAiPrompt = json.optBoolean("needsExternalAiPrompt", false),
            honestLimitNoteHi = json.optString("honestLimitNoteHi", "")
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary auto-edit timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary auto-edit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }
}
