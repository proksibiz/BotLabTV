package com.nuvio.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.settings.AppIconRepository

internal const val AppIntroMinDurationMs = 1300L
internal const val AppLaunchIntroMaxDurationMs = 5000L

@Composable
internal fun AppIntroContent(
    modifier: Modifier = Modifier,
    playIntro: Boolean = false,
    onIntroFinished: () -> Unit = {},
) {
    if (playIntro) {
        val iconState by remember {
            AppIconRepository.ensureLoaded()
            AppIconRepository.state
        }.collectAsStateWithLifecycle()
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.nuvio.colors.background),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalLaunchIcon provides iconState.selected) {
                LaunchAnimation(onFinished = onIntroFinished)
            }
        }
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.nuvio.colors.background),
        contentAlignment = Alignment.Center,
    ) {
        BotLabIntroLottieHold()
    }
}
