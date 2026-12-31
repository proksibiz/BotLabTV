package com.nuvio.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nuvio.app.features.settings.AppIconOption
import io.github.alexzhirkevich.compottie.LottieCompositionSpec
import io.github.alexzhirkevich.compottie.rememberLottieComposition
import io.github.alexzhirkevich.compottie.rememberLottiePainter
import kotlinx.coroutines.flow.first
import nuvio.composeapp.generated.resources.Res
import org.jetbrains.compose.resources.stringResource

internal val LocalLaunchAnimationLoading = staticCompositionLocalOf<((Boolean) -> Unit)?> { null }

internal val LocalLaunchIcon = staticCompositionLocalOf { AppIconOption.ORIGINAL }

private const val BOTLAB_SPLASH_PATH = "files/botlabtv_splash.json"

@Composable
internal fun LaunchAnimation(onFinished: () -> Unit) {
    val currentOnFinished by rememberUpdatedState(onFinished)
    val result = rememberLottieComposition(cache = null) {
        LottieCompositionSpec.JsonString(Res.readBytes(BOTLAB_SPLASH_PATH).decodeToString())
    }
    val setLoading = LocalLaunchAnimationLoading.current
    if (setLoading != null && !result.isComplete) {
        DisposableEffect(setLoading) {
            setLoading(true)
            onDispose { setLoading(false) }
        }
    }
    val progress = remember { Animatable(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(result.isComplete, lifecycle) {
        if (!result.isComplete) return@LaunchedEffect
        result.value?.let { animation ->
            lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
            withFrameNanos { }
            val ms = animation.duration.inWholeMilliseconds.toInt().coerceAtLeast(100)
            progress.animateTo(1f, tween(ms, easing = LinearEasing))
        }
        currentOnFinished()
    }

    val composition = result.value
    if (composition != null) {
        Image(
            painter = rememberLottiePainter(composition, progress = { progress.value }),
            contentDescription = stringResource(nuvio.composeapp.generated.resources.Res.string.app_brand_name),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .aspectRatio(1f),
        )
    }
}

@Composable
internal fun BotLabIntroLottieHold() {
    val result = rememberLottieComposition(cache = null) {
        LottieCompositionSpec.JsonString(Res.readBytes(BOTLAB_SPLASH_PATH).decodeToString())
    }
    val progress = remember { Animatable(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(result.isComplete, lifecycle) {
        if (!result.isComplete) return@LaunchedEffect
        result.value?.let { animation ->
            lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
            withFrameNanos { }
            val ms = animation.duration.inWholeMilliseconds.toInt().coerceAtLeast(100)
            progress.animateTo(1f, tween(ms, easing = LinearEasing))
        }
    }
    val composition = result.value
    if (composition != null) {
        Image(
            painter = rememberLottiePainter(composition, progress = { progress.value }),
            contentDescription = stringResource(nuvio.composeapp.generated.resources.Res.string.app_brand_name),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .aspectRatio(1f),
        )
    }
}
