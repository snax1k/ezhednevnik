package com.snax1k.chekki.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

internal data class ThemePalette(val material: ColorScheme, val colors: ChekkiColors)

internal val AppTheme.palette: ThemePalette
    get() = when (this) {
        AppTheme.Orange -> OrangePalette
        AppTheme.Blue -> BluePalette
        AppTheme.Pink -> PinkPalette
        AppTheme.Violet -> VioletPalette
    }

private val OrangePalette = ThemePalette(DarkColorScheme, DarkChekkiColors)

private val BlueMaterial = materialPalette(
    light = false,
    background = Color(0xFF0A1423),
    surface = Color(0xFF142940),
    raised = Color(0xFF1D3550),
    text = Color(0xFFF0F7FF),
    secondaryText = Color(0xFFA8C1D8),
    accent = Color(0xFF5DE0F1),
    onAccent = Color(0xFF08232D),
    inverseAccent = Color(0xFF005564),
    border = Color(0xFF6D88A1)
)
private val BluePalette = ThemePalette(
    BlueMaterial,
    DarkChekkiColors.copy(
        noDate = group(0xFF46BACE, 0xFFA2F0FA),
        tomorrow = group(0xFF4A9DED, 0xFF9EDFFF),
        thisWeek = group(0xFF5888D0, 0xFFABCFFC),
        thisMonth = group(0xFF8173E8, 0xFFD4C8FF),
        later = group(0xFF347BBF, 0xFFA1DBFF),
        done = group(0xFF6BA4B6, 0xFFC5E9F2),
        overdue = highlight(0xFF225D92, 0xFF1C3769, 0xFFF4FAFF, 0xFFDCEFFF),
        today = highlight(0xFF146677, 0xFF14435F, 0xFFF0FEFF, 0xFFC2F5FB),
        todayProgressTrack = Color(0xFF9BE5F3).copy(alpha = 0.30f),
        fabGradientStart = Color(0xFF5EE5F5),
        fabGradientEnd = Color(0xFF00BCD9),
        fabShadow = Color(0xFF00BCD9).copy(alpha = 0.36f),
        onFab = BlueMaterial.onPrimary,
        habits = listOf(
            tracker(0xFF107296), tracker(0xFF365AB5), tracker(0xFF0B6D75), tracker(0xFF60DBEC, 0xFF0A2430),
            tracker(0xFF5446AA), tracker(0xFF6250A4), tracker(0xFF15647C), tracker(0xFF598BBF, 0xFF071F36)
        ),
        taskDone = Color(0xFF6FDCCB),
        onTaskDone = BlueMaterial.onPrimary,
        taskDoneTitle = BlueMaterial.onSurfaceVariant,
        textPlaceholder = BlueMaterial.onSurfaceVariant,
        calendarWeekend = Color(0xFFBEAAE9)
    )
)

private val PinkMaterial = materialPalette(
    light = true,
    background = Color(0xFFFFEEF5),
    surface = Color(0xFFFCE1ED),
    raised = Color(0xFFF5D2E5),
    text = Color(0xFF39182D),
    secondaryText = Color(0xFF714459),
    accent = Color(0xFF9F1858),
    onAccent = Color(0xFFFFF6FA),
    inverseAccent = Color(0xFFFFA9D0),
    border = Color(0xFF91617A)
)
private val PinkPalette = ThemePalette(
    PinkMaterial,
    DarkChekkiColors.copy(
        noDate = group(0xFFBD785F, 0xFF763C33),
        tomorrow = group(0xFFE474A4, 0xFF941848),
        thisWeek = group(0xFFBD84DF, 0xFF6D297C),
        thisMonth = group(0xFFDC76C9, 0xFF8C2167),
        later = group(0xFFE65AA6, 0xFF8F1554),
        done = group(0xFFBA7DB1, 0xFF603153),
        overdue = highlight(0xFFFFCCDE, 0xFFF3B5E4, 0xFF7C0D3C, 0xFF61203C, 0xFFD6498B),
        today = highlight(0xFFFAC9E0, 0xFFFFD6E4, 0xFF78163E, 0xFF65213F, 0xFFDA5E91),
        todayProgressTrack = Color(0xFFAD2860).copy(alpha = 0.23f),
        fabGradientStart = Color(0xFFFF8CBD),
        fabGradientEnd = Color(0xFFF64B99),
        fabShadow = Color(0xFFC43170).copy(alpha = 0.30f),
        onFab = Color(0xFF4C0B2C),
        floatingShadow = Color(0xFF7C3559).copy(alpha = 0.24f),
        habits = listOf(
            tracker(0xFFF4AECD, 0xFF591535), tracker(0xFFD7B5F1, 0xFF482060),
            tracker(0xFFB9C9E9, 0xFF25395B), tracker(0xFFF4BFC4, 0xFF602535),
            tracker(0xFFEF9DCE, 0xFF581742), tracker(0xFFD6C7E9, 0xFF493069),
            tracker(0xFFC7DDCC, 0xFF28533D), tracker(0xFFF2CFB1, 0xFF563522)
        ),
        trackerRing = Color(0xFF8A2456),
        trackerRingTrack = Color(0xFF8A2456).copy(alpha = 0.20f),
        priorityHigh = Color(0xFFA42C45),
        priorityMedium = Color(0xFF794313),
        priorityLow = Color(0xFF4D4790),
        taskDone = Color(0xFF8E2057),
        onTaskDone = Color(0xFFFFF4FA),
        taskDoneTitle = PinkMaterial.onSurfaceVariant,
        textPlaceholder = PinkMaterial.onSurfaceVariant,
        swipePostpone = Color(0xFFF2BE9D),
        swipeDelete = Color(0xFFF397AE),
        calendarWeekend = Color(0xFF933C60)
    )
)

