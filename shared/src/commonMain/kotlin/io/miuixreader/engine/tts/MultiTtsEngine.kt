package io.miuixreader.engine.tts

import androidx.compose.ui.graphics.ImageBitmap
import io.miuixreader.engine.sync.MiniZipReader
import io.miuixreader.platform.PlatformBridge
import io.miuixreader.platform.WebDavHttpResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.coroutines.resume
import kotlin.math.roundToInt

@Serializable
data class TtsSpeaker(
    val id: String,
    val engineCode: String,
    val engineName: String,
    val code: String,
    val name: String,
    val desc: String = "",
    val gender: Int = 2, // 0 = 女, 1 = 男, 2 = 未知
    val locale: String = "zh-CN",
    val param: String = "",
    val speed: Float = 1.0f,
    val pitch: Float = 1.0f,
    val volume: Float = 1.0f,
    val sampleRate: Int = 16000,
    val avatarRelPath: String? = null,
    val qualityRank: Int = 1,
    val httpUrlTemplate: String? = null,
    val httpMethod: String = "GET",
    val httpHeadersJson: String? = null,
    val httpBodyTemplate: String? = null,
) {
    val isSystemVoice: Boolean get() = engineCode == "ios"
    val isBaiduOnline: Boolean get() = engineCode.equals("bdotts", ignoreCase = true)
    val isHttpTtsRule: Boolean get() = engineCode == "httptts"

    fun baiduPer(): String = param.substringBefore(',').trim().ifEmpty { code }
    fun baiduPdt(): String = param.substringAfter(',', "").trim().ifEmpty { "112" }
}

@Serializable
data class TtsReplaceRule(
    val id: String,
    val name: String = "",
    val pattern: String,
    val replacement: String = "",
    val isRegex: Boolean = false,
    val enabled: Boolean = true,
)

@Serializable
data class MultiTtsConfig(
    val narratorSpeakerId: String = "",
    val dialogueSpeakerId: String = "",
    val enableDualRole: Boolean = false,
    val globalSpeed: Float = 1.0f,
    val globalPitch: Float = 1.0f,
    val globalVolume: Float = 1.0f,
    val sentencePauseMs: Int = 160,
    val baiduApiKey: String = "",
    val baiduSecretKey: String = "",
    val customGatewayUrl: String = "",
    val customGatewayMethod: String = "GET",
    val customGatewayBody: String = "",
    val customGatewayHeaders: String = "",
)

data class TtsUtterance(
    val index: Int,
    val text: String,
    val isDialogue: Boolean,
    val charOffsetInChapter: Int,
)

data class MultiTtsImportSummary(
    val importedSpeakers: Int,
    val importedAvatars: Int,
    val importedReplaces: Int,
    val engineLabels: List<String>,
    val message: String,
)

/**
 * Full MultiTTS Engine for Folio iOS:
 * - Parses MultiTTS `.zip` voice packs (including nested `.zip` wrappers), `engines.yaml`, `config.yaml`,
 *   `replaces.yaml`, PNG avatars, and Legado `httpTTS.json`.
 * - Supports Apple native `AVSpeechSynthesizer` (including Enhanced/Premium Chinese voices),
 *   Baidu Official OAuth TTS (`tsn.baidu.com/text2audio` mapped from `BDoTTS` `config.yaml`),
 *   custom HTTP TTS gateways (`tts-server` / CosyVoice / FishSpeech / GPT-SoVITS / OpenAI),
 *   and Legado `httpTTS.json` templates.
 * - Splits chapters into Narration vs Dialogue segments for MultiTTS dual-role reading.
 */
object MultiTtsEngine {

    private const val PREF_KEY_TTS_CONFIG = "folio_multitts_config_v1"
    private const val PREF_KEY_TTS_SPEAKERS = "folio_multitts_speakers_v1"
    private const val PREF_KEY_TTS_REPLACES = "folio_multitts_replaces_v1"

    private val ttsJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    private val avatarBitmapCache = LinkedHashMap<String, ImageBitmap?>()

    // Cached Baidu OAuth access token (valid ~30 days; refreshed cleanly in-memory per session)
    private var cachedBaiduTokenKey: String = ""
    private var cachedBaiduToken: String? = null
    private var cachedBaiduTokenExpireMs: Long = 0L

    fun loadConfig(): MultiTtsConfig {
        val raw = PlatformBridge.loadString(PREF_KEY_TTS_CONFIG) ?: return MultiTtsConfig()
        return runCatching { ttsJson.decodeFromString<MultiTtsConfig>(raw) }.getOrDefault(MultiTtsConfig())
    }

    fun saveConfig(config: MultiTtsConfig) {
        runCatching { PlatformBridge.saveString(PREF_KEY_TTS_CONFIG, ttsJson.encodeToString(config)) }
    }

    fun loadImportedSpeakers(): List<TtsSpeaker> {
        val raw = PlatformBridge.readAppDataFile("tts/speakers.json")
            ?: PlatformBridge.loadString(PREF_KEY_TTS_SPEAKERS)
            ?: return emptyList()
        return runCatching { ttsJson.decodeFromString<List<TtsSpeaker>>(raw) }.getOrDefault(emptyList())
    }

    fun saveImportedSpeakers(speakers: List<TtsSpeaker>) {
        val encoded = runCatching { ttsJson.encodeToString(speakers) }.getOrNull() ?: return
        PlatformBridge.saveAppDataFile("tts/speakers.json", encoded)
    }

