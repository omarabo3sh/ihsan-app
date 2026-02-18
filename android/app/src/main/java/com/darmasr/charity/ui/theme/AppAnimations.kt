package com.darmasr.charity.ui.theme

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Centralized animation specifications for the entire app.
 * All screens use these specs for consistent timing and feel.
 */
object AppAnimations {

    // ==================== SCREEN TRANSITIONS ====================

    val screenEnter: EnterTransition = fadeIn(tween(300)) +
            slideInHorizontally(tween(300)) { it / 4 }

    val screenExit: ExitTransition = fadeOut(tween(200)) +
            slideOutHorizontally(tween(200)) { -it / 4 }

    val screenPopEnter: EnterTransition = fadeIn(tween(300)) +
            slideInHorizontally(tween(300)) { -it / 4 }

    val screenPopExit: ExitTransition = fadeOut(tween(200)) +
            slideOutHorizontally(tween(200)) { it / 4 }

    // ==================== LIST ITEM ANIMATIONS ====================

    val listItemEnter: EnterTransition = fadeIn(tween(300)) +
            slideInVertically(tween(300)) { it / 3 }

    val listItemExit: ExitTransition = fadeOut(tween(200)) +
            slideOutVertically(tween(200)) { -it / 3 }

    // ==================== CONTENT ANIMATIONS ====================

    val contentFadeIn: EnterTransition = fadeIn(tween(400))

    val contentSlideUp: EnterTransition = fadeIn(tween(400)) +
            slideInVertically(tween(400)) { it / 4 }

    val contentFadeOut: ExitTransition = fadeOut(tween(200))

    // ==================== DIALOG ANIMATIONS ====================

    val dialogEnter: EnterTransition = fadeIn(tween(200)) +
            scaleIn(tween(200), initialScale = 0.9f)

    val dialogExit: ExitTransition = fadeOut(tween(150)) +
            scaleOut(tween(150), targetScale = 0.9f)
}

// ==================== ANIMATED COUNTER ====================

/**
 * Animates an integer value with smooth counting effect.
 * Used for stats counters (login, served, remaining, etc.)
 */
@Composable
fun AnimatedCounter(
    targetValue: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = TextStyle.Default,
    fontWeight: FontWeight? = null,
    color: Color = Color.Unspecified
) {
    val animatedValue by animateIntAsState(
        targetValue = targetValue,
        animationSpec = tween(600, easing = FastOutSlowInEasing),
        label = "counter"
    )
    Text(
        text = animatedValue.toString(),
        modifier = modifier,
        style = style,
        fontWeight = fontWeight,
        color = color
    )
}

// ==================== BOUNCE CLICK ====================

/**
 * Adds a press-scale bounce animation to clickable elements.
 * Cards/buttons scale down to 95% on press, then spring back.
 */
fun Modifier.bounceClick(onClick: () -> Unit): Modifier = composed {
    val coroutineScope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }

    this
        .scale(scale.value)
        .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null // Remove default ripple, the scale IS the feedback
        ) {
            coroutineScope.launch {
                scale.animateTo(0.95f, tween(80))
                scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
            }
            onClick()
        }
}

// ==================== SHIMMER PLACEHOLDER ====================

/**
 * Loading shimmer effect — replaces CircularProgressIndicator
 * for a more polished loading state.
 */
@Composable
fun ShimmerPlaceholder(modifier: Modifier = Modifier) {
    val shimmerColors = listOf(
        Color.LightGray.copy(alpha = 0.6f),
        Color.LightGray.copy(alpha = 0.2f),
        Color.LightGray.copy(alpha = 0.6f)
    )

    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerTranslate"
    )

    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                colors = shimmerColors,
                start = Offset(translateAnim - 200f, 0f),
                end = Offset(translateAnim + 200f, 0f)
            )
        )
    )
}

// ==================== SUCCESS CHECKMARK ====================

/**
 * Animated success checkmark — bounces in when visible.
 * Show briefly after serve/login actions.
 */
@Composable
fun SuccessCheckmark(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
            initialScale = 0.3f
        ) + fadeIn(),
        exit = scaleOut(targetScale = 0.5f) + fadeOut(),
        modifier = modifier
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = AppColors.success,
            modifier = Modifier.size(64.dp)
        )
    }
}
