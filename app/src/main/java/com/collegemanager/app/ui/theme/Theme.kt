package com.collegemanager.app.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.collegemanager.app.settings.AppSettings
import kotlin.math.abs
import kotlin.math.roundToInt

/** True when the user picked "Vibrant Pop" styling (heavy accent borders/ripples). */
val LocalVibrantPop = compositionLocalOf { false }

/** True when "Advanced Terminal Mode" is active — swaps cards/nav/progress for CRT aesthetics. */
val LocalTerminalMode = compositionLocalOf { false }

/**
 * Animation specs for the whole app. When "120fps Smooth Mode" is on these are
 * low-bouncy springs; otherwise standard specs are used.
 */
class MotionSpecs(
    val itemFade: FiniteAnimationSpec<Float>,
    val itemPlacement: FiniteAnimationSpec<IntOffset>,
    val contentSize: FiniteAnimationSpec<IntSize>,
    val navFade: FiniteAnimationSpec<Float>,
    val navSlide: FiniteAnimationSpec<IntOffset>
)

val LocalMotion = compositionLocalOf {
    MotionSpecs(
        itemFade = spring(),
        itemPlacement = spring(),
        contentSize = spring(),
        navFade = tween(250),
        navSlide = tween(250)
    )
}

private val TrueBlack = Color.Black
private val DarkSurface = Color(0xFF121212)

// ---------- Cyber (glassmorphism) palette ----------

val CyberCyan = Color(0xFF00E5FF)
val CyberMagenta = Color(0xFFFF2EC4)
val CyberPurple = Color(0xFFB967FF)
val CyberObsidian = Color(0xFF0B0C10)
val CyberSurface = Color(0xFF1F2833)
val CyberGlass = Color(0x1F1F2833)

/** Electric cyan → hot magenta outline brush for glass borders. */
val CyberBorderBrush = Brush.linearGradient(
    listOf(CyberCyan, CyberMagenta)
)

/** Pink → blue sunset gradient for hero text. */
val CyberHeroBrush = Brush.linearGradient(
    listOf(CyberMagenta, CyberPurple, CyberCyan)
)

val LocalCyber = compositionLocalOf { false }

/**
 * Cyber glassmorphic backdrop: multi-stop vertical gradient — cheap, GPU-friendly,
 * and renders identically on every device (no runtime blur).
 */
@Composable
fun CyberBackdrop(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxSize()
            .background(CyberObsidian)
    )
}

private fun cyberScheme(): ColorScheme = darkColorScheme(
    primary = CyberCyan,
    onPrimary = Color.Black,
    primaryContainer = CyberCyan.copy(alpha = 0.14f),
    onPrimaryContainer = CyberCyan,
    secondary = CyberMagenta,
    onSecondary = Color.Black,
    secondaryContainer = CyberMagenta.copy(alpha = 0.14f),
    onSecondaryContainer = CyberMagenta,
    tertiary = CyberPurple,
    onTertiary = Color.Black,
    tertiaryContainer = CyberPurple.copy(alpha = 0.14f),
    onTertiaryContainer = CyberPurple,
    background = CyberObsidian,
    onBackground = Color(0xFFE6E9F0),
    surface = CyberObsidian,
    onSurface = Color(0xFFE6E9F0),
    surfaceVariant = CyberSurface,
    onSurfaceVariant = Color(0xFF9AA7B8),
    surfaceTint = CyberCyan,
    outline = CyberCyan.copy(alpha = 0.35f),
    outlineVariant = CyberCyan.copy(alpha = 0.15f),
    error = Color(0xFFFF5555),
    onError = Color.Black,
    errorContainer = Color(0xFF3A0D0D),
    onErrorContainer = Color(0xFFFFAAAA),
    inverseSurface = Color(0xFFE6E9F0),
    inverseOnSurface = Color.Black,
    inversePrimary = CyberMagenta
)

// ---------- Terminal (modern developer) palette ----------

private val TerminalAccentCyan = Color(0xFF38BDF8)
private val TerminalAccentEmerald = Color(0xFF34D399)
private val TerminalAccentViolet = Color(0xFFA78BFA)
private val TerminalAccentAmber = Color(0xFFFBBF24)
private val TerminalBg = Color(0xFF0A0E14)
private val TerminalCard = Color(0xFF11161F)
private val TerminalBorder = Color(0xFF1F2937)
private val TerminalText = Color(0xFFE6EDF3)
private val TerminalTextDim = Color(0xFF8B949E)

