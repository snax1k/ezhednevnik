package com.snax1k.chekki.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PalettesTest {
    @Test
    fun кодыТемСтабильныИНеизвестныйКодВозвращаетОранжевую() {
        assertEquals(listOf("orange", "blue", "pink", "violet"), AppTheme.entries.map { it.key })
        for (theme in AppTheme.entries) assertEquals(theme, AppTheme.fromKey(theme.key))
        assertEquals(AppTheme.Orange, AppTheme.fromKey(null))
        assertEquals(AppTheme.Orange, AppTheme.fromKey("old-value"))
    }

    @Test
    fun текстИУправлениеВНовыхТемахКонтрастны() {
        for (theme in listOf(AppTheme.Blue, AppTheme.Pink, AppTheme.Violet)) {
            val (scheme, colors) = theme.palette
            assertContrast(scheme.onSurface, scheme.background)
            assertContrast(scheme.onSurfaceVariant, scheme.surfaceContainerHigh)
            assertContrast(scheme.primary, scheme.surfaceContainerHigh)
            assertContrast(scheme.onPrimary, scheme.primary)
            assertContrast(scheme.onPrimaryContainer, scheme.primaryContainer)
            assertContrast(colors.onTaskDone, colors.taskDone)
            assertContrast(colors.onFab, colors.fabGradientStart)
            assertContrast(colors.onFab, colors.fabGradientEnd)
            for (card in listOf(colors.today, colors.overdue)) {
                assertContrast(card.content, card.gradientStart)
                assertContrast(card.contentSecondary, card.gradientStart)
                assertContrast(card.content, card.gradientEnd)
                assertContrast(card.contentSecondary, card.gradientEnd)
            }
            for (tracker in colors.habits) assertContrast(tracker.content, tracker.fill)
        }
    }

    @Test
    fun светлаяТемаДелаетЦветаКатегорийРазличимымиНаПодложке() {
        val pink = AppTheme.Pink.palette
        val surface = pink.material.surfaceContainerHigh
        for (color in pink.colors.categories + Color.White) assertContrast(color.onLightSurface(surface), surface)
        assertEquals(Color.Black, Color.Black.onLightSurface(surface))
        assertEquals(AppTheme.Orange.palette.colors.categories, pink.colors.categories)
    }

    private fun assertContrast(content: Color, background: Color) {
        val lighter = maxOf(content.luminance(), background.luminance())
        val darker = minOf(content.luminance(), background.luminance())
        val ratio = (lighter + 0.05f) / (darker + 0.05f)
        assertTrue("Контраст $ratio для $content на $background", ratio >= 4.5f)
    }
}
