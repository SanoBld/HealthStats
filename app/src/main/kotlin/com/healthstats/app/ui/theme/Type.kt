@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.healthstats.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.healthstats.app.R

/** Google Sans Flex (variable) at a given cut: weight, width and roundness, as in LastStats. */
private fun flex(weight: FontWeight, axis: Int, width: Float = 100f, round: Float = 0f) = Font(
    R.font.google_sans_flex,
    weight,
    variationSettings = FontVariation.Settings(
        FontVariation.weight(axis),
        FontVariation.width(width),
        FontVariation.Setting("ROND", round),
    ),
)

val AppFont = FontFamily(
    flex(FontWeight.Normal, 400),
    flex(FontWeight.Medium, 500),
    flex(FontWeight.SemiBold, 600),
    flex(FontWeight.Bold, 700),
    flex(FontWeight.ExtraBold, 800),
)

/** Wide, black and slightly rounded: big titles and numbers. */
private val DisplayFont = FontFamily(flex(FontWeight.Bold, 900, 112.5f, 35f), flex(FontWeight.ExtraBold, 900, 112.5f, 35f))

/** A bit narrower: page and section titles. */
private val HeadlineFont = FontFamily(
    flex(FontWeight.Bold, 780, 106f, 60f),
    flex(FontWeight.ExtraBold, 820, 106f, 60f),
    flex(FontWeight.SemiBold, 700, 106f, 60f),
)

private val d = Typography()
private fun TextStyle.f(family: FontFamily, weight: FontWeight? = null) =
    copy(fontFamily = family, fontWeight = weight ?: fontWeight)

val AppTypography = Typography(
    displayLarge = d.displayLarge.f(DisplayFont, FontWeight.Bold),
    displayMedium = d.displayMedium.f(DisplayFont, FontWeight.Bold),
    displaySmall = d.displaySmall.f(DisplayFont, FontWeight.Bold),
    headlineLarge = d.headlineLarge.f(HeadlineFont, FontWeight.Bold),
    headlineMedium = d.headlineMedium.f(HeadlineFont, FontWeight.Bold),
    headlineSmall = d.headlineSmall.f(HeadlineFont, FontWeight.Bold),
    titleLarge = d.titleLarge.f(AppFont, FontWeight.SemiBold),
    titleMedium = d.titleMedium.f(AppFont, FontWeight.SemiBold),
    titleSmall = d.titleSmall.f(AppFont, FontWeight.SemiBold),
    bodyLarge = d.bodyLarge.f(AppFont),
    bodyMedium = d.bodyMedium.f(AppFont),
    bodySmall = d.bodySmall.f(AppFont),
    labelLarge = d.labelLarge.f(AppFont),
    labelMedium = d.labelMedium.f(AppFont),
    labelSmall = d.labelSmall.f(AppFont),
)

/** Heavier styles for titles and big numbers (same idea as Material 3 "emphasized" styles). */
val Typography.strongDisplaySmall: TextStyle get() = displaySmall.copy(fontWeight = FontWeight.ExtraBold)
val Typography.strongHeadlineLarge: TextStyle get() = headlineLarge.copy(fontWeight = FontWeight.ExtraBold)
val Typography.strongHeadlineSmall: TextStyle get() = headlineSmall.copy(fontWeight = FontWeight.ExtraBold)
val Typography.strongTitleLarge: TextStyle get() = titleLarge.copy(fontWeight = FontWeight.Bold)
val Typography.strongTitleMedium: TextStyle get() = titleMedium.copy(fontWeight = FontWeight.Bold)
