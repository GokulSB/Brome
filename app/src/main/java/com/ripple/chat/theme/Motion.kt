package com.ripple.chat.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.ripple.chat.data.ListScrollAnimation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp

/**
 * Material 3 Expressive motion tokens.
 *
 * Spatial springs (position, size, shape) are allowed to overshoot slightly so movement feels
 * physical; effects springs (colour, alpha) never overshoot.
 */
object ExpressiveMotion {
    fun <T> fastSpatial(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.6f, stiffness = 800f)

    fun <T> defaultSpatial(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.8f, stiffness = 380f)

    fun <T> slowSpatial(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.8f, stiffness = 200f)

    fun <T> fastEffects(): FiniteAnimationSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 3800f)

    fun <T> defaultEffects(): FiniteAnimationSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 1600f)
}

/**
 * Press feedback: scales down on touch and springs back with an expressive bounce.
 *
 * With [onClick] it also makes the element clickable (original behaviour). Without it, the
 * modifier observes touches passively (never consuming them), so it can be stacked in front of
 * Surface(onClick = ...), combinedClickable, etc. and still react to presses.
 */
fun Modifier.pressScale(
    scaleFactor: Float = 0.96f,
    onClick: (() -> Unit)? = null
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val sourcePressed by interactionSource.collectIsPressedAsState()
    var touchPressed by remember { mutableStateOf(false) }
    val isPressed = sourcePressed || touchPressed

    val scale by animateFloatAsState(
        targetValue = if (isPressed) scaleFactor else 1f,
        animationSpec = ExpressiveMotion.fastSpatial(),
        label = "pressScale"
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(Unit) {
            val touchSlop = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val downPos = down.position
                touchPressed = true
                while (true) {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed || (change.position - downPos).getDistance() > touchSlop) {
                        break
                    }
                }
                touchPressed = false
            }
        }
        .then(
            if (onClick != null) {
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                )
            } else Modifier
        )
}

/**
 * Shape that morphs from [rest] to [pressed] corner radius while [interactionSource] is pressed.
 * Expressive buttons use this so a press visibly reshapes the container.
 */
@Composable
fun rememberPressedCornerShape(
    interactionSource: InteractionSource,
    rest: Dp,
    pressed: Dp
): Shape {
    val isPressed by interactionSource.collectIsPressedAsState()
    val radius by animateDpAsState(
        targetValue = if (isPressed) pressed else rest,
        animationSpec = ExpressiveMotion.fastSpatial(),
        label = "pressedCorner"
    )
    return RoundedCornerShape(radius.coerceAtLeast(Dp(0f)))
}

/**
 * Plays a bouncy spatial pop + tilt whenever [trigger] flips/changes.
 */
fun Modifier.expressiveIconBounce(
    trigger: Any? = Unit,
    peakScale: Float = 1.20f,
    tiltDeg: Float = -10f
): Modifier = composed {
    val scale = remember { Animatable(1f) }
    val rotation = remember { Animatable(0f) }
    var firstRun by remember { mutableStateOf(true) }

    LaunchedEffect(trigger) {
        if (firstRun) {
            firstRun = false
            return@LaunchedEffect
        }
        scale.snapTo(peakScale)
        rotation.snapTo(tiltDeg)
        scale.animateTo(1f, animationSpec = ExpressiveMotion.fastSpatial())
    }
    LaunchedEffect(trigger) {
        if (firstRun) return@LaunchedEffect
        rotation.animateTo(0f, animationSpec = ExpressiveMotion.defaultSpatial())
    }

    this.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        rotationZ = rotation.value
    }
}

/**
 * Subtle continuous breathing scale pulse for featured hero / empty-state icons.
 */
fun Modifier.expressiveIconPulse(
    enabled: Boolean = true,
    minScale: Float = 0.94f,
    maxScale: Float = 1.07f,
    durationMs: Int = 2200
): Modifier = composed {
    if (!enabled) return@composed this
    val inf = rememberInfiniteTransition(label = "iconPulse")
    val pulse by inf.animateFloat(
        initialValue = minScale,
        targetValue = maxScale,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMs, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "iconPulseVal"
    )
    this.graphicsLayer {
        scaleX = pulse
        scaleY = pulse
    }
}

/**
 * Gentle continuous ambient rotation (e.g. gear, sunny emblem, star badge).
 */
