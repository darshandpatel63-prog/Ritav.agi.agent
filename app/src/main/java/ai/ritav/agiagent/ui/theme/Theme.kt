package ai.ritav.agiagent.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.ritav.agiagent.R

// Obsidian Spatial Atelier Palette (Pro-Max Dark — Neon Glow + Crisp Readability)
val ObsidianCanvas = Color(0xFF060B16)
val ObsidianSurface = Color(0xFF0E1729)
val ObsidianCard = Color(0xFF15223B)
val ObsidianOutline = Color(0xFF2A4166)
val ElectricCyan = Color(0xFF18F7DE)
val SolarAmber = Color(0xFFFFC457)
val BiolumCoral = Color(0xFFFF6699)
val VerifiedMint = Color(0xFF34F5B2)
val IndigoAura = Color(0xFF7D97FF)
val IceInk = Color(0xFFF3F8FF)
val SlateMuted = Color(0xFFB3C5E0)

// Architectural Ivory Light Palette (Pro-Max Light — High-Contrast Jewel-Neon + Crisp Ink)
val IvoryCanvas = Color(0xFFF4F7FC)
val IvorySurface = Color(0xFFFFFFFF)
val IvoryCard = Color(0xFFEAF1FB)
val DeepCyan = Color(0xFF00796B)
val DeepMint = Color(0xFF047857)
val DeepAmber = Color(0xFFB45309)
val DeepCoral = Color(0xFFBE123C)
val DeepIndigo = Color(0xFF3730A3)
val DeepInk = Color(0xFF0B1426)
val LightSlateMuted = Color(0xFF3E5270)

@Immutable
data class RitavGlassTokens(
    val isDark: Boolean,
    val canvasDeep: Color,
    val auroraCyan: Color,
    val auroraAmber: Color,
    val auroraIndigo: Color,
    val glassTop: Color,
    val glassBottom: Color,
    val specularRimStart: Color,
    val specularRimEnd: Color,
    val dockFill: Color,
    val dockBorder: Color,
    val dockActivePill: Color,
    val gridMicroDot: Color,
    // Adaptive High-Contrast Neon Accents (always readable in BOTH Dark & Light Mode)
    val neonCyan: Color,
    val neonMint: Color,
    val neonAmber: Color,
    val neonCoral: Color,
    val neonIndigo: Color
)

private val DarkGlassTokens = RitavGlassTokens(
    isDark = true,
    canvasDeep = ObsidianCanvas,
    auroraCyan = Color(0xFF00F0D4).copy(alpha = 0.16f),
    auroraAmber = Color(0xFFFFBC4B).copy(alpha = 0.10f),
    auroraIndigo = Color(0xFF6B85FF).copy(alpha = 0.14f),
    glassTop = Color(0xFF182744).copy(alpha = 0.84f),
    glassBottom = Color(0xFF0D1629).copy(alpha = 0.92f),
    specularRimStart = Color(0xFF5CFCE8).copy(alpha = 0.42f),
    specularRimEnd = Color(0xFF28426B).copy(alpha = 0.36f),
    dockFill = Color(0xFF0E192E).copy(alpha = 0.94f),
    dockBorder = Color(0xFF3E6294).copy(alpha = 0.55f),
    dockActivePill = Color(0xFF18F7DE).copy(alpha = 0.20f),
    gridMicroDot = Color(0xFF4F70A0).copy(alpha = 0.24f),
    neonCyan = ElectricCyan,
    neonMint = VerifiedMint,
    neonAmber = SolarAmber,
    neonCoral = BiolumCoral,
    neonIndigo = IndigoAura
)

private val LightGlassTokens = RitavGlassTokens(
    isDark = false,
    canvasDeep = IvoryCanvas,
    auroraCyan = Color(0xFF00BFA5).copy(alpha = 0.12f),
    auroraAmber = Color(0xFFFFA726).copy(alpha = 0.10f),
    auroraIndigo = Color(0xFF5C6BC0).copy(alpha = 0.10f),
    glassTop = Color(0xFFFFFFFF).copy(alpha = 0.96f),
    glassBottom = Color(0xFFEDF3FC).copy(alpha = 0.94f),
    specularRimStart = Color(0xFF00796B).copy(alpha = 0.28f),
    specularRimEnd = Color(0xFF9FB4D4).copy(alpha = 0.55f),
    dockFill = Color(0xFFFFFFFF).copy(alpha = 0.96f),
    dockBorder = Color(0xFF9FB5D6).copy(alpha = 0.78f),
    dockActivePill = Color(0xFF00796B).copy(alpha = 0.14f),
    gridMicroDot = Color(0xFF8AA2C4).copy(alpha = 0.24f),
    neonCyan = DeepCyan,
    neonMint = DeepMint,
    neonAmber = DeepAmber,
    neonCoral = DeepCoral,
    neonIndigo = DeepIndigo
)

