package com.litertime.android.settings

import android.content.Context
import com.litertime.android.pipeline.VoiceMode
import com.litertime.android.pipeline.online.OnlineProviderDialect
import com.litertime.android.pipeline.online.ThinkingEffort
import com.litertime.android.storage.DownloadMirror
import com.litertime.android.ui.PastelPalette
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Properties

/**
 * The AI-mic actions that can each use their own online model. The plain [VoiceMode.WHISPER_RAW]
 * entry is the "普通纠错" action of the AI mic; the Whisper mic never uses these profiles.
 */
enum class OnlineLlmModelProfile(
    val displayName: String,
    val voiceMode: VoiceMode,
    val storageKey: String,
) {
    CORRECTION("语音纠错", VoiceMode.WHISPER_RAW, "Correction"),
    POLISH("正式润色", VoiceMode.GEMMA_POLISH_FORMAL, "Polish"),
    SCREENSHOT_CORRECTION(
        "截屏纠错",
        VoiceMode.GEMMA_SCREENSHOT_CORRECTION,
        "ScreenshotCorrection",
    ),
    SCREENSHOT_INSTRUCTION(
        "截屏指令",
        VoiceMode.GEMMA_SCREENSHOT_INSTRUCTION,
        "ScreenshotInstruction",
    ),
    SCREENSHOT_REBUTTAL(
        "截屏反驳",
        VoiceMode.GEMMA_SCREENSHOT_REBUTTAL,
        "ScreenshotRebuttal",
    );

    companion object {
        fun fromVoiceMode(mode: VoiceMode): OnlineLlmModelProfile =
            entries.firstOrNull { it.voiceMode == mode } ?: CORRECTION
    }
}

/** One profile's endpoint override. Blank / null fields fall back to the unified configuration. */
data class OnlineLlmOverride(
    val baseUrl: String = "",
    val apiKey: String = "",
    val modelName: String = "",
    /** null inherits the unified generation settings. */
    val maxTokens: Int? = null,
    val temperature: Double? = null,
    val thinkingEnabled: Boolean? = null,
    val thinkingEffort: ThinkingEffort? = null,
    /**
     * Per-profile provider adaptation. It is deliberately not inherited from the unified config:
     * each profile may point at a different endpoint, so "自动" re-detects from that profile's own
     * host and model.
     */
    val providerDialect: OnlineProviderDialect = OnlineProviderDialect.AUTO,
) {
    fun resolve(unified: ResolvedOnlineLlmConfig): ResolvedOnlineLlmConfig = ResolvedOnlineLlmConfig(
        baseUrl = baseUrl.trim().ifBlank { unified.baseUrl },
        apiKey = apiKey.trim().ifBlank { unified.apiKey },
        modelName = modelName.trim().ifBlank { unified.modelName },
        maxTokens = maxTokens ?: unified.maxTokens,
        temperature = temperature ?: unified.temperature,
        thinkingEnabled = thinkingEnabled ?: unified.thinkingEnabled,
        thinkingEffort = thinkingEffort ?: unified.thinkingEffort,
        providerDialect = providerDialect,
    )

    val isEmpty: Boolean
        get() = baseUrl.isBlank() &&
            apiKey.isBlank() &&
            modelName.isBlank() &&
            maxTokens == null &&
            temperature == null &&
            thinkingEnabled == null &&
            thinkingEffort == null &&
            providerDialect == OnlineProviderDialect.AUTO
}

/**
 * One user-defined AI-polish petal. The name is shown in the radial fan and is limited to six
 * characters; a blank system prompt falls back to [PromptTemplates.SYSTEM_PROMPT_CUSTOM_POLISH].
 * Blank endpoint fields inherit the unified online configuration.
 */
data class CustomPolishSlot(
    val name: String = DEFAULT_NAME,
    val systemPrompt: String = "",
    /** When enabled, this petal uses the endpoint/key/model below instead of the global routing. */
    val customModelEnabled: Boolean = false,
    val baseUrl: String = "",
    val apiKey: String = "",
    val modelName: String = "",
) {
    /** True when this slot should route through an online model configured just for it. */
    val hasExplicitOnlineModel: Boolean
        get() = customModelEnabled

    companion object {
        const val DEFAULT_NAME = "默认"
        const val MAX_NAME_LENGTH = 6
        const val MAX_SLOTS = 4

        /** Truncates to at most [MAX_NAME_LENGTH] Unicode code points, preserving blank input. */
        fun truncateName(raw: String): String {
            val codePoints = raw.codePoints().toArray()
            if (codePoints.size <= MAX_NAME_LENGTH) return raw
            return String(codePoints, 0, MAX_NAME_LENGTH)
        }

        /** Truncates to at most [MAX_NAME_LENGTH] Unicode code points, falling back to the default. */
        fun sanitizeName(raw: String): String = truncateName(raw.trim()).ifBlank { DEFAULT_NAME }
    }
}

