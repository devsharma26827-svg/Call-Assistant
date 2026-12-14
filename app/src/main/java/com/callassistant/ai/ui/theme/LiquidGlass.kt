package com.callassistant.ai.ui.theme

import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.callassistant.ai.R
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal fun rubberBandPull(delta: Float, maxPull: Float): Float {
    if (maxPull <= 0f || delta == 0f) return 0f
    val absD = abs(delta)
    val mag = (maxPull * absD) / (maxPull + absD * 1.15f)
    return if (delta < 0f) -mag else mag
}

/**
 * Exact ColorOS 17 / One Dialer ("Frosted Night Glass") palette tokens.
 */
object GlassPalette {
    val PitchBlack = Color(0xFF000000)
    val CharcoalCard = Color(0xFF1A1A1A)
    val CharcoalCardRaised = Color(0xFF333333)
    val CharcoalPill = Color(0xFF262626)
    val CharcoalPillActive = Color(0xFF404040)
    val SmokeGlass = Color(0xB31E1E1E)
    val SmokeModal = Color(0xC41E1E1E)

    val TextWhite = Color(0xE6FFFFFF)
    val SectionMist = Color(0xB8FFFFFF)
    val TextAsh = Color(0x8AFFFFFF)
    val TextGraphite = Color(0x4DFFFFFF)
    val HairlineDark = Color(0x33FFFFFF)
    val HairlineSubtle = Color(0x18FFFFFF)

    val CallGreen = Color(0xFF24B232)
    val AnswerGreen = Color(0xFF00BD13)
    val PhoneGreen = Color(0xFF00C05A)
    val DeclineRed = Color(0xFFEB3B2F)
    val HangUpRed = Color(0xFFDB382C)
    val AlertCoral = Color(0xFFFF6C61)
    val Orange = Color(0xFFF08222)
    val Yellow = Color(0xFFE5A100)

    // Legacy aliases mapped cleanly to One Dialer tokens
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

data class GlassLook(
    val opacity: Float,
    val edgeStrength: Float,
    val bottomLip: Float,
    val lipWidthDp: Float,
)

fun currentMainGlassLook(isLight: Boolean, classicOpacity: Float = 1f): GlassLook {
    if (isLight) {
        return GlassLook(opacity = 1f, edgeStrength = 2f, bottomLip = 1f, lipWidthDp = 1f)
    }
    return when (OneDialerUiPrefs.glassStyle) {
        "classic" -> GlassLook(opacity = classicOpacity, edgeStrength = 1f, bottomLip = 1f, lipWidthDp = 1f)
        "bold" -> GlassLook(opacity = 0.5f, edgeStrength = 3f, bottomLip = 3f, lipWidthDp = 2f)
        else -> GlassLook(opacity = 0.5f, edgeStrength = 2f, bottomLip = 1f, lipWidthDp = 1f)
    }
}

fun currentCallGlassLook(): GlassLook = when (OneDialerUiPrefs.glassStyle) {
    "classic" -> GlassLook(opacity = 1f, edgeStrength = 1f, bottomLip = 1f, lipWidthDp = 1f)
    "bold" -> GlassLook(opacity = 0.5f, edgeStrength = 3f, bottomLip = 3f, lipWidthDp = 2f)
    else -> GlassLook(opacity = 0.5f, edgeStrength = 2f, bottomLip = 1f, lipWidthDp = 1f)
}

/**
 * One Dialer Caller-Tinted Aurora Backdrop (`CallBackdrop`), or solid `palette.page` in main app.
 */
@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    intense: Boolean = false,
    animateOrbs: Boolean = false,
    auroraTint: Color = Color(0xFF0492D8),
    dimProgress: Float = 0f,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = MaterialTheme.onePalette
    if (!intense && !animateOrbs) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(palette.page),
            content = content,
        )
        return
    }

    val drift = if (animateOrbs) {
        val transition = rememberInfiniteTransition(label = "call_aurora_drift")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 10000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "aurora_phase",
        )
        value
    } else {
        0.35f
    }

    val clampedDim = dimProgress.coerceIn(0f, 1f)
    val hsl = remember(auroraTint) {
        val arr = FloatArray(3)
        android.graphics.Color.colorToHSV(
            android.graphics.Color.argb(
                255,
                (auroraTint.red * 255).toInt(),
                (auroraTint.green * 255).toInt(),
                (auroraTint.blue * 255).toInt(),
            ),
            arr,
        )
        arr
    }

    fun shiftedTone(shiftDeg: Float, sat: Float, value: Float, alpha: Float = 1f): Color {
        val h = ((hsl[0] + shiftDeg) % 360f + 360f) % 360f
        val argb = android.graphics.Color.HSVToColor((alpha * 255).toInt().coerceIn(0, 255), floatArrayOf(h, sat, value))
        return Color(argb)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF06080B))
            .drawWithCache {
                val w = size.width
                val h = size.height

                val baseBrush = Brush.linearGradient(
                    colors = listOf(
                        shiftedTone(0f, 0.55f, 0.24f),
                        shiftedTone(-30f, 0.48f, 0.14f),
                        Color(0xFF06080B),
                    ),
                    start = Offset.Zero,
                    end = Offset(w, h),
                )

                val c1 = Offset(w * (0.08f + 0.08f * drift), h * (0.12f + 0.04f * drift))
                val c2 = Offset(w * (0.94f - 0.10f * drift), h * (0.45f + 0.05f * drift))
                val c3 = Offset(w * (0.25f + 0.10f * (1f - drift)), h * 0.80f)
                val c4 = Offset(w * (0.85f - 0.08f * drift), h * 0.92f)

                val b1 = Brush.radialGradient(
                    colors = listOf(shiftedTone(0f, 0.65f, 0.54f, 0.72f), Color.Transparent),
                    center = c1,
                    radius = w * 0.95f,
                )
                val b2 = Brush.radialGradient(
                    colors = listOf(shiftedTone(45f, 0.65f, 0.48f, 0.58f), Color.Transparent),
                    center = c2,
                    radius = w * 0.85f,
                )
                val b3 = Brush.radialGradient(
                    colors = listOf(shiftedTone(-50f, 0.62f, 0.52f, 0.68f), Color.Transparent),
                    center = c3,
                    radius = w * 0.90f,
                )
                val b4 = Brush.radialGradient(
                    colors = listOf(shiftedTone(20f, 0.62f, 0.48f, 0.56f), Color.Transparent),
                    center = c4,
                    radius = w * 0.75f,
                )

                fun lerpColor(a: Color, b: Color, t: Float): Color = Color(
                    red = a.red + (b.red - a.red) * t,
                    green = a.green + (b.green - a.green) * t,
                    blue = a.blue + (b.blue - a.blue) * t,
                    alpha = a.alpha + (b.alpha - a.alpha) * t,
                )

                // Exact ColorOS 17 black top/bottom fades -> even dim when keypad opens
                val fadeBrush = Brush.verticalGradient(
                    0.00f to lerpColor(Color(0x99000000), Color(0x99000000), clampedDim),
                    0.22f to lerpColor(Color(0x33000000), Color(0x73000000), clampedDim),
                    0.50f to lerpColor(Color(0x24000000), Color(0x80000000), clampedDim),
                    0.78f to lerpColor(Color(0xA6000000), Color(0x8C000000), clampedDim),
                    1.00f to lerpColor(Color(0xF2000000), Color(0xB3000000), clampedDim),
                )

                onDrawBehind {
                    drawRect(brush = baseBrush)
                    drawCircle(brush = b1, radius = w * 0.95f, center = c1)
                    drawCircle(brush = b2, radius = w * 0.85f, center = c2)
                    drawCircle(brush = b3, radius = w * 0.90f, center = c3)
                    drawCircle(brush = b4, radius = w * 0.75f, center = c4)
                    drawRect(brush = fadeBrush)
                }
            },
        content = content,
    )
}