private fun terminalScheme(accent: Color): ColorScheme {
    val a = accent
    return darkColorScheme(
    primary = a,
    onPrimary = TerminalBg,
    primaryContainer = a.copy(alpha = 0.15f),
    onPrimaryContainer = a,
    secondary = TerminalAccentEmerald,
    onSecondary = TerminalBg,
    secondaryContainer = TerminalAccentEmerald.copy(alpha = 0.12f),
    onSecondaryContainer = TerminalAccentEmerald,
    tertiary = TerminalAccentAmber,
    onTertiary = TerminalBg,
    tertiaryContainer = TerminalAccentAmber.copy(alpha = 0.12f),
    onTertiaryContainer = TerminalAccentAmber,
    background = TerminalBg,
    onBackground = TerminalText,
    surface = TerminalCard,
    onSurface = TerminalText,
    surfaceVariant = TerminalCard,
    onSurfaceVariant = TerminalTextDim,
    outline = TerminalBorder,
    outlineVariant = TerminalBorder,
    error = Color(0xFFF87171),
    onError = TerminalBg,
    errorContainer = Color(0xFF3A1414),
    onErrorContainer = Color(0xFFFCA5A5),
    surfaceTint = a,
    inverseSurface = TerminalText,
    inverseOnSurface = TerminalBg,
    inversePrimary = TerminalBg
)
}

private val TerminalTypography = androidx.compose.material3.Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.Monospace),
    displayMedium = TextStyle(fontFamily = FontFamily.Monospace),
    displaySmall = TextStyle(fontFamily = FontFamily.Monospace),
    headlineLarge = TextStyle(fontFamily = FontFamily.Monospace),
    headlineMedium = TextStyle(fontFamily = FontFamily.Monospace),
    headlineSmall = TextStyle(fontFamily = FontFamily.Monospace),
    titleLarge = TextStyle(fontFamily = FontFamily.Monospace),
    titleMedium = TextStyle(fontFamily = FontFamily.Monospace),
    titleSmall = TextStyle(fontFamily = FontFamily.Monospace),
    bodyLarge = TextStyle(fontFamily = FontFamily.Monospace),
    bodyMedium = TextStyle(fontFamily = FontFamily.Monospace),
    bodySmall = TextStyle(fontFamily = FontFamily.Monospace),
    labelLarge = TextStyle(fontFamily = FontFamily.Monospace),
    labelMedium = TextStyle(fontFamily = FontFamily.Monospace),
    labelSmall = TextStyle(fontFamily = FontFamily.Monospace)
)

// ---------- Strict Light / AMOLED Dark schemes ----------

/** Crisp YouTube-style light theme — pure white surfaces, neutral cool greys. */
private val LightColorScheme = lightColorScheme(
    background = Color(0xFFFFFFFF),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFF2F2F2),
    surfaceContainerLowest = Color(0xFFF8F9FA),
    surfaceContainerLow = Color(0xFFF8F9FA),
    surfaceContainer = Color(0xFFF2F2F2),
    surfaceContainerHigh = Color(0xFFEDEDED),
    surfaceContainerHighest = Color(0xFFE5E5E5),
    primary = Color(0xFF0056B3),
    onPrimary = Color.White,
    secondary = Color(0xFF606060),
    onSurface = Color(0xFF0F0F0F),
    onSurfaceVariant = Color(0xFF606060),
    onBackground = Color(0xFF0F0F0F),
    outline = Color(0xFFE5E5E5),
    outlineVariant = Color(0xFFE5E5E5)
)

/** Pitch-black AMOLED with vibrant neon accents. */
private val AMOLEDDarkScheme = darkColorScheme(
    background = Color.Black,
    surface = Color(0xFF0A0A0A),
    surfaceVariant = Color(0xFF141414),
    surfaceContainerLowest = Color(0xFF050505),
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF141414),
    surfaceContainerHigh = Color(0xFF1C1C1E),
    surfaceContainerHighest = Color(0xFF2E2E2E),
    primary = Color(0xFF00E5FF),
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF003333),
    onPrimaryContainer = Color(0xFF00E5FF),
    secondary = Color(0xFFE0115F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF330011),
    onSecondaryContainer = Color(0xFFFF8FB3),
    tertiary = Color(0xFF8A2387),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF2A0A24),
    onTertiaryContainer = Color(0xFFD8A7FF),
    onSurface = Color.White,
    onBackground = Color.White,
    outline = Color(0xFF3A3F47),
    outlineVariant = Color(0xFF2A2F36)
)

