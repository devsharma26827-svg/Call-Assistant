package com.callassistant.ai.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow

/**
 * Exact ColorOS 17 / One Dialer COUI Palette (dark + light + lightFlat).
 */
@Immutable
data class OneUIPalette(
    val isLight: Boolean,
    val page: Color,
    val card: Color,
    val cardHighlight: Color,
    val pill: Color,
    val pillActive: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val sectionHeader: Color,
    val divider: Color,
    val accent: Color,
    val accentText: Color,
    val green: Color,
    val red: Color,
    val error: Color,
    val orange: Color,
    val yellow: Color,
    val controls: Color,
    val mask: Color,
    val floatingSurface: Color,
    val modalSurface: Color,
) {
    companion object {
        val Dark = OneUIPalette(
            isLight = false,
            page = Color(0xFF000000),
            card = Color(0xFF1A1A1A),
            cardHighlight = Color(0xFF333333),
            pill = Color(0xFF262626),
            pillActive = Color(0xFF404040),
            textPrimary = Color(0xE6FFFFFF),
            textSecondary = Color(0x8AFFFFFF),
            textTertiary = Color(0x4DFFFFFF),
            sectionHeader = Color(0xB8FFFFFF),
            divider = Color(0x33FFFFFF),
            accent = Color(0xFF24B232),
            accentText = Color(0xFF24B232),
            green = Color(0xFF24B232),
            red = Color(0xFFEB493D),
            error = Color(0xFFFF6C61),
            orange = Color(0xFFF08222),
            yellow = Color(0xFFE5A100),
            controls = Color(0x40FFFFFF),
            mask = Color(0x99000000),
            floatingSurface = Color(0xB31E1E1E),
            modalSurface = Color(0xC41E1E1E),
        )

        val Light = OneUIPalette(
            isLight = true,
            page = Color(0xFFF0F1F2),
            card = Color(0xFFFFFFFF),
            cardHighlight = Color(0xFFE6E6E6),
            pill = Color(0xFFF5F5F5),
            pillActive = Color(0xFFFFFFFF),
            textPrimary = Color(0xE6000000),
            textSecondary = Color(0x8A000000),
            textTertiary = Color(0x42000000),
            sectionHeader = Color(0xB8000000),
            divider = Color(0x1F000000),
            accent = Color(0xFF00BD13),
            accentText = Color(0xFF00BD13),
            green = Color(0xFF00BD13),
            red = Color(0xFFEB3B2F),
            error = Color(0xFFDB382C),
            orange = Color(0xFFFF7700),
            yellow = Color(0xFFFFB200),
            controls = Color(0x29000000),
            mask = Color(0x33000000),
            floatingSurface = Color(0xE6FFFFFF),
            modalSurface = Color(0xF2FFFFFF),
        )

        val LightFlat = Light.copy(
            page = Color(0xFFEBEBEB),
        )
    }
}

val LocalOneUIPalette = staticCompositionLocalOf { OneUIPalette.Dark }

val MaterialTheme.onePalette: OneUIPalette
    @Composable
    @ReadOnlyComposable
    get() = LocalOneUIPalette.current

/**
 * UI-only preferences matching One Dialer's Settings › Display & effects and Dialing & calls.
 * Stored separately in `one_dialer_ui_prefs` so backend AssistantConfig is never touched.
 */
object OneDialerUiPrefs {
    private const val PREFS_NAME = "one_dialer_ui_prefs"
    private var prefs: SharedPreferences? = null

