package com.nivy.design.system.colors

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

// Income's green and expenses' red: on light backgrounds a deep green and a deep crimson, at 4.7:1
// and 7.8:1 and more; on dark ones soft tints of them, at 7.8:1 and 5:1 and more. Calm as they
// are, they stay apart for red-green colorblind readers (OKLab ΔE ×100 9.8 on light themes and
// 9.9 on dark ones, simulated), as charts need. Both keep their color in minimal colors.
private val GreenOnLight = Color(0xFF0C785D)
private val RedOnLight = Color(0xFF892122)
private val GreenOnDark = Color(0xFF7BD3AF)
private val RedOnDark = Color(0xFFD98579)

/** Income's green, for amounts and marks on [background]. */
fun incomeGreen(background: Color): Color = if (isDarkColor(background)) GreenOnDark else GreenOnLight

/** Expenses' red, for amounts and marks on [background]. */
fun expenseRed(background: Color): Color = if (isDarkColor(background)) RedOnDark else RedOnLight

/**
 * The red of what deletes: expenses' red on the theme's surface, so that a theme has one red. On a
 * light theme the deep red gives a delete button's white icon 8.7:1; on a dark one its icon turns
 * black on the soft red.
 */
@Composable
@ReadOnlyComposable
fun deleteRed(): Color = expenseRed(MaterialTheme.colorScheme.surface)
