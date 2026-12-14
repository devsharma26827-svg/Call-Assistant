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
import androidx.compose.ui.draw.drawBehind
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

/**
 * Exact ColorOS 17 / One Dialer ("Frosted Night Glass") palette tokens.
 * Near-monochrome charcoal on OLED pitch black where green means Call and red means End/Missed.
 */
object GlassPalette {
    // Core Surfaces (One Dialer DESIGN.md)
    val PitchBlack = Color(0xFF000000)
    val CharcoalCard = Color(0xFF1A1A1A)
    val CharcoalCardRaised = Color(0xFF333333)
    val CharcoalPill = Color(0xFF262626)
    val CharcoalPillActive = Color(0xFF404040)
    val SmokeGlass = Color(0xB31E1E1E)
    val SmokeModal = Color(0xC41E1E1E)

    // Text Hierarchy
    val TextWhite = Color(0xE6FFFFFF)
    val SectionMist = Color(0xB8FFFFFF)
    val TextAsh = Color(0x8AFFFFFF)
    val TextGraphite = Color(0x4DFFFFFF)
    val HairlineDark = Color(0x33FFFFFF)
    val HairlineSubtle = Color(0x18FFFFFF)

    // Semantic Call Accents
    val CallGreen = Color(0xFF24B232)
    val AnswerGreen = Color(0xFF00BD13)
    val PhoneGreen = Color(0xFF00C05A)
    val DeclineRed = Color(0xFFEB3B2F)
    val HangUpRed = Color(0xFFDB382C)
    val AlertCoral = Color(0xFFFF6C61)

    // Legacy token aliases mapped cleanly to One Dialer's palette so all existing callers stay consistent
    val BgTop = PitchBlack
    val BgMid = PitchBlack
    val BgBottom = PitchBlack

    val AccentAmber = TextWhite
    val AccentGold = TextWhite
    val AccentGoldSoft = SectionMist
    val AccentCopper = CharcoalPillActive
    val AccentRose = AlertCoral
    val AccentEmerald = PhoneGreen
    val AccentEmeraldDeep = CallGreen
    val AccentRed = DeclineRed
    val AccentCoral = AlertCoral
}

private val CharcoalCardBorderBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0x28FFFFFF),
        Color(0x0DFFFFFF),
        Color(0x16FFFFFF)
    )
)

private val CallFrostWashBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0x33FFFFFF),
        Color(0x2BFFFFFF),
        Color(0x3DFFFFFF)
    )
)

private val CallFrostRimBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0x52FFFFFF),
        Color(0x1CFFFFFF),
        Color(0x42FFFFFF)
    )
)

/**
 * Main One Dialer OLED Pitch-Black ground (#000000), or optional Caller Aurora backdrop for InCallScreen.
 * Zero heavy runtime shaders — keeps MT6835 running at locked 60/120fps.
 */
@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    intense: Boolean = false,
    animateOrbs: Boolean = false,
    auroraTint: Color = Color(0xFF2A5C8A),
    dimProgress: Float = 0f,
    content: @Composable BoxScope.() -> Unit
) {
    if (!intense && !animateOrbs) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(GlassPalette.PitchBlack)
        ) {
            content()
        }
        return
    }

    val drift = if (animateOrbs) {
        val transition = rememberInfiniteTransition(label = "call_aurora_drift")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 10000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "aurora_phase"
        )
        value
    } else {
        0.35f
    }

    val clampedDim = dimProgress.coerceIn(0f, 1f)
    val blobAlpha = (0.34f * (1f - clampedDim * 0.45f))

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(GlassPalette.PitchBlack)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val secondaryTint = Color(0xFF3E4E88)
                val tertiaryTint = Color(0xFF1E6A6E)

                val center1 = Offset(w * (0.22f + 0.14f * drift), h * (0.20f + 0.05f * drift))
                val center2 = Offset(w * (0.82f - 0.14f * drift), h * (0.42f + 0.06f * drift))
                val center3 = Offset(w * (0.44f + 0.12f * (1f - drift)), h * 0.72f)

                val brush1 = Brush.radialGradient(
                    colors = listOf(auroraTint.copy(alpha = blobAlpha), Color.Transparent),
                    center = center1,
                    radius = w * 0.88f
                )
                val brush2 = Brush.radialGradient(
                    colors = listOf(secondaryTint.copy(alpha = blobAlpha * 0.85f), Color.Transparent),
                    center = center2,
                    radius = w * 0.84f
                )
                val brush3 = Brush.radialGradient(
                    colors = listOf(tertiaryTint.copy(alpha = blobAlpha * 0.65f), Color.Transparent),
                    center = center3,
                    radius = w * 0.80f
                )
                val topBottomFade = Brush.verticalGradient(
                    0.0f to Color(0xCC000000),
                    0.28f to Color(0x28000000),
                    0.68f to Color(0x38000000),
                    1.0f to Color(0xEE000000)
                )

                onDrawBehind {
                    drawCircle(brush = brush1, radius = w * 0.88f, center = center1)
                    drawCircle(brush = brush2, radius = w * 0.84f, center = center2)
                    drawCircle(brush = brush3, radius = w * 0.80f, center = center3)
                    drawRect(brush = topBottomFade)
                }
            }
    ) {
        content()
    }
}

