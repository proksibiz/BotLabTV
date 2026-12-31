package com.nuvio.app.core.ui

import android.net.Uri
import android.view.TextureView
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

@Composable
actual fun BotLabLoadingAnimation(modifier: Modifier) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val player = remember(appContext) {
        ExoPlayer.Builder(appContext).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            val uri = Uri.parse("android.resource://" + appContext.packageName + "/raw/botlab_loading")
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(player) {
        onDispose {
            runCatching { player.stop() }
            runCatching { player.clearVideoSurface() }
            runCatching { player.release() }
        }
    }

    AndroidView(
        factory = { viewContext ->
            TextureView(viewContext).also { tv ->
                tv.layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                player.setVideoTextureView(tv)
            }
        },
        modifier = modifier,
    )
}