/**
 * ColorOS 17 CallGlass surface (`TintedCallBody` + `CallFrost` + tier fallback):
 * Milky wash, soft inner edge glow, bright bottom rim glow, and 3D top/bottom specular lips.
 * Degrades honestly on Reduced (SmokeGlass) and Off (solid pill fill).
 */
@Composable
fun Modifier.callFrostSurface(
    shape: Shape = OneDialerShapes.Round,
    forCallScreen: Boolean = false,
): Modifier {
    val palette = MaterialTheme.onePalette
    val isFull = OneDialerUiPrefs.isFullEffects
    val isOff = OneDialerUiPrefs.isEffectsOff
    val light = !forCallScreen && palette.isLight

    if (!isFull) {
        val fill = when {
            forCallScreen -> if (isOff) Color(0xFF6E7278) else Color(0x2BFFFFFF)
            isOff -> if (light) Color(0xFFE0E2E5) else Color(0xFF262628)
            else -> if (light) OneUIPalette.Light.floatingSurface else Color(0xB31E1E1E)
        }
        return this
            .clip(shape)
            .background(fill, shape)
    }

    val look = if (forCallScreen) currentCallGlassLook() else currentMainGlassLook(light)
    val glassAlpha = look.opacity.coerceIn(0.35f, 1f)
    val glowMult = if (forCallScreen) 1f else 0.6f

    val washColors = if (light) {
        listOf(
            Color(0xD6FFFFFF),
            Color(0xB8FFFFFF),
            Color(0xC8FFFFFF),
        )
    } else {
        listOf(
            Color(0x33FFFFFF).copy(alpha = 0.20f * glassAlpha),
            Color(0x2BFFFFFF).copy(alpha = 0.17f * glassAlpha),
            Color(0x3DFFFFFF).copy(alpha = 0.24f * glassAlpha),
        )
    }

    val rimBrush = if (light) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xF2FFFFFF),
                Color(0x26FFFFFF),
                Color(0x1F000000),
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = (0.28f * look.edgeStrength * glassAlpha).coerceIn(0f, 0.65f)),
                Color.White.copy(alpha = (0.14f * glowMult * glassAlpha).coerceIn(0f, 0.30f)),
                Color.White.copy(alpha = (0.36f * look.edgeStrength * glowMult * glassAlpha).coerceIn(0f, 0.72f)),
            )
        )
    }

    val baseShadowMod = if (light) {
        this.shadow(elevation = 6.dp, shape = shape, ambientColor = Color(0x18000000), spotColor = Color(0x14000000))
    } else {
        this
    }

    return baseShadowMod
        .clip(shape)
        .background(
            color = if (light) Color(0xCCFFFFFF) else Color(0x8C18181A),
            shape = shape,
        )
        .background(
            brush = Brush.verticalGradient(colors = washColors),
            shape = shape,
        )
        .drawWithCache {
            val topLipBrush = Brush.horizontalGradient(
                0.08f to Color.Transparent,
                0.32f to Color.White.copy(alpha = (0.24f * look.edgeStrength * glassAlpha).coerceIn(0f, 0.62f)),
                0.68f to Color.White.copy(alpha = (0.24f * look.edgeStrength * glassAlpha).coerceIn(0f, 0.62f)),
                0.92f to Color.Transparent,
            )
            val bottomLipBrush = Brush.horizontalGradient(
                0.10f to Color.Transparent,
                0.32f to (if (light) Color(0x14000000) else Color.White.copy(alpha = (0.15f * look.bottomLip * glassAlpha).coerceIn(0f, 0.40f))),
                0.68f to (if (light) Color(0x14000000) else Color.White.copy(alpha = (0.15f * look.bottomLip * glassAlpha).coerceIn(0f, 0.40f))),
                0.90f to Color.Transparent,
            )
            onDrawWithContent {
                drawContent()
                val lipStroke = look.lipWidthDp.dp.toPx()
                drawLine(
                    brush = topLipBrush,
                    start = Offset(0f, lipStroke * 0.75f),
                    end = Offset(size.width, lipStroke * 0.75f),
                    strokeWidth = lipStroke,
                )
                drawLine(
                    brush = bottomLipBrush,
                    start = Offset(0f, size.height - lipStroke * 0.75f),
                    end = Offset(size.width, size.height - lipStroke * 0.75f),
                    strokeWidth = lipStroke,
                )
            }
        }
        .border(width = 0.9.dp, brush = rimBrush, shape = shape)
}

