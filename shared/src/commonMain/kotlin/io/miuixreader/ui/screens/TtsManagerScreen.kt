package io.miuixreader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.miuixreader.engine.tts.MultiTtsConfig
import io.miuixreader.engine.tts.MultiTtsEngine
import io.miuixreader.engine.tts.TtsReplaceRule
import io.miuixreader.engine.tts.TtsSpeaker
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.ui.icons.MiuixReaderIcons
import io.miuixreader.ui.miuix.HyperOsMotion
import io.miuixreader.ui.miuix.MiuixGlassHighlightButton
import io.miuixreader.ui.miuix.MiuixMorphingTopBar
import io.miuixreader.ui.miuix.MiuixSegmentedTabs
import io.miuixreader.ui.miuix.hyperOsPressScale
import io.miuixreader.ui.theme.ReaderSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/**
 * Full-screen Folio MultiTTS Voice & Config Manager:
 * - Direct import of MultiTTS `.zip` voice packs (including nested `.zip` like `BDoTTS`), `config.yaml`,
 *   `replaces.yaml`, and Legado `httpTTS.json` from iOS Files.
 * - Speaker gallery with real extracted PNG avatars, gender/engine filters, one-tap audition,
 *   and independent Narrator / Dialogue role assignment.
 * - Official Baidu OAuth API Key/Secret Key + custom HTTP gateway template + heteronym replace rules.
 */
