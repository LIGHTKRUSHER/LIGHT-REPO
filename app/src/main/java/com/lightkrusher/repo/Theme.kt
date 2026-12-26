package com.lightkrusher.repo

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val RepoBg = Color(0xFF05070D)
val RepoBgTop = Color(0xFF071322)
val RepoCard = Color(0xFF0C1525)
val RepoCardHigh = Color(0xFF101C31)
val RepoSurfaceVariant = Color(0xFF111D31)
val RepoOutline = Color(0xFF22324C)
val RepoOutlineSoft = Color(0xFF1A273D)
val RepoText = Color(0xFFEEF6FF)
val RepoTextSoft = Color(0xFFC7D7EC)
val RepoMuted = Color(0xFF8EA4C2)
val RepoCyan = Color(0xFF22D3EE)
val RepoCyanBright = Color(0xFF67E8F9)
val RepoGreen = Color(0xFF34D399)
val RepoPurple = Color(0xFF8B8CFF)
val RepoAmber = Color(0xFFFBBF24)
val RepoDanger = Color(0xFFFF6B81)
val RepoInk = Color(0xFF031218)

val AccentPalette: List<List<Color>> = listOf(
    listOf(Color(0xFF0B3B4A), Color(0xFF22D3EE)),
    listOf(Color(0xFF211F52), Color(0xFF8B8CFF)),
    listOf(Color(0xFF123A32), Color(0xFF34D399)),
    listOf(Color(0xFF3D2D12), Color(0xFFFBBF24)),
    listOf(Color(0xFF321D49), Color(0xFFC084FC)),
)

private val RepoScheme = darkColorScheme(
    primary = RepoCyan,
    onPrimary = RepoInk,
    primaryContainer = Color(0xFF0B3B47),
    onPrimaryContainer = Color(0xFFB6F3FF),
    secondary = RepoPurple,
    onSecondary = Color(0xFF0B0B2A),
    tertiary = RepoGreen,
    onTertiary = Color(0xFF04211A),
    background = RepoBg,
    onBackground = RepoText,
    surface = RepoCard,
    onSurface = RepoText,
    surfaceVariant = RepoSurfaceVariant,
    onSurfaceVariant = RepoMuted,
    outline = RepoOutline,
    error = RepoDanger,
    onError = Color(0xFF2B0710),
)

private val RepoTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 27.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 19.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Bold,
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleSmall = TextStyle(
        fontSize = 13.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    labelMedium = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelSmall = TextStyle(
        fontSize = 10.sp,
        lineHeight = 13.sp,
        fontWeight = FontWeight.Medium,
    ),
)

@Composable
fun LightRepoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RepoScheme,
        typography = RepoTypography,
        content = content,
    )
}