/** Fully resolved OpenAI-compatible endpoint used by both the settings UI and the backend. */
data class ResolvedOnlineLlmConfig(
    val baseUrl: String,
    val apiKey: String,
    val modelName: String,
    /** Upper bound for the generated answer, sent as `max_tokens` / `max_completion_tokens`. */
    val maxTokens: Int = DEFAULT_MAX_TOKENS,
    val temperature: Double = DEFAULT_TEMPERATURE,
    val thinkingEnabled: Boolean = false,
    val thinkingEffort: ThinkingEffort = ThinkingEffort.MEDIUM,
    val providerDialect: OnlineProviderDialect = OnlineProviderDialect.AUTO,
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && modelName.isNotBlank()

    companion object {
        const val MIN_MAX_TOKENS = 64
        const val MAX_MAX_TOKENS = 32768
        const val DEFAULT_MAX_TOKENS = 8000

        const val MIN_TEMPERATURE = 0.0
        const val MAX_TEMPERATURE = 2.0
        const val DEFAULT_TEMPERATURE = 0.35
    }
}

enum class HandwritingInkColor(val displayName: String, val argb: Int) {
    WHITE("纯白", 0xFFFFFFFF.toInt()),
    SKY_BLUE("天蓝", 0xFFADDDEF.toInt()),
    EMERALD("翠绿", 0xFFB2EAD3.toInt()),
    AMBER("琥珀", 0xFFF5E29E.toInt());

    companion object {
        fun fromId(value: String?): HandwritingInkColor =
            entries.firstOrNull { it.name == value } ?: WHITE
    }
}