    fun loadReplaceRules(): List<TtsReplaceRule> {
        val raw = PlatformBridge.readAppDataFile("tts/replaces.json")
            ?: PlatformBridge.loadString(PREF_KEY_TTS_REPLACES)
            ?: return emptyList()
        return runCatching { ttsJson.decodeFromString<List<TtsReplaceRule>>(raw) }.getOrDefault(emptyList())
    }

    fun saveReplaceRules(rules: List<TtsReplaceRule>) {
        val encoded = runCatching { ttsJson.encodeToString(rules) }.getOrNull() ?: return
        PlatformBridge.saveAppDataFile("tts/replaces.json", encoded)
    }

    fun loadSystemSpeakers(): List<TtsSpeaker> {
        val rawJson = PlatformBridge.listSystemTtsVoicesJson()
        val parsed = runCatching { ttsJson.parseToJsonElement(rawJson) }.getOrNull() as? JsonArray
            ?: return listOf(defaultFallbackSystemSpeaker())
        val out = parsed.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: id
            val locale = obj["locale"]?.jsonPrimitive?.contentOrNull ?: "zh-CN"
            val quality = obj["quality"]?.jsonPrimitive?.intOrNull ?: 1
            val gender = obj["gender"]?.jsonPrimitive?.intOrNull ?: 2
            val qualityLabel = when (quality) {
                3 -> "优质离线"
                2 -> "增强离线"
                else -> "标准离线"
            }
            TtsSpeaker(
                id = "ios:$id",
                engineCode = "ios",
                engineName = "iOS 系统语音",
                code = id,
                name = name,
                desc = "$locale · $qualityLabel",
                gender = gender,
                locale = locale,
                qualityRank = quality,
            )
        }
        return if (out.isNotEmpty()) out else listOf(defaultFallbackSystemSpeaker())
    }

    fun defaultFallbackSystemSpeaker(): TtsSpeaker = TtsSpeaker(
        id = "ios:default-zh-CN",
        engineCode = "ios",
        engineName = "iOS 系统语音",
        code = "",
        name = "系统默认中文",
        desc = "zh-CN · 离线可用",
        gender = 0,
        locale = "zh-CN",
        qualityRank = 1,
    )

    fun allAvailableSpeakers(imported: List<TtsSpeaker>, system: List<TtsSpeaker>): List<TtsSpeaker> =
        imported + system

    fun resolveSpeaker(
        speakerId: String,
        imported: List<TtsSpeaker>,
        system: List<TtsSpeaker>,
    ): TtsSpeaker {
        val all = allAvailableSpeakers(imported, system)
        if (speakerId.isNotBlank()) {
            all.firstOrNull { it.id == speakerId }?.let { return it }
        }
        return system.firstOrNull { it.locale.startsWith("zh", ignoreCase = true) }
            ?: all.firstOrNull()
            ?: defaultFallbackSystemSpeaker()
    }

    fun loadAvatarBitmap(relPath: String?): ImageBitmap? {
        if (relPath.isNullOrBlank()) return null
        if (relPath in avatarBitmapCache) return avatarBitmapCache[relPath]
        val bytes = PlatformBridge.readAppDataBytes(relPath)
        val bmp = bytes?.let { PlatformBridge.decodeImageBitmap(it) }
        if (avatarBitmapCache.size > 120) {
            avatarBitmapCache.keys.firstOrNull()?.let { avatarBitmapCache.remove(it) }
        }
        avatarBitmapCache[relPath] = bmp
        return bmp
    }

    /**
     * Imports a user-selected file from iOS Files:
     * - MultiTTS `.zip` voice pack (supports outer wrapper `.zip` containing inner `.zip`!)
     * - MultiTTS `config.yaml` / `replaces.yaml`
     * - Legado `httpTTS.json`
     */
    suspend fun importPickedFile(
        fileName: String,
        bytes: ByteArray,
        existingSpeakers: List<TtsSpeaker>,
        existingReplaces: List<TtsReplaceRule>,
    ): Result<Pair<Pair<List<TtsSpeaker>, List<TtsReplaceRule>>, MultiTtsImportSummary>> = withContext(Dispatchers.Default) {
        val lower = fileName.lowercase()
        val isZip = lower.endsWith(".zip") || (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte())

        if (isZip) {
            return@withContext importMultiTtsZip(bytes, existingSpeakers, existingReplaces)
        }

        val text = bytes.decodeToString()
        if (lower.endsWith(".json") || text.trimStart().startsWith("[") || text.trimStart().startsWith("{")) {
            val httpSpeakers = parseLegadoHttpTtsJson(text)
            if (httpSpeakers.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("未在该 JSON 中解析到有效的 Legado 朗读引擎规则"))
            }
            val merged = mergeSpeakers(existingSpeakers, httpSpeakers)
            saveImportedSpeakers(merged)
            val summary = MultiTtsImportSummary(
                importedSpeakers = httpSpeakers.size,
                importedAvatars = 0,
                importedReplaces = 0,
                engineLabels = listOf("Legado HTTP TTS"),
                message = "已导入 ${httpSpeakers.size} 个 Legado HTTP 朗读引擎",
            )
            return@withContext Result.success((merged to existingReplaces) to summary)
        }

        // YAML file: either `replaces.yaml` or `config.yaml`
        val isReplacesFile = lower.contains("replace") ||
            (!text.contains("org.nobody.multitts.tts.speaker.Speaker") && text.contains("pattern:"))
        if (isReplacesFile) {
            val rules = parseReplacesYaml(text)
            if (rules.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("未解析到有效的多音字替换规则"))
            }
            val mergedRules = mergeReplaces(existingReplaces, rules)
            saveReplaceRules(mergedRules)
            val summary = MultiTtsImportSummary(
                importedSpeakers = 0,
                importedAvatars = 0,
                importedReplaces = rules.size,
                engineLabels = emptyList(),
                message = "已导入 ${rules.size} 条 MultiTTS 多音字替换规则",
            )
            return@withContext Result.success((existingSpeakers to mergedRules) to summary)
        } else {
            val speakers = parseMultiTtsConfigYaml(text, emptyMap(), emptyMap())
            if (speakers.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("未在 YAML 中解析到 MultiTTS 发音人配置"))
            }
            val merged = mergeSpeakers(existingSpeakers, speakers)
            saveImportedSpeakers(merged)
            val engines = speakers.map { it.engineName }.distinct()
            val summary = MultiTtsImportSummary(
                importedSpeakers = speakers.size,
                importedAvatars = 0,
                importedReplaces = 0,
                engineLabels = engines,
                message = "已导入 ${speakers.size} 个发音人（${engines.joinToString(" / ")}）",
            )
            return@withContext Result.success((merged to existingReplaces) to summary)
        }
    }

    private fun importMultiTtsZip(
        rawZipBytes: ByteArray,
        existingSpeakers: List<TtsSpeaker>,
        existingReplaces: List<TtsReplaceRule>,
    ): Result<Pair<Pair<List<TtsSpeaker>, List<TtsReplaceRule>>, MultiTtsImportSummary>> {
        // Support nested zip archives (e.g. `语音朗读.zip` wrapping `【在线】 BDoTTS(百度在线).zip`)!
        var activeZipBytes = rawZipBytes
        var entryNames = MiniZipReader.listEntryNames(activeZipBytes)
        val hasDirectConfig = entryNames.any {
            val base = it.substringAfterLast('/').lowercase()
            base == "config.yaml" || base == "config.yml" || base == "replaces.yaml" || base == "engines.yaml"
        }
        if (!hasDirectConfig) {
            val innerZipPath = entryNames.firstOrNull { it.lowercase().endsWith(".zip") }
            if (innerZipPath != null) {
                val inner = MiniZipReader.extractByExactPaths(activeZipBytes, setOf(innerZipPath))[innerZipPath]
                if (inner != null && inner.isNotEmpty()) {
                    activeZipBytes = inner
                    entryNames = MiniZipReader.listEntryNames(activeZipBytes)
                }
            }
        }

        val configPath = entryNames.firstOrNull {
            val b = it.substringAfterLast('/').lowercase()
            b == "config.yaml" || b == "config.yml"
        }
        val enginesPath = entryNames.firstOrNull {
            val b = it.substringAfterLast('/').lowercase()
            b == "engines.yaml" || b == "engines.yml"
        }
        val replacesPath = entryNames.firstOrNull {
            val b = it.substringAfterLast('/').lowercase()
            b == "replaces.yaml" || b == "replaces.yml"
        }
        val avatarPaths = entryNames.filter { p ->
            val low = p.lowercase()
            !low.endsWith("/") && (low.endsWith(".png") || low.endsWith(".jpg") || low.endsWith(".jpeg") || low.endsWith(".webp"))
        }

        val wanted = buildSet {
            configPath?.let { add(it) }
            enginesPath?.let { add(it) }
            replacesPath?.let { add(it) }
            addAll(avatarPaths.take(200))
        }
        if (wanted.isEmpty()) {
            return Result.failure(IllegalArgumentException("压缩包内未找到 MultiTTS 配置文件（config.yaml / replaces.yaml）"))
        }

        val extracted = MiniZipReader.extractByExactPaths(activeZipBytes, wanted)

        // Save extracted PNG avatars into appData/tts/avatars/<stem>.png & index by lowercase filename
        val avatarMapByFileName = HashMap<String, String>()
        var savedAvatarCount = 0
        for (ap in avatarPaths) {
            val data = extracted[ap] ?: continue
            val cleanBase = ap.substringAfterLast('/').replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
            val relPath = "tts/avatars/$cleanBase"
            if (PlatformBridge.saveAppDataBytes(relPath, data)) {
                avatarMapByFileName[cleanBase.lowercase()] = relPath
                avatarMapByFileName[cleanBase.substringBeforeLast('.').lowercase()] = relPath
                avatarBitmapCache.remove(relPath)
                savedAvatarCount++
            }
        }

        val engineNamesByCode = enginesPath?.let { ep ->
            extracted[ep]?.decodeToString()?.let { parseEnginesYaml(it) }
        }.orEmpty()

        val parsedSpeakers = configPath?.let { cp ->
            extracted[cp]?.decodeToString()?.let { parseMultiTtsConfigYaml(it, engineNamesByCode, avatarMapByFileName) }
        }.orEmpty()

        val parsedReplaces = replacesPath?.let { rp ->
            extracted[rp]?.decodeToString()?.let { parseReplacesYaml(it) }
        }.orEmpty()

        if (parsedSpeakers.isEmpty() && parsedReplaces.isEmpty()) {
            return Result.failure(IllegalArgumentException("未能从压缩包解析出任何发音人或替换规则"))
        }

        val mergedSpeakers = mergeSpeakers(existingSpeakers, parsedSpeakers)
        val mergedReplaces = mergeReplaces(existingReplaces, parsedReplaces)
        if (parsedSpeakers.isNotEmpty()) saveImportedSpeakers(mergedSpeakers)
        if (parsedReplaces.isNotEmpty()) saveReplaceRules(mergedReplaces)

        val engineLabels = parsedSpeakers.map { it.engineName }.distinct()
        val msg = buildString {
            append("已导入 MultiTTS 配置：")
            if (parsedSpeakers.isNotEmpty()) append("${parsedSpeakers.size} 个发音人")
            if (savedAvatarCount > 0) append(" · $savedAvatarCount 张头像")
            if (parsedReplaces.isNotEmpty()) append(" · ${parsedReplaces.size} 条替换规则")
        }
        return Result.success(
            (mergedSpeakers to mergedReplaces) to MultiTtsImportSummary(
                importedSpeakers = parsedSpeakers.size,
                importedAvatars = savedAvatarCount,
                importedReplaces = parsedReplaces.size,
                engineLabels = engineLabels,
                message = msg,
            ),
        )
    }

    /**
     * Parses MultiTTS `engines.yaml`:
     * ```
     * engines:
     * - code: bdotts
     *   name: BDoTTS
     * ```
     */
    private fun parseEnginesYaml(yaml: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        var curCode: String? = null
        var curName: String? = null
        fun flush() {
            val c = curCode?.takeIf { it.isNotBlank() }
            if (c != null) result[c] = curName?.takeIf { it.isNotBlank() } ?: c
            curCode = null
            curName = null
        }
        for (rawLine in yaml.lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("!!")) continue
            if (trimmed.startsWith("- ")) {
                flush()
                val rest = trimmed.removePrefix("- ").trim()
                if (':' in rest) {
                    val k = rest.substringBefore(':').trim()
                    val v = cleanYamlScalar(rest.substringAfter(':'))
                    if (k == "code") curCode = v
                    if (k == "name") curName = v
                }
            } else if (':' in trimmed) {
                val k = trimmed.substringBefore(':').trim()
                val v = cleanYamlScalar(trimmed.substringAfter(':'))
                if (k == "code") curCode = v
                if (k == "name") curName = v
            }
        }
        flush()
        return result
    }

    /**
     * Parses MultiTTS `config.yaml` containing engine blocks and `!!org.nobody.multitts.tts.speaker.Speaker` entries.
     */
    private fun parseMultiTtsConfigYaml(
        yaml: String,
        engineNamesByCode: Map<String, String>,
        avatarMapByKey: Map<String, String>,
    ): List<TtsSpeaker> {
        val speakers = mutableListOf<TtsSpeaker>()
        var currentEngineCode = "multitts"
        var fields: MutableMap<String, String>? = null

        fun flushSpeaker() {
            val f = fields ?: return
            fields = null
            val code = f["code"].orEmpty().trim()
            val name = f["name"].orEmpty().trim().ifEmpty { code }
            if (name.isBlank()) return
            val param = f["param"].orEmpty().trim()
            val rawAvatar = f["avatar"].orEmpty().trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            val resolvedAvatar = rawAvatar?.lowercase()?.let { avatarMapByKey[it] }
                ?: avatarMapByKey[code.lowercase()]
                ?: avatarMapByKey[code.trimEnd('_').lowercase()]
                ?: avatarMapByKey[name.lowercase()]

            val engineName = engineNamesByCode[currentEngineCode] ?: when {
                currentEngineCode.equals("bdotts", ignoreCase = true) -> "BDoTTS (百度在线)"
                else -> currentEngineCode
            }
            val uniqueKey = "$currentEngineCode:${code.ifBlank { name }}:${param.ifBlank { speakers.size.toString() }}"
            speakers += TtsSpeaker(
                id = uniqueKey,
                engineCode = currentEngineCode,
                engineName = engineName,
                code = code,
                name = name,
                desc = f["desc"].orEmpty().takeUnless { it.equals("null", ignoreCase = true) }.orEmpty(),
                gender = f["gender"]?.toIntOrNull() ?: 2,
                locale = f["locale"].orEmpty().ifBlank { "zh-CN" },
                param = param,
                speed = f["speed"]?.toFloatOrNull()?.coerceIn(0.5f, 2.5f) ?: 1.0f,
                pitch = f["pitch"]?.toFloatOrNull()?.coerceIn(0.5f, 2.0f) ?: 1.0f,
                volume = f["volume"]?.toFloatOrNull()?.coerceIn(0.1f, 2.0f) ?: 1.0f,
                sampleRate = f["sampleRate"]?.toIntOrNull() ?: 16000,
                avatarRelPath = resolvedAvatar,
            )
        }

        for (rawLine in yaml.lineSequence()) {
            if (rawLine.isBlank()) continue
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("#")) continue

            // Top-level engine key (no leading indentation, ends with `:`, not a list item)
            if (!rawLine.startsWith(" ") && !rawLine.startsWith("\t") && !rawLine.startsWith("-") && trimmed.endsWith(":")) {
                flushSpeaker()
                currentEngineCode = trimmed.removeSuffix(":").trim()
                continue
            }

            if (trimmed.startsWith("- ")) {
                flushSpeaker()
                fields = LinkedHashMap()
                val rest = trimmed.removePrefix("- ").trim()
                if (!rest.startsWith("!!") && ':' in rest) {
                    val k = rest.substringBefore(':').trim()
                    val v = cleanYamlScalar(rest.substringAfter(':'))
                    fields?.put(k, v)
                }
                continue
            }

            if (fields != null && ':' in trimmed) {
                val k = trimmed.substringBefore(':').trim()
                val v = cleanYamlScalar(trimmed.substringAfter(':'))
                fields?.put(k, v)
            }
        }
        flushSpeaker()
        return speakers
    }

    private fun parseReplacesYaml(yaml: String): List<TtsReplaceRule> {
        val rules = mutableListOf<TtsReplaceRule>()
        var fields: MutableMap<String, String>? = null
        fun flush() {
            val f = fields ?: return
            fields = null
            val pat = (f["pattern"] ?: f["match"] ?: f["from"] ?: f["src"]).orEmpty()
            if (pat.isBlank()) return
            val rep = (f["replacement"] ?: f["replace"] ?: f["to"] ?: f["dst"]).orEmpty()
            val name = (f["name"] ?: f["comment"] ?: "$pat -> $rep").trim()
            val isRegex = (f["isRegex"] ?: f["regex"] ?: "false").equals("true", ignoreCase = true)
            val enabled = !(f["enabled"] ?: f["enable"] ?: "true").equals("false", ignoreCase = true)
            rules += TtsReplaceRule(
                id = "rep_${pat.hashCode()}_${rep.hashCode()}",
                name = name,
                pattern = pat,
                replacement = rep,
                isRegex = isRegex,
                enabled = enabled,
            )
        }
        for (rawLine in yaml.lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            if (trimmed.startsWith("- ")) {
                flush()
                fields = LinkedHashMap()
                val rest = trimmed.removePrefix("- ").trim()
                if (!rest.startsWith("!!") && ':' in rest) {
                    fields?.put(rest.substringBefore(':').trim(), cleanYamlScalar(rest.substringAfter(':')))
                }
                continue
            }
            if (fields != null && ':' in trimmed) {
                fields?.put(trimmed.substringBefore(':').trim(), cleanYamlScalar(trimmed.substringAfter(':')))
            } else if (fields == null && ':' in trimmed && !trimmed.endsWith(":")) {
                // Simple `词A: 词B` flat YAML dictionary support!
                val k = cleanYamlScalar(trimmed.substringBefore(':'))
                val v = cleanYamlScalar(trimmed.substringAfter(':'))
                if (k.isNotBlank()) {
                    rules += TtsReplaceRule(
                        id = "rep_${k.hashCode()}_${v.hashCode()}",
                        name = "$k → $v",
                        pattern = k,
                        replacement = v,
                        isRegex = false,
                        enabled = true,
                    )
                }
            }
        }
        flush()
        return rules
    }

    /**
     * Parses Legado `httpTTS.json` (array or single JSON object).
     */
    private fun parseLegadoHttpTtsJson(rawJson: String): List<TtsSpeaker> {
        val root = runCatching { ttsJson.parseToJsonElement(rawJson.trim()) }.getOrNull() ?: return emptyList()
        val items: List<JsonElement> = when (root) {
            is JsonArray -> root
            is JsonObject -> listOf(root)
            else -> emptyList()
        }
        return items.mapIndexedNotNull { idx, elem ->
            val obj = elem as? JsonObject ?: return@mapIndexedNotNull null
            val url = obj["url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (url.isBlank()) return@mapIndexedNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "HTTP TTS #${idx + 1}" }
            val header = obj["header"]?.jsonPrimitive?.contentOrNull?.trim()
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: "httptts_${name.hashCode()}_$idx"
            // Legado httpTTS supports `url,{"method":"POST","body":"...","headers":{...}}`
            val splitIdx = url.indexOf(",{")
            val baseUrl = if (splitIdx > 0) url.substring(0, splitIdx).trim() else url
            var method = "GET"
            var bodyTpl: String? = null
            var mergedHeaders = header
            if (splitIdx > 0) {
                val optJson = runCatching { ttsJson.parseToJsonElement(url.substring(splitIdx + 1)).jsonObject }.getOrNull()
                if (optJson != null) {
                    optJson["method"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let { method = it.uppercase() }
                    optJson["body"]?.jsonPrimitive?.contentOrNull?.let { bodyTpl = it }
                    optJson["headers"]?.toString()?.let { if (mergedHeaders.isNullOrBlank()) mergedHeaders = it }
                }
            }
            TtsSpeaker(
                id = "httptts:$id",
                engineCode = "httptts",
                engineName = "Legado HTTP TTS",
                code = id,
                name = name,
                desc = baseUrl.substringBefore('?').take(46),
                gender = 2,
                locale = "zh-CN",
                httpUrlTemplate = baseUrl,
                httpMethod = method,
                httpHeadersJson = mergedHeaders,
                httpBodyTemplate = bodyTpl,
            )
        }
    }

    private fun cleanYamlScalar(raw: String): String {
        val s = raw.trim()
        if (s.equals("null", ignoreCase = true) || s == "~") return ""
        return if ((s.startsWith("\"") && s.endsWith("\"") && s.length >= 2) ||
            (s.startsWith("'") && s.endsWith("'") && s.length >= 2)
        ) {
            s.substring(1, s.length - 1)
        } else {
            s
        }
    }

    private fun mergeSpeakers(existing: List<TtsSpeaker>, incoming: List<TtsSpeaker>): List<TtsSpeaker> {
        val map = LinkedHashMap<String, TtsSpeaker>()
        existing.forEach { map[it.id] = it }
        incoming.forEach { map[it.id] = it }
        return map.values.toList()
    }

    private fun mergeReplaces(existing: List<TtsReplaceRule>, incoming: List<TtsReplaceRule>): List<TtsReplaceRule> {
        val map = LinkedHashMap<String, TtsReplaceRule>()
        existing.forEach { map[it.id] = it }
        incoming.forEach { map[it.id] = it }
        return map.values.toList()
    }

    /**
     * Applies MultiTTS `replaces.yaml` rules to a spoken text segment safely.
     */
    fun applyReplaceRules(text: String, rules: List<TtsReplaceRule>): String {
        if (rules.isEmpty() || text.isBlank()) return text
        var out = text
        for (rule in rules) {
            if (!rule.enabled || rule.pattern.isEmpty()) continue
            out = if (rule.isRegex) {
                runCatching { Regex(rule.pattern).replace(out, rule.replacement) }.getOrDefault(out)
            } else {
                out.replace(rule.pattern, rule.replacement)
            }
        }
        return out
    }

    /**
     * Splits a chapter body into speakable utterances, automatically detecting quoted dialogue
     * (`“...”`, `「...」`, `『...』`, `"..."`) when MultiTTS dual-role mode is enabled!
     */
    fun splitChapterIntoUtterances(
        chapterText: String,
        dualRoleEnabled: Boolean,
        replaceRules: List<TtsReplaceRule>,
    ): List<TtsUtterance> {
        if (chapterText.isBlank()) return emptyList()
        val utterances = mutableListOf<TtsUtterance>()
        val quoteRegex = Regex("""[“「『"]([^”」』"\n]{2,260})[”」』"]""")
        val sentenceSplitRegex = Regex("""(?<=[。！？；!?…])""")

        var offset = 0
        val lines = chapterText.split('\n')
        for (rawLine in lines) {
            val lineStart = offset
            offset += rawLine.length + 1
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue

            fun emitSegment(rawSeg: String, isDialogue: Boolean, segOffset: Int) {
                val cleaned = applyReplaceRules(rawSeg.trim(), replaceRules).trim()
                if (cleaned.isEmpty()) return
                if (cleaned.length <= 200) {
                    utterances += TtsUtterance(
                        index = utterances.size,
                        text = cleaned,
                        isDialogue = isDialogue,
                        charOffsetInChapter = segOffset,
                    )
                } else {
                    val parts = cleaned.split(sentenceSplitRegex).filter { it.isNotBlank() }
                    var buf = StringBuilder()
                    var partOff = segOffset
                    for (p in parts) {
                        if (buf.length + p.length > 200 && buf.isNotEmpty()) {
                            utterances += TtsUtterance(
                                index = utterances.size,
                                text = buf.toString().trim(),
                                isDialogue = isDialogue,
                                charOffsetInChapter = partOff,
                            )
                            partOff += buf.length
                            buf = StringBuilder()
                        }
                        buf.append(p)
                    }
                    if (buf.isNotBlank()) {
                        utterances += TtsUtterance(
                            index = utterances.size,
                            text = buf.toString().trim(),
                            isDialogue = isDialogue,
                            charOffsetInChapter = partOff,
                        )
                    }
                }
            }

            if (!dualRoleEnabled) {
                emitSegment(trimmed, isDialogue = false, segOffset = lineStart)
            } else {
                var cursor = 0
                for (m in quoteRegex.findAll(trimmed)) {
                    if (m.range.first > cursor) {
                        emitSegment(trimmed.substring(cursor, m.range.first), isDialogue = false, segOffset = lineStart + cursor)
                    }
                    val spokenQuote = m.groupValues[1].trim()
                    if (spokenQuote.isNotEmpty()) {
                        emitSegment(spokenQuote, isDialogue = true, segOffset = lineStart + m.range.first)
                    }
                    cursor = m.range.last + 1
                }
                if (cursor < trimmed.length) {
                    emitSegment(trimmed.substring(cursor), isDialogue = false, segOffset = lineStart + cursor)
                }
            }
        }
        return utterances
    }

    /**
     * Synthesizes HTTP/Baidu audio bytes for non-system speakers (can be called ahead of time to prefetch!).
     */
    suspend fun synthesizeAudioBytes(
        text: String,
        speaker: TtsSpeaker,
        config: MultiTtsConfig,
    ): Result<ByteArray> = withContext(Dispatchers.Default) {
        val effSpeed = (speaker.speed * config.globalSpeed).coerceIn(0.5f, 2.5f)
        val effPitch = (speaker.pitch * config.globalPitch).coerceIn(0.5f, 2.0f)
        val effVol = (speaker.volume * config.globalVolume).coerceIn(0.1f, 1.5f)

        // 1. Legado `httpTTS.json` rule
        if (speaker.isHttpTtsRule && !speaker.httpUrlTemplate.isNullOrBlank()) {
            return@withContext executeTemplateHttpTts(
                urlTemplate = speaker.httpUrlTemplate,
                method = speaker.httpMethod,
                bodyTemplate = speaker.httpBodyTemplate,
                headersRaw = speaker.httpHeadersJson,
                text = text,
                speaker = speaker,
                speed = effSpeed,
                pitch = effPitch,
                volume = effVol,
            )
        }

        // 2. Custom HTTP TTS Gateway (works for BDoTTS & any imported MultiTTS YAML pack!)
        if (config.customGatewayUrl.isNotBlank()) {
            return@withContext executeTemplateHttpTts(
                urlTemplate = config.customGatewayUrl.trim(),
                method = config.customGatewayMethod.ifBlank { "GET" },
                bodyTemplate = config.customGatewayBody.takeIf { it.isNotBlank() },
                headersRaw = config.customGatewayHeaders.takeIf { it.isNotBlank() },
                text = text,
                speaker = speaker,
                speed = effSpeed,
                pitch = effPitch,
                volume = effVol,
            )
        }

        // 3. Official Baidu AI Open Platform OAuth TTS (`tsn.baidu.com/text2audio`) for BDoTTS speakers
        if (speaker.isBaiduOnline) {
            if (config.baiduApiKey.isBlank() || config.baiduSecretKey.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("BDoTTS 音色需要在「语音朗读设置」填写百度智能云 API Key / Secret Key 或自定义 HTTP 转发地址（也可切换为 iOS 系统语音免配置离线听书）"),
                )
            }
            val tokenRes = fetchBaiduOAuthToken(config.baiduApiKey.trim(), config.baiduSecretKey.trim())
            val token = tokenRes.getOrElse { return@withContext Result.failure(it) }
            val spdInt = (effSpeed * 5f).roundToInt().coerceIn(0, 15)
            val pitInt = (effPitch * 5f).roundToInt().coerceIn(0, 15)
            val volInt = (effVol * 5f).roundToInt().coerceIn(0, 15)
            val per = speaker.baiduPer()
            // Double-encode `tex` per Baidu REST TTS specification
            val texEncoded = percentEncodeUtf8(percentEncodeUtf8(text))
            val bodyForm = "tex=$texEncoded&tok=${percentEncodeUtf8(token)}&cuid=folio_ios_tts&ctp=1&lan=zh&spd=$spdInt&pit=$pitInt&vol=$volInt&per=${percentEncodeUtf8(per)}&aue=3"
            val resp = httpRequestBytesSuspend(
                method = "POST",
                url = "https://tsn.baidu.com/text2audio",
                headers = mapOf("Content-Type" to "application/x-www-form-urlencoded"),
                body = bodyForm,
            )
            return@withContext validateAudioResponse(resp, "百度语音合成")
        }

        Result.failure(
            IllegalStateException("引擎「${speaker.engineName}」需要配置自定义 HTTP 转发地址，或请切换为 iOS 系统语音"),
        )
    }

    private suspend fun fetchBaiduOAuthToken(apiKey: String, secretKey: String): Result<String> {
        val now = PlatformBridge.currentTimeMillis()
        val keySig = "$apiKey|$secretKey"
        if (cachedBaiduTokenKey == keySig && !cachedBaiduToken.isNullOrBlank() && now < cachedBaiduTokenExpireMs) {
            return Result.success(cachedBaiduToken!!)
        }
        val tokenUrl = "https://aip.baidubce.com/oauth/2.0/token?grant_type=client_credentials" +
            "&client_id=${percentEncodeUtf8(apiKey)}&client_secret=${percentEncodeUtf8(secretKey)}"
        val resp = httpRequestBytesSuspend(method = "POST", url = tokenUrl)
        if (resp.statusCode !in 200..299 || resp.body == null) {
            return Result.failure(IllegalStateException("获取百度 OAuth Token 失败 (HTTP ${resp.statusCode})"))
        }
        val text = resp.body.decodeToString()
        val obj = runCatching { ttsJson.parseToJsonElement(text).jsonObject }.getOrNull()
        val token = obj?.get("access_token")?.jsonPrimitive?.contentOrNull
        if (token.isNullOrBlank()) {
            val errDesc = obj?.get("error_description")?.jsonPrimitive?.contentOrNull ?: "API Key 或 Secret Key 无效"
            return Result.failure(IllegalStateException("百度鉴权失败：$errDesc"))
        }
        val expiresSec = obj["expires_in"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 86400L
        cachedBaiduTokenKey = keySig
        cachedBaiduToken = token
        cachedBaiduTokenExpireMs = now + (expiresSec - 300L).coerceAtLeast(600L) * 1000L
        return Result.success(token)
    }

    private suspend fun executeTemplateHttpTts(
        urlTemplate: String,
        method: String,
        bodyTemplate: String?,
        headersRaw: String?,
        text: String,
        speaker: TtsSpeaker,
        speed: Float,
        pitch: Float,
        volume: Float,
    ): Result<ByteArray> {
        val encodedText = percentEncodeUtf8(text)
        val jsonEscapedText = escapeJsonString(text)
        val legadoSpeedInt = (speed * 10f).roundToInt().coerceIn(5, 30).toString()
        val speedStr = ((speed * 100f).roundToInt() / 100f).toString()
        val pitchStr = ((pitch * 100f).roundToInt() / 100f).toString()
        val volStr = ((volume * 100f).roundToInt() / 100f).toString()

        fun expand(tpl: String, encodeForUrl: Boolean): String {
            val textVal = if (encodeForUrl) encodedText else jsonEscapedText
            return tpl
                .replace("{{java.encodeURI(speakText)}}", encodedText)
                .replace("{{speakText}}", textVal)
                .replace("{{text}}", textVal)
                .replace("{{rawText}}", jsonEscapedText)
                .replace("{{speakSpeed}}", legadoSpeedInt)
                .replace("{{speed}}", speedStr)
                .replace("{{pitch}}", pitchStr)
                .replace("{{volume}}", volStr)
                .replace("{{per}}", percentEncodeUtf8(speaker.baiduPer()))
                .replace("{{pdt}}", percentEncodeUtf8(speaker.baiduPdt()))
                .replace("{{code}}", percentEncodeUtf8(speaker.code))
                .replace("{{param}}", percentEncodeUtf8(speaker.param))
                .replace("{{name}}", if (encodeForUrl) percentEncodeUtf8(speaker.name) else escapeJsonString(speaker.name))
        }

        val finalUrl = expand(urlTemplate, encodeForUrl = true)
        val finalBody = bodyTemplate?.let { expand(it, encodeForUrl = false) }
        val headers = parseHeadersMap(headersRaw)
        val resp = httpRequestBytesSuspend(
            method = method.uppercase(),
            url = finalUrl,
            headers = headers,
            body = finalBody,
        )
        return validateAudioResponse(resp, speaker.engineName)
    }

    private fun validateAudioResponse(resp: WebDavHttpResponse, label: String): Result<ByteArray> {
        if (resp.errorMessage != null) {
            return Result.failure(IllegalStateException("$label 请求失败：${resp.errorMessage}"))
        }
        val data = resp.body
        if (resp.statusCode !in 200..299 || data == null || data.size < 64) {
            return Result.failure(IllegalStateException("$label 返回异常 (HTTP ${resp.statusCode})"))
        }
        // Detect JSON/HTML error payloads returned with HTTP 200 (classic Baidu / gateway error behavior)
        val head = data.copyOfRange(0, minOf(data.size, 32)).decodeToString().trimStart()
        if (head.startsWith("{") || head.startsWith("<html", ignoreCase = true) || head.startsWith("<!DOCTYPE", ignoreCase = true)) {
            val snippet = data.copyOfRange(0, minOf(data.size, 220)).decodeToString()
            return Result.failure(IllegalStateException("$label 返回错误而非音频：$snippet"))
        }
        return Result.success(data)
    }

    private fun parseHeadersMap(raw: String?): Map<String, String> {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return emptyMap()
        if (text.startsWith("{")) {
            val obj = runCatching { ttsJson.parseToJsonElement(text).jsonObject }.getOrNull()
            if (obj != null) {
                return obj.mapNotNull { (k, v) ->
                    v.jsonPrimitive.contentOrNull?.let { k to it }
                }.toMap()
            }
        }
        val out = LinkedHashMap<String, String>()
        for (line in text.lineSequence()) {
            val idx = line.indexOf(':')
            if (idx > 0) {
                val k = line.substring(0, idx).trim()
                val v = line.substring(idx + 1).trim()
                if (k.isNotEmpty()) out[k] = v
            }
        }
        return out
    }

    private suspend fun httpRequestBytesSuspend(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
    ): WebDavHttpResponse = suspendCancellableCoroutine { cont ->
        PlatformBridge.httpRequestBytes(
            method = method,
            urlString = url,
            headers = headers,
            body = body,
            timeoutSeconds = 15.0,
            onResult = { resp ->
                if (cont.isActive) cont.resume(resp)
            },
        )
    }

    suspend fun speakSystemSuspend(
        text: String,
        speaker: TtsSpeaker,
        config: MultiTtsConfig,
    ): Boolean = suspendCancellableCoroutine { cont ->
        val effRate = (speaker.speed * config.globalSpeed).coerceIn(0.5f, 2.2f)
        val effPitch = (speaker.pitch * config.globalPitch).coerceIn(0.5f, 2.0f)
        val effVol = (speaker.volume * config.globalVolume).coerceIn(0.1f, 1.0f)
        cont.invokeOnCancellation { PlatformBridge.ttsStop() }
        PlatformBridge.ttsSpeakSystem(
            text = text,
            voiceId = speaker.code,
            rate = effRate,
            pitch = effPitch,
            volume = effVol,
            onDone = { ok ->
                if (cont.isActive) cont.resume(ok)
            },
        )
    }

    suspend fun playAudioBytesSuspend(
        bytes: ByteArray,
        rate: Float = 1.0f,
        volume: Float = 1.0f,
    ): Boolean = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { PlatformBridge.ttsStop() }
        PlatformBridge.ttsPlayAudioBytes(
            audioBytes = bytes,
            rate = rate.coerceIn(0.5f, 2.5f),
            volume = volume.coerceIn(0.1f, 1.0f),
            onDone = { ok ->
                if (cont.isActive) cont.resume(ok)
            },
        )
    }

    private fun percentEncodeUtf8(input: String): String {
        val bytes = input.encodeToByteArray()
        val sb = StringBuilder(bytes.size * 2)
        val hex = "0123456789ABCDEF"
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            val safe = (c in 'A'.code..'Z'.code) ||
                (c in 'a'.code..'z'.code) ||
                (c in '0'.code..'9'.code) ||
                c == '-'.code || c == '_'.code || c == '.'.code || c == '~'.code
            if (safe) {
                sb.append(c.toChar())
            } else {
                sb.append('%')
                sb.append(hex[(c ushr 4) and 0x0F])
                sb.append(hex[c and 0x0F])
            }
        }
        return sb.toString()
    }

    private fun escapeJsonString(input: String): String = buildString(input.length + 8) {
        for (ch in input) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }
}