private fun amoledOverrides(scheme: ColorScheme): ColorScheme = scheme.copy(
    background = TrueBlack,
    surface = TrueBlack,
    surfaceDim = TrueBlack,
    surfaceBright = Color(0xFF1C1C1E),
    surfaceContainerLowest = Color(0xFF0A0A0A),
    surfaceContainerLow = Color(0xFF141414),
    surfaceContainer = Color(0xFF1A1A1A),
    surfaceContainerHigh = Color(0xFF242424),
    surfaceContainerHighest = Color(0xFF2E2E2E),
    // Kill Material pastels: vibrant cyan/magenta accents on AMOLED black.
    primary = Color(0xFF00E5FF),
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF003333),
    onPrimaryContainer = Color(0xFF00E5FF),
    secondary = Color(0xFFE0115F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF330011),
    onSecondaryContainer = Color(0xFFFF8FB3),
    tertiary = Color(0xFF8A2387),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF2A0A24),
    onTertiaryContainer = Color(0xFFD8A7FF),
    outline = Color(0xFF3A3F47),
    outlineVariant = Color(0xFF2A2F36)
)

// ---------- Seed -> tonal ColorScheme ----------

private fun seedHsv(seed: Color): FloatArray {
    val arr = FloatArray(3)
    android.graphics.Color.RGBToHSV(
        (seed.red * 255).toInt(), (seed.green * 255).toInt(), (seed.blue * 255).toInt(), arr
    )
    return arr
}

private fun hslToColorInt(h: Float, s: Float, l: Float): Int {
    val hf = ((h % 360f) + 360f) % 360f / 360f
    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs((hf * 6f) % 2f - 1f))
    val m = l - c / 2f
    val (r, g, b) = when {
        hf < 1f / 6f -> Triple(c, x, 0f)
        hf < 2f / 6f -> Triple(x, c, 0f)
        hf < 3f / 6f -> Triple(0f, c, x)
        hf < 4f / 6f -> Triple(0f, x, c)
        hf < 5f / 6f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    fun ch(v: Float) = ((v + m) * 255f).roundToInt().coerceIn(0, 255)
    return android.graphics.Color.rgb(ch(r), ch(g), ch(b))
}

private fun hslColor(h: Float, s: Float, l: Float): Color =
    Color(hslToColorInt(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f)))

