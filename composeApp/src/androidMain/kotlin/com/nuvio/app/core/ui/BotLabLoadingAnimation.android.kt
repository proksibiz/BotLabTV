package com.nuvio.app.core.ui

import android.net.Uri
import android.os.Build
import android.view.TextureView
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.nuvio.app.R
import coil3.compose.AsyncImage

@Composable
actual fun BotLabLoadingAnimation(modifier: Modifier) {
    val context = LocalContext.current

    if (Build.VERSION.SDK_INT >= 28) {
        // True-alpha animated WebP decoded via Coil AnimatedImageDecoder (ImageDecoder) -> renders directly in Compose layer with transparency
        val uri = remember(context) {
            Uri.parse("android.resource://" + context.packageName + "/" + R.raw.botlab_loading_alpha)
        }
        AsyncImage(
            model = uri,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
        return
    }

    // Legacy fallback for Android 7.x / 8.x without ImageDecoder animated WebP support
    val appContext = context.applicationContext
    val player = remember(appContext) {
        ExoPlayer.Builder(appContext).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            val uri = Uri.parse("android.resource://" + appContext.packageName + "/" + R.raw.botlab_loading)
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
                tv.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                player.setVideoTextureView(tv)
            }
        },
        modifier = modifier,
    )
}