@Composable
fun TtsManagerScreen(
    ttsConfig: MultiTtsConfig,
    importedSpeakers: List<TtsSpeaker>,
    systemSpeakers: List<TtsSpeaker>,
    replaceRules: List<TtsReplaceRule>,
    readerSettings: ReaderSettings,
    isLandscape16x9: Boolean,
    onUpdateConfig: (MultiTtsConfig) -> Unit,
    onUpdateImportedSpeakers: (List<TtsSpeaker>) -> Unit,
    onUpdateReplaceRules: (List<TtsReplaceRule>) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val backdrop = rememberLayerBackdrop()
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val collapseRangePx = with(density) { 42.dp.toPx() }
    val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableIntStateOf(0) } // 0: 音色库, 1: 引擎配置, 2: 多音字替换
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("ALL") } // ALL, IMPORTED, IOS, FEMALE, MALE
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var auditionSpeakerId by remember { mutableStateOf<String?>(null) }
    var auditionJob by remember { mutableStateOf<Job?>(null) }
    var importing by remember { mutableStateOf(false) }

    val allSpeakers = remember(importedSpeakers, systemSpeakers) {
        MultiTtsEngine.allAvailableSpeakers(importedSpeakers, systemSpeakers)
    }
    val activeNarrator = remember(ttsConfig.narratorSpeakerId, importedSpeakers, systemSpeakers) {
        MultiTtsEngine.resolveSpeaker(ttsConfig.narratorSpeakerId, importedSpeakers, systemSpeakers)
    }
    val activeDialogue = remember(ttsConfig.dialogueSpeakerId, importedSpeakers, systemSpeakers) {
        if (ttsConfig.dialogueSpeakerId.isBlank()) activeNarrator
        else MultiTtsEngine.resolveSpeaker(ttsConfig.dialogueSpeakerId, importedSpeakers, systemSpeakers)
    }

    val filteredSpeakers = remember(allSpeakers, searchQuery, filterMode) {
        val q = searchQuery.trim()
        allSpeakers.filter { sp ->
            val passFilter = when (filterMode) {
                "IMPORTED" -> !sp.isSystemVoice
                "IOS" -> sp.isSystemVoice
                "FEMALE" -> sp.gender == 0
                "MALE" -> sp.gender == 1
                else -> true
            }
            if (!passFilter) return@filter false
            if (q.isEmpty()) true
            else sp.name.contains(q, ignoreCase = true) ||
                sp.desc.contains(q, ignoreCase = true) ||
                sp.engineName.contains(q, ignoreCase = true) ||
                sp.code.contains(q, ignoreCase = true)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            auditionJob?.cancel()
            PlatformBridge.ttsStop()
        }
    }

    fun triggerImportFile() {
        if (importing) return
        PlatformBridge.pickBinaryDocument { fileName, bytes ->
            if (fileName != null && bytes != null) {
                importing = true
                statusBanner = "正在解析 $fileName…"
                scope.launch {
                    val res = MultiTtsEngine.importPickedFile(
                        fileName = fileName,
                        bytes = bytes,
                        existingSpeakers = importedSpeakers,
                        existingReplaces = replaceRules,
                    )
                    importing = false
                    res.fold(
                        onSuccess = { (lists, summary) ->
                            onUpdateImportedSpeakers(lists.first)
                            onUpdateReplaceRules(lists.second)
                            statusBanner = summary.message
                            if (summary.importedReplaces > 0 && summary.importedSpeakers == 0) {
                                activeTab = 2
                            } else {
                                activeTab = 0
                                if (summary.importedSpeakers > 0) filterMode = "IMPORTED"
                            }
                        },
                        onFailure = { err ->
                            statusBanner = err.message ?: "导入失败"
                        },
                    )
                }
            }
        }
    }

    fun auditionSpeaker(sp: TtsSpeaker) {
        if (auditionSpeakerId == sp.id) {
            auditionJob?.cancel()
            PlatformBridge.ttsStop()
            auditionSpeakerId = null
            return
        }
        auditionJob?.cancel()
        PlatformBridge.ttsStop()
        auditionSpeakerId = sp.id
        statusBanner = "正在试听：${sp.name}…"
        val sampleText = MultiTtsEngine.applyReplaceRules(
            "你好，欢迎使用 Folio 语音朗读，当前发音人是${sp.name}。",
            replaceRules,
        )
        auditionJob = scope.launch {
            if (sp.isSystemVoice) {
                MultiTtsEngine.speakSystemSuspend(sampleText, sp, ttsConfig)
                if (auditionSpeakerId == sp.id) auditionSpeakerId = null
            } else {
                val res = MultiTtsEngine.synthesizeAudioBytes(sampleText, sp, ttsConfig)
                res.fold(
                    onSuccess = { audioBytes ->
                        statusBanner = "正在播放：${sp.name}"
                        MultiTtsEngine.playAudioBytesSuspend(audioBytes, rate = 1.0f, volume = ttsConfig.globalVolume)
                        if (auditionSpeakerId == sp.id) auditionSpeakerId = null
                    },
                    onFailure = { err ->
                        statusBanner = err.message ?: "试听失败"
                        if (auditionSpeakerId == sp.id) auditionSpeakerId = null
                    },
                )
            }
        }
    }

    val collapseFraction by remember {
        derivedStateOf {
            if (activeTab != 0) 0f
            else if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / collapseRangePx).coerceIn(0f, 1f)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(MiuixTheme.colorScheme.background),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = 12.dp,
                        end = 12.dp,
                        top = statusBarTopDp + 96.dp,
                    ),
            ) {
                MiuixSegmentedTabs(
                    tabs = listOf("音色库 (${allSpeakers.size})", "引擎配置", "多音字 (${replaceRules.size})"),
                    selectedIndex = activeTab,
                    onSelected = { activeTab = it },
                    height = 38.dp,
                )

                if (!statusBanner.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = statusBanner!!,
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "关闭",
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier
                                    .clickable { statusBanner = null }
                                    .padding(start = 8.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (fadeIn(tween(220, easing = HyperOsMotion.EaseOutQuint)) +
                            slideInHorizontally(tween(260, easing = HyperOsMotion.EaseOutQuint)) { dir * it / 8 })
                            .togetherWith(
                                fadeOut(tween(150)) +
                                    slideOutHorizontally(tween(200)) { -dir * it / 12 },
                            )
                    },
                    label = "ttsManagerTabTransition",
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) { tab ->
                    when (tab) {
                        0 -> {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                // Active Narrator / Dialogue Dual-Role Card
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "旁白：${activeNarrator.name}",
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MiuixTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = if (ttsConfig.enableDualRole) {
                                                        "对话：${activeDialogue.name}（引号内自动切换）"
                                                    } else {
                                                        "单角色模式 · 开启右侧开关即可旁白/对话双角色分轨"
                                                    },
                                                    fontSize = 11.sp,
                                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Switch(
                                                checked = ttsConfig.enableDualRole,
                                                onCheckedChange = { on ->
                                                    onUpdateConfig(ttsConfig.copy(enableDualRole = on))
                                                },
                                            )
                                        }
                                    }
                                }

                                // Search & Filter Row
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MiuixTheme.colorScheme.surface)
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                ) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = "搜索发音人名称 / 风格 / 引擎…",
                                            fontSize = 13.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                    }
                                    BasicTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        singleLine = true,
                                        textStyle = TextStyle(fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface),
                                        cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                ) {
                                    listOf(
                                        "ALL" to "全部 (${allSpeakers.size})",
                                        "IMPORTED" to "MultiTTS (${importedSpeakers.size})",
                                        "IOS" to "iOS 离线 (${systemSpeakers.size})",
                                        "FEMALE" to "女声",
                                        "MALE" to "男声",
                                    ).forEach { (key, label) ->
                                        val selected = filterMode == key
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(
                                                    if (selected) MiuixTheme.colorScheme.primary
                                                    else MiuixTheme.colorScheme.surface,
                                                )
                                                .hyperOsPressScale(pressedScale = 0.94f, hapticOnTap = true) {
                                                    filterMode = key
                                                }
                                                .padding(horizontal = 11.dp, vertical = 6.dp),
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 12.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (selected) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }

                                LazyColumn(
                                    state = listState,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(bottom = navBarBottomDp + 24.dp),
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                ) {
                                    items(filteredSpeakers, key = { it.id }) { sp ->
                                        val isNarrator = activeNarrator.id == sp.id
                                        val isDialogue = ttsConfig.enableDualRole && activeDialogue.id == sp.id
                                        val isAuditioning = auditionSpeakerId == sp.id
                                        val avatarBmp = remember(sp.avatarRelPath) {
                                            MultiTtsEngine.loadAvatarBitmap(sp.avatarRelPath)
                                        }
                                        Card(modifier = Modifier.fillMaxWidth()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                            ) {
                                                // Extracted MultiTTS Avatar PNG or crisp gendered badge
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            when {
                                                                sp.isSystemVoice -> MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                                                                sp.gender == 0 -> Color(0xFFEC4899).copy(alpha = 0.16f)
                                                                sp.gender == 1 -> Color(0xFF3B82F6).copy(alpha = 0.16f)
                                                                else -> MiuixTheme.colorScheme.surfaceContainer
                                                            },
                                                        ),
                                                ) {
                                                    if (avatarBmp != null) {
                                                        Image(
                                                            bitmap = avatarBmp,
                                                            contentDescription = sp.name,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize(),
                                                        )
                                                    } else {
                                                        Text(
                                                            text = sp.name.take(1),
                                                            fontSize = 15.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MiuixTheme.colorScheme.primary,
                                                        )
                                                    }
                                                }

                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                    ) {
                                                        Text(
                                                            text = sp.name,
                                                            fontSize = 14.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MiuixTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f, fill = false),
                                                        )
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(5.dp))
                                                                .background(
                                                                    if (sp.isSystemVoice) Color(0xFF10B981).copy(alpha = 0.14f)
                                                                    else MiuixTheme.colorScheme.primary.copy(alpha = 0.14f),
                                                                )
                                                                .padding(horizontal = 5.dp, vertical = 1.dp),
                                                        ) {
                                                            Text(
                                                                text = if (sp.isSystemVoice) "离线" else sp.engineCode.uppercase(),
                                                                fontSize = 9.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = if (sp.isSystemVoice) Color(0xFF059669) else MiuixTheme.colorScheme.primary,
                                                            )
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(
                                                        text = buildString {
                                                            if (sp.desc.isNotBlank()) append(sp.desc)
                                                            if (sp.param.isNotBlank()) {
                                                                if (isNotEmpty()) append(" · ")
                                                                append("ID:${sp.baiduPer()}")
                                                            }
                                                            if (isEmpty()) append(sp.engineName)
                                                        },
                                                        fontSize = 11.sp,
                                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }

                                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                    SmallTtsRolePill(
                                                        label = if (isAuditioning) "停" else "试听",
                                                        active = isAuditioning,
                                                        accent = Color(0xFF10B981),
                                                        onClick = { auditionSpeaker(sp) },
                                                    )
                                                    SmallTtsRolePill(
                                                        label = "旁白",
                                                        active = isNarrator,
                                                        accent = MiuixTheme.colorScheme.primary,
                                                        onClick = {
                                                            onUpdateConfig(ttsConfig.copy(narratorSpeakerId = sp.id))
                                                            statusBanner = "已将「${sp.name}」设为旁白音色"
                                                        },
                                                    )
                                                    if (ttsConfig.enableDualRole) {
                                                        SmallTtsRolePill(
                                                            label = "对话",
                                                            active = isDialogue,
                                                            accent = Color(0xFF8B5CF6),
                                                            onClick = {
                                                                onUpdateConfig(ttsConfig.copy(dialogueSpeakerId = sp.id))
                                                                statusBanner = "已将「${sp.name}」设为对话音色"
                                                            },
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        1 -> {
                            var baiduAk by remember(ttsConfig.baiduApiKey) { mutableStateOf(ttsConfig.baiduApiKey) }
                            var baiduSk by remember(ttsConfig.baiduSecretKey) { mutableStateOf(ttsConfig.baiduSecretKey) }
                            var gatewayUrl by remember(ttsConfig.customGatewayUrl) { mutableStateOf(ttsConfig.customGatewayUrl) }
                            var gatewayMethod by remember(ttsConfig.customGatewayMethod) { mutableStateOf(ttsConfig.customGatewayMethod) }
                            var gatewayBody by remember(ttsConfig.customGatewayBody) { mutableStateOf(ttsConfig.customGatewayBody) }
                            var gatewayHeaders by remember(ttsConfig.customGatewayHeaders) { mutableStateOf(ttsConfig.customGatewayHeaders) }

                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(bottom = navBarBottomDp + 32.dp),
                            ) {
                                // Import MultiTTS zip/yaml/json card
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(14.dp),
                                    ) {
                                        Text(
                                            text = "导入 MultiTTS / Legado 配置文件",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MiuixTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = "支持直接选择 MultiTTS 语音包 `.zip`（含嵌套 zip，自动提取 `config.yaml`、`engines.yaml`、`replaces.yaml` 与全部 PNG 头像），或单独导入 `config.yaml` / `replaces.yaml` / Legado `httpTTS.json`。",
                                            fontSize = 12.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .weight(1.4f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(MiuixTheme.colorScheme.primary)
                                                    .hyperOsPressScale(pressedScale = 0.95f, hapticOnTap = true) {
                                                        triggerImportFile()
                                                    }
                                                    .padding(vertical = 10.dp),
                                            ) {
                                                Text(
                                                    text = if (importing) "解析中…" else "从「文件」导入配置",
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MiuixTheme.colorScheme.onPrimary,
                                                )
                                            }
                                            if (importedSpeakers.isNotEmpty()) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .weight(0.8f)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(Color(0xFFEF4444).copy(alpha = 0.12f))
                                                        .hyperOsPressScale(pressedScale = 0.95f, hapticOnTap = true) {
                                                            onUpdateImportedSpeakers(emptyList())
                                                            statusBanner = "已清空全部已导入音色"
                                                        }
                                                        .padding(vertical = 10.dp),
                                                ) {
                                                    Text(
                                                        text = "清空导入",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = Color(0xFFEF4444),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Global speed / pitch / pause controls
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(14.dp),
                                    ) {
                                        Text(
                                            text = "全局朗读参数",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MiuixTheme.colorScheme.onSurface,
                                        )
                                        val speedLabel = "${((ttsConfig.globalSpeed * 10).roundToInt() / 10f)}×"
                                        Text("全局语速：$speedLabel", fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                        Slider(
                                            value = ttsConfig.globalSpeed,
                                            onValueChange = { onUpdateConfig(ttsConfig.copy(globalSpeed = (it * 20).roundToInt() / 20f)) },
                                            valueRange = 0.6f..2.2f,
                                        )
                                        val pitchLabel = "${((ttsConfig.globalPitch * 10).roundToInt() / 10f)}×"
                                        Text("全局音调：$pitchLabel", fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                        Slider(
                                            value = ttsConfig.globalPitch,
                                            onValueChange = { onUpdateConfig(ttsConfig.copy(globalPitch = (it * 20).roundToInt() / 20f)) },
                                            valueRange = 0.6f..1.6f,
                                        )
                                        Text("句间停顿：${ttsConfig.sentencePauseMs} ms", fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                        Slider(
                                            value = ttsConfig.sentencePauseMs.toFloat(),
                                            onValueChange = { onUpdateConfig(ttsConfig.copy(sentencePauseMs = (it / 20f).roundToInt() * 20)) },
                                            valueRange = 0f..600f,
                                        )
                                    }
                                }

                                // Official Baidu AI Open Platform credentials for BDoTTS speakers
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(14.dp),
                                    ) {
                                        Text(
                                            text = "百度智能云语音鉴权（适配 BDoTTS 配置）",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MiuixTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = "填入你在百度智能云语音合成申请的 API Key 与 Secret Key 后，导入的 BDoTTS 72 个发音人即可通过官方 OAuth 接口直连发声。",
                                            fontSize = 11.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                        TtsInputBox("API Key", baiduAk, "粘贴百度 API Key") { baiduAk = it }
                                        TtsInputBox("Secret Key", baiduSk, "粘贴百度 Secret Key") { baiduSk = it }
                                    }
                                }

                                // Custom HTTP TTS Gateway template
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(14.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                text = "自定义 HTTP 转发网关（优先于百度直连）",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MiuixTheme.colorScheme.onSurface,
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                listOf("GET", "POST").forEach { m ->
                                                    SmallTtsRolePill(
                                                        label = m,
                                                        active = gatewayMethod.equals(m, ignoreCase = true),
                                                        accent = MiuixTheme.colorScheme.primary,
                                                        onClick = { gatewayMethod = m },
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = "支持 TTS-Server / CosyVoice / FishSpeech / OpenAI 等。可用占位符：{{text}} {{per}} {{pdt}} {{code}} {{speed}} {{pitch}} {{volume}}",
                                            fontSize = 11.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                        TtsInputBox("请求 URL 模板", gatewayUrl, "http://192.168.1.5:1233/api/tts?text={{text}}&per={{per}}") {
                                            gatewayUrl = it
                                        }
                                        if (gatewayMethod.equals("POST", ignoreCase = true)) {
                                            TtsInputBox("POST Body 模板", gatewayBody, "{\"input\":\"{{text}}\",\"voice\":\"{{code}}\"}") {
                                                gatewayBody = it
                                            }
                                        }
                                        TtsInputBox("自定义请求头（可选，每行 Key: Value 或 JSON）", gatewayHeaders, "Authorization: Bearer ...") {
                                            gatewayHeaders = it
                                        }
                                    }
                                }

                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MiuixTheme.colorScheme.primary)
                                        .hyperOsPressScale(pressedScale = 0.96f, hapticOnTap = true) {
                                            onUpdateConfig(
                                                ttsConfig.copy(
                                                    baiduApiKey = baiduAk.trim(),
                                                    baiduSecretKey = baiduSk.trim(),
                                                    customGatewayUrl = gatewayUrl.trim(),
                                                    customGatewayMethod = gatewayMethod.uppercase(),
                                                    customGatewayBody = gatewayBody.trim(),
                                                    customGatewayHeaders = gatewayHeaders.trim(),
                                                ),
                                            )
                                            statusBanner = "已保存 MultiTTS 引擎配置"
                                        }
                                        .padding(vertical = 13.dp),
                                ) {
                                    Text(
                                        text = "保存引擎配置",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.onPrimary,
                                    )
                                }
                            }
                        }

                        else -> {
                            var newPattern by remember { mutableStateOf("") }
                            var newReplacement by remember { mutableStateOf("") }
                            var newIsRegex by remember { mutableStateOf(false) }

                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(12.dp),
                                    ) {
                                        Text(
                                            text = "新增多音字 / 发音替换规则（兼容 replaces.yaml）",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MiuixTheme.colorScheme.onSurface,
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Box(modifier = Modifier.weight(1f)) {
                                                TtsInputBox("原文", newPattern, "如：重逢") { newPattern = it }
                                            }
                                            Box(modifier = Modifier.weight(1f)) {
                                                TtsInputBox("读音替换", newReplacement, "如：虫逢") { newReplacement = it }
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Text("正则模式", fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                                Switch(checked = newIsRegex, onCheckedChange = { newIsRegex = it })
                                            }
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MiuixTheme.colorScheme.primary)
                                                    .hyperOsPressScale(pressedScale = 0.94f, hapticOnTap = true) {
                                                        val p = newPattern.trim()
                                                        if (p.isNotEmpty()) {
                                                            val added = TtsReplaceRule(
                                                                id = "rep_${p.hashCode()}_${PlatformBridge.currentTimeMillis()}",
                                                                name = "$p → ${newReplacement.trim()}",
                                                                pattern = p,
                                                                replacement = newReplacement.trim(),
                                                                isRegex = newIsRegex,
                                                                enabled = true,
                                                            )
                                                            onUpdateReplaceRules(listOf(added) + replaceRules)
                                                            newPattern = ""
                                                            newReplacement = ""
                                                            statusBanner = "已添加多音字规则：${added.name}"
                                                        }
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                                            ) {
                                                Text("添加", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onPrimary)
                                            }
                                        }
                                    }
                                }

                                if (replaceRules.isEmpty()) {
                                    Card(modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            text = "暂无替换规则。点击右上角「+」可直接导入 MultiTTS 的 replaces.yaml，或在上方手动添加多音字纠偏。",
                                            fontSize = 12.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            modifier = Modifier.padding(14.dp),
                                        )
                                    }
                                } else {
                                    LazyColumn(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        contentPadding = PaddingValues(bottom = navBarBottomDp + 24.dp),
                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                    ) {
                                        items(replaceRules, key = { it.id }) { rule ->
                                            Card(modifier = Modifier.fillMaxWidth()) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "${rule.pattern}  →  ${rule.replacement.ifBlank { "(删除)" }}",
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = MiuixTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        if (rule.isRegex) {
                                                            Text(
                                                                text = "正则表达式",
                                                                fontSize = 10.sp,
                                                                color = MiuixTheme.colorScheme.primary,
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = "删",
                                                        fontSize = 12.sp,
                                                        color = Color(0xFFEF4444).copy(alpha = 0.85f),
                                                        modifier = Modifier
                                                            .clickable {
                                                                onUpdateReplaceRules(replaceRules.filterNot { it.id == rule.id })
                                                            }
                                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                                    )
                                                    Switch(
                                                        checked = rule.enabled,
                                                        onCheckedChange = { on ->
                                                            onUpdateReplaceRules(
                                                                replaceRules.map {
                                                                    if (it.id == rule.id) it.copy(enabled = on) else it
                                                                },
                                                            )
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Morphing Blur Top Bar with Import & Back Glass Highlight Buttons
        Box(modifier = Modifier.align(Alignment.TopCenter)) {
            MiuixMorphingTopBar(
                title = "语音朗读",
                subtitle = "MultiTTS · 当前旁白：${activeNarrator.name}",
                collapseFraction = collapseFraction,
                isScrolling = listState.isScrollInProgress,
                backdrop = backdrop,
                blurEnabled = readerSettings.enableSoftGlowBlur,
                actions = {
                    MiuixGlassHighlightButton(
                        icon = MiuixReaderIcons.Plus,
                        contentDescription = "导入 MultiTTS 配置",
                        backdrop = backdrop,
                        blurEnabled = readerSettings.enableSoftGlowBlur,
                        highlighted = importedSpeakers.isEmpty(),
                        onClick = { triggerImportFile() },
                    )
                    MiuixGlassHighlightButton(
                        icon = MiuixReaderIcons.BackChevron,
                        contentDescription = "返回",
                        backdrop = backdrop,
                        blurEnabled = readerSettings.enableSoftGlowBlur,
                        highlighted = false,
                        onClick = onBack,
                    )
                },
            )
        }
    }
}

@Composable
private fun SmallTtsRolePill(
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) accent else accent.copy(alpha = 0.12f))
            .hyperOsPressScale(pressedScale = 0.92f, hapticOnTap = true, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (active) Color.White else accent,
        )
    }
}

@Composable
private fun TtsInputBox(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(11.dp))
                .background(MiuixTheme.colorScheme.surfaceContainer)
                .border(
                    width = 0.6.dp,
                    color = MiuixTheme.colorScheme.outline.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(11.dp),
                )
                .padding(horizontal = 10.dp, vertical = 9.dp),
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