/**
 * Smoked glass surface for floating navigation bar, search pills, and modals.
 */
@Composable
fun Modifier.smokeGlassSurface(
    shape: Shape = OneDialerShapes.Round,
    modal: Boolean = false,
): Modifier {
    val palette = MaterialTheme.onePalette
    val isFull = OneDialerUiPrefs.isFullEffects
    val bg = when {
        modal -> palette.modalSurface
        isFull && !palette.isLight -> Color(0xCC1E1E20)
        else -> palette.floatingSurface
    }
    val borderBrush = if (palette.isLight) {
        Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0x22000000)))
    } else {
        Brush.verticalGradient(listOf(Color(0x42FFFFFF), Color(0x14FFFFFF), Color(0x2CFFFFFF)))
    }
    return this
        .then(
            if (palette.isLight && isFull) {
                Modifier.shadow(if (modal) 16.dp else 8.dp, shape = shape, ambientColor = Color(0x22000000), spotColor = Color(0x1C000000))
            } else {
                Modifier
            }
        )
        .clip(shape)
        .background(bg, shape)
        .border(width = 0.9.dp, brush = borderBrush, shape = shape)
}

/**
 * One Dialer Group Card (`OneUIGroupCard`): flat #1A1A1A (dark) or #FFFFFF (light)
 * 26dp squircle card, zero heavy shadows, crisp inset dividers.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    tintColor: Color? = null,
    tintAlpha: Float = 1f,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 17.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = MaterialTheme.onePalette
    val shape = SquircleCornerShape(cornerRadius)
    val resolvedBg = when {
        tintColor != null && tintColor != Color.White -> tintColor.copy(alpha = tintAlpha.coerceIn(0f, 1f))
        else -> palette.card
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(color = resolvedBg, shape = shape)
            .padding(contentPadding),
        content = content,
    )
}

data class OneUIGroupItemData(
    val title: String,
    val subtitle: String? = null,
    val subtitleColor: Color? = null,
    val value: String? = null,
    val leading: (@Composable () -> Unit)? = null,
    val trailing: (@Composable () -> Unit)? = null,
    val enabled: Boolean = true,
    val onClick: (() -> Unit)? = null,
)

@Composable
fun OneUIGroupCard(
    items: List<OneUIGroupItemData>,
    modifier: Modifier = Modifier,
    headerTitle: String? = null,
) {
    val palette = MaterialTheme.onePalette
    Column(modifier = modifier.fillMaxWidth()) {
        if (headerTitle != null) {
            Text(
                text = headerTitle,
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal,
                color = palette.textSecondary,
                modifier = Modifier.padding(start = 18.dp, bottom = 8.dp, top = 4.dp),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(OneDialerShapes.Card)
                .background(palette.card, OneDialerShapes.Card)
        ) {
            items.forEachIndexed { idx, item ->
                val isLast = idx == items.lastIndex
                val rowAlpha = if (item.enabled) 1f else 0.4f
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (item.enabled && item.onClick != null) {
                                Modifier.clickable { item.onClick.invoke() }
                            } else {
                                Modifier
                            }
                        )
                        .alpha(rowAlpha)
                        .padding(horizontal = 18.dp, vertical = 17.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (item.leading != null) {
                        item.leading.invoke()
                        Spacer(modifier = Modifier.width(16.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Normal,
                            lineHeight = 21.sp,
                            letterSpacing = (-0.2).sp,
                            color = palette.textPrimary,
                        )
                        if (item.subtitle != null) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = item.subtitle,
                                fontSize = 13.5.sp,
                                lineHeight = 17.sp,
                                color = item.subtitleColor ?: palette.textSecondary,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    if (item.value != null) {
                        Text(
                            text = item.value,
                            fontSize = 15.sp,
                            color = palette.textSecondary,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    if (item.trailing != null) {
                        item.trailing.invoke()
                    } else if (item.onClick != null || !item.enabled) {
                        ChevronRightGlyph(color = palette.textSecondary)
                    }
                }
                if (!isLast) {
                    HorizontalDivider(
                        modifier = Modifier.padding(
                            start = if (item.leading != null) 70.dp else 18.dp,
                            end = 18.dp,
                        ),
                        thickness = 0.8.dp,
                        color = palette.divider,
                    )
                }
            }
        }
    }
}

/**
 * Lit ColorOS 17 Call Button (`LitButton` / `solidBody`):
 * Call Green `#24B232`, white top rim, brighter green bottom rim, soft colored shadow.
 */
