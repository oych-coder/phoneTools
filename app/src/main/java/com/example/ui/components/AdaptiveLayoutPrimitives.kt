package com.example.ui.components

import android.content.Context
import android.content.ContextWrapper
import android.app.Activity
import android.os.Build
import android.view.Surface
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Container-aware landscape / wide-screen detection without relying on hardcoded pixel constants.
 * Returns true when available container width exceeds height and width is at least 520.dp
 * (typical phone landscape or unfolded tablet/multi-window).
 */
fun isWideLandscape(maxWidth: Dp, maxHeight: Dp): Boolean {
    return maxWidth > maxHeight && maxWidth >= 500.dp
}

/**
 * Container-aware compact-height check (phone held horizontally, where vertical space is tight).
 */
fun isCompactHeightLandscape(maxWidth: Dp, maxHeight: Dp): Boolean {
    return maxWidth > maxHeight && maxHeight < 520.dp
}

/**
 * Reusable container-based adaptive layout wrapper:
 * - Portrait / narrow container: renders [portraitContent] centered with [portraitMaxWidth].
 * - Landscape / wide container: renders [landscapeContent] across full available width (capped cleanly
 *   at [landscapeMaxWidth]) so instruments & workbenches form balanced two-pane layouts with zero clipping.
 */
@Composable
fun AdaptiveInstrumentContainer(
    modifier: Modifier = Modifier,
    portraitMaxWidth: Dp = 600.dp,
    landscapeMaxWidth: Dp = 1120.dp,
    portraitContent: @Composable BoxScope.(maxWidth: Dp, maxHeight: Dp) -> Unit,
    landscapeContent: @Composable BoxScope.(maxWidth: Dp, maxHeight: Dp) -> Unit
) {
    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val containerWidth = maxWidth
        val containerHeight = maxHeight
        val wide = isWideLandscape(containerWidth, containerHeight)
        if (wide) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = landscapeMaxWidth)
            ) {
                landscapeContent(containerWidth, containerHeight)
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = portraitMaxWidth)
            ) {
                portraitContent(containerWidth, containerHeight)
            }
        }
    }
}

/**
 * Standard horizontal two-pane workbench row for landscape mode.
 */
@Composable
fun LandscapeTwoPane(
    leftWeight: Float = 1f,
    rightWeight: Float = 1f,
    spacing: Dp = 14.dp,
    modifier: Modifier = Modifier,
    leftPane: @Composable BoxScope.() -> Unit,
    rightPane: @Composable BoxScope.() -> Unit
) {
    Row(
        modifier = modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .weight(leftWeight)
                .fillMaxHeight()
        ) {
            leftPane()
        }
        Box(
            modifier = Modifier
                .weight(rightWeight)
                .fillMaxHeight()
        ) {
            rightPane()
        }
    }
}

/**
 * Resolves the current Android Display rotation (Surface.ROTATION_0/90/180/270) safely across API 24..36.
 */
fun Context.currentDisplayRotation(): Int {
    val activity = findActivity()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        activity?.display?.let { return it.rotation }
    }
    @Suppress("DEPRECATION")
    val wm = (activity ?: this).getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    @Suppress("DEPRECATION")
    return wm?.defaultDisplay?.rotation ?: Surface.ROTATION_0
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
