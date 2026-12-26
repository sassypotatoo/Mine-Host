package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

/** Recovered Anvil fonts: Space Grotesk for UI display/body, Noto Sans Bold for nav labels. */
val AnvilSpaceGrotesk = FontFamily(
    Font(R.font.space_grotesk_regular, FontWeight.Normal),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
)

val AnvilNotoSansBold = FontFamily(
    Font(R.font.noto_sans_bold, FontWeight.Bold),
)

object AnvilTextStyles {
    val Hero = TextStyle(
        fontFamily = AnvilSpaceGrotesk,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.56).sp,
    )
    val HeroSubtitle = TextStyle(
        fontFamily = AnvilSpaceGrotesk,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 18.sp,
    )
    val ScreenTitle = TextStyle(
        fontFamily = AnvilSpaceGrotesk,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
    )
    val ToolbarTitle = TextStyle(
        fontFamily = AnvilSpaceGrotesk,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    )
    val CardTitle = TextStyle(
        fontFamily = AnvilSpaceGrotesk,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    )
    val SectionLabel = TextStyle(
        fontFamily = AnvilSpaceGrotesk,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.72.sp,
    )
    val Body = TextStyle(
        fontFamily = AnvilSpaceGrotesk,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    )
    val BodySmall = TextStyle(
        fontFamily = AnvilSpaceGrotesk,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    )
    val Button = TextStyle(
        fontFamily = AnvilSpaceGrotesk,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 20.sp,
    )
    val NavLabel = TextStyle(
        fontFamily = AnvilNotoSansBold,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        lineHeight = 12.sp,
    )
}

val AnvilTypography = Typography(
    displayLarge = AnvilTextStyles.Hero.copy(fontSize = 36.sp, lineHeight = 40.sp),
    displayMedium = AnvilTextStyles.Hero,
    displaySmall = AnvilTextStyles.ScreenTitle,
    headlineLarge = AnvilTextStyles.Hero,
    headlineMedium = AnvilTextStyles.ScreenTitle,
    headlineSmall = AnvilTextStyles.ToolbarTitle.copy(fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = AnvilTextStyles.ToolbarTitle,
    titleMedium = AnvilTextStyles.CardTitle.copy(fontSize = 18.sp, lineHeight = 24.sp),
    titleSmall = AnvilTextStyles.CardTitle,
    bodyLarge = AnvilTextStyles.HeroSubtitle,
    bodyMedium = AnvilTextStyles.Body,
    bodySmall = AnvilTextStyles.BodySmall,
    labelLarge = AnvilTextStyles.Button.copy(fontSize = 13.sp, lineHeight = 17.sp),
    labelMedium = AnvilTextStyles.SectionLabel,
    labelSmall = AnvilTextStyles.NavLabel,
)

// Kept as the existing symbol for untouched call sites.
val Typography = AnvilTypography