@Composable
fun Modifier.litSolidCallSurface(
    baseColor: Color,
    shape: Shape = OneDialerShapes.Round,
    enabled: Boolean = true,
    flat: Boolean = !OneDialerUiPrefs.isFullEffects,
): Modifier {
    val palette = MaterialTheme.onePalette
    val effectiveAlpha = if (enabled) 1f else 0.36f
    if (flat) {
        return this
            .clip(shape)
            .background(baseColor.copy(alpha = effectiveAlpha), shape)
    }

    val light = palette.isLight
    val topShade = if (light) {
        Color(
            red = (baseColor.red + (1f - baseColor.red) * 0.10f).coerceIn(0f, 1f),
            green = (baseColor.green + (1f - baseColor.green) * 0.10f).coerceIn(0f, 1f),
            blue = (baseColor.blue + (1f - baseColor.blue) * 0.10f).coerceIn(0f, 1f),
            alpha = effectiveAlpha,
        )
    } else {
        Color(
            red = (baseColor.red * 0.90f).coerceIn(0f, 1f),
            green = (baseColor.green * 0.92f).coerceIn(0f, 1f),
            blue = (baseColor.blue * 0.90f).coerceIn(0f, 1f),
            alpha = effectiveAlpha,
        )
    }
    val bottomShade = if (light) {
        baseColor.copy(alpha = effectiveAlpha)
    } else {
        Color(
            red = (baseColor.red + (1f - baseColor.red) * 0.14f).coerceIn(0f, 1f),
            green = (baseColor.green + (1f - baseColor.green) * 0.14f).coerceIn(0f, 1f),
            blue = (baseColor.blue + (1f - baseColor.blue) * 0.14f).coerceIn(0f, 1f),
            alpha = effectiveAlpha,
        )
    }
    val rimBrush = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = if (enabled) 0.38f else 0.14f),
        0.3f to Color.Transparent,
        0.6f to Color.Transparent,
        1.0f to Color(
            red = (baseColor.red + (1f - baseColor.red) * 0.22f).coerceIn(0f, 1f),
            green = (baseColor.green + (1f - baseColor.green) * 0.22f).coerceIn(0f, 1f),
            blue = (baseColor.blue + (1f - baseColor.blue) * 0.22f).coerceIn(0f, 1f),
            alpha = if (enabled) 0.92f else 0.22f,
        ),
    )

    return this
        .drawBehind {
            if (enabled) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            baseColor.copy(alpha = if (light) 0.26f else 0.34f),
                            baseColor.copy(alpha = 0.08f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width / 2f, size.height * 0.58f),
                        radius = size.maxDimension * 0.85f,
                    ),
                    radius = size.maxDimension * 0.85f,
                    center = Offset(size.width / 2f, size.height * 0.58f),
                )
            }
        }
        .clip(shape)
        .background(
            brush = Brush.verticalGradient(colors = listOf(topShade, baseColor.copy(alpha = effectiveAlpha), bottomShade)),
            shape = shape,
        )
        .border(width = 1.3.dp, brush = rimBrush, shape = shape)
}

/**
 * ColorOS 17 Raised Solid Cushion Body (`_RaisedBody` for End pill, Answer, Decline):
 * Deeper top half, 6-layer soft cushion bottom glow hugging the curve, and top highlight.
 */