data class ImeSettings(
    val activeAsrModelId: String = "whisper-small",
    val activeLlmModelId: String = "gemma4-e2b",
    val useGpuForLlm: Boolean = true,
    /**
     * When enabled, AI-mic voice input is first transcribed by Whisper/ASR and only the text is
     * handed to the large model (cascade), instead of feeding audio straight into Gemma 4.
     */
    val voiceCascadeEnabled: Boolean = false,
    val whisperLanguage: String = "",
    val downloadMirror: DownloadMirror = DownloadMirror.HF_MIRROR,
    /** Prefer an OpenAI-compatible online model over the on-device Gemma 4 model. */
    val onlineLlmPreferred: Boolean = false,
    val onlineBaseUrl: String = "https://api.openai.com/v1",
    val onlineApiKey: String = "",
    val onlineModelName: String = "gpt-4o-mini",
    /** Unified generation parameters shared by every AI-mic mode unless overridden. */
    val onlineMaxTokens: Int = ResolvedOnlineLlmConfig.DEFAULT_MAX_TOKENS,
    val onlineTemperature: Double = ResolvedOnlineLlmConfig.DEFAULT_TEMPERATURE,
    val onlineThinkingEnabled: Boolean = false,
    val onlineThinkingEffort: ThinkingEffort = ThinkingEffort.MEDIUM,
    /** Provider adaptation for the thinking wire format; AUTO detects it from host + model. */
    val onlineProviderDialect: OnlineProviderDialect = OnlineProviderDialect.AUTO,
    /** When enabled each AI-mic mode may override endpoint/key/model independently. */
    val onlinePerModeModels: Boolean = false,
    /** Endpoint overrides keyed by [OnlineLlmModelProfile]. Empty values use the unified config. */
    val onlineOverrides: Map<OnlineLlmModelProfile, OnlineLlmOverride> = emptyMap(),
    /** When enabled, the AI mic grows an outer ring of user-defined polish petals. */
    val customPolishEnabled: Boolean = false,
    /** How many custom petals are shown in the outer ring, `0..`[CustomPolishSlot.MAX_SLOTS]. */
    val customPolishCount: Int = 0,
    /** Fixed-size slot storage so the settings UI can edit all four even while fewer are shown. */
    val customPolishSlots: List<CustomPolishSlot> =
        List(CustomPolishSlot.MAX_SLOTS) { CustomPolishSlot() },
    /** When enabled, every AI request is persisted under `files/ai-request-logs/`. */
    val debugRequestLoggingEnabled: Boolean = false,
    /** When enabled, a sentence-final period in the generated text is dropped before committing. */
    val stripTrailingPeriod: Boolean = false,
    /** Unified system prompt. Blank keeps the built-in default from `PromptTemplates`. */
    val systemPromptOverride: String = "",
    /** Dedicated system prompt for the screenshot instruction mode. Blank keeps the default. */
    val systemPromptScreenshotInstruction: String = "",
    /** Dedicated system prompt for the screenshot rebuttal mode. Blank keeps the default. */
    val systemPromptScreenshotRebuttal: String = "",
    /** Per-mode user prompt overrides. Blank keeps the built-in default for that mode. */
    val userPromptWhisperRaw: String = "",
    val userPromptPolishFormal: String = "",
    val userPromptScreenshotCorrection: String = "",
    val userPromptScreenshotInstruction: String = "",
    val userPromptRebuttal: String = "",
    /** Chinese handwriting delay (ms) after last stroke before auto-commit + fade-out. */
    val handwritingFadeDelayMs: Int = DEFAULT_HANDWRITING_FADE_DELAY_MS,
    val handwritingAutoCommitFirst: Boolean = true,
    val handwritingStrokeWidthDp: Float = DEFAULT_HANDWRITING_STROKE_WIDTH_DP,
    val handwritingInkColor: HandwritingInkColor = HandwritingInkColor.WHITE,
    val handwritingShowGrid: Boolean = false,
    /** When enabled, Chinese handwriting shows two side-by-side boxes for alternating writing. */
    val handwritingDualBoxEnabled: Boolean = true,
    val handwritingPanelHeightDp: Int = DEFAULT_HANDWRITING_PANEL_HEIGHT_DP,
    /** English QWERTY keyboard settings. */
    val keyboardHeightDp: Int = DEFAULT_KEYBOARD_HEIGHT_DP,
    val keyboardShowNumberRow: Boolean = false,
    val keyboardHapticEnabled: Boolean = true,
    val keyboardKeyPopupEnabled: Boolean = true,
    val keyboardAutoCapsEnabled: Boolean = true,
    val keyboardDoubleSpacePeriod: Boolean = true,
    /** Custom keyboard theme: accent 1 (selected sky-blue family). */
    val accentColor1: Int = PastelPalette.DEFAULT_ACCENT_1,
    /** Custom keyboard theme: accent 2 (Enter/Done & loaded-AI pink family). */
    val accentColor2: Int = PastelPalette.DEFAULT_ACCENT_2,
    /** Custom keyboard theme: the base canvas the subtle key surfaces are derived from. */
    val backgroundColor: Int = PastelPalette.DEFAULT_BG_CANVAS,
    val recentEmojis: String = "",
) {
    val hasCustomKeyboardColors: Boolean
        get() = accentColor1 != PastelPalette.DEFAULT_ACCENT_1 ||
            accentColor2 != PastelPalette.DEFAULT_ACCENT_2 ||
            backgroundColor != PastelPalette.DEFAULT_BG_CANVAS
    fun recentEmojiList(): List<String> =
        recentEmojis.split(RECENT_EMOJI_SEPARATOR).filter { it.isNotEmpty() }

    fun withAddedRecentEmoji(emoji: String): ImeSettings {
        if (emoji.isBlank()) return this
        val updated = (listOf(emoji) + recentEmojiList().filter { it != emoji }).take(MAX_RECENT_EMOJIS)
        return copy(recentEmojis = updated.joinToString(RECENT_EMOJI_SEPARATOR))
    }

    companion object {
        const val MIN_HANDWRITING_FADE_DELAY_MS = 400
        const val MAX_HANDWRITING_FADE_DELAY_MS = 2500
        const val DEFAULT_HANDWRITING_FADE_DELAY_MS = 1000

        const val MIN_HANDWRITING_STROKE_WIDTH_DP = 2.5f
        const val MAX_HANDWRITING_STROKE_WIDTH_DP = 10.0f
        const val DEFAULT_HANDWRITING_STROKE_WIDTH_DP = 5.0f

        const val MIN_HANDWRITING_PANEL_HEIGHT_DP = 220
        const val MAX_HANDWRITING_PANEL_HEIGHT_DP = 340
        const val DEFAULT_HANDWRITING_PANEL_HEIGHT_DP = 270

        const val MIN_KEYBOARD_HEIGHT_DP = 200
        const val MAX_KEYBOARD_HEIGHT_DP = 320
        const val DEFAULT_KEYBOARD_HEIGHT_DP = 240

        const val MAX_RECENT_EMOJIS = 32
        private const val RECENT_EMOJI_SEPARATOR = "\u001F"
    }
    /** The unified endpoint shared by every AI-mic mode unless an override is filled in. */
    val onlineUnifiedConfig: ResolvedOnlineLlmConfig
        get() = ResolvedOnlineLlmConfig(
            baseUrl = onlineBaseUrl.trim(),
            apiKey = onlineApiKey.trim(),
            modelName = onlineModelName.trim(),
            maxTokens = onlineMaxTokens,
            temperature = onlineTemperature,
            thinkingEnabled = onlineThinkingEnabled,
            thinkingEffort = onlineThinkingEffort,
            providerDialect = onlineProviderDialect,
        )

    fun onlineConfigFor(mode: VoiceMode): ResolvedOnlineLlmConfig {
        val unified = onlineUnifiedConfig
        if (!onlinePerModeModels) return unified
        val override = onlineOverrides[OnlineLlmModelProfile.fromVoiceMode(mode)] ?: return unified
        return override.resolve(unified)
    }

    fun onlineOverride(profile: OnlineLlmModelProfile): OnlineLlmOverride =
        onlineOverrides[profile] ?: OnlineLlmOverride()

    fun withOnlineOverride(
        profile: OnlineLlmModelProfile,
        override: OnlineLlmOverride,
    ): ImeSettings {
        val updated = onlineOverrides.toMutableMap()
        if (override.isEmpty) {
            updated.remove(profile)
        } else {
            updated[profile] = override
        }
        return copy(onlineOverrides = updated)
    }

    /** Number of custom petals actually rendered in the outer ring. */
    val effectiveCustomPolishCount: Int
        get() = if (!customPolishEnabled) {
            0
        } else {
            customPolishCount.coerceIn(0, CustomPolishSlot.MAX_SLOTS)
        }

    /** The four slot definitions, always padded to [CustomPolishSlot.MAX_SLOTS]. */
    val normalizedCustomPolishSlots: List<CustomPolishSlot>
        get() = List(CustomPolishSlot.MAX_SLOTS) { index ->
            customPolishSlots.getOrNull(index) ?: CustomPolishSlot()
        }

    fun customPolishSlot(index: Int): CustomPolishSlot =
        normalizedCustomPolishSlots[index.coerceIn(0, CustomPolishSlot.MAX_SLOTS - 1)]

    fun withCustomPolishSlot(index: Int, slot: CustomPolishSlot): ImeSettings {
        if (index !in 0 until CustomPolishSlot.MAX_SLOTS) return this
        val updated = normalizedCustomPolishSlots.toMutableList()
        updated[index] = slot.copy(name = CustomPolishSlot.truncateName(slot.name))
        return copy(customPolishSlots = updated)
    }

    fun withCustomPolishCount(count: Int): ImeSettings =
        copy(customPolishCount = count.coerceIn(0, CustomPolishSlot.MAX_SLOTS))

    /** Resolved endpoint for one custom slot: explicit fields first, then the unified config. */
    fun onlineConfigForCustomSlot(slot: CustomPolishSlot): ResolvedOnlineLlmConfig {
        val unified = onlineUnifiedConfig
        val explicitBaseUrl = slot.baseUrl.trim()
        return unified.copy(
            baseUrl = explicitBaseUrl.ifBlank { unified.baseUrl },
            apiKey = slot.apiKey.trim().ifBlank { unified.apiKey },
            modelName = slot.modelName.trim().ifBlank { unified.modelName },
            // A slot may point at a different host, so let the wire format re-detect itself
            // instead of inheriting the unified provider's thinking dialect.
            providerDialect = if (explicitBaseUrl.isNotBlank() && explicitBaseUrl != unified.baseUrl) {
                OnlineProviderDialect.AUTO
            } else {
                unified.providerDialect
            },
        )
    }

    fun userPromptOverride(mode: VoiceMode): String = when (mode) {
        VoiceMode.WHISPER_RAW -> userPromptWhisperRaw
        VoiceMode.GEMMA_POLISH_FORMAL -> userPromptPolishFormal
        VoiceMode.GEMMA_SCREENSHOT_CORRECTION -> userPromptScreenshotCorrection
        VoiceMode.GEMMA_SCREENSHOT_INSTRUCTION -> userPromptScreenshotInstruction
        VoiceMode.GEMMA_SCREENSHOT_REBUTTAL -> userPromptRebuttal
        // Custom petals never expose a saved user prompt: the ASR transcript or the audio is the
        // user message, and the slot's system prompt carries the instructions.
        VoiceMode.CUSTOM_POLISH -> ""
    }

    fun withUserPromptOverride(mode: VoiceMode, prompt: String): ImeSettings = when (mode) {
        VoiceMode.WHISPER_RAW -> copy(userPromptWhisperRaw = prompt)
        VoiceMode.GEMMA_POLISH_FORMAL -> copy(userPromptPolishFormal = prompt)
        VoiceMode.GEMMA_SCREENSHOT_CORRECTION -> copy(userPromptScreenshotCorrection = prompt)
        VoiceMode.GEMMA_SCREENSHOT_INSTRUCTION -> copy(userPromptScreenshotInstruction = prompt)
        VoiceMode.GEMMA_SCREENSHOT_REBUTTAL -> copy(userPromptRebuttal = prompt)
        VoiceMode.CUSTOM_POLISH -> this
    }
}

