package com.alad1nks.you2.core.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alad1nks.you2.feature.designsystem.theme.AppShapes
import com.alad1nks.you2.feature.designsystem.theme.backgroundLight
import com.alad1nks.you2.feature.designsystem.theme.onBackgroundLight
import com.alad1nks.you2.resources.generated.Res
import com.alad1nks.you2.resources.generated.loading_image
import org.jetbrains.compose.resources.stringResource

data class WishImageState(val painter: Painter, val isLoading: Boolean = false)

@Composable
fun WishImageContent(
    state: WishImageState,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    imageModifier: Modifier = Modifier,
    showLoadingLabel: Boolean = false,
    viewer: Boolean = false,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Image(
            state.painter,
            contentDescription,
            Modifier.matchParentSize().then(imageModifier),
            contentScale = contentScale,
        )
        if (state.isLoading) {
            ImageLoadingPlaceholder(Modifier.matchParentSize(), showLoadingLabel, viewer)
        }
    }
}

@Composable
fun ImageLoadingPlaceholder(
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
    viewer: Boolean = false,
) {
    val label = stringResource(Res.string.loading_image)
    val foreground = if (viewer) backgroundLight else MaterialTheme.colorScheme.secondary
    Box(
        modifier.background(if (viewer) onBackgroundLight else MaterialTheme.colorScheme.surfaceContainer)
            .testTag("image-loading")
            .semantics(mergeDescendants = true) {
                progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                if (!showLabel) contentDescription = label
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (viewer) 16.dp else 10.dp),
        ) {
            if (viewer) {
                val rotation by rememberInfiniteTransition(label = "Image loading").animateFloat(
                    0f,
                    360f,
                    infiniteRepeatable(tween(1000, easing = LinearEasing)),
                    label = "Spinner rotation",
                )
                Canvas(Modifier.size(32.dp).graphicsLayer { rotationZ = rotation }) {
                    val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(foreground, radius = center.x - stroke.width / 2, style = stroke)
                    // The Figma arc sits half a dp outside the ring and clips at the canvas edge.
                    val inset = 1.dp.toPx()
                    clipRect {
                        drawArc(
                            color = foreground,
                            startAngle = -90f,
                            sweepAngle = 180f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - 2 * inset, size.height - 2 * inset),
                            style = stroke,
                        )
                    }
                }
            } else {
                val pulse = rememberInfiniteTransition(label = "Loading dots")
                val opacities =
                    List(3) { index ->
                        pulse.animateFloat(
                            1f,
                            1f,
                            infiniteRepeatable(
                                keyframes {
                                    durationMillis = 1200
                                    1f at 150 + index * 150
                                    .3f at 450 + index * 150
                                    1f at 750 + index * 150
                                },
                            ),
                            label = "Dot $index opacity",
                        )
                    }
                Canvas(Modifier.size(23.dp, 5.dp)) {
                    val radius = size.height / 2
                    opacities.forEachIndexed { index, opacity ->
                        drawCircle(
                            color = foreground,
                            radius = radius,
                            center = Offset(radius + index * 9.dp.toPx(), center.y),
                            alpha = opacity.value,
                        )
                    }
                }
            }
            if (showLabel) {
                Text(label, color = foreground, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun WishCover(
    state: WishImageState,
    modifier: Modifier = Modifier,
    height: Dp = 160.dp,
    showLoadingLabel: Boolean = true,
) {
    WishImageContent(
        state,
        null,
        modifier.fillMaxWidth().heightIn(min = height, max = height).clip(AppShapes.image),
        contentScale = ContentScale.Crop,
        showLoadingLabel = showLoadingLabel,
    )
}