@Composable
fun Modifier.raisedCallBody(
    baseColor: Color,
    shape: Shape = OneDialerShapes.Round,
    flat: Boolean = !OneDialerUiPrefs.isFullEffects,
): Modifier {
    if (flat) {
        return this
            .clip(shape)
            .background(baseColor, shape)
    }
    val topDark = Color(
        red = baseColor.red * 0.96f,
        green = baseColor.green * 0.96f,
        blue = baseColor.blue * 0.96f,
        alpha = 1f,
    )
    val cushionTint = Color(
        red = (baseColor.red + (1f - baseColor.red) * 0.34f).coerceIn(0f, 1f),
        green = (baseColor.green + (1f - baseColor.green) * 0.34f).coerceIn(0f, 1f),
        blue = (baseColor.blue + (1f - baseColor.blue) * 0.34f).coerceIn(0f, 1f),
        alpha = 0.14f,
    )
    return this
        .drawBehind {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(baseColor.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(size.width / 2f, size.height * 0.6f),
                    radius = size.maxDimension * 0.78f,
                ),
                radius = size.maxDimension * 0.78f,
                center = Offset(size.width / 2f, size.height * 0.6f),
            )
        }
        .clip(shape)
        .background(
            brush = Brush.verticalGradient(
                0.25f to topDark,
                0.60f to baseColor,
                1.00f to baseColor,
            ),
            shape = shape,
        )
        .drawWithCache {
            val bottomGlowBrush = Brush.verticalGradient(
                0.0f to Color.Transparent,
                0.5f to Color.Transparent,
                1.0f to cushionTint,
            )
            val topHighlight = Brush.verticalGradient(
                0.0f to Color(0x4DFFFFFF),
                0.35f to Color.Transparent,
            )
            onDrawWithContent {
                drawContent()
                for (i in 1..6) {
                    val strokeW = size.height * 0.055f * i
                    drawRoundRect(
                        brush = bottomGlowBrush,
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                        style = Stroke(width = strokeW),
                    )
                }
                drawRoundRect(
                    brush = topHighlight,
                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
}

/**
 * One Dialer PressGlow tactile animation (`GlassButton.custom` feel):
 * Real touch-down squeeze, subtle pull toward finger, ambient glass lift, and spring rebound.
 */
fun Modifier.bouncyGlowClick(
    enabled: Boolean = true,
    pressScale: Float = 0.92f,
    maxPull: Dp = 9.dp,
    glowColor: Color = Color.White,
    glowAlphaMax: Float = 0.28f,
    shape: Shape = OneDialerShapes.Round,
    onClick: () -> Unit,
): Modifier = bouncyGlowCombinedClick(
    enabled = enabled,
    pressScale = pressScale,
    maxPull = maxPull,
    glowColor = glowColor,
    glowAlphaMax = glowAlphaMax,
    shape = shape,
    onClick = onClick,
    onLongClick = null,
)

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.bouncyGlowCombinedClick(
    enabled: Boolean = true,
    pressScale: Float = 0.91f,
    maxPull: Dp = 9.dp,
    glowColor: Color = Color.White,
    glowAlphaMax: Float = 0.28f,
    shape: Shape = OneDialerShapes.Round,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val maxPullPx = with(density) { maxPull.toPx() }
    val scaleAnim = remember { Animatable(1f) }
    val pullX = remember { Animatable(0f) }
    val pullY = remember { Animatable(0f) }
    val glowAnim = remember { Animatable(0f) }
    var fingerPos by remember { mutableStateOf(Offset.Unspecified) }

    val pointerGlowMod = if (enabled) {
        Modifier.pointerInput(enabled, maxPullPx) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val startPos = down.position
                fingerPos = down.position
                scope.launch {
                    scaleAnim.animateTo(
                        targetValue = pressScale,
                        animationSpec = spring(dampingRatio = 0.68f, stiffness = 480f),
                    )
                }
                scope.launch {
                    glowAnim.animateTo(
                        targetValue = glowAlphaMax,
                        animationSpec = tween(durationMillis = 70),
                    )
                }
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null || !change.pressed) {
                        break
                    }
                    fingerPos = change.position
                    val dx = change.position.x - startPos.x
                    val dy = change.position.y - startPos.y
                    val pullAmount = hypot(dx, dy)
                    val targetX = rubberBandPull(dx, maxPullPx)
                    val targetY = rubberBandPull(dy, maxPullPx)
                    scope.launch {
                        pullX.snapTo(targetX)
                        pullY.snapTo(targetY)
                        if (maxPullPx > 0f) {
                            val stretch = ((pullAmount / (maxPullPx * 3.5f)).coerceIn(0f, 1f)) * 0.06f
                            scaleAnim.snapTo((pressScale + stretch).coerceAtMost(1.03f))
                        }
                    }
                }
                scope.launch {
                    pullX.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.42f, stiffness = 360f),
                    )
                }
                scope.launch {
                    pullY.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.42f, stiffness = 360f),
                    )
                }
                scope.launch {
                    scaleAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.46f, stiffness = 340f),
                    )
                }
                scope.launch {
                    glowAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                    )
                }
            }
        }
    } else {
        Modifier
    }

    val clickMod = if (onLongClick != null) {
        Modifier.combinedClickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    } else {
        Modifier.clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        )
    }

    val full = OneDialerUiPrefs.isFullEffects
    this
        .then(pointerGlowMod)
        .then(clickMod)
        .graphicsLayer {
            translationX = pullX.value
            translationY = pullY.value
            val s = scaleAnim.value
            scaleX = s
            scaleY = s
        }
        .clip(shape)
        .drawWithContent {
            drawContent()
            val alpha = if (full) glowAnim.value else 0f
            if (alpha > 0.01f) {
                val center = if (fingerPos == Offset.Unspecified) {
                    Offset(size.width / 2f, size.height / 2f)
                } else {
                    fingerPos
                }
                val radius = size.maxDimension * 0.95f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = (alpha * 0.65f).coerceIn(0f, 1f)),
                            glowColor.copy(alpha = (alpha * 0.35f).coerceIn(0f, 1f)),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )
            }
        }
}

/**
 * ColorOS 17 Top Status Bar Progressive Scrim (`OneUIStatusBarScrim`).
 * Covers the status bar and header button row and fades gracefully into the page background.
 */
@Composable
fun OneUIStatusBarScrim(
    modifier: Modifier = Modifier,
    extraHeight: Dp = 80.dp,
) {
    val palette = MaterialTheme.onePalette
    val page = palette.page
    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(extraHeight)
            .background(
                Brush.verticalGradient(
                    0.00f to page.copy(alpha = 0.88f),
                    0.42f to page.copy(alpha = 0.62f),
                    0.76f to page.copy(alpha = 0.20f),
                    1.00f to Color.Transparent,
                )
            )
    )
}

/**
 * ColorOS 17 Bottom Vignette (`OneUIBottomVignette`) behind floating bottom pills / nav bar.
 */
@Composable
fun OneUIBottomVignette(
    modifier: Modifier = Modifier,
    height: Dp = 112.dp,
) {
    val page = MaterialTheme.onePalette.page
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(
                Brush.verticalGradient(
                    0.00f to Color.Transparent,
                    0.50f to page.copy(alpha = 0.72f),
                    1.00f to page.copy(alpha = 0.96f),
                )
            )
    )
}

/**
 * ColorOS 17 Round Header Glass Icon Button (`RoundIconButton`, 48.dp circle).
 */
@Composable
fun RoundIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "",
    icon: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .bouncyGlowClick(
                pressScale = 0.89f,
                glowColor = Color.White,
                shape = CircleShape,
                onClick = onClick,
            )
            .callFrostSurface(shape = CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.onePalette.textPrimary) {
            icon()
        }
    }
}

/**
 * ColorOS 17 Subpage (`OneUISubpage`):
 * Pinned `OneUIStatusBarScrim`, round glass Back button + 22.sp title, optional trailing round glass button,
 * and optional floating bottom pill.
 */