fun Modifier.expressiveIconSpin(
    enabled: Boolean = true,
    durationMs: Int = 12000
): Modifier = composed {
    if (!enabled) return@composed this
    val inf = rememberInfiniteTransition(label = "iconSpin")
    val deg by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "iconSpinDeg"
    )
    this.graphicsLayer {
        rotationZ = deg
    }
}

/**
 * Smooth spatial tilt & scale boost when [active] toggles on (e.g., starred, pinned, active tab).
 */
fun Modifier.expressiveIconActiveWobble(
    active: Boolean,
    activeScale: Float = 1.12f,
    activeRotation: Float = 12f
): Modifier = composed {
    val scale by animateFloatAsState(
        targetValue = if (active) activeScale else 1f,
        animationSpec = ExpressiveMotion.fastSpatial(),
        label = "activeIconScale"
    )
    val rot by animateFloatAsState(
        targetValue = if (active) activeRotation else 0f,
        animationSpec = ExpressiveMotion.fastSpatial(),
        label = "activeIconRot"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
        rotationZ = rot
    }
}

/**
 * Applies the user-chosen Material 3 Expressive scroll animation transform to a list item
 * cleanly inside the draw layer (`graphicsLayer`) without causing recompositions.
 * Accounts for bottom content padding (behind floating navigation bars) so transitions
 * happen cleanly within the visible scroll area. When [style] is [ListScrollAnimation.OFF],
 * no transform is applied.
 */
fun Modifier.expressiveListScrollTransform(
    listState: LazyListState,
    itemKey: Any,
    style: ListScrollAnimation
): Modifier {
    if (style == ListScrollAnimation.OFF) return this
    return this.graphicsLayer {
        val layoutInfo = listState.layoutInfo
        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == itemKey } ?: return@graphicsLayer
        val itemTop = itemInfo.offset.toFloat()
        val itemSize = (itemInfo.size.takeIf { it > 0 } ?: 220).toFloat()
        val visibleStart = (layoutInfo.viewportStartOffset + layoutInfo.beforeContentPadding).toFloat()
        val visibleEnd = (layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding * 0.65f)
            .coerceAtLeast(visibleStart + 1f)

        // Smooth edge progress: 0f when cleanly inside the visible area, 1f exiting top / entering bottom
        val topExit = if (itemTop < visibleStart) {
            ((visibleStart - itemTop) / (itemSize * 0.90f)).coerceIn(0f, 1f)
        } else 0f

        val bottomZoneStart = (visibleEnd - itemSize * 0.45f).coerceAtLeast(visibleStart)
        val bottomEnter = if (itemTop + itemSize > bottomZoneStart) {
            ((itemTop + itemSize - bottomZoneStart) / (itemSize * 1.15f)).coerceIn(0f, 1f)
        } else 0f

        val edge = maxOf(topExit, bottomEnter)
        when (style) {
            ListScrollAnimation.OFF -> Unit
            ListScrollAnimation.GENTLE_SCALE -> {
                alpha = 1f - 0.58f * edge
                val s = 1f - 0.14f * edge
                scaleX = s
                scaleY = s
            }
            ListScrollAnimation.STACK_CARDS -> {
                val s = 1f - 0.16f * edge
                scaleX = s
                scaleY = s
                alpha = 1f - 0.48f * edge
                translationY = (topExit * itemSize * 0.28f) - (bottomEnter * 36f * density * 0.35f)
            }
            ListScrollAnimation.WAVE_TILT -> {
                cameraDistance = 10f * density
                rotationX = (topExit * 24f) - (bottomEnter * 24f)
                val s = 1f - 0.11f * edge
                scaleX = s
                scaleY = s
                alpha = 1f - 0.40f * edge
            }
            ListScrollAnimation.POP_SLIDE -> {
                translationX = (bottomEnter * 48f * density * 0.45f) - (topExit * 36f * density * 0.45f)
                rotationZ = (bottomEnter * 2.5f) - (topExit * 2f)
                val s = 1f - 0.12f * edge
                scaleX = s
                scaleY = s
                alpha = 1f - 0.48f * edge
            }
        }
    }
}

/**
 * Applies LazyColumn item insert/reorder/fade animations only when [style] is not [ListScrollAnimation.OFF].
 */
fun LazyItemScope.expressiveItemMotion(style: ListScrollAnimation): Modifier =
    if (style == ListScrollAnimation.OFF) {
        Modifier
    } else {
        Modifier.animateItem(
            fadeInSpec = ExpressiveMotion.fastEffects(),
            fadeOutSpec = ExpressiveMotion.fastEffects(),
            placementSpec = ExpressiveMotion.defaultSpatial()
        )
    }
