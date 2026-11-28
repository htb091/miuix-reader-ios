package io.miuixreader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

enum class ReadingPalette(
    val displayName: String,
    val background: Color,
    val textColor: Color,
    val secondaryText: Color,
    val isDark: Boolean,
) {
    PAPER_WHITE(
        displayName = "澎湃纸白",
        background = Color(0xFFF7F7F7),
        textColor = Color(0xFF1C1C1E),
        secondaryText = Color(0xFF6E6E73),
        isDark = false,
    ),
    WARM_SEPIA(
        displayName = "暖黄羊皮",
        background = Color(0xFFF4ECD8),
        textColor = Color(0xFF3B2F23),
        secondaryText = Color(0xFF7B6B58),
        isDark = false,
    ),
    EYE_GREEN(
        displayName = "豆沙护眼",
        background = Color(0xFFDCEAD8),
        textColor = Color(0xFF233325),
        secondaryText = Color(0xFF566B58),
        isDark = false,
    ),
    NIGHT_GRAY(
        displayName = "暗夜深灰",
        background = Color(0xFF161618),
        textColor = Color(0xFFC8C8CC),
        secondaryText = Color(0xFF7D7D84),
        isDark = true,
    ),
    OLED_BLACK(
        displayName = "纯粹纯黑",
        background = Color(0xFF000000),
        textColor = Color(0xFFA8A8AD),
        secondaryText = Color(0xFF66666C),
        isDark = true,
    ),
}

data class ReaderSettings(
    val followSystemDark: Boolean = true,
    val forceDarkMode: Boolean = false,
    val gridLayout: Boolean = true,
    val landscapeDualColumnHint: Boolean = true,
    val fontSizeSp: Float = 17f,
    val lineHeightMultiplier: Float = 1.65f,
    val palette: ReadingPalette = ReadingPalette.WARM_SEPIA,
    val webDavServerUrl: String = "https://dav.jianguoyun.com/dav/",
    val webDavAutoSyncProgress: Boolean = false,
)

@Composable
fun MiuixReaderTheme(
    settings: ReaderSettings,
    content: @Composable () -> Unit,
) {
    val useDark = if (settings.followSystemDark) {
        isSystemInDarkTheme()
    } else {
        settings.forceDarkMode
    }
    val colors = if (useDark) darkColorScheme() else lightColorScheme()
    MiuixTheme(
        colors = colors,
        content = content,
    )
}