@Composable
fun OneUISubpage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    trailingAction: (@Composable RowScope.() -> Unit)? = null,
    bottomPill: (@Composable BoxScope.() -> Unit)? = null,
    scrollable: Boolean = false,
    contentPadding: PaddingValues? = null,
    content: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    val palette = MaterialTheme.onePalette
    val topBarClearance = 76.dp
    val bottomClearance = if (bottomPill != null) 104.dp else 28.dp
    val effectivePadding = contentPadding ?: PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = topBarClearance,
        bottom = bottomClearance,
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.page)
    ) {
        if (scrollable) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState()),
            ) {
                content(effectivePadding)
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                content(effectivePadding)
            }
        }

        // Top Progressive Header Scrim
        OneUIStatusBarScrim(
            modifier = Modifier.align(Alignment.TopCenter),
            extraHeight = 82.dp,
        )

        // Pinned Header Row (Back Round Button + 22sp Title + Optional Trailing Action)
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(
                onClick = onBack,
                contentDescription = "Back",
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_back),
                    contentDescription = "Back",
                    modifier = Modifier.size(22.dp),
                    colorFilter = ColorFilter.tint(palette.textPrimary),
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = title,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.3).sp,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (trailingAction != null) {
                Spacer(modifier = Modifier.width(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    content = trailingAction,
                )
            }
        }

        if (bottomPill != null) {
            OneUIBottomVignette(
                modifier = Modifier.align(Alignment.BottomCenter),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp),
                contentAlignment = Alignment.Center,
                content = bottomPill,
            )
        }
    }
}

/**
 * ColorOS 17 Segmented FilterTabs (`All | Missed`) with dual-spring stretchy-squashy thumb!
 */
@Composable
fun OneDialerFilterTabs(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MaterialTheme.onePalette
    val density = LocalDensity.current

    // Fitted to ColorOS 17: leading edge springs fast (stiffness 296, ratio 0.86), trailing follows (166, 0.92)
    val leftEdge by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(
            dampingRatio = if (selectedIndex > 0) 0.92f else 0.86f,
            stiffness = if (selectedIndex > 0) 166f else 296f,
        ),
        label = "filter_thumb_left",
    )
    val rightEdge by animateFloatAsState(
        targetValue = (selectedIndex + 1).toFloat(),
        animationSpec = spring(
            dampingRatio = if (selectedIndex > 0) 0.86f else 0.92f,
            stiffness = if (selectedIndex > 0) 296f else 166f,
        ),
        label = "filter_thumb_right",
    )

    val stretch = (rightEdge - leftEdge - 1f).coerceIn(0f, 0.35f)
    val squash = (stretch * 0.36f).coerceIn(0f, 0.13f)
    val tabWidth = 76.dp
    val totalWidth = tabWidth * labels.size
    val thumbColor = if (palette.isLight) Color(0x14000000) else Color(0x3DFFFFFF)
    val pullScope = rememberCoroutineScope()
    val pillPullX = remember { Animatable(0f) }
    val pillPullY = remember { Animatable(0f) }
    val maxPillPullPx = with(density) { 8.dp.toPx() }

    Box(
        modifier = modifier
            .pointerInput(maxPillPullPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startPos = down.position
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) break
                        val rx = rubberBandPull(change.position.x - startPos.x, maxPillPullPx)
                        val ry = rubberBandPull(change.position.y - startPos.y, maxPillPullPx * 0.6f)
                        pullScope.launch {
                            pillPullX.snapTo(rx)
                            pillPullY.snapTo(ry)
                        }
                    }
                    pullScope.launch {
                        pillPullX.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 360f))
                    }
                    pullScope.launch {
                        pillPullY.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 360f))
                    }
                }
            }
            .graphicsLayer {
                translationX = pillPullX.value
                translationY = pillPullY.value
            }
            .height(48.dp)
            .callFrostSurface(shape = OneDialerShapes.Round)
            .padding(4.dp)
            .width(totalWidth)
    ) {
        // Animated stretching thumb
        Canvas(modifier = Modifier.fillMaxSize()) {
            val tw = size.width / labels.size.toFloat()
            val insetY = size.height * squash / 2f
            val l = (leftEdge * tw).coerceAtLeast(0f)
            val r = (rightEdge * tw).coerceAtMost(size.width)
            val h = (size.height - insetY * 2f).coerceAtLeast(4f)
            val rad = min(h / 2f, (r - l) / 2f)
            drawRoundRect(
                color = thumbColor,
                topLeft = Offset(l, insetY),
                size = Size((r - l).coerceAtLeast(h), h),
                cornerRadius = CornerRadius(rad, rad),
            )
        }

        Row(modifier = Modifier.fillMaxSize()) {
            labels.forEachIndexed { idx, label ->
                val isSelected = idx == selectedIndex
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) palette.textPrimary else palette.textSecondary,
                    animationSpec = tween(200),
                    label = "filter_tab_text_$idx",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(OneDialerShapes.Round)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelect(idx) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = textColor,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * ColorOS 17 `OneUISwitch` (40x23dp pill track, 17dp white circular thumb, 200ms slide + haptic).
 */
@Composable
fun OneUISwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MaterialTheme.onePalette
    val haptic = LocalHapticFeedback.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) palette.accent else palette.controls,
        animationSpec = tween(200, easing = FastOutSlowInEasing),
        label = "switch_track",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 17.dp else 0.dp,
        animationSpec = tween(200, easing = FastOutSlowInEasing),
        label = "switch_thumb",
    )

    Box(
        modifier = modifier
            .width(40.dp)
            .height(23.dp)
            .clip(RoundedCornerShape(11.5.dp))
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(17.dp)
                .shadow(2.dp, CircleShape, ambientColor = Color(0x33000000))
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

/**
 * ColorOS 17 `LetterAvatar` & `CallerAvatar`:
 * 6-color palette + single uppercase letter, or grey silhouette for unsaved/private numbers.
 */
object OneDialerAvatarPalette {
    val colors = listOf(
        Color(0xFFD6634B), // red-orange
        Color(0xFFA361CA), // purple
        Color(0xFF0492D8), // blue
        Color(0xFF7C72D1), // indigo
        Color(0xFFE09404), // amber
        Color(0xFF01A7C5), // teal
    )

    fun colorFor(name: String): Color {
        val h = abs(name.trim().lowercase().hashCode())
        return colors[h % colors.size]
    }

    fun initialLetter(name: String): String {
        for (ch in name) {
            if (ch.isLetter()) return ch.uppercaseChar().toString()
        }
        return ""
    }
}

@Composable
fun OneDialerAvatar(
    name: String,
    photoBitmap: Bitmap? = null,
    isPrivate: Boolean = false,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val showPhotos = OneDialerUiPrefs.showContactPhotos
    if (showPhotos && photoBitmap != null) {
        Image(
            bitmap = photoBitmap.asImageBitmap(),
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(CircleShape),
        )
        return
    }

    val letter = if (isPrivate) "" else OneDialerAvatarPalette.initialLetter(name)
    if (letter.isEmpty()) {
        // ColorOS 17 grey silhouette
        Canvas(modifier = modifier.size(size)) {
            val d = this.size.minDimension
            val center = Offset(d / 2f, d / 2f)
            drawCircle(color = Color(0xFF909090), radius = d / 2f, center = center)
            val light = Color(0xFFF4F4F4)
            drawCircle(color = light, radius = d * 0.15f, center = Offset(d / 2f, d * 0.41f))
            // Shoulders clipped inside a slightly inset circle
            val clipPath = Path().apply {
                addOval(Rect(center = center, radius = d * 0.4475f))
            }
            drawContext.canvas.save()
            drawContext.canvas.clipPath(clipPath)
            drawCircle(color = light, radius = d * 0.392f, center = Offset(d / 2f, d * 1.042f))
            drawContext.canvas.restore()
        }
        return
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(OneDialerAvatarPalette.colorFor(name)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = letter,
            fontSize = (size.value * 0.48f).sp,
            fontWeight = FontWeight.Medium,
            color = Color.White,
        )
    }
}

/**
 * ColorOS 17 `SelectMark`: 22.dp rounded-square (`6.dp` squircle) checkbox.
 * Slot springs open when entering selection mode; ticking scales green fill + white check.
 */
@Composable
fun OneDialerSelectMark(
    selecting: Boolean,
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = MaterialTheme.onePalette
    val slotProgress by animateFloatAsState(
        targetValue = if (selecting) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = 300f),
        label = "select_mark_slot",
    )
    val checkProgress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "select_mark_check",
    )

    if (slotProgress <= 0.01f) return

    Box(
        modifier = modifier
            .width((34f * slotProgress.coerceIn(0f, 1f)).dp)
            .height(22.dp),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .scale(slotProgress.coerceIn(0f, 1.15f))
                .border(1.5.dp, palette.textTertiary, OneDialerShapes.SelectBox),
            contentAlignment = Alignment.Center,
        ) {
            if (checkProgress > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(0.4f + 0.6f * checkProgress)
                        .clip(OneDialerShapes.SelectBox)
                        .background(palette.accent.copy(alpha = checkProgress)),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.size(13.dp)) {
                        val p = Path().apply {
                            moveTo(size.width * 0.16f, size.height * 0.52f)
                            lineTo(size.width * 0.42f, size.height * 0.78f)
                            lineTo(size.width * 0.86f, size.height * 0.24f)
                        }
                        drawPath(
                            path = p,
                            color = Color.White.copy(alpha = checkProgress),
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                }
            }
        }
    }
}

