package com.lifebalance.app.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.lifebalance.app.data.PlanRepository

val LifeBalanceLightColors = lightColorScheme(
    primary = Color(0xFF0F766E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCCFBF1),
    onPrimaryContainer = Color(0xFF042F2E),
    secondary = Color(0xFF0369A1),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF082F49),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF475569)
)

val LifeBalanceDarkColors = darkColorScheme(
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF042F2E),
    primaryContainer = Color(0xFF115E59),
    onPrimaryContainer = Color(0xFFCCFBF1),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF082F49),
    secondaryContainer = Color(0xFF075985),
    onSecondaryContainer = Color(0xFFE0F2FE),
    background = Color(0xFF0B1120),
    onBackground = Color(0xFFE2E8F0),
    surface = Color(0xFF111827),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFFCBD5E1)
)

@Composable
fun resolveIsDarkTheme(themeMode: String): Boolean {
    return when (themeMode) {
        PlanRepository.THEME_DARK -> true
        PlanRepository.THEME_LIGHT -> false
        else -> isSystemInDarkTheme()
    }
}

@Composable
fun LifeBalanceTheme(
    themeMode: String,
    content: @Composable () -> Unit
) {
    val darkTheme = resolveIsDarkTheme(themeMode)
    val colorScheme = if (darkTheme) LifeBalanceDarkColors else LifeBalanceLightColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}

fun scheduleTagColor(tag: String, isDark: Boolean): Color {
    return if (isDark) {
        when (tag) {
            "email" -> Color(0xFF38BDF8)
            "workout" -> Color(0xFF2DD4BF)
            "social" -> Color(0xFFC084FC)
            "meal" -> Color(0xFFFBBF24)
            "hobby" -> Color(0xFFF472B6)
            "sleep" -> Color(0xFF94A3B8)
            else -> Color(0xFFCBD5E1)
        }
    } else {
        when (tag) {
            "email" -> Color(0xFF0369A1)
            "workout" -> Color(0xFF0F766E)
            "social" -> Color(0xFF9333EA)
            "meal" -> Color(0xFFD97706)
            "hobby" -> Color(0xFFDB2777)
            "sleep" -> Color(0xFF334155)
            else -> Color(0xFF475569)
        }
    }
}

fun discoverCategoryColor(category: String, isDark: Boolean): Color {
    return if (isDark) {
        when (category) {
            "buffet" -> Color(0xFFFB923C)
            "hotel_buffet" -> Color(0xFFFBBF24)
            "rooftop" -> Color(0xFFC084FC)
            "cafe" -> Color(0xFF2DD4BF)
            "dinner" -> Color(0xFFF472B6)
            "event" -> Color(0xFF38BDF8)
            "workshop" -> Color(0xFFA3E635)
            "volunteer" -> Color(0xFF34D399)
            "cruise" -> Color(0xFF60A5FA)
            else -> Color(0xFFCBD5E1)
        }
    } else {
        when (category) {
            "buffet" -> Color(0xFFEA580C)
            "hotel_buffet" -> Color(0xFFB45309)
            "rooftop" -> Color(0xFF7E22CE)
            "cafe" -> Color(0xFF0F766E)
            "dinner" -> Color(0xFFBE185D)
            "event" -> Color(0xFF0369A1)
            "workshop" -> Color(0xFF4D7C0F)
            "volunteer" -> Color(0xFF047857)
            "cruise" -> Color(0xFF1D4ED8)
            else -> Color(0xFF475569)
        }
    }
}