val LocalRitavGlass = staticCompositionLocalOf { DarkGlassTokens }

/**
 * Automatically maps bright Dark-Mode neon accents to readable high-contrast jewel-neon tones
 * in Light Mode so green/cyan/amber labels never wash out on white backgrounds.
 */
fun Color.adaptiveForTheme(isDark: Boolean): Color {
    if (isDark) return this
    return when (this) {
        ElectricCyan -> DeepCyan
        VerifiedMint -> DeepMint
        SolarAmber -> DeepAmber
        BiolumCoral -> DeepCoral
        IndigoAura -> DeepIndigo
        else -> this
    }
}

@Composable
fun Color.readableAccent(): Color = adaptiveForTheme(LocalRitavGlass.current.isDark)

private val RitavDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = Color(0xFF03211E),
    primaryContainer = Color(0xFF0C4642),
    onPrimaryContainer = Color(0xFFB4FFF6),
    secondary = SolarAmber,
    onSecondary = Color(0xFF281700),
    secondaryContainer = Color(0xFF472F0A),
    onSecondaryContainer = Color(0xFFFFE5BA),
    tertiary = BiolumCoral,
    onTertiary = Color(0xFF2E0413),
    tertiaryContainer = Color(0xFF521329),
    onTertiaryContainer = Color(0xFFFFD0DF),
    background = ObsidianCanvas,
    onBackground = IceInk,
    surface = ObsidianSurface,
    onSurface = IceInk,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = SlateMuted,
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF223554),
    error = BiolumCoral,
    onError = Color(0xFF2E0413)
)

private val RitavLightColorScheme = lightColorScheme(
    primary = DeepCyan,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC2F3EC),
    onPrimaryContainer = Color(0xFF003630),
    secondary = DeepAmber,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE2B5),
    onSecondaryContainer = Color(0xFF381E00),
    tertiary = DeepCoral,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFD7E2),
    onTertiaryContainer = Color(0xFF400018),
    background = IvoryCanvas,
    onBackground = DeepInk,
    surface = IvorySurface,
    onSurface = DeepInk,
    surfaceVariant = IvoryCard,
    onSurfaceVariant = LightSlateMuted,
    outline = Color(0xFFA8BCD9),
    outlineVariant = Color(0xFFCEDAEF),
    error = DeepCoral,
    onError = Color.White
)

val SpaceGroteskFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold)
)

val PlusJakartaFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val JetBrainsMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

val RitavTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 23.sp,
        lineHeight = 29.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    titleSmall = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    ),
    labelSmall = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 10.sp,
        lineHeight = 13.sp
    )
)

val RitavShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

data class RitavThemeControllerState(
    val themeMode: ai.ritav.agiagent.data.AppThemeMode = ai.ritav.agiagent.data.AppThemeMode.SYSTEM,
    val isDarkActive: Boolean = true,
    val isFollowingSystem: Boolean = true
)

val LocalRitavThemeState = staticCompositionLocalOf { RitavThemeControllerState() }

/**
 * Adaptive Theme Provider that automatically syncs with the Android system Day/Night mode
 * by default (`AppThemeMode.SYSTEM`) and allows instant user override (`DARK` / `LIGHT`)
 * while guaranteeing high-contrast text and readable neon accents in both modes.
 */
@Composable
fun RitavThemeProvider(
    themeMode: ai.ritav.agiagent.data.AppThemeMode,
    content: @Composable (resolvedDarkTheme: Boolean) -> Unit
) {
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val resolvedDark = when (themeMode) {
        ai.ritav.agiagent.data.AppThemeMode.SYSTEM -> systemDark
        ai.ritav.agiagent.data.AppThemeMode.DARK -> true
        ai.ritav.agiagent.data.AppThemeMode.LIGHT -> false
    }
    val controllerState = RitavThemeControllerState(
        themeMode = themeMode,
        isDarkActive = resolvedDark,
        isFollowingSystem = themeMode == ai.ritav.agiagent.data.AppThemeMode.SYSTEM
    )
    CompositionLocalProvider(LocalRitavThemeState provides controllerState) {
        RitavTheme(darkTheme = resolvedDark) {
            content(resolvedDark)
        }
    }
}

@Composable
fun RitavTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val glass = if (darkTheme) DarkGlassTokens else LightGlassTokens
    val colors = if (darkTheme) RitavDarkColorScheme else RitavLightColorScheme
    CompositionLocalProvider(LocalRitavGlass provides glass) {
        MaterialTheme(
            colorScheme = colors,
            typography = RitavTypography,
            shapes = RitavShapes
        ) {
            // CRITICAL: Provide LocalContentColor so Text inside non-Surface containers
            // (Boxes, Columns, SpatialGlassCards) always has crisp contrast in Dark & Light modes!
            CompositionLocalProvider(
                LocalContentColor provides colors.onBackground,
                content = content
            )
        }
    }
}