/**
 * ColorOS 17 10-dot DialPad glyph (`DialPadGlyph`: 3x3 + 1 bottom center).
 */
@Composable
fun DialPadDotsGlyph(
    color: Color,
    size: Dp = 24.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val gap = this.size.height / 4.6f
        val dot = gap * 0.30f
        val left = this.size.width / 2f - gap
        val top = this.size.height / 2f - gap * 1.5f
        for (row in 0..3) {
            for (col in 0..2) {
                if (row == 3 && col != 1) continue
                drawCircle(
                    color = color,
                    radius = dot,
                    center = Offset(left + col * gap, top + row * gap),
                )
            }
        }
    }
}

/**
 * ColorOS 17 Call Type Arrow (`arrow_in`, `arrow_out`, `arrow_blocked`).
 */
@Composable
fun CallTypeArrowGlyph(
    kind: Int, // 0 = incoming, 1 = outgoing, 2 = missed, 3 = blocked/rejected
    color: Color,
    size: Dp = 15.dp,
) {
    Canvas(modifier = Modifier.size(size)) {
        val s = this.size.minDimension
        val sw = 1.6.dp.toPx()
        when (kind) {
            1 -> {
                // Outgoing arrow (bottom-left to top-right)
                drawLine(color, Offset(s * 0.24f, s * 0.76f), Offset(s * 0.76f, s * 0.24f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(color, Offset(s * 0.40f, s * 0.24f), Offset(s * 0.76f, s * 0.24f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(color, Offset(s * 0.76f, s * 0.24f), Offset(s * 0.76f, s * 0.60f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            3 -> {
                // Blocked / Rejected barred circle
                drawCircle(color, radius = s * 0.36f, style = Stroke(width = sw))
                drawLine(color, Offset(s * 0.28f, s * 0.72f), Offset(s * 0.72f, s * 0.28f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            else -> {
                // Incoming / Missed arrow (top-right to bottom-left)
                drawLine(color, Offset(s * 0.76f, s * 0.24f), Offset(s * 0.24f, s * 0.76f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(color, Offset(s * 0.24f, s * 0.40f), Offset(s * 0.24f, s * 0.76f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(color, Offset(s * 0.24f, s * 0.76f), Offset(s * 0.60f, s * 0.76f), strokeWidth = sw, cap = StrokeCap.Round)
            }
        }
    }
}

@Composable
fun ChevronRightGlyph(
    color: Color,
    size: Dp = 18.dp,
) {
    Canvas(modifier = Modifier.size(size)) {
        val p = Path().apply {
            moveTo(this@Canvas.size.width * 0.36f, this@Canvas.size.height * 0.24f)
            lineTo(this@Canvas.size.width * 0.66f, this@Canvas.size.height * 0.50f)
            lineTo(this@Canvas.size.width * 0.36f, this@Canvas.size.height * 0.76f)
        }
        drawPath(
            path = p,
            color = color,
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * Legacy helper pills retained with ColorOS 17 colors & squircles so any AI module badges stay unified.
 */
@Composable
fun LiquidGlassPill(
    text: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val palette = MaterialTheme.onePalette
    val shape = OneDialerShapes.Round
    val isGreen = accentColor == GlassPalette.AccentEmerald ||
        accentColor == GlassPalette.AccentEmeraldDeep ||
        accentColor == GlassPalette.CallGreen ||
        accentColor == GlassPalette.PhoneGreen ||
        accentColor == GlassPalette.AnswerGreen
    val isRed = accentColor == GlassPalette.AccentRed ||
        accentColor == GlassPalette.AccentCoral ||
        accentColor == GlassPalette.DeclineRed ||
        accentColor == GlassPalette.HangUpRed ||
        accentColor == GlassPalette.AlertCoral

    val fill = when {
        isGreen -> palette.green.copy(alpha = 0.18f)
        isRed -> palette.error.copy(alpha = 0.18f)
        else -> palette.pill
    }
    val stroke = when {
        isGreen -> palette.green.copy(alpha = 0.45f)
        isRed -> palette.error.copy(alpha = 0.42f)
        else -> palette.divider
    }
    val labelColor = when {
        isGreen -> if (palette.isLight) Color(0xFF008A0E) else Color(0xFF7CE89A)
        isRed -> if (palette.isLight) Color(0xFFB72219) else Color(0xFFFF968E)
        else -> palette.textSecondary
    }

    Box(
        modifier = modifier
            .wrapContentWidth()
            .clip(shape)
            .background(fill, shape)
            .border(width = 0.8.dp, color = stroke, shape = shape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = labelColor,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun LiquidGlassActionPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = GlassPalette.CharcoalPillActive,
) {
    val palette = MaterialTheme.onePalette
    val shape = OneDialerShapes.Round
    val isCallGreen = accentColor == GlassPalette.AccentEmerald ||
        accentColor == GlassPalette.AccentEmeraldDeep ||
        accentColor == GlassPalette.CallGreen ||
        accentColor == GlassPalette.PhoneGreen ||
        accentColor == Color(0xFF22C55E)
    val isRed = accentColor == GlassPalette.AccentRed ||
        accentColor == GlassPalette.AccentCoral ||
        accentColor == GlassPalette.DeclineRed ||
        accentColor == GlassPalette.HangUpRed ||
        accentColor == GlassPalette.AlertCoral

    val textColor = when {
        !enabled -> palette.textTertiary
        isCallGreen -> Color.White
        isRed -> if (palette.isLight) Color(0xFFB72219) else Color(0xFFFF968E)
        else -> palette.textPrimary
    }

    val surfaceMod = when {
        isCallGreen -> Modifier.litSolidCallSurface(palette.green, shape, enabled = enabled)
        isRed -> Modifier
            .clip(shape)
            .background(palette.error.copy(alpha = if (enabled) 0.22f else 0.10f), shape)
            .border(0.9.dp, palette.error.copy(alpha = 0.48f), shape)
        else -> Modifier.callFrostSurface(shape)
    }

    Box(
        modifier = modifier
            .bouncyGlowClick(
                enabled = enabled,
                pressScale = 0.92f,
                glowColor = if (isCallGreen) palette.green else Color.White,
                shape = shape,
                onClick = onClick,
            )
            .then(surfaceMod)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * ColorOS 17 `CosConfirmDialog`: bottom-anchored frosted card (`46dp` squircle or `26dp`)
 * with spring pop and stadium `CallGlass` / destructive / green pills.
 */
@Composable
fun OneDialerConfirmDialog(
    title: String,
    message: String? = null,
    confirmLabel: String,
    cancelLabel: String = "Cancel",
    destructive: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val palette = MaterialTheme.onePalette
    val shape = SquircleCornerShape(34.dp)
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .smokeGlassSurface(shape = shape, modal = true)
                    .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                    color = palette.textPrimary,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                if (!message.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = message,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        color = palette.textSecondary,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .bouncyGlowClick(shape = OneDialerShapes.Round, onClick = onDismiss)
                            .callFrostSurface(OneDialerShapes.Round),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = cancelLabel,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .bouncyGlowClick(
                                glowColor = if (destructive) palette.error else palette.green,
                                shape = OneDialerShapes.Round,
                                onClick = onConfirm,
                            )
                            .then(
                                if (destructive) {
                                    Modifier.litSolidCallSurface(GlassPalette.DeclineRed, OneDialerShapes.Round)
                                } else {
                                    Modifier.litSolidCallSurface(palette.green, OneDialerShapes.Round)
                                }
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = confirmLabel,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}
