package com.nuvio.app.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Branded BotLab loading animation shown while fetching sources, opening streams and buffering.
 */
@Composable
expect fun BotLabLoadingAnimation(modifier: Modifier = Modifier)