/**
 * Cross-process settings store backed by `<app>/files/ime-settings.properties` with mtime caching,
 * allowing both the IME process and `:inference` process to read fresh preferences.
 */
class ImeSettingsStore(private val appFilesDir: File) {
    constructor(context: Context) : this(context.applicationContext.filesDir)

    private val settingsFile = File(appFilesDir, "ime-settings.properties")

    @Volatile
    private var cachedMtime: Long = -1L

    @Volatile
    private var cachedSettings: ImeSettings = ImeSettings()

    @Synchronized
    fun getSettings(): ImeSettings {
        if (!settingsFile.isFile) {
            cachedMtime = -1L
            cachedSettings = ImeSettings()
            return cachedSettings
        }
        val mtime = settingsFile.lastModified()
        if (mtime == cachedMtime) {
            return cachedSettings
        }
        val props = Properties()
        runCatching {
            FileInputStream(settingsFile).use { props.load(it) }
        }
        // Migrate the old "provider radio" setting: any non-local provider meant online priority.
        val legacyOnlinePreferred = props.getProperty("llmProvider")
            ?.let { it != "LOCAL_LITERT" }
            ?: false
        val loaded = ImeSettings(
            activeAsrModelId = props.getProperty("activeAsrModelId", "whisper-small"),
            activeLlmModelId = props.getProperty("activeLlmModelId", "gemma4-e2b"),
            useGpuForLlm = props.getProperty("useGpuForLlm", "true").toBoolean(),
            voiceCascadeEnabled = props.getProperty("voiceCascadeEnabled", "false").toBoolean(),
            whisperLanguage = props.getProperty("whisperLanguage", ""),
            downloadMirror = DownloadMirror.fromId(props.getProperty("downloadMirror")),
            onlineLlmPreferred = props.getProperty("onlineLlmPreferred")?.toBoolean()
                ?: legacyOnlinePreferred,
            onlineBaseUrl = props.getProperty("onlineBaseUrl", "https://api.openai.com/v1"),
            onlineApiKey = props.getProperty("onlineApiKey", ""),
            onlineModelName = props.getProperty("onlineModelName", "gpt-4o-mini"),
            onlineMaxTokens = (props.getProperty("onlineMaxTokens")?.toIntOrNull()
                ?: ResolvedOnlineLlmConfig.DEFAULT_MAX_TOKENS)
                .coerceIn(
                    ResolvedOnlineLlmConfig.MIN_MAX_TOKENS,
                    ResolvedOnlineLlmConfig.MAX_MAX_TOKENS,
                ),
            onlineTemperature = (props.getProperty("onlineTemperature")?.toDoubleOrNull()
                ?: ResolvedOnlineLlmConfig.DEFAULT_TEMPERATURE)
                .coerceIn(
                    ResolvedOnlineLlmConfig.MIN_TEMPERATURE,
                    ResolvedOnlineLlmConfig.MAX_TEMPERATURE,
                ),
            onlineThinkingEnabled = props.getProperty("onlineThinkingEnabled", "false").toBoolean(),
            onlineThinkingEffort = ThinkingEffort.fromStorageIdOrDefault(
                props.getProperty("onlineThinkingEffort"),
            ),
            onlineProviderDialect = OnlineProviderDialect.fromStorageId(
                props.getProperty("onlineProviderDialect"),
            ),
            onlinePerModeModels = props.getProperty("onlinePerModeModels", "false").toBoolean(),
            onlineOverrides = OnlineLlmModelProfile.entries.associateWith { profile ->
                OnlineLlmOverride(
                    baseUrl = props.getProperty("online${profile.storageKey}BaseUrl", ""),
                    apiKey = props.getProperty("online${profile.storageKey}ApiKey", ""),
                    modelName = props.getProperty("online${profile.storageKey}ModelName", ""),
                    maxTokens = props.getProperty("online${profile.storageKey}MaxTokens")
                        ?.toIntOrNull()
                        ?.coerceIn(
                            ResolvedOnlineLlmConfig.MIN_MAX_TOKENS,
                            ResolvedOnlineLlmConfig.MAX_MAX_TOKENS,
                        ),
                    temperature = props.getProperty("online${profile.storageKey}Temperature")
                        ?.toDoubleOrNull()
                        ?.coerceIn(
                            ResolvedOnlineLlmConfig.MIN_TEMPERATURE,
                            ResolvedOnlineLlmConfig.MAX_TEMPERATURE,
                        ),
                    thinkingEnabled = props.getProperty("online${profile.storageKey}ThinkingEnabled")
                        ?.toBooleanStrictOrNull(),
                    thinkingEffort = ThinkingEffort.fromStorageId(
                        props.getProperty("online${profile.storageKey}ThinkingEffort"),
                    ),
                    providerDialect = OnlineProviderDialect.fromStorageId(
                        props.getProperty("online${profile.storageKey}ProviderDialect"),
                    ),
                )
            }.filterValues { !it.isEmpty },
            customPolishEnabled = props.getProperty("customPolishEnabled", "false").toBoolean(),
            customPolishCount = (props.getProperty("customPolishCount")?.toIntOrNull() ?: 0)
                .coerceIn(0, CustomPolishSlot.MAX_SLOTS),
            customPolishSlots = List(CustomPolishSlot.MAX_SLOTS) { index ->
                CustomPolishSlot(
                    name = CustomPolishSlot.sanitizeName(
                        props.getProperty("customPolish${index}Name", CustomPolishSlot.DEFAULT_NAME),
                    ),
                    systemPrompt = props.getProperty("customPolish${index}SystemPrompt", ""),
                    customModelEnabled = props.getProperty(
                        "customPolish${index}CustomModelEnabled",
                    )?.toBooleanStrictOrNull() ?: (
                        props.getProperty("customPolish${index}BaseUrl", "").isNotBlank() ||
                            props.getProperty("customPolish${index}ModelName", "").isNotBlank()
                        ),
                    baseUrl = props.getProperty("customPolish${index}BaseUrl", ""),
                    apiKey = props.getProperty("customPolish${index}ApiKey", ""),
                    modelName = props.getProperty("customPolish${index}ModelName", ""),
                )
            },
            debugRequestLoggingEnabled = props.getProperty("debugRequestLoggingEnabled", "false").toBoolean(),
            stripTrailingPeriod = props.getProperty("stripTrailingPeriod", "false").toBoolean(),
            systemPromptOverride = props.getProperty("promptSystem", ""),
            systemPromptScreenshotInstruction = props.getProperty("promptSystemScreenshotInstruction", ""),
            systemPromptScreenshotRebuttal = props.getProperty("promptSystemScreenshotRebuttal", ""),
            userPromptWhisperRaw = props.getProperty("promptUserWhisperRaw", ""),
            userPromptPolishFormal = props.getProperty("promptUserPolishFormal", ""),
            userPromptScreenshotCorrection = props.getProperty("promptUserScreenshotCorrection", ""),
            userPromptScreenshotInstruction = props.getProperty("promptUserScreenshotInstruction", ""),
            userPromptRebuttal = props.getProperty("promptUserRebuttal", ""),
            handwritingFadeDelayMs = (props.getProperty("handwritingFadeDelayMs")?.toIntOrNull()
                ?: ImeSettings.DEFAULT_HANDWRITING_FADE_DELAY_MS)
                .coerceIn(ImeSettings.MIN_HANDWRITING_FADE_DELAY_MS, ImeSettings.MAX_HANDWRITING_FADE_DELAY_MS),
            handwritingAutoCommitFirst = props.getProperty("handwritingAutoCommitFirst", "true").toBoolean(),
            handwritingStrokeWidthDp = (props.getProperty("handwritingStrokeWidthDp")?.toFloatOrNull()
                ?: ImeSettings.DEFAULT_HANDWRITING_STROKE_WIDTH_DP)
                .coerceIn(ImeSettings.MIN_HANDWRITING_STROKE_WIDTH_DP, ImeSettings.MAX_HANDWRITING_STROKE_WIDTH_DP),
            handwritingInkColor = HandwritingInkColor.fromId(props.getProperty("handwritingInkColor")),
            handwritingShowGrid = props.getProperty("handwritingShowGrid", "false").toBoolean(),
            handwritingDualBoxEnabled = props.getProperty("handwritingDualBoxEnabled", "true").toBoolean(),
            handwritingPanelHeightDp = (props.getProperty("handwritingPanelHeightDp")?.toIntOrNull()
                ?: ImeSettings.DEFAULT_HANDWRITING_PANEL_HEIGHT_DP)
                .coerceIn(ImeSettings.MIN_HANDWRITING_PANEL_HEIGHT_DP, ImeSettings.MAX_HANDWRITING_PANEL_HEIGHT_DP),
            keyboardHeightDp = (props.getProperty("keyboardHeightDp")?.toIntOrNull()
                ?: ImeSettings.DEFAULT_KEYBOARD_HEIGHT_DP)
                .coerceIn(ImeSettings.MIN_KEYBOARD_HEIGHT_DP, ImeSettings.MAX_KEYBOARD_HEIGHT_DP),
            keyboardShowNumberRow = props.getProperty("keyboardShowNumberRow", "false").toBoolean(),
            keyboardHapticEnabled = props.getProperty("keyboardHapticEnabled", "true").toBoolean(),
            keyboardKeyPopupEnabled = props.getProperty("keyboardKeyPopupEnabled", "true").toBoolean(),
            keyboardAutoCapsEnabled = props.getProperty("keyboardAutoCapsEnabled", "true").toBoolean(),
            keyboardDoubleSpacePeriod = props.getProperty("keyboardDoubleSpacePeriod", "true").toBoolean(),
            accentColor1 = parseColor(props.getProperty("accentColor1"), PastelPalette.DEFAULT_ACCENT_1),
            accentColor2 = parseColor(props.getProperty("accentColor2"), PastelPalette.DEFAULT_ACCENT_2),
            backgroundColor = parseColor(props.getProperty("backgroundColor"), PastelPalette.DEFAULT_BG_CANVAS),
            recentEmojis = props.getProperty("recentEmojis", ""),
        )
        cachedMtime = mtime
        cachedSettings = loaded
        return loaded
    }

