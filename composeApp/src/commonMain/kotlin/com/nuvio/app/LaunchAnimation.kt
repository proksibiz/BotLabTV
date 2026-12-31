package com.nuvio.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nuvio.app.core.ui.BotLabLoadingAnimation
import com.nuvio.app.features.settings.AppIconOption
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

private const val BotLabIntroHoldMs = 2400L

internal val LocalLaunchAnimationLoading = staticCompositionLocalOf<((Boolean) -> Unit)?> { null }

internal val LocalLaunchIcon = staticCompositionLocalOf { AppIconOption.ORIGINAL }

@Composable
internal fun LaunchAnimation(onFinished: () -> Unit) {
    BotLabIntroBrand(
        holdMs = BotLabIntroHoldMs,
        onFinished = onFinished,
    )
}

@Composable
internal fun BotLabIntroBrand(
    modifier: Modifier = Modifier,
    holdMs: Long = 0L,
    onFinished: (() -> Unit)? = null,
) {
    val currentOnFinished by rememberUpdatedState(onFinished)
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    if (onFinished != null && holdMs > 0L) {
        LaunchedEffect(holdMs) {
            lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
            delay(holdMs)
            currentOnFinished?.invoke()
        }
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BotLabLoadingAnimation(
            modifier = Modifier
                .size(220.dp)
                .clip(RoundedCornerShape(36.dp)),
        )
        Spacer(modifier = Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "BotLab",
                color = Color.White,
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "TV",
                color = Color(0xFFFF5E1A),
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
            )
        }
    }
}
