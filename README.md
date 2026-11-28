# Miuix Reader (iOS 16 · iPhone SE 3 16:9 专版)

基于 [`compose-miuix-ui/miuix`](https://github.com/compose-miuix-ui/miuix)（Compose Multiplatform HyperOS 风格组件库）构建的 iOS 16 本地电子书阅读器，面向 **iPhone SE 3（4.7" 16:9）** 与 **巨魔（TrollStore）永久侧载**，底层数据模型与 TXT 分章引擎对齐 [`HapeLee/legado-with-MD3`](https://github.com/HapeLee/legado-with-MD3)。

## 当前进度（M1 底座）

- [x] Kotlin Multiplatform + Compose Multiplatform + Miuix `0.9.4` 静态 Framework 配置
- [x] iPhone SE 3 竖屏 9:16（3列书架 + 紧凑底栏）与横屏 16:9（5列书架 + 左侧导航栏）自适应布局
- [x] 移植 Legado `txtTocRule` 正则分章引擎与兼容模型（`bookshelf.json` / `bookProgress/*.json` / `txtTocRule.json`）
- [x] iOS 16 系统“文件”导入（`UIDocumentPickerViewController`）、Open-In 分享接收、Files App 沙盒目录扫描、UTF-8/GB18030(GBK)/UTF-16 自动解码
- [x] TXT 本地阅读器（5 套护眼/澎湃主题、字号调节、目录抽屉、章节进度记忆）
- [x] GitHub Actions（`macos-15` + XcodeGen）免证书自动打包 `.ipa` 与 `.tipa`
- [ ] M2：Room KMP 持久化、书签、精确分页断行引擎、自定义外部字体
- [ ] M3：接入 `readium/swift-toolkit`（EPUB 2/3 & PDF 原生渲染）
- [ ] M4：接入 `dav4kmp` + `ZIPFoundation`，完整实现与 `HapeLee/legado-with-MD3` 的 WebDAV 双向同步

## 云端打包与巨魔安装步骤

1. 将本仓库推送到你的 GitHub 仓库（默认分支 `main`）。
2. 进入 GitHub 仓库的 **Actions** -> **Build iOS 16 TrollStore IPA** -> 点击 **Run workflow**（或推送 `v0.1.0` 标签自动发布 Release）。
3. 构建完成后下载 Artifact 中的 `MiuixReader-SE3-iOS16.tipa`（或 `.ipa`）。
4. 通过隔空投送（AirDrop）或 Safari 传至 iPhone SE 3，选择用 **TrollStore** 打开即可一键永久安装。
