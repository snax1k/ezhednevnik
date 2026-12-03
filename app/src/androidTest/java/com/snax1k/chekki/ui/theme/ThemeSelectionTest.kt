package com.snax1k.chekki.ui.theme

import androidx.core.view.WindowCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import com.snax1k.chekki.ChekkiApplication
import com.snax1k.chekki.MainActivity
import com.snax1k.chekki.R
import com.snax1k.chekki.ui.VisibleUi
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemeSelectionTest {
    @get:Rule val activity = ActivityScenarioRule(MainActivity::class.java)

    @Test
    fun переключениеЧетырёхТемИВосстановлениеПослеПересоздания() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val settings = (context.applicationContext as ChekkiApplication).container.themeSettings
        val previous = settings.theme.value
        val ui = VisibleUi()
        try {
            openPicker(ui)
            for (theme in AppTheme.entries.filter { it != previous } + previous) {
                ui.click(theme.title)
                ui.requireSelected(theme.title)
                activity.scenario.onActivity { screen ->
                    assertEquals(theme, settings.theme.value)
                    val controller = WindowCompat.getInsetsController(screen.window, screen.window.decorView)
                    assertEquals(theme.isLight, controller.isAppearanceLightStatusBars)
                    assertEquals(theme.isLight, controller.isAppearanceLightNavigationBars)
                }
            }
            if (previous != AppTheme.Pink) ui.click(R.string.theme_pink)
            ui.requireSelected(R.string.theme_pink)
            ui.click(R.string.action_done)
            assertEquals(AppTheme.Pink, ThemeSettings(context).theme.value)
            activity.scenario.recreate()
            openPicker(ui)
            ui.requireSelected(R.string.theme_pink)
        } finally {
            activity.scenario.onActivity { settings.select(previous) }
        }
    }

    private fun openPicker(ui: VisibleUi) {
        ui.click(R.string.main_menu)
        ui.click(R.string.menu_theme)
    }
}