/**
 * One Dialer Group Card: flat Charcoal (#1A1A1A) content card with 26.dp squircle/round corners
 * and whisper-soft 1.dp rim. Used for Settings groups, Profile sections, and Contact/Call blocks.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    tintColor: Color = GlassPalette.CharcoalCard,
    tintAlpha: Float = 1f,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 17.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val shape: Shape = RoundedCornerShape(cornerRadius)
    val surfaceColor = if (tintColor == Color.White) {
        if (tintAlpha <= 0.10f) Color(0xFF141414) else GlassPalette.CharcoalCard
    } else {
        tintColor.copy(alpha = tintAlpha.coerceIn(0.6f, 1f))
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(color = surfaceColor, shape = shape)
            .border(width = 0.8.dp, brush = CharcoalCardBorderBrush, shape = shape)
            .padding(contentPadding),
        content = content
    )
}

/**
 * ColorOS 17 Call Frost Glass modifier (TintedCallBody equivalent without expensive per-control blurs):
 * Milky translucent white wash over the backdrop + brighter top lip & bottom rim glow.
 */
fun Modifier.callFrostSurface(
    shape: Shape = RoundedCornerShape(999.dp)
): Modifier = this
    .clip(shape)
    .background(brush = CallFrostWashBrush, shape = shape)
    .border(width = 1.dp, brush = CallFrostRimBrush, shape = shape)

/**
 * Frosted Smoke Glass surface (`#B31E1E1E`) for main-app floating pills, search bar, and dock.
 */
fun Modifier.smokeGlassSurface(
    shape: Shape = RoundedCornerShape(999.dp),
    modal: Boolean = false
): Modifier = this
    .clip(shape)
    .background(if (modal) GlassPalette.SmokeModal else GlassPalette.SmokeGlass, shape)
    .border(
        width = 0.9.dp,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0x40FFFFFF),
                Color(0x12FFFFFF),
                Color(0x28FFFFFF)
            )
        ),
        shape = shape
    )

/**
 * Lit ColorOS 17 Solid Action Circle/Pill (Call Green `#24B232`, Answer `#00BD13`, End `#DB382C`).
 * Raised top-to-bottom shading + subtle luminous aura without frame lag.
 */
fun Modifier.litSolidCallSurface(
    baseColor: Color,
    shape: Shape = RoundedCornerShape(999.dp),
    enabled: Boolean = true
): Modifier {
    val effectiveAlpha = if (enabled) 1f else 0.36f
    val topShade = Color(
        red = (baseColor.red * 0.90f).coerceIn(0f, 1f),
        green = (baseColor.green * 0.94f).coerceIn(0f, 1f),
        blue = (baseColor.blue * 0.90f).coerceIn(0f, 1f),
        alpha = effectiveAlpha
    )
    val bottomShade = Color(
        red = (baseColor.red + (1f - baseColor.red) * 0.14f).coerceIn(0f, 1f),
        green = (baseColor.green + (1f - baseColor.green) * 0.14f).coerceIn(0f, 1f),
        blue = (baseColor.blue + (1f - baseColor.blue) * 0.14f).coerceIn(0f, 1f),
        alpha = effectiveAlpha
    )
    return this
        .drawBehind {
            if (enabled) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            baseColor.copy(alpha = 0.34f),
                            baseColor.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = Offset(size.width / 2f, size.height * 0.58f),
                        radius = size.maxDimension * 0.85f
                    ),
                    radius = size.maxDimension * 0.85f,
                    center = Offset(size.width / 2f, size.height * 0.58f)
                )
            }
        }
        .clip(shape)
        .background(
            brush = Brush.verticalGradient(colors = listOf(topShade, bottomShade)),
            shape = shape
        )
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (enabled) 0.42f else 0.16f),
                    Color.White.copy(alpha = if (enabled) 0.12f else 0.05f),
                    Color.White.copy(alpha = if (enabled) 0.28f else 0.10f)
                )
            ),
            shape = shape
        )
}

