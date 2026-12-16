package com.example.tutorial

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.servercreation.WizardTheme

/** Where the spotlight is aimed, in the overlay's own coordinate space. */
data class SpotlightTarget(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val center: Offset get() = Offset(left + width / 2f, top + height / 2f)

    companion object {
        /** A zero-area target at the origin — the "nothing to highlight" case. */
        val None = SpotlightTarget(0f, 0f, 0f, 0f)

        fun fromBounds(left: Float, top: Float, right: Float, bottom: Float): SpotlightTarget =
            SpotlightTarget(left, top, right, bottom)
    }
}

/**
 * The coachmark overlay Anvil MC showed over its UI.
 *
 * Ported from `TutorialOverlayView` + `SpotlightScrimView`: a dimmed scrim with a rounded cutout
 * around the current step's card, and a card below it carrying the copy, progress and controls.
 * Anvil cut the scrim around individual tab items; MineHost's tour is scoped to the wizard card,
 * which is what [SpotlightTarget] refers to.
 *
 * The cutout is drawn by not painting scrim inside the target's rounded rect: a full-screen dim
 * layer with a hole is not expressible as a plain alpha, so the scrim is composed of four
 * rectangles framing the hole rather than one rectangle with a blend mode. That keeps a hole in a
 * [Canvas] without a `BlendMode.Clear` pass, which would punch through whatever sits behind this
 * overlay.
 */
@Composable
fun TutorialSpotlightOverlay(
    step: TutorialStep,
    stepIndex: Int,
    totalSteps: Int,
    target: SpotlightTarget,
    visible: Boolean,
    isFirstStep: Boolean,
    isLastStep: Boolean,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(140)),
        modifier = modifier,
    ) {
        Box(Modifier.fillMaxSize()) {
            ScrimWithCutout(target = target, dim = Color(0xB30A1738))
            TutorialCoachmarkCard(
                step = step,
                stepIndex = stepIndex,
                totalSteps = totalSteps,
                isFirstStep = isFirstStep,
                isLastStep = isLastStep,
                onNext = onNext,
                onBack = onBack,
                onSkip = onSkip,
                onFinish = onFinish,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 24.dp),
            )
        }
    }
}

/** Dims the whole screen except a rounded rect around [target]. */
@Composable
private fun ScrimWithCutout(target: SpotlightTarget, dim: Color) {
    AnimatedTarget(
        target = target,
        modifier = Modifier.fillMaxSize(),
    ) { animated ->
        Canvas(Modifier.fillMaxSize()) {
            drawScrimWithRoundedCutout(cutout = animated, dim = dim)
        }
    }
}

/**
 * Tweens [target] toward its new value so the cutout slides between steps instead of jumping.
 * When the target is [SpotlightTarget.None] the cutout is skipped entirely (no hole to lerp to).
 */
@Composable
private fun AnimatedTarget(
    target: SpotlightTarget,
    modifier: Modifier = Modifier,
    content: @Composable (SpotlightTarget) -> Unit,
) {
    val hasTarget = target.width > 0f && target.height > 0f
    val left by animateFloatAsState(
        targetValue = if (hasTarget) target.left else 0f,
        animationSpec = tween(durationMillis = 260),
        label = "spotlightLeft",
    )
    val top by animateFloatAsState(
        targetValue = if (hasTarget) target.top else 0f,
        animationSpec = tween(durationMillis = 260),
        label = "spotlightTop",
    )
    val right by animateFloatAsState(
        targetValue = if (hasTarget) target.right else 0f,
        animationSpec = tween(durationMillis = 260),
        label = "spotlightRight",
    )
    val bottom by animateFloatAsState(
        targetValue = if (hasTarget) target.bottom else 0f,
        animationSpec = tween(durationMillis = 260),
        label = "spotlightBottom",
    )
    content(SpotlightTarget(left, top, right, bottom))
}

/**
 * Paints [dim] over the whole canvas, leaving a rounded hole at [cutout] plus a soft glow ring
 * outlining it. Built as four bands so no blend/clear pass is needed.
 */
