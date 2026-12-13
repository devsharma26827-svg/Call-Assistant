package com.callassistant.ai.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

object GlassPalette {
    val BgTop = Color(0xFF0A080D)
    val BgMid = Color(0xFF15101B)
    val BgBottom = Color(0xFF09070C)

    val AccentAmber = Color(0xFFF59E0B)
    val AccentGold = Color(0xFFFBBF24)
    val AccentGoldSoft = Color(0xFFFDE68A)
    val AccentCopper = Color(0xFFEA580C)
    val AccentRose = Color(0xFFFB7185)
    val AccentEmerald = Color(0xFF34D399)
    val AccentEmeraldDeep = Color(0xFF22C55E)
    val AccentRed = Color(0xFFEF4444)
    val AccentCoral = Color(0xFFF87171)
}

private val BackdropGradient = Brush.verticalGradient(
    colors = listOf(
        GlassPalette.BgTop,
        GlassPalette.BgMid,
        GlassPalette.BgBottom
    )
)

private val GlassBorderBrush = Brush.linearGradient(
    colors = listOf(
        Color(0x66FFFFFF),
        Color(0x18FFFFFF),
        Color(0x45FBBF24)
    )
)

/**
 * High-performance Warm Obsidian & Champagne Amber ambient backdrop.
 */
@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    intense: Boolean = false,
    animateOrbs: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val drift = if (animateOrbs) {
        val transition = rememberInfiniteTransition(label = "liquid_backdrop")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 9000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "orb_drift"
        )
        value
    } else {
        0.35f
    }

    val alphaBoost = if (intense) 0.30f else 0.20f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BackdropGradient)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val orb1Center = Offset(w * (0.18f + 0.14f * drift), h * (0.14f + 0.06f * drift))
                val orb2Center = Offset(w * (0.86f - 0.16f * drift), h * (0.44f + 0.08f * drift))
                val orb3Center = Offset(w * (0.35f + 0.15f * (1f - drift)), h * 0.85f)

                val orb1 = Brush.radialGradient(
                    colors = listOf(GlassPalette.AccentAmber.copy(alpha = alphaBoost), Color.Transparent),
                    center = orb1Center,
                    radius = w * 0.78f
                )
                val orb2 = Brush.radialGradient(
                    colors = listOf(GlassPalette.AccentRose.copy(alpha = alphaBoost * 0.78f), Color.Transparent),
                    center = orb2Center,
                    radius = w * 0.82f
                )
                val orb3 = Brush.radialGradient(
                    colors = listOf(GlassPalette.AccentCopper.copy(alpha = alphaBoost * 0.60f), Color.Transparent),
                    center = orb3Center,
                    radius = w * 0.75f
                )

                onDrawBehind {
                    drawCircle(brush = orb1, radius = w * 0.78f, center = orb1Center)
                    drawCircle(brush = orb2, radius = w * 0.82f, center = orb2Center)
                    drawCircle(brush = orb3, radius = w * 0.75f, center = orb3Center)
                }
            }
    ) {
        content()
    }
}

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    tintColor: Color = Color.White,
    tintAlpha: Float = 0.12f,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val shape: Shape = RoundedCornerShape(cornerRadius)
    val glassFill = Brush.verticalGradient(
        colors = listOf(
            tintColor.copy(alpha = tintAlpha + 0.04f),
            tintColor.copy(alpha = (tintAlpha * 0.55f).coerceAtLeast(0.04f)),
            Color(0xFFA8A29E).copy(alpha = 0.06f)
        )
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(brush = glassFill, shape = shape)
            .border(width = 1.dp, brush = GlassBorderBrush, shape = shape)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun LiquidGlassPill(
    text: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = modifier
            .wrapContentWidth()
            .clip(shape)
            .background(accentColor.copy(alpha = 0.18f), shape)
            .border(
                width = 0.9.dp,
                color = accentColor.copy(alpha = 0.45f),
                shape = shape
            )
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = accentColor.copy(alpha = 0.98f),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Global tactile press animation: combines a crisp springy bounce with a soft radial
 * luminous glow on tap so every clickable surface across the app feels responsive and fluid.
 */
fun Modifier.bouncyGlowClick(
    enabled: Boolean = true,
    pressScale: Float = 0.92f,
    glowColor: Color = GlassPalette.AccentGold,
    glowAlphaMax: Float = 0.44f,
    shape: Shape = RoundedCornerShape(999.dp),
    onClick: () -> Unit
): Modifier = bouncyGlowCombinedClick(
    enabled = enabled,
    pressScale = pressScale,
    glowColor = glowColor,
    glowAlphaMax = glowAlphaMax,
    shape = shape,
    onClick = onClick,
    onLongClick = null
)

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.bouncyGlowCombinedClick(
    enabled: Boolean = true,
    pressScale: Float = 0.91f,
    glowColor: Color = GlassPalette.AccentGold,
    glowAlphaMax: Float = 0.50f,
    shape: Shape = RoundedCornerShape(999.dp),
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    val scaleAnim = remember { Animatable(1f) }
    val glowAnim = remember { Animatable(0f) }

    fun triggerClickBurst() {
        scope.launch {
            scaleAnim.stop()
            scaleAnim.snapTo(1f)
            scaleAnim.animateTo(pressScale, animationSpec = tween(durationMillis = 55))
            scaleAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.44f,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
        scope.launch {
            glowAnim.stop()
            glowAnim.snapTo(glowAlphaMax)
            glowAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 270, easing = FastOutSlowInEasing)
            )
        }
    }

    this
        .scale(scaleAnim.value)
        .clip(shape)
        .drawWithContent {
            drawContent()
            val alpha = glowAnim.value
            if (alpha > 0.005f) {
                val radius = maxOf(size.width, size.height) * 0.80f
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowColor.copy(alpha = alpha),
                            glowColor.copy(alpha = alpha * 0.36f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.5f),
                        radius = radius
                    )
                )
            }
        }
        .combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = {
                triggerClickBurst()
                onClick()
            },
            onLongClick = onLongClick
        )
}

@Composable
fun LiquidGlassActionPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = GlassPalette.AccentGold
) {
    val shape = RoundedCornerShape(999.dp)
    val effectiveAlpha = if (enabled) 0.24f else 0.08f
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (enabled) 0.55f else 0.18f),
            accentColor.copy(alpha = if (enabled) 0.48f else 0.15f)
        )
    )

    Box(
        modifier = modifier
            .wrapContentWidth()
            .bouncyGlowClick(
                enabled = enabled,
                pressScale = 0.93f,
                glowColor = accentColor,
                shape = shape,
                onClick = onClick
            )
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = effectiveAlpha + 0.08f),
                        accentColor.copy(alpha = effectiveAlpha * 0.7f)
                    )
                ),
                shape
            )
            .border(1.dp, borderBrush, shape)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(
            LocalContentColor provides Color.White.copy(alpha = if (enabled) 0.96f else 0.45f)
        ) {
            Text(
                text = text,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
