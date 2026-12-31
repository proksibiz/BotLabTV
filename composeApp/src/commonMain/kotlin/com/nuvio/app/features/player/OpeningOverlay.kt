package com.nuvio.app.features.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.BotLabLoadingAnimation
import com.nuvio.app.core.ui.NuvioBackButton
import com.nuvio.app.core.ui.LocalVerticalBarPadding
import com.nuvio.app.core.ui.centeredVerticalBarPadding
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_player_close
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun OpeningOverlay(
    artwork: String?,
    logo: String?,
    title: String?,
    onBack: () -> Unit,
    horizontalSafePadding: Dp,
    modifier: Modifier = Modifier,
    message: String? = null,
    networkSpeed: String? = null,
    progress: Float? = null,
) {

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (artwork != null) {
            AsyncImage(
                model = artwork,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to Color.Black.copy(alpha = 0.3f),
                                0.35f to Color.Black.copy(alpha = 0.6f),
                                0.7f to Color.Black.copy(alpha = 0.8f),
                                1f to Color.Black.copy(alpha = 0.9f),
                            ),
                        ),
                    ),
            )
        }

        NuvioBackButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(LocalVerticalBarPadding.current)
                .windowInsetsPadding(WindowInsets.safeContent.only(WindowInsetsSides.Top))
                .padding(top = 20.dp, start = horizontalSafePadding, end = horizontalSafePadding + 20.dp),
            containerColor = Color.Black.copy(alpha = 0.3f),
            contentColor = Color.White,
            buttonSize = 44.dp,
            iconSize = 24.dp,
            contentDescription = stringResource(Res.string.compose_player_close),
        )

        val overlayMaxWidth = maxWidth
        val overlayMaxHeight = maxHeight
        val targetProgress = progress?.coerceIn(0f, 1f)
        val animatedProgress by animateFloatAsState(
            targetValue = targetProgress ?: 0f,
            animationSpec = tween(
                durationMillis = if ((targetProgress ?: 0f) >= 0.999f) 160 else 400,
                easing = LinearEasing,
            ),
            label = "openingOverlayP2pProgress",
        )
        val progressActive = targetProgress != null
        Layout(
            modifier = Modifier
                .fillMaxSize()
                .padding(centeredVerticalBarPadding(24.dp)),
            content = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    val videoSize = minOf(250.dp, overlayMaxWidth * 0.52f, overlayMaxHeight * 0.40f)
                        .coerceAtLeast(140.dp)
                    BotLabLoadingAnimation(
                        modifier = Modifier
                            .size(videoSize)
                            .clip(RoundedCornerShape(24.dp)),
                    )
                    if (!title.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = title,
                            color = Color.White.copy(alpha = 0.92f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            modifier = Modifier
                                .padding(horizontal = 32.dp),
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val showHorizontalProgress = progressActive
                    Spacer(modifier = Modifier.height(16.dp))
                    Crossfade(
                        targetState = message?.takeIf { it.isNotBlank() },
                        animationSpec = tween(260),
                        label = "openingLoadingMessage",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp),
                    ) { loadingMessage ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (loadingMessage != null) {
                                Text(
                                    text = loadingMessage,
                                    color = Color.White.copy(alpha = 0.72f),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp),
                                )
                            }
                        }
                    }
                    AnimatedVisibility(visible = networkSpeed != null, enter = fadeIn(), exit = fadeOut()) {
                        Text(
                            text = networkSpeed.orEmpty(),
                            color = Color.White.copy(alpha = 0.56f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (showHorizontalProgress) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .width(240.dp)
                                .height(4.dp)
                                .background(
                                    color = Color.White.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(2.dp),
                                ),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animatedProgress)
                                    .height(4.dp)
                                    .background(
                                        color = Color.White.copy(alpha = 0.85f),
                                        shape = RoundedCornerShape(2.dp),
                                    ),
                            )
                        }
                    }
                }
            },
        ) { measurables, constraints ->
            val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)
            val artworkContent = measurables[0].measure(looseConstraints)
            val artworkTop = (constraints.maxHeight - artworkContent.height) / 2
            val statusTop = artworkTop + artworkContent.height
            val statusContent = measurables[1].measure(
                looseConstraints.copy(maxHeight = constraints.maxHeight - statusTop),
            )
            layout(constraints.maxWidth, constraints.maxHeight) {
                artworkContent.placeRelative((constraints.maxWidth - artworkContent.width) / 2, artworkTop)
                statusContent.placeRelative((constraints.maxWidth - statusContent.width) / 2, statusTop)
            }
        }
    }
}