private fun DrawScope.drawScrimWithRoundedCutout(
    cutout: SpotlightTarget,
    dim: Color,
    cornerRadius: CornerRadius = CornerRadius(WizardTheme.OptionCardRadius.toPx(), WizardTheme.OptionCardRadius.toPx()),
    ringWidth: Dp = 2.dp,
    glowAlpha: Float = 0.35f,
) {
    val hasCutout = cutout.width > 0f && cutout.height > 0f
    if (!hasCutout) {
        drawRect(dim)
        return
    }

    val left = cutout.left.coerceAtLeast(0f)
    val top = cutout.top.coerceAtLeast(0f)
    val right = cutout.right.coerceAtMost(size.width)
    val bottom = cutout.bottom.coerceAtMost(size.height)
    val cutWidth = (right - left).coerceAtLeast(0f)
    val cutHeight = (bottom - top).coerceAtLeast(0f)

    // Top band.
    drawRect(dim, size = Size(size.width, top.coerceAtMost(size.height)))
    // Bottom band.
    val bottomBandTop = (top + cutHeight).coerceIn(0f, size.height)
    drawRect(
        dim,
        topLeft = Offset(0f, bottomBandTop),
        size = Size(size.width, (size.height - bottomBandTop).coerceAtLeast(0f)),
    )
    // Left band (between top and bottom bands).
    drawRect(
        dim,
        topLeft = Offset(0f, top),
        size = Size(left.coerceIn(0f, size.width), cutHeight),
    )
    // Right band.
    val rightBandLeft = (left + cutWidth).coerceIn(0f, size.width)
    drawRect(
        dim,
        topLeft = Offset(rightBandLeft, top),
        size = Size((size.width - rightBandLeft).coerceAtLeast(0f), cutHeight),
    )

    // Highlight ring so the cutout reads as a target, not an accident.
    val ringPx = ringWidth.toPx()
    val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = ringPx)
    drawRoundRect(
        color = Color.White.copy(alpha = glowAlpha),
        topLeft = Offset(left - ringPx / 2f, top - ringPx / 2f),
        size = Size(cutWidth + ringPx, cutHeight + ringPx),
        cornerRadius = cornerRadius,
        style = stroke,
    )
}

/** The card that explains the current step and drives the tour. */
@Composable
private fun TutorialCoachmarkCard(
    step: TutorialStep,
    stepIndex: Int,
    totalSteps: Int,
    isFirstStep: Boolean,
    isLastStep: Boolean,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(WizardTheme.MainCardRadius),
        color = WizardTheme.Surface,
        shadowElevation = 12.dp,
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Step ${stepIndex + 1} of $totalSteps",
                    style = MaterialTheme.typography.labelLarge,
                    color = WizardTheme.PrimaryBlue,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(10.dp))
                LinearProgressIndicator(
                    progress = {
                        if (totalSteps <= 0) 0f else (stepIndex + 1).toFloat() / totalSteps.toFloat()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = WizardTheme.PrimaryBlue,
                    trackColor = WizardTheme.InactiveProgress,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                step.title,
                style = MaterialTheme.typography.titleLarge,
                color = WizardTheme.PrimaryText,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                step.message,
                style = MaterialTheme.typography.bodyMedium,
                color = WizardTheme.SecondaryText,
                textAlign = TextAlign.Start,
            )
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onSkip) {
                    Text("Skip tour", color = WizardTheme.SecondaryText)
                }
                Spacer(Modifier.weight(1f))
                if (!isFirstStep) {
                    TextButton(onClick = onBack) {
                        Text("Back", color = WizardTheme.SecondaryText)
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Button(
                    onClick = if (isLastStep) onFinish else onNext,
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(if (isLastStep) "Finish" else "Next")
                    if (isLastStep) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Convenience for previews: the overlay over a placeholder background. */
@Composable
internal fun TutorialSpotlightOverlayPreviewTarget(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(WizardTheme.Background)
            .clickable(enabled = false) {},
    )
}

/** A [Rect] helper used by callers that hold an `androidx.compose.ui.layout.LayoutCoordinates`. */
fun Rect.toSpotlightTarget(): SpotlightTarget = SpotlightTarget(left, top, right, bottom)