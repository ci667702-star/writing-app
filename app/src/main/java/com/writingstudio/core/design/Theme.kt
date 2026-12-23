package com.writingstudio.core.design

import android.graphics.Typeface
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import com.writingstudio.domain.model.FontChoice
import com.writingstudio.domain.model.ReaderTheme
import com.writingstudio.domain.model.ThemeMode

// 무채색 위주 + 한 가지 포인트 색(파랑). 글에 집중할 수 있도록 색을 아낀다.
private val LightColors = lightColorScheme(
    primary = Color(0xFF15709F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9EEFA),
    onPrimaryContainer = Color(0xFF0B3A52),
    secondary = Color(0xFF5E5E5E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2E2E2),
    onSecondaryContainer = Color(0xFF1E1E1E),
    tertiary = Color(0xFF8A6D45),
    onTertiary = Color.White,
    background = Color(0xFFF7F7F7),
    onBackground = Color(0xFF1E1E1E),
    surface = Color(0xFFF7F7F7),
    onSurface = Color(0xFF1E1E1E),
    surfaceVariant = Color(0xFFE9E9E9),
    onSurfaceVariant = Color(0xFF636363),
    surfaceTint = Color(0xFFF7F7F7),
    // 테두리·보조 아이콘 전용. 글자에는 onSurfaceVariant 를 쓴다
    outline = Color(0xFF8A8A8A),
    outlineVariant = Color(0xFFE0E0E0),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFDDDDDD),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFCFCFC),
    surfaceContainer = Color(0xFFF1F1F1),
    surfaceContainerHigh = Color(0xFFEBEBEB),
    surfaceContainerHighest = Color(0xFFE3E3E3),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5BB8E8),
    onPrimary = Color(0xFF00344D),
    primaryContainer = Color(0xFF0E4A66),
    onPrimaryContainer = Color(0xFFCDEBFA),
    secondary = Color(0xFFB5B5B5),
    onSecondary = Color(0xFF1E1E1E),
    secondaryContainer = Color(0xFF353535),
    onSecondaryContainer = Color(0xFFE6E6E6),
    tertiary = Color(0xFFD9BE94),
    onTertiary = Color(0xFF3A2A12),
    background = Color(0xFF121212),
    onBackground = Color(0xFFE6E6E6),
    surface = Color(0xFF121212),
    onSurface = Color(0xFFE6E6E6),
    surfaceVariant = Color(0xFF2A2A2A),
    onSurfaceVariant = Color(0xFFA3A3A3),
    surfaceTint = Color(0xFF121212),
    outline = Color(0xFF707070),
    outlineVariant = Color(0xFF303030),
    surfaceBright = Color(0xFF363636),
    surfaceDim = Color(0xFF121212),
    surfaceContainerLowest = Color(0xFF0D0D0D),
    surfaceContainerLow = Color(0xFF1A1A1A),
    surfaceContainer = Color(0xFF1E1E1E),
    surfaceContainerHigh = Color(0xFF262626),
    surfaceContainerHighest = Color(0xFF2E2E2E),
)

val LocalDarkTheme = staticCompositionLocalOf { false }

@Composable
fun isAppInDarkTheme(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun WritingTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            content = content,
        )
    }
}

fun FontChoice.toFontFamily(): FontFamily = when (this) {
    FontChoice.SANS -> FontFamily.SansSerif
    FontChoice.SERIF -> FontFamily.Serif
    FontChoice.MONO -> FontFamily.Monospace
}

/** 시스템 글꼴 사용: 한글은 기기의 Noto CJK 계열로 대체 출력된다. */
fun FontChoice.toTypeface(): Typeface = when (this) {
    FontChoice.SANS -> Typeface.SANS_SERIF
    FontChoice.SERIF -> Typeface.SERIF
    FontChoice.MONO -> Typeface.MONOSPACE
}

/** 표지 이미지가 없을 때 쓰는 종이 표지 색 */
@Immutable
data class PaperCover(val background: Color, val spine: Color)

fun paperCover(dark: Boolean): PaperCover =
    if (dark) PaperCover(Color(0xFF26241F), Color(0xFF36332C)) else PaperCover(Color(0xFFFBF8F1), Color(0xFFE6DFD0))

/** 읽기 모드 전용 색. 에디터와 확실히 구분되도록 종이 느낌의 배경을 쓴다. */
@Immutable
data class ReaderPalette(
    val background: Color,
    val text: Color,
    val secondary: Color,
    val accent: Color,
    val codeBackground: Color,
    val rule: Color,
    val isDark: Boolean,
)

fun readerPalette(theme: ReaderTheme, appDark: Boolean): ReaderPalette = when (theme) {
    ReaderTheme.SYSTEM -> if (appDark) DarkReader else PaperReader
    ReaderTheme.PAPER -> PaperReader
    ReaderTheme.SEPIA -> SepiaReader
    ReaderTheme.DARK -> DarkReader
}

private val PaperReader = ReaderPalette(
    background = Color(0xFFFBF9F4),
    text = Color(0xFF2B2A28),
    secondary = Color(0xFF6F6A61),
    accent = Color(0xFF1F709F),
    codeBackground = Color(0xFFEFEBE3),
    rule = Color(0xFFD8D2C6),
    isDark = false,
)

private val SepiaReader = ReaderPalette(
    background = Color(0xFFF3E9D2),
    text = Color(0xFF4A3B2A),
    secondary = Color(0xFF725C40),
    accent = Color(0xFF83542A),
    codeBackground = Color(0xFFE8DBBE),
    rule = Color(0xFFD3C29E),
    isDark = false,
)

private val DarkReader = ReaderPalette(
    background = Color(0xFF1B1B1D),
    text = Color(0xFFD4D2CC),
    secondary = Color(0xFF8E8C87),
    accent = Color(0xFF7FB8DA),
    codeBackground = Color(0xFF2A2A2D),
    rule = Color(0xFF3A3A3D),
    isDark = true,
)