private val VioletMaterial = materialPalette(
    light = false,
    background = Color(0xFF151023),
    surface = Color(0xFF251A3B),
    raised = Color(0xFF33234C),
    text = Color(0xFFF9EFFF),
    secondaryText = Color(0xFFCDB7DE),
    accent = Color(0xFFE2A1FF),
    onAccent = Color(0xFF311244),
    inverseAccent = Color(0xFF672988),
    border = Color(0xFF977DB0)
)
private val VioletPalette = ThemePalette(
    VioletMaterial,
    DarkChekkiColors.copy(
        noDate = group(0xFFD5805C, 0xFFFFCC86),
        tomorrow = group(0xFFA56DE5, 0xFFE5B5FF),
        thisWeek = group(0xFF9068E1, 0xFFD2A8FF),
        thisMonth = group(0xFFB960DF, 0xFFF1B3FF),
        later = group(0xFFA852C9, 0xFFEAB6FF),
        done = group(0xFFA17AD2, 0xFFE6CDF5),
        overdue = highlight(0xFFA42377, 0xFF601A67, 0xFFFFF3FE, 0xFFFFDCF4),
        today = highlight(0xFF8131A9, 0xFF492684, 0xFFFFF4FF, 0xFFF1D6FF),
        todayProgressTrack = Color(0xFFE5A8FF).copy(alpha = 0.32f),
        fabGradientStart = Color(0xFFF0A3FF),
        fabGradientEnd = Color(0xFFD978F3),
        fabShadow = Color(0xFFC252EE).copy(alpha = 0.38f),
        onFab = VioletMaterial.onPrimary,
        habits = listOf(
            tracker(0xFF6B39BD), tracker(0xFF5139A2), tracker(0xFF23549A), tracker(0xFF793DB7),
            tracker(0xFFA42D91), tracker(0xFF633E99), tracker(0xFF236D79), tracker(0xFFB294E8, 0xFF2C1748)
        ),
        taskDone = Color(0xFFD9A4F9),
        onTaskDone = VioletMaterial.onPrimary,
        taskDoneTitle = VioletMaterial.onSurfaceVariant,
        textPlaceholder = VioletMaterial.onSurfaceVariant,
        calendarWeekend = Color(0xFFF2ACD6)
    )
)

private fun materialPalette(
    light: Boolean,
    background: Color,
    surface: Color,
    raised: Color,
    text: Color,
    secondaryText: Color,
    accent: Color,
    onAccent: Color,
    inverseAccent: Color,
    border: Color
): ColorScheme {
    val base = if (light) lightColorScheme() else darkColorScheme()
    val container = accent.copy(alpha = 0.16f).compositeOver(surface)
    return base.copy(
        primary = accent, onPrimary = onAccent, primaryContainer = container, onPrimaryContainer = text,
        secondary = secondaryText, onSecondary = background, secondaryContainer = raised, onSecondaryContainer = text,
        tertiary = accent, onTertiary = onAccent, tertiaryContainer = container, onTertiaryContainer = text,
        background = background, onBackground = text, surface = background, onSurface = text,
        surfaceVariant = surface, onSurfaceVariant = secondaryText,
        surfaceContainerLowest = background, surfaceContainerLow = lerp(background, surface, 0.5f),
        surfaceContainer = surface, surfaceContainerHigh = raised, surfaceContainerHighest = raised,
        surfaceBright = if (light) background else raised, surfaceDim = if (light) raised else background,
        surfaceTint = accent, inverseSurface = text, inverseOnSurface = background, inversePrimary = inverseAccent,
        outline = border, outlineVariant = lerp(surface, border, 0.40f)
    )
}

private fun group(base: Long, tint: Long) = GroupColor(Color(base), Color(tint))

private fun tracker(fill: Long, content: Long = 0xFFFFFFFF) = TrackerColors(Color(fill), Color(content))

private fun highlight(
    start: Long, end: Long, content: Long, secondary: Long, icon: Long = 0xFFFFFFFF
) = HighlightCardColors(
    gradientStart = Color(start),
    gradientEnd = Color(end),
    shadow = Color(end).copy(alpha = 0.24f),
    content = Color(content),
    contentSecondary = Color(secondary),
    iconContainer = Color(icon).copy(alpha = 0.22f)
)

/** У светлой темы цвет, сохранённый пользователем, может сливаться с фоном и подложкой. */
internal fun Color.onLightSurface(surface: Color): Color {
    val minimumContrast = 4.5f
    val surfaceLuminance = surface.luminance()
    if ((surfaceLuminance + 0.05f) / (luminance() + 0.05f) >= minimumContrast) return this
    var low = 0f
    var high = 1f
    repeat(8) {
        val amount = (low + high) / 2f
        val mixed = lerp(this, Color.Black, amount)
        if ((surfaceLuminance + 0.05f) / (mixed.luminance() + 0.05f) >= minimumContrast) high = amount
        else low = amount
    }
    return lerp(this, Color.Black, high)
}
