package io.miuixreader.ui.sample

import io.miuixreader.engine.txt.LegadoTxtTocEngine
import io.miuixreader.model.BookFormat
import io.miuixreader.model.LocalBook

object SampleBooks {

    private val guideBookText = """
第一章 欢迎使用 Miuix Reader (SE 3 专版)

这是一本内置的示例 TXT 书籍，用于在首次通过巨魔（TrollStore）安装 M1 底座后，立即体验 HyperOS 风格界面、16:9 屏占比排版与 Legado 兼容的分章引擎。

你可以点击屏幕中央区域呼出或隐藏顶部与底部悬浮菜单，点击屏幕左右两侧快速切换章节，或在底部排版设置中调整字号与护眼配色。

第二章 iPhone SE 3 16:9 屏占比优化

iPhone SE 3 拥有经典的 4.7 英寸 16:9 屏幕（逻辑分辨率 375×667pt），没有刘海和底部虚拟横条遮挡。

本阅读器在竖屏模式下紧贴 20pt 状态栏与底部边缘，采用紧凑 3 列封面网格；当你将手机横置为 16:9 宽屏时，书架底部导航会自动切换为左侧边栏，正文区域也会自动居中到舒适的护眼行宽。

第三章 如何导入你的本地小说

你可以通过以下任意方式导入本地 TXT 书籍：
1. 点击书架右上角的“+ 导入”按钮，直接从 iOS 系统“文件”App 选取本地 TXT。
2. 在微信、Safari、隔空投送（AirDrop）或“文件”App 中长按 TXT/EPUB 文件，选择“共享 -> 拷贝到 Miuix Reader”。
3. 打开系统“文件”App -> 我的 iPhone -> Miuix Reader -> books 文件夹，直接批量放入书籍，重新打开应用即可自动扫描入库。

第四章 后续路线：Readium 与 Legado WebDAV 互通

M2 阶段将补齐 Room KMP 本地持久化、书签、自定义字体与精确按页断行引擎。
M3 阶段将通过 Xcode SPM 接入成熟开源引擎 readium/swift-toolkit，提供原生级 EPUB 2/3 与 PDF 渲染。
M4 阶段将接入 dav4kmp 与 ZIPFoundation，完整支持恢复安卓端 HapeLee/legado-with-MD3 的 WebDAV 本地书架与 bookProgress 双向进度同步，且不会破坏安卓端在线书源。
    """.trimIndent()

    private val proseBookText = """
第一章 荷塘月色（节选）

这几天心里颇不宁静。今晚在院子里坐着乘凉，忽然想起日日走过的荷塘，在这满月的光里，总该另有一番样子吧。

月亮渐渐地升高了，墙外马路上孩子们的欢笑，已经听不见了；妻在屋里拍着闰儿，迷迷糊糊地哼着眠歌。我悄悄地披了大衫，带上门出去。

第二章 曲曲折折的荷塘

沿着荷塘，是一条曲折的小煤屑路。这是一条幽僻的路；白天也少人走，夜晚更加寂寞。荷塘四面，长着许多树，蓊蓊郁郁的。

曲曲折折的荷塘上面，弥望的是田田的叶子。叶子出水很高，像亭亭的舞女的裙。层层的叶子中间，零星地点缀着些白花，有袅娜地开着的，有羞涩地打着朵儿的。

第三章 月色与树影

月光如流水一般，静静地泻在这一片叶子和花上。薄薄的青雾浮起在荷塘里。叶子和花仿佛在牛乳中洗过一样；又像笼着轻纱的梦。

弯弯的杨柳的稀疏的倩影，却又像是画在荷叶上。塘中的月色并不均匀；但光与影有着和谐的旋律，如梵婀玲上奏着的名曲。
    """.trimIndent()

    fun builtInSamples(): List<LocalBook> {
        val guideChapters = LegadoTxtTocEngine.splitChapters(guideBookText).chapters
        val proseChapters = LegadoTxtTocEngine.splitChapters(proseBookText).chapters
        return listOf(
            LocalBook(
                id = "sample-guide",
                name = "Miuix Reader 上手指南",
                author = "SE 3 适配说明",
                format = BookFormat.TXT,
                sampleContent = guideBookText,
                coverTintHex = 0xFF314458,
                durChapterIndex = 0,
                durChapterTitle = guideChapters.firstOrNull()?.title ?: "第一章",
                totalChapters = guideChapters.size,
                readTimeMillis = 12 * 60_000L,
            ),
            LocalBook(
                id = "sample-prose",
                name = "荷塘月色（排版示例）",
                author = "朱自清",
                format = BookFormat.TXT,
                sampleContent = proseBookText,
                coverTintHex = 0xFF374E47,
                durChapterIndex = 0,
                durChapterTitle = proseChapters.firstOrNull()?.title ?: "第一章",
                totalChapters = proseChapters.size,
                readTimeMillis = 5 * 60_000L,
            ),
        )
    }
}
