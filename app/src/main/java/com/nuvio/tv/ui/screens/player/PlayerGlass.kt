package com.nuvio.tv.ui.screens.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// The video surface stays native. No readback of protected video or per-frame CPU copies.
private val glassEdge = Brush.verticalGradient(
    0f to Color(0x87FFFFFF), 0.45f to Color(0x32FFFFFF), 1f to Color(0x55FFFFFF)
)
private val glassTint = Brush.verticalGradient(
    0f to Color(0x745B5F65), 0.30f to Color(0x8F22262E), 1f to Color(0xA611141A)
)
private val glassLight = Brush.verticalGradient(
    0f to Color(0x5CFFFFFF), 0.35f to Color(0x25FFFFFF), 1f to Color(0x18FFFFFF)
)

internal fun Modifier.playerGlass(highlight: Boolean = false): Modifier =
    clip(CircleShape)
        .background(glassTint)
        .then(if (highlight) Modifier.background(glassLight) else Modifier)
        .border(if (highlight) 2.dp else 1.dp, if (highlight) glassLightEdge else glassEdge, CircleShape)

private val glassLightEdge = Brush.verticalGradient(listOf(Color.White, Color(0xBDFFFFFF)))
