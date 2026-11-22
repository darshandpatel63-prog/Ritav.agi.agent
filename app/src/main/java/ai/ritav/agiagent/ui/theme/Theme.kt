package ai.ritav.agiagent.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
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

// Obsidian Spatial Atelier Palette (Pro-Max Dark)
val ObsidianCanvas = Color(0xFF050912)
val ObsidianSurface = Color(0xFF0C1424)
val ObsidianCard = Color(0xFF121D32)
val ObsidianOutline = Color(0xFF233654)
val ElectricCyan = Color(0xFF00F0D4)
val SolarAmber = Color(0xFFFFBC4B)
val BiolumCoral = Color(0xFFFF5A8A)
val VerifiedMint = Color(0xFF2EF2A8)
val IndigoAura = Color(0xFF5B7CFF)
val IceInk = Color(0xFFF0F6FF)
val SlateMuted = Color(0xFF8EA5C6)

// Architectural Ivory Light Palette (Pro-Max Light)
val IvoryCanvas = Color(0xFFF1F5FB)
val IvorySurface = Color(0xFFFFFFFF)
val IvoryCard = Color(0xFFE7EEF9)
val DeepCyan = Color(0xFF008575)
val DeepAmber = Color(0xFFC06E00)
val DeepInk = Color(0xFF0A1424)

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
    val gridMicroDot: Color
)

private val DarkGlassTokens = RitavGlassTokens(
    isDark = true,
    canvasDeep = ObsidianCanvas,
    auroraCyan = Color(0xFF00E5CC).copy(alpha = 0.14f),
    auroraAmber = Color(0xFFFFB547).copy(alpha = 0.09f),
    auroraIndigo = Color(0xFF4F6BFF).copy(alpha = 0.12f),
    glassTop = Color(0xFF182742).copy(alpha = 0.78f),
    glassBottom = Color(0xFF0B1323).copy(alpha = 0.88f),
    specularRimStart = Color(0xFF8CFBF0).copy(alpha = 0.34f),
    specularRimEnd = Color(0xFF1F3352).copy(alpha = 0.28f),
    dockFill = Color(0xFF0D1729).copy(alpha = 0.92f),
    dockBorder = Color(0xFF3A5882).copy(alpha = 0.45f),
    dockActivePill = Color(0xFF00F0D4).copy(alpha = 0.18f),
    gridMicroDot = Color(0xFF47648E).copy(alpha = 0.22f)
)

private val LightGlassTokens = RitavGlassTokens(
    isDark = false,
    canvasDeep = IvoryCanvas,
    auroraCyan = Color(0xFF00C7B1).copy(alpha = 0.11f),
    auroraAmber = Color(0xFFFFB547).copy(alpha = 0.09f),
    auroraIndigo = Color(0xFF4F6BFF).copy(alpha = 0.08f),
    glassTop = Color(0xFFFFFFFF).copy(alpha = 0.92f),
    glassBottom = Color(0xFFEAF1FC).copy(alpha = 0.88f),
    specularRimStart = Color(0xFFFFFFFF).copy(alpha = 0.95f),
    specularRimEnd = Color(0xFFAEBED8).copy(alpha = 0.55f),
    dockFill = Color(0xFFFFFFFF).copy(alpha = 0.94f),
    dockBorder = Color(0xFFBACBE4).copy(alpha = 0.70f),
    dockActivePill = Color(0xFF008575).copy(alpha = 0.14f),
    gridMicroDot = Color(0xFF8FA5C4).copy(alpha = 0.22f)
)

val LocalRitavGlass = staticCompositionLocalOf { DarkGlassTokens }

private val RitavDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = Color(0xFF03211E),
    primaryContainer = Color(0xFF0A3C3A),
    onPrimaryContainer = Color(0xFF9EFFF4),
    secondary = SolarAmber,
    onSecondary = Color(0xFF281700),
    secondaryContainer = Color(0xFF3E2908),
    onSecondaryContainer = Color(0xFFFFE1B0),
    tertiary = BiolumCoral,
    onTertiary = Color(0xFF2E0413),
    tertiaryContainer = Color(0xFF481024),
    onTertiaryContainer = Color(0xFFFFC4D6),
    background = ObsidianCanvas,
    onBackground = IceInk,
    surface = ObsidianSurface,
    onSurface = IceInk,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = SlateMuted,
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF1A2942),
    error = BiolumCoral,
    onError = Color(0xFF2E0413)
)

private val RitavLightColorScheme = lightColorScheme(
    primary = DeepCyan,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC5F7EF),
    onPrimaryContainer = Color(0xFF003731),
    secondary = DeepAmber,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE4BA),
    onSecondaryContainer = Color(0xFF351D00),
    tertiary = Color(0xFFC42758),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFD8E4),
    onTertiaryContainer = Color(0xFF3E0018),
    background = IvoryCanvas,
    onBackground = DeepInk,
    surface = IvorySurface,
    onSurface = DeepInk,
    surfaceVariant = IvoryCard,
    onSurfaceVariant = Color(0xFF43556F),
    outline = Color(0xFFB8C7DF),
    outlineVariant = Color(0xFFD5E0EF),
    error = Color(0xFFBA1A3A),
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

@Composable
fun RitavTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val glass = if (darkTheme) DarkGlassTokens else LightGlassTokens
    CompositionLocalProvider(LocalRitavGlass provides glass) {
        MaterialTheme(
            colorScheme = if (darkTheme) RitavDarkColorScheme else RitavLightColorScheme,
            typography = RitavTypography,
            shapes = RitavShapes,
            content = content
        )
    }
}
