package com.callassistant.ai.ui.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.callassistant.ai.R
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

data class FloatingMenuItemData(
    val label: String,
    val selected: Boolean = false,
    val enabled: Boolean = true,
    val destructive: Boolean = false,
    val leading: (@Composable () -> Unit)? = null,
    val onClick: () -> Unit,
)

class FloatingMenuAnchor {
    var boundsInWindow: Rect? by mutableStateOf(null)
}

fun Modifier.floatingMenuAnchor(anchor: FloatingMenuAnchor): Modifier = onGloballyPositioned { coords ->
    anchor.boundsInWindow = coords.boundsInWindow()
}

/**
 * ColorOS 17 `OneUIFloatingMenu`:
 * Springs out of a sliver beside its anchor button (below or above, never covering the button),
 * with slight spring overshoot swell (`stiffness = 410f, dampingRatio = 0.77f`),
 * 26dp squircle frosted smoke glass card, and 48dp rows.
 */
@Composable
fun OneUIFloatingMenuPopup(
    expanded: Boolean,
    anchor: FloatingMenuAnchor,
    items: List<FloatingMenuItemData>,
    widthDp: Float = 236f,
    onDismiss: () -> Unit,
) {
    if (!expanded) return

    val palette = MaterialTheme.onePalette
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val animProgress = remember { Animatable(0f) }

    LaunchedEffect(expanded) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        animProgress.snapTo(0.06f)
        animProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.77f, stiffness = 410f),
        )
    }

    Popup(
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true, dismissOnBackPress = true, dismissOnClickOutside = true),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
        ) {
            val screenW = with(density) { maxWidth.toPx() }
            val screenH = with(density) { maxHeight.toPx() }
            val edgePx = with(density) { 16.dp.toPx() }
            val gapPx = with(density) { 10.dp.toPx() }
            val menuW = min(with(density) { widthDp.dp.toPx() }, screenW - edgePx * 2f)
            val menuH = with(density) { (items.size * 48 + 12).dp.toPx() }

            val anchorRect = anchor.boundsInWindow ?: Rect(
                left = screenW - edgePx - with(density) { 48.dp.toPx() },
                top = with(density) { 54.dp.toPx() },
                right = screenW - edgePx,
                bottom = with(density) { 102.dp.toPx() },
            )

            val upwards = anchorRect.center.y > screenH * 0.52f
            val rawLeft = if (anchorRect.center.x < screenW / 2f) {
                anchorRect.left
            } else {
                anchorRect.right - menuW
            }
            val rawTop = if (upwards) {
                anchorRect.top - gapPx - menuH
            } else {
                anchorRect.bottom + gapPx
            }

            val leftPx = rawLeft.coerceIn(edgePx, max(edgePx, screenW - edgePx - menuW))
            val topPx = rawTop.coerceIn(edgePx, max(edgePx, screenH - edgePx - menuH))

            val pivotX = ((anchorRect.center.x - leftPx) / menuW).coerceIn(0.1f, 0.9f)
            val pivotY = if (upwards) 0.88f else 0.12f
            val p = animProgress.value
            val scale = (0.14f + 0.86f * p).coerceIn(0.05f, 1.06f)
            val alpha = (p * 1.45f).coerceIn(0f, 1f)
            val menuShape = SquircleCornerShape(26.dp)

            Column(
                modifier = Modifier
                    .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
                    .width(with(density) { menuW.toDp() })
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        this.alpha = alpha
                        transformOrigin = TransformOrigin(pivotX, pivotY)
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .smokeGlassSurface(shape = menuShape, modal = true)
                    .padding(6.dp),
            ) {
                items.forEach { item ->
                    val rowColor = when {
                        !item.enabled -> palette.textTertiary
                        item.destructive -> palette.error
                        item.selected -> palette.accent
                        else -> palette.textPrimary
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(SquircleCornerShape(20.dp))
                            .then(
                                if (item.enabled) {
                                    Modifier.clickable {
                                        onDismiss()
                                        item.onClick()
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (item.leading != null) {
                            item.leading.invoke()
                            Spacer(modifier = Modifier.width(12.dp))
                        }
                        Text(
                            text = item.label,
                            fontSize = 15.5.sp,
                            fontWeight = if (item.selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = rowColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (item.selected) {
                            Canvas(modifier = Modifier.size(16.dp)) {
                                drawCircle(
                                    color = palette.accent,
                                    radius = 4.dp.toPx(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * One Dialer `SwipeAction` row:
 * - Swipe right to Call (reveals round CallGlass -> Lit green Call button when armed at 35%)
 * - Swipe left to Message (reveals round CallGlass -> Lit accent Message button when armed at 35%)
 * - Rubber-band resistance past threshold + spring rebound on release (`stiffness = 420f, ratio = 0.82f`).
 */
@Composable
fun OneDialerSwipeActionRow(
    enabled: Boolean,
    onCall: (() -> Unit)?,
    onMessage: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!enabled || (onCall == null && onMessage == null)) {
        Box(modifier = modifier) { content() }
        return
    }

    val palette = MaterialTheme.onePalette
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val dxAnim = remember { Animatable(0f) }
    val popAnim = remember { Animatable(0f) }
    var rowWidth by remember { mutableFloatStateOf(1f) }
    var rawDx by remember { mutableFloatStateOf(0f) }
    var armed by remember { mutableStateOf(false) }

    val threshold = 0.32f
    val resistance = 0.72f
    val limit = (rowWidth * threshold).coerceAtLeast(80f)

    fun band(raw: Float): Float = if (abs(raw) <= limit) {
        raw
    } else {
        sign(raw) * (limit + (abs(raw) - limit) * resistance)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { rowWidth = it.size.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled, onCall, onMessage) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        rawDx = dxAnim.value
                    },
                    onDragCancel = {
                        armed = false
                        scope.launch {
                            dxAnim.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 420f))
                        }
                    },
                    onDragEnd = {
                        val didAct = armed
                        val currentDx = dxAnim.value
                        if (didAct) {
                            if (currentDx > 0f) onCall?.invoke() else onMessage?.invoke()
                        }
                        armed = false
                        scope.launch {
                            if (didAct) {
                                popAnim.snapTo(1f)
                                popAnim.animateTo(0f, tween(160))
                            }
                            dxAnim.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 420f))
                        }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        var next = rawDx + dragAmount
                        if (onCall == null) next = min(next, 0f)
                        if (onMessage == null) next = max(next, 0f)
                        if (abs(next) > 6f) {
                            change.consume()
                        }
                        rawDx = next
                        val clamped = band(next)
                        val nowArmed = abs(clamped) >= limit
                        if (nowArmed && !armed) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            scope.launch {
                                popAnim.snapTo(0f)
                                popAnim.animateTo(1f, tween(120))
                                popAnim.animateTo(0f, tween(120))
                            }
                        } else if (!nowArmed && armed) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        armed = nowArmed
                        scope.launch { dxAnim.snapTo(clamped) }
                    },
                )
            }
    ) {
        val dx = dxAnim.value
        if (abs(dx) > 1f) {
            val isRight = dx > 0f
            val p = (abs(dx) / limit).coerceIn(0f, 1f)
            val scale = (0.55f + 0.45f * p) * (1f + 0.08f * popAnim.value)
            val actionColor = if (isRight) palette.green else Color(0xFF0492D8)

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(palette.page),
            ) {
                Box(
                    modifier = Modifier
                        .align(if (isRight) Alignment.CenterStart else Alignment.CenterEnd)
                        .width(with(LocalDensity.current) { abs(dx).toDp() }),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .scale(scale)
                            .then(
                                if (armed) {
                                    Modifier.litSolidCallSurface(actionColor, CircleShape)
                                } else {
                                    Modifier.callFrostSurface(CircleShape)
                                }
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        val iconTint = if (armed) Color.White else palette.textPrimary
                        if (isRight) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_call_answer),
                                contentDescription = "Call",
                                modifier = Modifier.size(22.dp),
                                colorFilter = ColorFilter.tint(iconTint),
                            )
                        } else {
                            // Clean message bubble glyph
                            Canvas(modifier = Modifier.size(21.dp)) {
                                drawRoundRect(
                                    color = iconTint,
                                    topLeft = Offset(size.width * 0.12f, size.height * 0.18f),
                                    size = androidx.compose.ui.geometry.Size(size.width * 0.76f, size.height * 0.54f),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                    style = Stroke(width = 1.8.dp.toPx()),
                                )
                                drawLine(
                                    color = iconTint,
                                    start = Offset(size.width * 0.28f, size.height * 0.40f),
                                    end = Offset(size.width * 0.72f, size.height * 0.40f),
                                    strokeWidth = 1.6.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                                drawLine(
                                    color = iconTint,
                                    start = Offset(size.width * 0.28f, size.height * 0.54f),
                                    end = Offset(size.width * 0.56f, size.height * 0.54f),
                                    strokeWidth = 1.6.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(dx.roundToInt(), 0) }
                .background(palette.page),
        ) {
            content()
        }
    }
}

/**
 * One Dialer `SearchScreen`: full-screen overlay that morphs cleanly with a frosted
 * `CallGlass` search field + `Cancel` pill at the top and lazy results below.
 */
@Composable
fun OneDialerSearchOverlay(
    visible: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    hint: String,
    onDismiss: () -> Unit,
    resultsContent: LazyListScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(240, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(180, easing = FastOutSlowInEasing)),
    ) {
        val palette = MaterialTheme.onePalette
        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(visible) {
            if (visible) focusRequester.requestFocus()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.page)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(top = 74.dp, bottom = 32.dp),
                content = resultsContent,
            )

            OneUIStatusBarScrim(
                modifier = Modifier.align(Alignment.TopCenter),
                extraHeight = 82.dp,
            )

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .callFrostSurface(OneDialerShapes.Round)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SearchMagnifierGlyph(color = palette.textSecondary, size = 20.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = hint,
                                fontSize = 16.sp,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = palette.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Normal,
                            ),
                            cursorBrush = SolidColor(palette.green),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                        )
                    }
                    if (query.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(palette.textTertiary.copy(alpha = 0.45f))
                                .clickable { onQueryChange("") },
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(modifier = Modifier.size(10.dp)) {
                                drawLine(Color.White, Offset.Zero, Offset(size.width, size.height), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
                                drawLine(Color.White, Offset(size.width, 0f), Offset(0f, size.height), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .bouncyGlowClick(shape = OneDialerShapes.Round, onClick = onDismiss)
                        .callFrostSurface(OneDialerShapes.Round)
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Cancel",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-0.2).sp,
                        color = palette.textPrimary,
                    )
                }
            }
        }
    }
}

@Composable
fun SearchMagnifierGlyph(
    color: Color,
    size: androidx.compose.ui.unit.Dp = 22.dp,
) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 2.dp.toPx()
        val r = this.size.minDimension * 0.32f
        val c = Offset(this.size.width * 0.42f, this.size.height * 0.42f)
        drawCircle(color = color, radius = r, center = c, style = Stroke(width = sw))
        drawLine(
            color = color,
            start = Offset(c.x + r * 0.72f, c.y + r * 0.72f),
            end = Offset(this.size.width * 0.85f, this.size.height * 0.85f),
            strokeWidth = sw,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun MoreDotsGlyph(
    color: Color,
    size: androidx.compose.ui.unit.Dp = 22.dp,
) {
    Canvas(modifier = Modifier.size(size)) {
        val r = 1.9.dp.toPx()
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val dy = 5.8.dp.toPx()
        drawCircle(color, radius = r, center = Offset(cx, cy - dy))
        drawCircle(color, radius = r, center = Offset(cx, cy))
        drawCircle(color, radius = r, center = Offset(cx, cy + dy))
    }
}
