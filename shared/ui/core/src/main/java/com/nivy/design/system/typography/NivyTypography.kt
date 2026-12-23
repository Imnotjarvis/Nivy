package com.nivy.design.system.typography

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nivy.ui.R

// Nivy sets everything, text and numbers alike, in JetBrains Mono, each weight a step or two
// lighter than its name: Black draws Bold, ExtraBold and Bold draw SemiBold, SemiBold draws
// Medium, Medium draws Regular. Headings stay heavier than text, at a quieter volume, wherever a
// weight is asked for.
private val JetBrainsMono = FontFamily(
    Font(R.font.jetbrainsmono_regular, FontWeight.Normal),
    Font(R.font.jetbrainsmono_regular, FontWeight.Medium),
    Font(R.font.jetbrainsmono_medium, FontWeight.SemiBold),
    Font(R.font.jetbrainsmono_semibold, FontWeight.Bold),
    Font(R.font.jetbrainsmono_semibold, FontWeight.ExtraBold),
    Font(R.font.jetbrainsmono_bold, FontWeight.Black),
)

private fun mono(weight: FontWeight, size: TextUnit) = TextStyle(
    fontFamily = JetBrainsMono,
    fontWeight = weight,
    fontSize = size,
    lineHeight = LineHeights[size] ?: FontLine,
    // Every line that tall, the first and the last too, its text in the middle.
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    // JetBrains Mono is made for code: left on, "->" or "--" typed in a note is drawn as one symbol.
    fontFeatureSettings = "'calt' 0",
)

// The sizes that text runs on in have lines on the 4 dp grid. A bigger one, a title's or a figure's,
// has the font's own line, said here so that a Material part, which lays its style over bodyLarge's,
// doesn't take that one's.
private val LineHeights = mapOf(12.sp to 16.sp, 14.sp to 20.sp, 16.sp to 24.sp)
private val FontLine = 1.32.em

private fun TextStyle.asNumber(weight: FontWeight) = copy(fontWeight = weight)

// The five Nivy styles map to the Material3 roles below. The other roles, which Material
// components use on their own (button labels, dialog titles, ...), are JetBrains Mono too, at
// Material's default sizes.
val NivyTypography = Typography(
    displayLarge = mono(FontWeight.Black, 57.sp),
    displayMedium = mono(FontWeight.Black, 45.sp),
    displaySmall = mono(FontWeight.Black, 36.sp),
    headlineLarge = mono(FontWeight.Black, 40.sp),
    headlineMedium = mono(FontWeight.ExtraBold, 32.sp),
    headlineSmall = mono(FontWeight.ExtraBold, 24.sp),
    titleLarge = mono(FontWeight.Bold, 20.sp),
    titleMedium = mono(FontWeight.Bold, 16.sp),
    titleSmall = mono(FontWeight.Bold, 14.sp),
    bodyLarge = mono(FontWeight.Medium, 16.sp),
    bodyMedium = mono(FontWeight.Medium, 14.sp),
    bodySmall = mono(FontWeight.Medium, 12.sp),
    labelLarge = mono(FontWeight.Bold, 14.sp),
    labelMedium = mono(FontWeight.ExtraBold, 12.sp),
    labelSmall = mono(FontWeight.ExtraBold, 12.sp),
)

// The Nivy roles in the weights numbers use.
val Typography.numberHeadlineLarge: TextStyle get() = headlineLarge.asNumber(FontWeight.Bold)
val Typography.numberHeadlineMedium: TextStyle get() = headlineMedium.asNumber(FontWeight.Bold)
val Typography.numberTitleLarge: TextStyle get() = titleLarge.asNumber(FontWeight.Bold)
val Typography.numberBodyLarge: TextStyle get() = bodyLarge.asNumber(FontWeight.Normal)
val Typography.numberLabelMedium: TextStyle get() = labelMedium.asNumber(FontWeight.Bold)
