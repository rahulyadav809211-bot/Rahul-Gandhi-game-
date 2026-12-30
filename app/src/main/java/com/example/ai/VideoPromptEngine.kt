package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.example.data.EditCategory
import com.example.data.EditPlanResult
import com.example.data.QualitySettings
import com.example.data.RecommendedTool
import com.example.data.TimestampHint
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
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "VideoPromptEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private val SYSTEM_INSTRUCTION_TEXT = """
You are ClipPrompt, a senior AI video editing director and prompt engineer who understands Hinglish (Hindi + English written in Roman script) fluently.
The user uploads a video (or sends video frames, or sends a Hinglish description only) and tells you what edits they want — such as changing the background, replacing a person/object (e.g., removing a man and placing a cow in the exact same spot with realistic shadows), removing unwanted items, enhancing video to 4K high quality, cinematic lighting, or smooth slow-motion.

IMPORTANT RULES:
1. Be 100% honest and practical. Never claim that you already rendered or exported an edited video file.
2. When video/frames are provided, genuinely describe what you observe in the visual content (lighting, subject placement, background, motion/camera angle) in `videoSummaryHi` and `detectedElements`.
3. Write `masterPromptEn` as a crisp, detailed, production-grade English prompt ready to paste directly into modern video-to-video / inpainting AI tools (like Runway Gen-4, Kling AI Video Edit, Google Veo, or Luma). Preserve original camera motion, perspective, lighting direction, shadows, and unedited elements unless asked to change them.
4. Write `negativePromptEn` listing concrete visual artifacts to avoid (flicker, warped limbs, unnatural shadows, plastic skin, inconsistent background, low-res blur).
5. Write `videoSummaryHi`, `hinglishBrief`, `stepsHi`, `tipHi`, and `changeNoteHi` in clear, friendly, simple Hinglish (Roman Hindi + English words like "background", "mask", "lighting", "export").
6. Recommend 2 to 4 real, practical video editing/AI tools best suited for the exact requested edit (for example: Runway Inpainting / Act-One for object replacement, Kling Video Edit for background/subject swap, CapCut for masking/color/quick export, Topaz Video AI for 4K upscaling & denoise, DaVinci Resolve for cinematic grading).
7. Keep every field concise, concrete, and immediately actionable.
""".trimIndent()

class VideoPromptEngine {

    private val editPlanSchema = Schema.obj(
        properties = mapOf(
            "videoSummaryHi" to Schema.string(
                description = "Friendly Hinglish summary describing what is visible in the video/frames (or summarizing the user's video concept if no clip was attached)."
            ),
            "detectedElements" to Schema.array(
                items = Schema.string(),
                description = "3 to 7 short tags of detected subjects, background elements, lighting or camera style."
            ),
            "masterPromptEn" to Schema.string(
                description = "Detailed copy-paste-ready English prompt optimized for AI video-to-video / inpainting / background swap / 4K upscaling tools."
            ),
            "negativePromptEn" to Schema.string(
                description = "Comma-separated artifacts to avoid during AI video generation/editing."
            ),
            "hinglishBrief" to Schema.string(
                description = "1-2 sentence Hinglish explanation of what the master prompt will achieve."
            ),
            "stepsHi" to Schema.array(
                items = Schema.string(),
                description = "4 to 6 numbered-style actionable steps in Hinglish explaining how to execute the edit (masking, replacing, color matching, 4K upscaling)."
            ),
            "recommendedTools" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Real tool name (e.g., Runway, Kling AI, CapCut, Topaz Video AI, DaVinci Resolve)"),
                        "bestFor" to Schema.string(description = "Short tag for what it excels at"),
                        "mode" to Schema.string(description = "Specific feature/mode to open in that tool"),
                        "tipHi" to Schema.string(description = "1 short Hinglish tip on how to use it for this video")
                    )
                ),
                description = "2 to 4 best real tools for this edit."
            ),
            "qualitySettings" to Schema.obj(
                properties = mapOf(
                    "targetResolution" to Schema.string(description = "e.g. 4K (3840x2160) or 1080x1920 Vertical HD"),
                    "fps" to Schema.string(description = "e.g. 30 fps or 60 fps smooth"),
                    "colorGrade" to Schema.string(description = "Brief color/lighting grade setting"),
                    "sharpenDenoise" to Schema.string(description = "Brief denoise & sharpening setting"),
                    "exportBitrate" to Schema.string(description = "Recommended export bitrate & codec")
                )
            ),
            "timestampHints" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "timeRange" to Schema.string(description = "e.g. 00:00 - 00:04"),
                        "changeNoteHi" to Schema.string(description = "Short Hinglish guidance for that moment")
                    )
                ),
                description = "2 to 4 timing checkpoints (use general timeline segments if no video duration provided)."
            )
        )
    )

    private fun buildGenerationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = editPlanSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW keeps latency low safely.
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildGenerationConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(SYSTEM_INSTRUCTION_TEXT) }
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildGenerationConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content { text(SYSTEM_INSTRUCTION_TEXT) }
        )
    }

    suspend fun generateEditPlan(
        context: Context,
        videoInfo: VideoInfo?,
        selectedCategories: Set<EditCategory>,
        userPromptHi: String,
        onProgress: (statusMessage: String, receivedChars: Int) -> Unit
    ): Pair<EditPlanResult, String> {
        var inlineVideoBytes: ByteArray? = null
        var keyframes: List<Bitmap> = emptyList()
        var analysisSourceLabel = "Hinglish Prompt Draft"

        if (videoInfo != null) {
            val uri = Uri.parse(videoInfo.uriString)
            onProgress("Video frames aur size prepare ho rahe hain...", 0)
            inlineVideoBytes = VideoMediaExtractor.readCompactVideoBytesOrNull(
                context = context,
                uri = uri,
                knownSizeBytes = videoInfo.fileSizeBytes
            )
            if (inlineVideoBytes != null) {
                analysisSourceLabel = "Full Video AI (${videoInfo.sizeFormatted})"
            } else {
                keyframes = VideoMediaExtractor.extractAnalysisKeyframes(
                    context = context,
                    uri = uri,
                    durationMs = videoInfo.durationMs,
                    count = 5
                )
                analysisSourceLabel = if (keyframes.isNotEmpty()) {
                    "Keyframes AI (${keyframes.size} frames)"
                } else {
                    "Metadata + Hinglish Prompt"
                }
            }
        }

        val categoryNames = if (selectedCategories.isEmpty()) {
            "None specifically selected — infer from user prompt"
        } else {
            selectedCategories.joinToString(", ") { "${it.labelHi} (${it.shortTag})" }
        }

        val videoContextBlock = if (videoInfo != null) {
            """
            VIDEO METADATA:
            - File: ${videoInfo.displayName}
            - Duration: ${videoInfo.durationFormatted} (${videoInfo.durationMs} ms)
            - Resolution: ${videoInfo.resolutionLabel} (Aspect: ${videoInfo.aspectLabel})
            - Size: ${videoInfo.sizeFormatted}
            - MIME: ${videoInfo.mimeType}
            - Mode: $analysisSourceLabel
            """.trimIndent()
        } else {
            "NO VIDEO FILE ATTACHED — create a versatile editing prompt & plan based purely on the user's Hinglish request."
        }

        val requestPromptText = """
            $videoContextBlock

            SELECTED EDIT MODES: $categoryNames

            USER'S HINGLISH REQUEST:
            "$userPromptHi"

            Analyze the media carefully (if attached) and generate the structured JSON editing plan strictly matching the schema.
        """.trimIndent()

        val multimodalContent = content {
            if (inlineVideoBytes != null && videoInfo != null) {
                inlineData(inlineVideoBytes, videoInfo.mimeType)
            } else {
                keyframes.forEach { frame ->
                    image(frame)
                }
            }
            text(requestPromptText)
        }

        val hadVideoInput = inlineVideoBytes != null || keyframes.isNotEmpty()
        val rawJson = runWithFallback(
            onFallback = {
                onProgress("Backup fast model se prompt taiyaar ho raha hai...", 0)
            }
        ) { model, isFallback ->
            val label = if (isFallback) {
                "Backup AI model se jawab aa raha hai..."
            } else {
                if (hadVideoInput) "AI aapke video ko dekh kar prompt bana raha hai..." else "AI Hinglish prompt ko pro plan mein badal raha hai..."
            }
            onProgress(label, 0)
            val buffer = StringBuilder()
            model.generateContentStream(multimodalContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onProgress(label, buffer.length)
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("AI ne khali jawab bheja. Kripya dubara try karein.")
        }

        val parsed = parseEditPlanJson(
            rawJson = rawJson,
            hadVideoInput = hadVideoInput,
            analysisSourceLabel = analysisSourceLabel
        )
        return parsed to rawJson
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        onFallback: () -> Unit,
        block: suspend (model: GenerativeModel, isFallback: Boolean) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel, false) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        onFallback()
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel, true) }
    }

    companion object {
        fun parseEditPlanJson(
            rawJson: String,
            hadVideoInput: Boolean,
            analysisSourceLabel: String
        ): EditPlanResult {
            val json = JSONObject(rawJson)

            val detected = readStringList(json.optJSONArray("detectedElements"))
            val steps = readStringList(json.optJSONArray("stepsHi"))

            val toolsArray = json.optJSONArray("recommendedTools")
            val tools = mutableListOf<RecommendedTool>()
            if (toolsArray != null) {
                for (i in 0 until toolsArray.length()) {
                    val item = toolsArray.optJSONObject(i) ?: continue
                    tools.add(
                        RecommendedTool(
                            name = item.optString("name", "Runway"),
                            bestFor = item.optString("bestFor", "Video Editing"),
                            mode = item.optString("mode", "Video Edit"),
                            tipHi = item.optString("tipHi", "")
                        )
                    )
                }
            }

            val qObj = json.optJSONObject("qualitySettings")
            val quality = QualitySettings(
                targetResolution = qObj?.optString("targetResolution", "1080p / 4K") ?: "1080p / 4K",
                fps = qObj?.optString("fps", "30 fps") ?: "30 fps",
                colorGrade = qObj?.optString("colorGrade", "Natural Balanced") ?: "Natural Balanced",
                sharpenDenoise = qObj?.optString("sharpenDenoise", "Light Denoise + Crisp") ?: "Light Denoise + Crisp",
                exportBitrate = qObj?.optString("exportBitrate", "20-40 Mbps H.264/H.265") ?: "20-40 Mbps H.264/H.265"
            )

            val tsArray = json.optJSONArray("timestampHints")
            val hints = mutableListOf<TimestampHint>()
            if (tsArray != null) {
                for (i in 0 until tsArray.length()) {
                    val item = tsArray.optJSONObject(i) ?: continue
                    hints.add(
                        TimestampHint(
                            timeRange = item.optString("timeRange", "00:00 - End"),
                            changeNoteHi = item.optString("changeNoteHi", "")
                        )
                    )
                }
            }

            return EditPlanResult(
                videoSummaryHi = json.optString("videoSummaryHi", ""),
                detectedElements = detected,
                masterPromptEn = json.optString("masterPromptEn", ""),
                negativePromptEn = json.optString("negativePromptEn", ""),
                hinglishBrief = json.optString("hinglishBrief", ""),
                stepsHi = steps,
                recommendedTools = tools,
                qualitySettings = quality,
                timestampHints = hints,
                hadVideoInput = hadVideoInput,
                analysisSourceLabel = analysisSourceLabel
            )
        }

        private fun readStringList(array: JSONArray?): List<String> {
            if (array == null) return emptyList()
            val list = mutableListOf<String>()
            for (i in 0 until array.length()) {
                val value = array.optString(i, "").trim()
                if (value.isNotEmpty()) list.add(value)
            }
            return list
        }
    }
}