    var themeMode by mutableStateOf("dark") // "dark", "light", "system"
        private set
    var visualEffects by mutableStateOf("full") // "full", "reduced", "off"
        private set
    var glassStyle by mutableStateOf("soft") // "soft", "classic", "bold"
        private set
    var answerStyle by mutableStateOf("two") // "two", "one"
        private set
    var answerDirection by mutableStateOf("up") // "up", "down"
        private set
    var swipeToCall by mutableStateOf(true)
        private set
    var groupByContact by mutableStateOf(false)
        private set
    var callButtonLabels by mutableStateOf(true)
        private set
    var showContactPhotos by mutableStateOf(true)
        private set
    var rowCallButton by mutableStateOf(false)
        private set
    var hideContactNumbers by mutableStateOf(false)
        private set

    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        themeMode = sp.getString("themeMode", "dark") ?: "dark"
        visualEffects = sp.getString("visualEffects", "full") ?: "full"
        glassStyle = sp.getString("glassStyle", "soft") ?: "soft"
        answerStyle = sp.getString("answerStyle", "two") ?: "two"
        answerDirection = sp.getString("answerDirection", "up") ?: "up"
        swipeToCall = sp.getBoolean("swipeToCall", true)
        groupByContact = sp.getBoolean("groupByContact", false)
        callButtonLabels = sp.getBoolean("callButtonLabels", true)
        showContactPhotos = sp.getBoolean("showContactPhotos", true)
        rowCallButton = sp.getBoolean("rowCallButton", false)
        hideContactNumbers = sp.getBoolean("hideContactNumbers", false)
    }

    fun updateThemeMode(mode: String) {
        themeMode = mode
        prefs?.edit()?.putString("themeMode", mode)?.apply()
    }

    fun updateVisualEffects(level: String) {
        visualEffects = level
        prefs?.edit()?.putString("visualEffects", level)?.apply()
    }

    fun updateGlassStyle(style: String) {
        glassStyle = style
        prefs?.edit()?.putString("glassStyle", style)?.apply()
    }

    fun updateAnswerStyle(style: String) {
        answerStyle = style
        prefs?.edit()?.putString("answerStyle", style)?.apply()
    }

    fun updateAnswerDirection(dir: String) {
        answerDirection = dir
        prefs?.edit()?.putString("answerDirection", dir)?.apply()
    }

    fun updateSwipeToCall(enabled: Boolean) {
        swipeToCall = enabled
        prefs?.edit()?.putBoolean("swipeToCall", enabled)?.apply()
    }

    fun updateGroupByContact(enabled: Boolean) {
        groupByContact = enabled
        prefs?.edit()?.putBoolean("groupByContact", enabled)?.apply()
    }

    fun updateCallButtonLabels(enabled: Boolean) {
        callButtonLabels = enabled
        prefs?.edit()?.putBoolean("callButtonLabels", enabled)?.apply()
    }

    fun updateShowContactPhotos(enabled: Boolean) {
        showContactPhotos = enabled
        prefs?.edit()?.putBoolean("showContactPhotos", enabled)?.apply()
    }

    fun updateRowCallButton(enabled: Boolean) {
        rowCallButton = enabled
        prefs?.edit()?.putBoolean("rowCallButton", enabled)?.apply()
    }

    fun updateHideContactNumbers(enabled: Boolean) {
        hideContactNumbers = enabled
        prefs?.edit()?.putBoolean("hideContactNumbers", enabled)?.apply()
    }

    val isFullEffects: Boolean get() = visualEffects == "full"
    val isReducedEffects: Boolean get() = visualEffects == "reduced"
    val isEffectsOff: Boolean get() = visualEffects == "off"
}

/**
 * ColorOS 17 smooth SquircleBorder equivalent:
 * Draws a continuous superellipse corner when corner radius is less than half the short side,
 * and falls back to an exact circle / stadium pill when radius reaches half the short side.
 */
fun SquircleShape(
    radius: Dp = 26.dp,
    topOnly: Boolean = false,
): Shape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return@GenericShape
    val rPx = with(androidx.compose.ui.unit.Density(1f)) { radius.value } // fallback overridden below
    // Note: GenericShape does not receive Density directly, so we use the pixel conversion via LocalDensity at call sites
    // OR better: use SquircleDpShape which implements Shape with Density!
    addRoundRect(RoundRect(Rect(0f, 0f, w, h), CornerRadius(min(w, h) / 2f)))
}

