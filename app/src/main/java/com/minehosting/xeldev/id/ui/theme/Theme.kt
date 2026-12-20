package com.minehosting.xeldev.id.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF2E9E5B), secondary = Color(0xFF00A8C6),
    background = Color(0xFFF6F8F7), surface = Color(0xFFFFFFFF), surfaceVariant = Color(0xFFE6ECE9)
)
private val Dark = darkColorScheme(
    primary = Color(0xFF3DDC84), secondary = Color(0xFF4DD0E1),
    background = Color(0xFF0F1412), surface = Color(0xFF161D1A), surfaceVariant = Color(0xFF212A26)
)

/** mode: "SYSTEM" | "LIGHT" | "DARK" */
@Composable
fun MinehostTheme(mode: String = "SYSTEM", content: @Composable () -> Unit) {
    val dark = when (mode) { "LIGHT" -> false; "DARK" -> true; else -> isSystemInDarkTheme() }
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
