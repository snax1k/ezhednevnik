package com.snax1k.chekki

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.snax1k.chekki.ui.navigation.ChekkiApp
import com.snax1k.chekki.ui.theme.AppTheme
import com.snax1k.chekki.ui.theme.ChekkiTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = (application as ChekkiApplication).container.themeSettings
        val transparent = android.graphics.Color.TRANSPARENT
        val initialTheme = settings.theme.value
        enableEdgeToEdge(
            statusBarStyle = systemBarStyle(initialTheme, transparent),
            navigationBarStyle = systemBarStyle(initialTheme, transparent)
        )
        setContent {
            val theme by settings.theme.collectAsStateWithLifecycle()
            LaunchedEffect(theme) {
                val insets = WindowCompat.getInsetsController(window, window.decorView)
                insets.isAppearanceLightStatusBars = theme.isLight
                insets.isAppearanceLightNavigationBars = theme.isLight
            }
            ChekkiTheme(theme) {
                ChekkiApp(theme, settings::select)
            }
        }
    }

    private fun systemBarStyle(theme: AppTheme, scrim: Int): SystemBarStyle =
        if (theme.isLight) SystemBarStyle.light(scrim, scrim) else SystemBarStyle.dark(scrim)

    override fun onStart() {
        super.onStart()
        // Проверка обновления — только при открытом приложении, не чаще раза в 6 часов
        (application as ChekkiApplication).container.updateManager.onAppStart()
        // Новый день мог принести новый сезон: маскот в меню — сразу, иконка — при выходе
        (application as ChekkiApplication).container.seasonalIcon.refresh()
    }

    override fun onStop() {
        super.onStop()
        // Сезонную иконку меняем, когда экран уже не виден: некоторые лаунчеры при смене входа закрывают приложение
        if (!isChangingConfigurations) (application as ChekkiApplication).container.seasonalIcon.applyToLauncher()
    }

    override fun onResume() {
        super.onResume()
        // Вернулись из настроек, где разрешили установку обновлений, — продолжаем
        (application as ChekkiApplication).container.updateManager.onResume()
    }
}