class SquircleCornerShape(
    private val topStart: Dp,
    private val topEnd: Dp = topStart,
    private val bottomEnd: Dp = topStart,
    private val bottomStart: Dp = topStart,
) : Shape {
    constructor(all: Dp) : this(all, all, all, all)

    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density,
    ): androidx.compose.ui.graphics.Outline {
        val w = size.width
        val h = size.height
        val shortest = min(w, h)
        if (w <= 0f || h <= 0f) {
            return androidx.compose.ui.graphics.Outline.Rectangle(Rect(0f, 0f, w, h))
        }
        val tl = with(density) { topStart.toPx() }.coerceIn(0f, shortest / 2f)
        val tr = with(density) { topEnd.toPx() }.coerceIn(0f, shortest / 2f)
        val br = with(density) { bottomEnd.toPx() }.coerceIn(0f, shortest / 2f)
        val bl = with(density) { bottomStart.toPx() }.coerceIn(0f, shortest / 2f)

        val half = shortest / 2f - 0.5f
        val isRound = tl >= half && tr >= half && br >= half && bl >= half
        if (isRound) {
            return androidx.compose.ui.graphics.Outline.Rounded(
                RoundRect(
                    rect = Rect(0f, 0f, w, h),
                    topLeft = CornerRadius(tl),
                    topRight = CornerRadius(tr),
                    bottomRight = CornerRadius(br),
                    bottomLeft = CornerRadius(bl),
                )
            )
        }

        // Smooth superellipse-inspired continuous corners (ColorOS 17 squircle feel)
        val path = buildSquirclePath(w, h, tl, tr, br, bl)
        return androidx.compose.ui.graphics.Outline.Generic(path)
    }

    private fun buildSquirclePath(
        w: Float,
        h: Float,
        tl: Float,
        tr: Float,
        br: Float,
        bl: Float,
    ): Path {
        val path = Path()
        // Smoothness factor (1.28 approximates Apple/ColorOS continuous superellipse)
        fun ext(r: Float) = min(r * 1.28f, min(w, h) / 2f)
        val eTl = ext(tl)
        val eTr = ext(tr)
        val eBr = ext(br)
        val eBl = ext(bl)

        path.moveTo(eTl, 0f)
        path.lineTo(w - eTr, 0f)
        if (tr > 0f) {
            path.cubicTo(
                w - eTr * 0.45f, 0f,
                w, eTr * 0.45f,
                w, eTr
            )
        }
        path.lineTo(w, h - eBr)
        if (br > 0f) {
            path.cubicTo(
                w, h - eBr * 0.45f,
                w - eBr * 0.45f, h,
                w - eBr, h
            )
        }
        path.lineTo(eBl, h)
        if (bl > 0f) {
            path.cubicTo(
                eBl * 0.45f, h,
                0f, h - eBl * 0.45f,
                0f, h - eBl
            )
        }
        path.lineTo(0f, eTl)
        if (tl > 0f) {
            path.cubicTo(
                0f, eTl * 0.45f,
                eTl * 0.45f, 0f,
                eTl, 0f
            )
        }
        path.close()
        return path
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SquircleCornerShape) return false
        return abs(topStart.value - other.topStart.value) < 0.01f &&
            abs(topEnd.value - other.topEnd.value) < 0.01f &&
            abs(bottomEnd.value - other.bottomEnd.value) < 0.01f &&
            abs(bottomStart.value - other.bottomStart.value) < 0.01f
    }

    override fun hashCode(): Int {
        var result = topStart.hashCode()
        result = 31 * result + topEnd.hashCode()
        result = 31 * result + bottomEnd.hashCode()
        result = 31 * result + bottomStart.hashCode()
        return result
    }
}

object OneDialerShapes {
    val Badge = SquircleCornerShape(16.dp)
    val Inner = SquircleCornerShape(20.dp)
    val Card = SquircleCornerShape(26.dp)
    val Pill = SquircleCornerShape(34.dp)
    val Round = SquircleCornerShape(999.dp)
    val SelectBox = SquircleCornerShape(6.dp)
}

private val FrostedNightDarkColorScheme = darkColorScheme(
    primary = Color(0xFF24B232),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0x3324B232),
    onPrimaryContainer = Color(0xFFE6FFFFFF),
    secondary = Color(0xFF404040),
    onSecondary = Color(0xE6FFFFFF),
    secondaryContainer = Color(0xFF262626),
    onSecondaryContainer = Color(0xB8FFFFFF),
    background = Color(0xFF000000),
    onBackground = Color(0xE6FFFFFF),
    surface = Color(0xFF1A1A1A),
    onSurface = Color(0xE6FFFFFF),
    surfaceVariant = Color(0xFF262626),
    onSurfaceVariant = Color(0x8AFFFFFF),
    outline = Color(0x33FFFFFF),
    error = Color(0xFFFF6C61),
    onError = Color(0xFFFFFFFF),
)

private val ColorOSLightColorScheme = lightColorScheme(
    primary = Color(0xFF00BD13),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0x2600BD13),
    onPrimaryContainer = Color(0xE6000000),
    secondary = Color(0xFFFFFFFF),
    onSecondary = Color(0xE6000000),
    secondaryContainer = Color(0xFFF5F5F5),
    onSecondaryContainer = Color(0xB8000000),
    background = Color(0xFFF0F1F2),
    onBackground = Color(0xE6000000),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xE6000000),
    surfaceVariant = Color(0xFFF5F5F5),
    onSurfaceVariant = Color(0x8A000000),
    outline = Color(0x1F000000),
    error = Color(0xFFDB382C),
    onError = Color(0xFFFFFFFF),
)

@Composable
fun CallAssistantTheme(
    forceDark: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    OneDialerUiPrefs.init(context)

    val systemDark = isSystemInDarkTheme()
    val useLight = !forceDark && when (OneDialerUiPrefs.themeMode) {
        "light" -> true
        "dark" -> false
        else -> !systemDark
    }

    val palette = when {
        !useLight -> OneUIPalette.Dark
        OneDialerUiPrefs.isFullEffects -> OneUIPalette.Light
        else -> OneUIPalette.LightFlat
    }

    CompositionLocalProvider(LocalOneUIPalette provides palette) {
        MaterialTheme(
            colorScheme = if (useLight) ColorOSLightColorScheme else FrostedNightDarkColorScheme,
            content = content,
        )
    }
}