    @Synchronized
    fun update(transform: (ImeSettings) -> ImeSettings): ImeSettings {
        val updated = transform(getSettings())
        saveSettings(updated)
        return updated
    }

    @Synchronized
    fun saveSettings(settings: ImeSettings) {
        appFilesDir.mkdirs()
        val props = Properties().apply {
            setProperty("activeAsrModelId", settings.activeAsrModelId)
            setProperty("activeLlmModelId", settings.activeLlmModelId)
            setProperty("useGpuForLlm", settings.useGpuForLlm.toString())
            setProperty("voiceCascadeEnabled", settings.voiceCascadeEnabled.toString())
            setProperty("whisperLanguage", settings.whisperLanguage)
            setProperty("downloadMirror", settings.downloadMirror.name)
            setProperty("onlineLlmPreferred", settings.onlineLlmPreferred.toString())
            setProperty("onlineBaseUrl", settings.onlineBaseUrl)
            setProperty("onlineApiKey", settings.onlineApiKey)
            setProperty("onlineModelName", settings.onlineModelName)
            setProperty(
                "onlineMaxTokens",
                settings.onlineMaxTokens
                    .coerceIn(
                        ResolvedOnlineLlmConfig.MIN_MAX_TOKENS,
                        ResolvedOnlineLlmConfig.MAX_MAX_TOKENS,
                    )
                    .toString(),
            )
            setProperty(
                "onlineTemperature",
                settings.onlineTemperature
                    .coerceIn(
                        ResolvedOnlineLlmConfig.MIN_TEMPERATURE,
                        ResolvedOnlineLlmConfig.MAX_TEMPERATURE,
                    )
                    .toString(),
            )
            setProperty("onlineThinkingEnabled", settings.onlineThinkingEnabled.toString())
            setProperty("onlineThinkingEffort", settings.onlineThinkingEffort.storageId)
            setProperty("onlineProviderDialect", settings.onlineProviderDialect.storageId)
            setProperty("onlinePerModeModels", settings.onlinePerModeModels.toString())
            OnlineLlmModelProfile.entries.forEach { profile ->
                val override = settings.onlineOverrides[profile] ?: OnlineLlmOverride()
                setProperty("online${profile.storageKey}BaseUrl", override.baseUrl)
                setProperty("online${profile.storageKey}ApiKey", override.apiKey)
                setProperty("online${profile.storageKey}ModelName", override.modelName)
                setProperty(
                    "online${profile.storageKey}MaxTokens",
                    override.maxTokens?.toString().orEmpty(),
                )
                setProperty(
                    "online${profile.storageKey}Temperature",
                    override.temperature?.toString().orEmpty(),
                )
                setProperty(
                    "online${profile.storageKey}ThinkingEnabled",
                    override.thinkingEnabled?.toString().orEmpty(),
                )
                setProperty(
                    "online${profile.storageKey}ThinkingEffort",
                    override.thinkingEffort?.storageId.orEmpty(),
                )
                setProperty(
                    "online${profile.storageKey}ProviderDialect",
                    override.providerDialect.storageId,
                )
            }
            setProperty("customPolishEnabled", settings.customPolishEnabled.toString())
            setProperty(
                "customPolishCount",
                settings.customPolishCount.coerceIn(0, CustomPolishSlot.MAX_SLOTS).toString(),
            )
            settings.normalizedCustomPolishSlots.forEachIndexed { index, slot ->
                setProperty(
                    "customPolish${index}Name",
                    CustomPolishSlot.sanitizeName(slot.name),
                )
                setProperty("customPolish${index}SystemPrompt", slot.systemPrompt)
                setProperty(
                    "customPolish${index}CustomModelEnabled",
                    slot.customModelEnabled.toString(),
                )
                setProperty("customPolish${index}BaseUrl", slot.baseUrl)
                setProperty("customPolish${index}ApiKey", slot.apiKey)
                setProperty("customPolish${index}ModelName", slot.modelName)
            }
            setProperty("debugRequestLoggingEnabled", settings.debugRequestLoggingEnabled.toString())
            setProperty("stripTrailingPeriod", settings.stripTrailingPeriod.toString())
            setProperty("promptSystem", settings.systemPromptOverride)
            setProperty(
                "promptSystemScreenshotInstruction",
                settings.systemPromptScreenshotInstruction,
            )
            setProperty(
                "promptSystemScreenshotRebuttal",
                settings.systemPromptScreenshotRebuttal,
            )
            setProperty("promptUserWhisperRaw", settings.userPromptWhisperRaw)
            setProperty("promptUserPolishFormal", settings.userPromptPolishFormal)
            setProperty("promptUserScreenshotCorrection", settings.userPromptScreenshotCorrection)
            setProperty("promptUserScreenshotInstruction", settings.userPromptScreenshotInstruction)
            setProperty("promptUserRebuttal", settings.userPromptRebuttal)
            setProperty(
                "handwritingFadeDelayMs",
                settings.handwritingFadeDelayMs
                    .coerceIn(ImeSettings.MIN_HANDWRITING_FADE_DELAY_MS, ImeSettings.MAX_HANDWRITING_FADE_DELAY_MS)
                    .toString(),
            )
            setProperty("handwritingAutoCommitFirst", settings.handwritingAutoCommitFirst.toString())
            setProperty(
                "handwritingStrokeWidthDp",
                settings.handwritingStrokeWidthDp
                    .coerceIn(ImeSettings.MIN_HANDWRITING_STROKE_WIDTH_DP, ImeSettings.MAX_HANDWRITING_STROKE_WIDTH_DP)
                    .toString(),
            )
            setProperty("handwritingInkColor", settings.handwritingInkColor.name)
            setProperty("handwritingShowGrid", settings.handwritingShowGrid.toString())
            setProperty("handwritingDualBoxEnabled", settings.handwritingDualBoxEnabled.toString())
            setProperty(
                "handwritingPanelHeightDp",
                settings.handwritingPanelHeightDp
                    .coerceIn(ImeSettings.MIN_HANDWRITING_PANEL_HEIGHT_DP, ImeSettings.MAX_HANDWRITING_PANEL_HEIGHT_DP)
                    .toString(),
            )
            setProperty(
                "keyboardHeightDp",
                settings.keyboardHeightDp
                    .coerceIn(ImeSettings.MIN_KEYBOARD_HEIGHT_DP, ImeSettings.MAX_KEYBOARD_HEIGHT_DP)
                    .toString(),
            )
            setProperty("keyboardShowNumberRow", settings.keyboardShowNumberRow.toString())
            setProperty("keyboardHapticEnabled", settings.keyboardHapticEnabled.toString())
            setProperty("keyboardKeyPopupEnabled", settings.keyboardKeyPopupEnabled.toString())
            setProperty("keyboardAutoCapsEnabled", settings.keyboardAutoCapsEnabled.toString())
            setProperty("keyboardDoubleSpacePeriod", settings.keyboardDoubleSpacePeriod.toString())
            setProperty("accentColor1", formatColor(settings.accentColor1))
            setProperty("accentColor2", formatColor(settings.accentColor2))
            setProperty("backgroundColor", formatColor(settings.backgroundColor))
            setProperty("recentEmojis", settings.recentEmojis)
        }
        val tmp = File(appFilesDir, "ime-settings.properties.tmp")
        FileOutputStream(tmp).use { props.store(it, "LiteRT IME settings") }
        if (!tmp.renameTo(settingsFile)) {
            tmp.copyTo(settingsFile, overwrite = true)
            tmp.delete()
        }
        cachedMtime = settingsFile.lastModified()
        cachedSettings = settings
    }
}

/** Persist an ARGB color as an unsigned 8-digit hex string (e.g. `FFADDDEF`). */
private fun formatColor(argb: Int): String = "%08X".format(argb)

private fun parseColor(raw: String?, fallback: Int): Int =
    raw?.trim()?.takeIf { it.isNotEmpty() }?.toLongOrNull(16)?.toInt() ?: fallback