/** Vibrant Pop boosts saturation so accents feel neon, especially on AMOLED black. */
private fun boostSeed(seed: Color): Color {
    val hsv = seedHsv(seed)
    hsv[1] = (hsv[1] * 1.3f + 0.08f).coerceIn(0f, 1f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

private fun onTone(lightness: Float): Color =
    if (lightness < 0.62f) Color(0xFFFFFFFF) else Color(0xFF1D1B20)

/** Builds a full Material 3 scheme harmonized to an arbitrary seed hue. */
private fun schemeFromSeed(seed: Color, dark: Boolean): ColorScheme {
    val hsv = seedHsv(seed)
    val h = hsv[0]
    val s = if (hsv[1] < 0.08f) 0.45f else hsv[1] // give near-grays a usable hue presence

    fun tone(l: Float, satMul: Float = 1f, hueShift: Float = 0f) =
        hslColor((h + hueShift + 360f) % 360f, s * satMul, l)

    val base = if (dark) darkColorScheme() else lightColorScheme()
    return if (dark) {
        base.copy(
            primary = tone(0.80f),
            onPrimary = onTone(0.20f),
            primaryContainer = tone(0.30f),
            onPrimaryContainer = tone(0.90f),
            secondary = tone(0.80f, 0.55f),
            onSecondary = onTone(0.20f),
            secondaryContainer = tone(0.30f, 0.55f),
            onSecondaryContainer = tone(0.90f),
            tertiary = tone(0.80f, 0.7f, 55f),
            onTertiary = onTone(0.20f),
            tertiaryContainer = tone(0.30f, 0.7f, 55f),
            onTertiaryContainer = tone(0.90f),
            surfaceTint = tone(0.80f)
        )
    } else {
        base.copy(
            primary = tone(0.40f),
            onPrimary = onTone(0.40f),
            primaryContainer = tone(0.90f),
            onPrimaryContainer = hslColor(h, s * 0.5f, 0.18f),
            secondary = tone(0.40f, 0.55f),
            onSecondary = onTone(0.40f),
            secondaryContainer = tone(0.90f, 0.55f),
            onSecondaryContainer = hslColor(h, s * 0.4f, 0.20f),
            tertiary = tone(0.40f, 0.7f, 55f),
            onTertiary = onTone(0.40f),
            tertiaryContainer = tone(0.90f, 0.7f, 55f),
            onTertiaryContainer = hslColor((h + 55f) % 360f, s * 0.5f, 0.18f),
            surfaceTint = tone(0.40f)
        )
    }
}

/** Typography with every style switched to a downloadable Google Font. */
private fun appTypography(fontName: String): androidx.compose.material3.Typography {
    if (fontName.isEmpty()) return androidx.compose.material3.Typography()
    val family = com.collegemanager.app.ui.components.googleFontFamily(fontName)
    val base = androidx.compose.material3.Typography()
    fun androidx.compose.ui.text.TextStyle.withFont() = copy(fontFamily = family)
    return androidx.compose.material3.Typography(
        displayLarge = base.displayLarge.withFont(),
        displayMedium = base.displayMedium.withFont(),
        displaySmall = base.displaySmall.withFont(),
        headlineLarge = base.headlineLarge.withFont(),
        headlineMedium = base.headlineMedium.withFont(),
        headlineSmall = base.headlineSmall.withFont(),
        titleLarge = base.titleLarge.withFont(),
        titleMedium = base.titleMedium.withFont(),
        titleSmall = base.titleSmall.withFont(),
        bodyLarge = base.bodyLarge.withFont(),
        bodyMedium = base.bodyMedium.withFont(),
        bodySmall = base.bodySmall.withFont(),
        labelLarge = base.labelLarge.withFont(),
        labelMedium = base.labelMedium.withFont(),
        labelSmall = base.labelSmall.withFont()
    )
}

@Composable
fun CollegeManagerTheme(
    darkTheme: Boolean,
    appFontName: String = "",
    amoledBlack: Boolean = false,
    accentArgb: Int = AppSettings.ACCENT_DYNAMIC,
    vibrantPop: Boolean = true,
    smoothAnimations: Boolean = false,
    terminalMode: Boolean = false,
    cyberMode: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val customSeed = accentArgb
        .takeIf { it != AppSettings.ACCENT_DYNAMIC && it != 0 }
        ?.let { Color(it) }
    val seedSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    // Animate the seed so picking a color crossfades the whole palette.
    val animatedSeed by animateColorAsState(
        targetValue = customSeed ?: Color(0xFF6750A4),
        animationSpec = tween(durationMillis = 450),
        label = "accentSeed"
    )

    // Terminal mode bypasses the whole Material palette — neon phosphor on black,
    // slowly blending through random terminal colors every 30s.
    // (Animatable drives a 0→1 blend factor; colors are lerped manually since
    //  Compose has no built-in Color vector converter in this version.)
    val terminalPalette = remember {
        listOf(
            TerminalAccentCyan, TerminalAccentEmerald,
            TerminalAccentViolet, TerminalAccentAmber
        )
    }
    val terminalBlend = remember { Animatable(1f, Float.VectorConverter) }
    var terminalFrom by remember { mutableStateOf(TerminalAccentCyan) }
    var terminalTo by remember { mutableStateOf(TerminalAccentCyan) }
    LaunchedEffect(terminalMode) {
        if (!terminalMode) return@LaunchedEffect
        while (true) {
            terminalFrom = terminalTo
            terminalTo = terminalPalette.random()
            terminalBlend.snapTo(0f)
            terminalBlend.animateTo(
                1f,
                animationSpec = tween(durationMillis = 120000, easing = LinearEasing)
            )
        }
    }
    // Quantize the blend into ~40 steps per cycle. The Animatable still ticks every
    // frame, but derivedStateOf only emits when the bucket changes — so the theme
    // recomposes ~40 times per 2 minutes instead of every frame. Visually identical
    // for a 2-minute drift, and it eliminates the 120fps recomposition storm.
    val quantizedBlend by remember {
        derivedStateOf {
            (terminalBlend.value * 40f).toInt().coerceIn(0, 40) / 40f
        }
    }
    val terminalAccent = lerp(terminalFrom, terminalTo, quantizedBlend)

    // Status/nav bar icon contrast: dark icons on light theme, light on dark.
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        androidx.compose.runtime.SideEffect {
            val window = (view.context as android.app.Activity).window
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            val ic = androidx.core.view.WindowCompat.getInsetsController(window, view)
            ic.isAppearanceLightStatusBars = !darkTheme
            ic.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    val colorScheme = if (terminalMode) {
        terminalScheme(terminalAccent)
    } else if (cyberMode) {
        cyberScheme()
    } else if (amoledBlack && darkTheme) {
        AMOLEDDarkScheme
    } else when {
        !darkTheme && customSeed == null -> LightColorScheme
        customSeed == null && seedSupported -> {
            val s = if (darkTheme) dynamicDarkColorScheme(context)
            else dynamicLightColorScheme(context)
            s
        }
        darkTheme -> {
            val raw = if (vibrantPop) boostSeed(animatedSeed) else animatedSeed
            val s = schemeFromSeed(raw, dark = true)
            if (amoledBlack) amoledOverrides(s) else s.copy(surface = DarkSurface, background = DarkSurface)
        }
        else -> {
            val raw = if (vibrantPop) boostSeed(animatedSeed) else animatedSeed
            schemeFromSeed(raw, dark = false)
        }
    }

    val rippleColor = if (vibrantPop) {
        colorScheme.primary.copy(alpha = 0.22f)
    } else {
        colorScheme.onSurfaceVariant.copy(alpha = 0.10f)
    }
    val indication = ripple(bounded = true, color = rippleColor)

    val motion = remember(smoothAnimations, terminalMode) {
        if (terminalMode) {
            // Terminal UI uses instant transitions — no easing, no springs.
            MotionSpecs(
                itemFade = snap(),
                itemPlacement = snap(),
                contentSize = snap(),
                navFade = snap(),
                navSlide = snap()
            )
        } else if (smoothAnimations) {
            MotionSpecs(
                itemFade = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessLow
                ),
                itemPlacement = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessLow
                ),
                contentSize = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                navFade = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                navSlide = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessLow
                )
            )
        } else {
            // Normal mode: standard Material motion, no bounce.
            MotionSpecs(
                itemFade = tween(300, easing = FastOutSlowInEasing),
                itemPlacement = tween(300, easing = FastOutSlowInEasing),
                contentSize = tween(300, easing = FastOutSlowInEasing),
                navFade = tween(300, easing = FastOutSlowInEasing),
                navSlide = tween(300, easing = FastOutSlowInEasing)
            )
        }
    }

    // Light mode: kill Material tonal-elevation color overlays so white
    // surfaces stay crisp instead of picking up muddy tint.
    val defaultElevation = androidx.compose.material3.LocalAbsoluteTonalElevation.current
    val flatLight = !darkTheme && !terminalMode && !cyberMode

    CompositionLocalProvider(
        LocalIndication provides indication,
        androidx.compose.material3.LocalAbsoluteTonalElevation provides
            if (flatLight) 0.dp else defaultElevation,
        androidx.compose.ui.platform.LocalHapticFeedback provides remember { AppHaptics(context) },
        LocalCyber provides (cyberMode && !terminalMode),
        LocalVibrantPop provides (vibrantPop && !terminalMode),
        LocalMotion provides motion,
        LocalTerminalMode provides terminalMode
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = when {
                terminalMode -> TerminalTypography
                appFontName.isNotEmpty() -> appTypography(appFontName)
                else -> androidx.compose.material3.Typography()
            },
            shapes = if (terminalMode) androidx.compose.material3.Shapes(
                extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(0.dp),
                small = androidx.compose.foundation.shape.RoundedCornerShape(0.dp),
                medium = androidx.compose.foundation.shape.RoundedCornerShape(0.dp),
                large = androidx.compose.foundation.shape.RoundedCornerShape(0.dp),
                extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(0.dp)
            ) else androidx.compose.material3.Shapes(),
            content = content
        )
    }
}
