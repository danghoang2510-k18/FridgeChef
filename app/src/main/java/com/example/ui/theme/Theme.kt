package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

// Palette (same values as res/values/colors.xml and the design/ mockups)
object BepColors {
    val BackgroundWarm = Color(0xFFFFF5EB)
    val Background = Color(0xFFFCF9F8)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceContainerLow = Color(0xFFF6F3F2)
    val SurfaceContainer = Color(0xFFF0EDED)
    val SurfaceContainerHigh = Color(0xFFEAE7E7)

    val Primary = Color(0xFFA23F09)
    val PrimaryContainer = Color(0xFFF47C45)
    val PrimaryDark = Color(0xFFDC6334)
    val PrimaryFixed = Color(0xFFFFDBCD)

    val Secondary = Color(0xFF366945)
    val SecondaryLight = Color(0xFFE7F0E5)
    val SecondaryContainer = Color(0xFFB5EDC0)

    val Tertiary = Color(0xFF845400)
    val TertiaryContainer = Color(0xFFD4902A)
    val TertiaryFixed = Color(0xFFFFDDB6)

    val TextPrimary = Color(0xFF242424)
    val OnSurface = Color(0xFF1B1C1C)
    val OnSurfaceVariant = Color(0xFF57423A)
    val TextSecondary = Color(0xFF777777)
    val BorderSubtle = Color(0xFFEAE3DC)

    val Success = Color(0xFF36865A)
    val Warning = Color(0xFFE9A23B)
    val Error = Color(0xFFD9534F)
    val ErrorContainer = Color(0xFFFFDAD6)
}

private val BepColorScheme = lightColorScheme(
    primary = BepColors.Primary,
    onPrimary = Color.White,
    primaryContainer = BepColors.PrimaryContainer,
    onPrimaryContainer = Color.White,
    secondary = BepColors.Secondary,
    onSecondary = Color.White,
    secondaryContainer = BepColors.SecondaryContainer,
    onSecondaryContainer = BepColors.Secondary,
    tertiary = BepColors.Tertiary,
    background = BepColors.Background,
    onBackground = BepColors.OnSurface,
    surface = BepColors.Surface,
    onSurface = BepColors.OnSurface,
    surfaceVariant = BepColors.SurfaceContainerLow,
    onSurfaceVariant = BepColors.OnSurfaceVariant,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = BepColors.SurfaceContainerLow,
    surfaceContainer = BepColors.SurfaceContainer,
    surfaceContainerHigh = BepColors.SurfaceContainerHigh,
    outline = BepColors.BorderSubtle,
    outlineVariant = BepColors.BorderSubtle,
    error = BepColors.Error,
    errorContainer = BepColors.ErrorContainer
)

// Full Vietnamese glyph coverage, bundled locally with a real font file for each weight.
val BeVietnamPro = FontFamily(
    Font(R.font.be_vietnam_pro_regular, FontWeight.Normal),
    Font(R.font.be_vietnam_pro_medium, FontWeight.Medium),
    Font(R.font.be_vietnam_pro_semibold, FontWeight.SemiBold),
    Font(R.font.be_vietnam_pro_bold, FontWeight.Bold),
    Font(R.font.be_vietnam_pro_extrabold, FontWeight.ExtraBold)
)

private val BepTypography = Typography().run {
    fun TextStyle.vietnamese() = copy(fontFamily = BeVietnamPro)
    Typography(
        displayLarge = displayLarge.vietnamese(),
        displayMedium = displayMedium.vietnamese(),
        displaySmall = displaySmall.vietnamese(),
        headlineLarge = headlineLarge.vietnamese().copy(fontWeight = FontWeight.ExtraBold),
        headlineMedium = headlineMedium.vietnamese().copy(fontWeight = FontWeight.Bold, fontSize = 26.sp),
        headlineSmall = headlineSmall.vietnamese().copy(fontWeight = FontWeight.Bold, fontSize = 22.sp),
        titleLarge = titleLarge.vietnamese().copy(fontWeight = FontWeight.Bold, fontSize = 20.sp),
        titleMedium = titleMedium.vietnamese().copy(fontWeight = FontWeight.SemiBold),
        titleSmall = titleSmall.vietnamese().copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = bodyLarge.vietnamese(),
        bodyMedium = bodyMedium.vietnamese(),
        bodySmall = bodySmall.vietnamese(),
        labelLarge = labelLarge.vietnamese().copy(fontWeight = FontWeight.SemiBold),
        labelMedium = labelMedium.vietnamese(),
        labelSmall = labelSmall.vietnamese()
    )
}

private val BepShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BepTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BepColorScheme,
        typography = BepTypography,
        shapes = BepShapes,
        content = content
    )
}
