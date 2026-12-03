package com.snax1k.chekki.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

private val LocalChekkiColors = staticCompositionLocalOf { DarkChekkiColors }

@Composable
fun ChekkiTheme(theme: AppTheme = AppTheme.Orange, content: @Composable () -> Unit) {
    val palette = theme.palette
    CompositionLocalProvider(LocalChekkiColors provides palette.colors) {
        MaterialTheme(
            colorScheme = palette.material,
            typography = Typography,
            shapes = Shapes,
            content = content
        )
    }
}

object ChekkiTheme {
    /** Цвета групп, карточек, трекеров, категорий и приоритетов. */
    val colors: ChekkiColors
        @Composable
        @ReadOnlyComposable
        get() = LocalChekkiColors.current
}

/** Цвет значка или текста на поверхности. Исходный цвет остаётся в палитре и в базе. */
@Composable
internal fun surfaceAccent(color: Color): Color {
    val scheme = MaterialTheme.colorScheme
    val surface = scheme.surfaceContainerHighest
    return remember(color, surface) {
        if (surface.luminance() > 0.5f) color.onLightSurface(surface) else color
    }
}
