package com.sumitburad.expensetracker.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val IncomeGreen = Color(0xFF2E7D32)
val ExpenseRed = Color(0xFFC62828)

private val Light = lightColorScheme(
    primary = Color(0xFF1B5E20),
    secondary = Color(0xFF00695C),
    tertiary = Color(0xFF6D4C41),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF81C784),
    secondary = Color(0xFF80CBC4),
    tertiary = Color(0xFFBCAAA4),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
