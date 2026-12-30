package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.VideoEditParams
import com.example.data.VideoInfo
import com.example.media.VideoEffectsBuilder

fun shareExportedVideo(context: Context, uriString: String) {
    val uri = Uri.parse(uriString)
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.export_share_mp4)))
}

@OptIn(UnstableApi::class)
@Composable
fun EditorLivePreviewPlayer(
    videoInfo: VideoInfo,
    params: VideoEditParams,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isPlaying by remember(videoInfo.uriString) { mutableStateOf(true) }
    var showOriginal by remember(videoInfo.uriString) { mutableStateOf(false) }

    val exoPlayer = remember(videoInfo.uriString) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
            playWhenReady = true
            setMediaItem(MediaItem.fromUri(Uri.parse(videoInfo.uriString)))
            prepare()
        }
    }

    // Apply trim clipping & live GPU effects whenever user drags sliders or picks a preset
    LaunchedEffect(
        exoPlayer,
        params.presetId,
        params.brightness,
        params.contrast,
        params.saturation,
        params.warmth,
        params.sharpnessBoost,
        params.isGrayscale,
        params.rotationDegrees,
        showOriginal
    ) {
        val effects = if (showOriginal) {
            emptyList()
        } else {
            VideoEffectsBuilder.buildVideoEffects(params = params, includeExportResolution = false)
        }
        exoPlayer.setVideoEffects(effects)
    }

    LaunchedEffect(exoPlayer, params.speed) {
        exoPlayer.setPlaybackSpeed(params.speed.coerceIn(0.5f, 2.0f))
    }

    LaunchedEffect(exoPlayer, params.muteAudio) {
        exoPlayer.volume = if (params.muteAudio) 0f else 1f
    }

    LaunchedEffect(exoPlayer, params.trimStartMs, params.trimEndMs, videoInfo.uriString) {
        val safeEnd = when {
            params.trimEndMs > params.trimStartMs + 300L -> params.trimEndMs
            videoInfo.durationMs > 0L -> videoInfo.durationMs
            else -> 0L
        }
        val itemBuilder = MediaItem.Builder().setUri(Uri.parse(videoInfo.uriString))
        if (params.trimStartMs > 0L || (videoInfo.durationMs > 0L && safeEnd < videoInfo.durationMs - 200L)) {
            val clipBuilder = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(params.trimStartMs.coerceAtLeast(0L))
            if (safeEnd > params.trimStartMs) clipBuilder.setEndPositionMs(safeEnd)
            itemBuilder.setClippingConfiguration(clipBuilder.build())
        }
        val currentPos = exoPlayer.currentPosition
        val wasPlaying = exoPlayer.playWhenReady
        exoPlayer.setMediaItem(itemBuilder.build())
        exoPlayer.prepare()
        if (currentPos in 1L..(safeEnd - 200L)) {
            exoPlayer.seekTo(currentPos)
        }
        exoPlayer.playWhenReady = wasPlaying
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(
                if (videoInfo.height > videoInfo.width && videoInfo.width > 0) 4f / 5f else 16f / 9f
            )
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black)
            .clickable {
                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
            }
            .testTag("editor_live_preview")
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    player = exoPlayer
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Subtle edge gradient for legible overlays
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.25f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.52f)
                        )
                    )
                )
        )

        // Top-left live badge + Before/After Compare toggle
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (showOriginal) Color.Black.copy(alpha = 0.72f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.92f)
            ) {
                Text(
                    text = if (showOriginal) "ORIGINAL" else "LIVE EDIT",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (showOriginal) Color.White else MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            if (params.speed != 1.0f) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.72f)
                ) {
                    Text(
                        text = "${params.speed}×",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Top-right compare toggle (48dp touch target)
        IconButton(
            onClick = { showOriginal = !showOriginal },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(2.dp)
                .testTag("editor_compare_button")
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        if (showOriginal) MaterialTheme.colorScheme.secondary else Color.Black.copy(alpha = 0.65f)
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Compare,
                    contentDescription = "Compare original and edited video",
                    tint = if (showOriginal) Color.Black else Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Center play/pause indicator when paused
        if (!isPlaying) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.72f))
                    .border(1.dp, MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.cd_play_pause),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            }
        }

        // Bottom info strip + mute button
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(shape = RoundedCornerShape(6.dp), color = Color.Black.copy(alpha = 0.7f)) {
                Text(
                    text = videoInfo.resolutionLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
            Surface(shape = RoundedCornerShape(6.dp), color = Color.Black.copy(alpha = 0.7f)) {
                Text(
                    text = "→ ${params.exportQuality.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                modifier = Modifier.testTag("editor_play_pause_button")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.cd_play_pause),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onToggleMute,
                modifier = Modifier.testTag("editor_mute_button")
            ) {
                Icon(
                    imageVector = if (params.muteAudio) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = stringResource(R.string.cd_mute_unmute),
                    tint = if (params.muteAudio) MaterialTheme.colorScheme.error else Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
