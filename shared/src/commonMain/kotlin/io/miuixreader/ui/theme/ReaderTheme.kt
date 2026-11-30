package io.miuixreader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.miuixreader.engine.reader.ReaderParallaxPolicy
import io.miuixreader.engine.reader.ReaderTapZoneMode
import io.miuixreader.engine.reader.ReaderTransitionMode
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

@Serializable
enum class ReadingPalette(
    val displayName: String,
    val backgroundArgb: Long,
    val textArgb: Long,
    val secondaryTextArgb: Long,
    val isDark: Boolean,
) {
    PAPER_WHITE(
        displayName = "澎湃纸白",
        backgroundArgb = 0xFFF7F7F7L,
        textArgb = 0xFF1C1C1EL,
        secondaryTextArgb = 0xFF6E6E73L,
        isDark = false,
    ),
    WARM_SEPIA(
        displayName = "暖黄羊皮",
        backgroundArgb = 0xFFF4ECD8L,
        textArgb = 0xFF3B2F23L,
        secondaryTextArgb = 0xFF7B6B58L,
        isDark = false,
    ),
    EYE_GREEN(
        displayName = "豆沙护眼",
        backgroundArgb = 0xFFDCEAD8L,
        textArgb = 0xFF233325L,
        secondaryTextArgb = 0xFF566B58L,
        isDark = false,
    ),
    NIGHT_GRAY(
        displayName = "暗夜深灰",
        backgroundArgb = 0xFF161618L,
        textArgb = 0xFFC8C8CCL,
        secondaryTextArgb = 0xFF7D7D84L,
        isDark = true,
    ),
    OLED_BLACK(
        displayName = "纯粹纯黑",
        backgroundArgb = 0xFF000000L,
        textArgb = 0xFFA8A8ADL,
        secondaryTextArgb = 0xFF66666CL,
        isDark = true,
    );

    val background: Color get() = Color(backgroundArgb)
    val textColor: Color get() = Color(textArgb)
    val secondaryText: Color get() = Color(secondaryTextArgb)

    companion object {
        fun fromIndex(index: Int): ReadingPalette =
            entries.getOrElse(index) { WARM_SEPIA }
    }
}

@Serializable
data class ReaderSettings(
    val followSystemDark: Boolean = true,
    val forceDarkMode: Boolean = false,
    val enableSoftGlowBlur: Boolean = true,
    val glassHighlightAngleDeg: Float = 45f, // 默认 45° = 左上 ↔ 右下 Miuix 对角高光
    val glassHighlightWidthDp: Float = 1.0f, // 0.4..2.4 dp
    val glassOpacity: Float = 0.50f,         // 0.15..0.90 全局高级材质不透明度（不含列表弹窗）
    val glassBlurRadiusDp: Float = 24f,      // 8..48 dp 全局高级材质模糊半径（不含列表弹窗）
    val gridLayout: Boolean = true,
    val bookshelfSortMode: Int = 0, // 0=最近阅读, 1=书名排序, 2=阅读进度
    val transitionMode: ReaderTransitionMode = ReaderTransitionMode.PARALLAX,
    val parallaxFraction: Float = ReaderParallaxPolicy.defaultMovementFraction,
    val pageTurnDurationMs: Int = 280,
    val bookAnimSpeedScale: Float = 1.0f, // 0.5x..2.0x 书籍打开/关闭动画速率调节
    val tapZoneMode: ReaderTapZoneMode = ReaderTapZoneMode.CLASSIC,
    val fontSizeSp: Float = 17.5f,
    val lineHeightMultiplier: Float = 1.65f,
    val letterSpacingSp: Float = 0.4f,
    val paragraphSpacingDp: Float = 10f,
    val leftPaddingDp: Float = 18f,
    val rightPaddingDp: Float = 18f,
    val topPaddingDp: Float = 10f,
    val bottomPaddingDp: Float = 10f,
    val firstLineIndentSpaces: Int = 2, // 0..4 全角格
    // Legacy fields preserved with defaults for seamless JSON deserialization
    val horizontalPaddingDp: Float = 18f,
    val verticalPaddingDp: Float = 10f,
    val paragraphGapEnabled: Boolean = true,
    val firstLineIndent: Boolean = true,
    val boldText: Boolean = false,
    val fontWeightIndex: Int = 1, // 0=细体(300), 1=常规(400), 2=中等(500), 3=粗体(700)
    val titleCentered: Boolean = false,
    val autoPageIntervalSec: Int = 8,
    val showHeaderFooter: Boolean = true,
    val warmGlowOverlayAlpha: Float = 0f,
    val palette: ReadingPalette = ReadingPalette.WARM_SEPIA,
    val webDavServerUrl: String = "https://dav.jianguoyun.com/dav/",
    val webDavSubDir: String = "legado",
    val webDavAccount: String = "",
    val webDavPassword: String = "",
    val webDavAutoSyncProgress: Boolean = false,
    val autoSyncOnBookExit: Boolean = true,
    val autoSyncOnAppBackground: Boolean = true,
    val autoSyncDirtyOnly: Boolean = true,
    val readerProgressBarMode: Int = 0, // 0=全书进度（按章）, 1=章内进度（按页）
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
