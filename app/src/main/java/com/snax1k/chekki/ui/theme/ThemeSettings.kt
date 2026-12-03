package com.snax1k.chekki.ui.theme

import android.content.Context
import androidx.annotation.StringRes
import androidx.core.content.edit
import com.snax1k.chekki.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppTheme(val key: String, @param:StringRes val title: Int, val isLight: Boolean = false) {
    Orange("orange", R.string.theme_orange),
    Blue("blue", R.string.theme_blue),
    Pink("pink", R.string.theme_pink, isLight = true),
    Violet("violet", R.string.theme_violet);

    companion object {
        fun fromKey(key: String?): AppTheme = entries.firstOrNull { it.key == key } ?: Orange
    }
}

class ThemeSettings(context: Context) {
    private val preferences = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    private val selectedTheme = MutableStateFlow(AppTheme.fromKey(preferences.getString("theme", null)))
    val theme = selectedTheme.asStateFlow()

    fun select(theme: AppTheme) {
        if (selectedTheme.value == theme) return
        preferences.edit { putString("theme", theme.key) }
        selectedTheme.value = theme
    }
}
