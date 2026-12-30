package com.example.media

import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.transformer.Effects
import com.example.data.VideoEditParams
import kotlin.math.abs

@OptIn(UnstableApi::class)
object VideoEffectsBuilder {

    /**
     * Builds the ordered GPU Effect pipeline shared identically between
     * live ExoPlayer preview and final Media3 Transformer MP4 export.
     */
    fun buildVideoEffects(
        params: VideoEditParams,
        includeExportResolution: Boolean = false
    ): List<Effect> {
        val effects = mutableListOf<Effect>()

        // 1. Resolution scaling (export only so live preview stays snappy)
        if (includeExportResolution) {
            params.exportQuality.targetShortEdgePx?.let { shortSide ->
                effects.add(Presentation.createForShortSide(shortSide))
            }
        }

        // 2. Rotation
        if (params.rotationDegrees % 360 != 0) {
            effects.add(
                ScaleAndRotateTransformation.Builder()
                    .setRotationDegrees(params.rotationDegrees.toFloat())
                    .build()
            )
        }

        // 3. Brightness (-1f..1f)
        if (abs(params.brightness) > 0.005f) {
            effects.add(Brightness(params.brightness.coerceIn(-0.45f, 0.45f)))
        }

        // 4. Contrast + subtle crisp micro-contrast when sharpnessBoost is enabled
        val effectiveContrast = (params.contrast + params.sharpnessBoost * 0.08f).coerceIn(-0.45f, 0.6f)
        if (abs(effectiveContrast) > 0.005f) {
            effects.add(Contrast(effectiveContrast))
        }

        // 5. Color Saturation or Grayscale film
        if (params.isGrayscale || params.saturation <= -98f) {
            effects.add(RgbFilter.createGrayscaleFilter())
        } else if (abs(params.saturation) > 0.5f) {
            effects.add(
                HslAdjustment.Builder()
                    .adjustSaturation(params.saturation.coerceIn(-100f, 100f))
                    .build()
            )
        }

        // 6. Warmth (amber/cool balance) + clean highlight gain from sharpnessBoost
        val gain = 1f + (params.sharpnessBoost * 0.03f)
        val rScale = (gain + params.warmth * 0.55f).coerceIn(0.6f, 1.5f)
        val gScale = (gain + params.warmth * 0.10f).coerceIn(0.6f, 1.5f)
        val bScale = (gain - params.warmth * 0.55f).coerceIn(0.6f, 1.5f)
        if (abs(rScale - 1f) > 0.005f || abs(gScale - 1f) > 0.005f || abs(bScale - 1f) > 0.005f) {
            effects.add(
                RgbAdjustment.Builder()
                    .setRedScale(rScale)
                    .setGreenScale(gScale)
                    .setBlueScale(bScale)
                    .build()
            )
        }

        return effects
    }

    /**
     * Builds the full Effects bundle (video + audio) for Media3 Transformer export,
     * including optional speed scaling via SonicAudioProcessor + SpeedChangeEffect.
     */
    fun buildExportEffects(params: VideoEditParams): Effects {
        val videoEffects = buildVideoEffects(params = params, includeExportResolution = true).toMutableList()
        val audioProcessors = mutableListOf<AudioProcessor>()

        val speed = params.speed.coerceIn(0.5f, 2.0f)
        if (abs(speed - 1.0f) > 0.02f) {
            videoEffects.add(SpeedChangeEffect(speed))
            if (!params.muteAudio) {
                val sonic = SonicAudioProcessor()
                sonic.setSpeed(speed)
                audioProcessors.add(sonic)
            }
        }

        return Effects(audioProcessors, videoEffects)
    }
}