@Composable
fun LiquidGlassPill(
    text: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(999.dp)
    val isAccentGreen = accentColor == GlassPalette.AccentEmerald ||
        accentColor == GlassPalette.AccentEmeraldDeep ||
        accentColor == GlassPalette.CallGreen ||
        accentColor == GlassPalette.PhoneGreen ||
        accentColor == GlassPalette.AnswerGreen
    val isAccentRed = accentColor == GlassPalette.AccentRed ||
        accentColor == GlassPalette.AccentCoral ||
        accentColor == GlassPalette.DeclineRed ||
        accentColor == GlassPalette.HangUpRed ||
        accentColor == GlassPalette.AlertCoral

    val fill = when {
        isAccentGreen -> GlassPalette.CallGreen.copy(alpha = 0.22f)
        isAccentRed -> GlassPalette.DeclineRed.copy(alpha = 0.22f)
        else -> GlassPalette.CharcoalPill
    }
    val stroke = when {
        isAccentGreen -> GlassPalette.PhoneGreen.copy(alpha = 0.48f)
        isAccentRed -> GlassPalette.AlertCoral.copy(alpha = 0.45f)
        else -> Color(0x28FFFFFF)
    }
    val labelColor = when {
        isAccentGreen -> Color(0xFF7CE89A)
        isAccentRed -> Color(0xFFFF968E)
        else -> GlassPalette.SectionMist
    }

    Box(
        modifier = modifier
            .wrapContentWidth()
            .clip(shape)
            .background(fill, shape)
            .border(width = 0.8.dp, color = stroke, shape = shape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = labelColor,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * One Dialer PressGlow tactile animation: springy squeeze + subtle luminous tap glow.
 */
fun Modifier.bouncyGlowClick(
    enabled: Boolean = true,
    pressScale: Float = 0.92f,
    glowColor: Color = Color.White,
    glowAlphaMax: Float = 0.28f,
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
    glowColor: Color = Color.White,
    glowAlphaMax: Float = 0.30f,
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
            scaleAnim.animateTo(pressScale, animationSpec = tween(durationMillis = 52))
            scaleAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.46f,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
        scope.launch {
            glowAnim.stop()
            glowAnim.snapTo(glowAlphaMax)
            glowAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
            )
        }
    }

    val clickMod = if (onLongClick != null) {
        Modifier.combinedClickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                triggerClickBurst()
                onClick()
            },
            onLongClick = onLongClick
        )
    } else {
        Modifier.clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                triggerClickBurst()
                onClick()
            }
        )
    }

    this
        .scale(scaleAnim.value)
        .clip(shape)
        .then(clickMod)
        .drawWithContent {
            drawContent()
            val alpha = glowAnim.value
            if (alpha > 0.01f) {
                val radius = size.maxDimension * 0.72f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = (alpha * 0.75f).coerceIn(0f, 1f)),
                            glowColor.copy(alpha = (alpha * 0.45f).coerceIn(0f, 1f)),
                            Color.Transparent
                        ),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = radius
                    ),
                    radius = radius,
                    center = Offset(size.width / 2f, size.height / 2f)
                )
            }
        }
}

@Composable
fun LiquidGlassActionPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = GlassPalette.CharcoalPillActive
) {
    val shape = RoundedCornerShape(999.dp)
    val isCallGreen = accentColor == GlassPalette.AccentEmerald ||
        accentColor == GlassPalette.AccentEmeraldDeep ||
        accentColor == GlassPalette.CallGreen ||
        accentColor == GlassPalette.PhoneGreen
    val isRed = accentColor == GlassPalette.AccentRed ||
        accentColor == GlassPalette.AccentCoral ||
        accentColor == GlassPalette.DeclineRed ||
        accentColor == GlassPalette.HangUpRed ||
        accentColor == GlassPalette.AlertCoral

    val bgColor = when {
        !enabled -> GlassPalette.CharcoalPill.copy(alpha = 0.45f)
        isCallGreen -> GlassPalette.CallGreen
        isRed -> GlassPalette.DeclineRed.copy(alpha = 0.24f)
        else -> GlassPalette.CharcoalPillActive
    }
    val borderColor = when {
        !enabled -> Color(0x18FFFFFF)
        isCallGreen -> Color(0x55FFFFFF)
        isRed -> GlassPalette.AlertCoral.copy(alpha = 0.55f)
        else -> Color(0x38FFFFFF)
    }
    val textColor = when {
        !enabled -> GlassPalette.TextAsh
        isCallGreen -> Color.White
        isRed -> Color(0xFFFFA59E)
        else -> GlassPalette.TextWhite
    }

    Box(
        modifier = modifier
            .bouncyGlowClick(
                enabled = enabled,
                pressScale = 0.92f,
                glowColor = if (isCallGreen) GlassPalette.CallGreen else Color.White,
                shape = shape,
                onClick = onClick
            )
            .background(bgColor, shape)
            .border(width = 0.9.dp, color = borderColor, shape = shape)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides textColor) {
            Text(
                text = text,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
