package com.litertime.android.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.litertime.android.BuildConfig
import com.litertime.android.LiteRtImeApp
import com.litertime.android.accessibility.ScreenCaptureAccessibilityService
import com.litertime.android.debug.AiRequestLogEntry
import com.litertime.android.debug.AiRequestLogStore
import com.litertime.android.debug.PlaygroundDraft
import com.litertime.android.inference.InferenceClient
import com.litertime.android.inference.StreamListener
import com.litertime.android.pipeline.LiteRtGemmaBackend
import com.litertime.android.pipeline.PromptTemplates
import com.litertime.android.pipeline.VoiceMode
import com.litertime.android.pipeline.online.OnlineLlmApi
import com.litertime.android.settings.CustomPolishSlot
import com.litertime.android.settings.HandwritingInkColor
import com.litertime.android.settings.ImeSettings
import com.litertime.android.settings.ResolvedOnlineLlmConfig
import com.litertime.android.storage.DownloadMirror
import com.litertime.android.storage.DownloadState
import com.litertime.android.storage.ModelCatalog
import com.litertime.android.storage.ModelDownloader
import com.litertime.android.storage.StorageAccess
import com.litertime.android.storage.StorageMode
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    private lateinit var inferenceClient: InferenceClient
    private lateinit var modelDownloader: ModelDownloader
    private val playgroundRunState = PlaygroundRunState()

    private val playgroundListener = object : StreamListener {
        override fun onStatusChanged(status: String) {
            playgroundRunState.onStatus(status)
        }

        override fun onToken(requestId: String, delta: String) {
            playgroundRunState.onToken(requestId, delta)
        }

        override fun onComplete(requestId: String) {
            playgroundRunState.onComplete(requestId)
        }

        override fun onError(requestId: String, errorMessage: String) {
            playgroundRunState.onError(requestId, errorMessage)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as LiteRtImeApp
        val initialSettings = app.settingsStore.getSettings()
        // Resolve the saved keyboard theme before the first frame so there is no default flash.
        PastelPalette.applyTheme(
            accent1 = initialSettings.accentColor1,
            accent2 = initialSettings.accentColor2,
            background = initialSettings.backgroundColor,
        )
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(initialSettings.backgroundColor),
            navigationBarStyle = SystemBarStyle.dark(initialSettings.backgroundColor),
        )
        inferenceClient = InferenceClient(this)
        inferenceClient.addListener(playgroundListener)
        inferenceClient.bind()
        modelDownloader = ModelDownloader(app.modelStorage)

        setContent {
            LiteRtImeSettingsScreen(
                app = app,
                inferenceClient = inferenceClient,
                downloader = modelDownloader,
                playgroundRunState = playgroundRunState,
            )
        }
    }

    override fun onDestroy() {
        inferenceClient.removeListener(playgroundListener)
        inferenceClient.unbind()
        super.onDestroy()
    }
}

/**
 * Transient Compose state for the most recent playground replay so it survives recomposition and
 * the vertical scroll position while tokens stream in.
 */
private class PlaygroundRunState {
    var requestId by mutableStateOf<String?>(null)
        private set
    var output by mutableStateOf("")
        private set
    var statusLine by mutableStateOf("")
        private set
    var running by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var sourceLogId by mutableStateOf<String?>(null)
        private set
    var finishedTick by mutableIntStateOf(0)
        private set

    fun start(id: String, sourceLogId: String) {
        requestId = id
        this.sourceLogId = sourceLogId
        output = ""
        statusLine = "正在排队…"
        running = true
        errorMessage = null
    }

    fun fail(message: String) {
        running = false
        statusLine = ""
        errorMessage = message
    }

    fun onStatus(status: String) {
        if (running && status.isNotBlank()) {
            statusLine = status
        }
    }

    fun onToken(id: String, delta: String) {
        if (id == requestId) {
            output += delta
            statusLine = ""
        }
    }

    fun onComplete(id: String) {
        if (id == requestId) {
            running = false
            statusLine = "完成"
            finishedTick++
        }
    }

    fun onError(id: String, message: String) {
        if (id == requestId) {
            running = false
            statusLine = "失败"
            errorMessage = message
            finishedTick++
        }
    }
}

/**
 * Two-level settings navigation: [HOME] lists the sections with a compact status preview and each
 * detail page shows the full controls.
 */
private enum class SettingsPage(val title: String) {
    HOME("LiteRT 语音输入法设置"),
    PERMISSIONS("输入法与系统权限"),
    STORAGE("模型共享存储"),
    SERVICE("独立推理引擎状态"),
    MODELS("模型下载与选择"),
    INPUT("输入设置"),
    TRADITIONAL_INPUT("手写与键盘设置"),
    COLORS("色彩自定义"),
    ONLINE("在线大模型设置"),
    CUSTOM_POLISH("自定义 AI 润色"),
    PROMPTS("提示词编辑"),
    DEBUG("AI 请求调试与回放"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LiteRtImeSettingsScreen(
    app: LiteRtImeApp,
    inferenceClient: InferenceClient,
    downloader: ModelDownloader,
    playgroundRunState: PlaygroundRunState,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val storage = app.modelStorage
    val settingsStore = app.settingsStore
    val logStore = remember { AiRequestLogStore(app.filesDir, app.cacheDir) }
    val debugScope = rememberCoroutineScope()

    var currentPage by rememberSaveable { mutableStateOf(SettingsPage.HOME) }

    BackHandler(enabled = currentPage != SettingsPage.HOME) {
        currentPage = SettingsPage.HOME
    }

    var refreshTick by remember { mutableIntStateOf(0) }
    var settings by remember(refreshTick) { mutableStateOf(settingsStore.getSettings()) }
    var storageConfig by remember(refreshTick) { mutableStateOf(storage.getConfig()) }
    var storageError by remember { mutableStateOf<String?>(null) }

    // Resolve the palette synchronously so every direct PastelPalette read below (chips, switches,
    // swatches) already sees the new colors in this composition pass.
    PastelPalette.applyTheme(
        accent1 = settings.accentColor1,
        accent2 = settings.accentColor2,
        background = settings.backgroundColor,
    )

    // Keep the system bars in sync with the background color.
    LaunchedEffect(settings.backgroundColor) {
        (context as? ComponentActivity)?.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(settings.backgroundColor),
            navigationBarStyle = SystemBarStyle.dark(settings.backgroundColor),
        )
    }

    var logEntries by remember { mutableStateOf<List<AiRequestLogEntry>>(emptyList()) }
    var selectedLogId by rememberSaveable { mutableStateOf<String?>(null) }
    var draftSystemPrompt by rememberSaveable { mutableStateOf("") }
    var draftUserPrompt by rememberSaveable { mutableStateOf("") }
    var draftModelId by rememberSaveable { mutableStateOf("") }
    var draftReplayBackendType by rememberSaveable { mutableStateOf("") }
    var draftUseCustomOnline by rememberSaveable { mutableStateOf(false) }
    var draftCustomOnlineBaseUrl by rememberSaveable { mutableStateOf("") }
    var draftCustomOnlineApiKey by rememberSaveable { mutableStateOf("") }
    var draftCustomOnlineModelName by rememberSaveable { mutableStateOf("") }
    var showReplayOnlineDialog by remember { mutableStateOf(false) }
    var loadedDraftId by remember { mutableStateOf<String?>(null) }

    val inferenceState by inferenceClient.statusState.collectAsState()
    val downloadStates by downloader.states.collectAsState()
    val a11yConnected by ScreenCaptureAccessibilityService.isConnected.collectAsState()
    val a11yEnabled by ScreenCaptureAccessibilityService.isSystemEnabled.collectAsState()

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var hasNotifPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var hasAllFilesAccess by remember { mutableStateOf(Environment.isExternalStorageManager()) }
    var imeEnabled by remember { mutableStateOf(isImeEnabled(context)) }
    var imeSelected by remember { mutableStateOf(isImeSelected(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasMicPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                hasNotifPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) == PackageManager.PERMISSION_GRANTED
                hasAllFilesAccess = Environment.isExternalStorageManager()
                imeEnabled = isImeEnabled(context)
                imeSelected = isImeSelected(context)
                ScreenCaptureAccessibilityService.refreshSystemEnabledState(context)
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(refreshTick) {
        logEntries = withContext(Dispatchers.IO) { logStore.listEntries() }
    }

    LaunchedEffect(playgroundRunState.finishedTick) {
        if (playgroundRunState.finishedTick > 0) {
            refreshTick++
        }
    }

    LaunchedEffect(selectedLogId, logEntries) {
        val id = selectedLogId ?: return@LaunchedEffect
        val entry = logEntries.firstOrNull { it.id == id } ?: return@LaunchedEffect
        if (loadedDraftId != id) {
            val draft = withContext(Dispatchers.IO) { logStore.loadDraft(entry) }
            draftSystemPrompt = draft.systemPrompt
            draftUserPrompt = draft.userPrompt
            draftModelId = draft.modelId
            draftReplayBackendType = draft.replayBackendType.ifBlank { entry.backendType }
            draftUseCustomOnline = draft.useCustomOnline
            draftCustomOnlineBaseUrl = draft.customOnlineBaseUrl
            draftCustomOnlineApiKey = draft.customOnlineApiKey
            draftCustomOnlineModelName = draft.customOnlineModelName
            loadedDraftId = id
        }
        snapshotFlow {
            listOf(
                draftSystemPrompt,
                draftUserPrompt,
                draftModelId,
                draftReplayBackendType,
                draftUseCustomOnline.toString(),
                draftCustomOnlineBaseUrl,
                draftCustomOnlineApiKey,
                draftCustomOnlineModelName,
            )
        }
            .drop(1)
            .collectLatest { values ->
                delay(350)
                withContext(Dispatchers.IO) {
                    logStore.saveDraft(
                        id,
                        PlaygroundDraft(
                            systemPrompt = values[0],
                            userPrompt = values[1],
                            modelId = values[2],
                            replayBackendType = values[3],
                            useCustomOnline = values[4].toBoolean(),
                            customOnlineBaseUrl = values[5],
                            customOnlineApiKey = values[6],
                            customOnlineModelName = values[7],
                        ),
                    )
                }
            }
    }

    val selectedLogEntry = logEntries.firstOrNull { it.id == selectedLogId }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasMicPermission = granted
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotifPermission = granted
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            val resolvedPath = storage.resolveTreeUriToPath(treeUri)
            if (resolvedPath == null) {
                storageError = "无法解析所选目录的本地路径，请选择手机内部存储中的文件夹"
            } else {
                val targetDir = File(resolvedPath)
                val access = if (Environment.isExternalStorageManager()) {
                    StorageAccess.ALL_FILES
                } else {
                    StorageAccess.SAF
                }
                val ok = storage.setSharedDirectory(
                    dir = targetDir,
                    access = access,
                    treeUri = treeUri.toString(),
                    label = resolvedPath.removePrefix("/storage/emulated/0/").ifBlank { resolvedPath },
                )
                if (ok) {
                    storageError = null
                    storageConfig = storage.getConfig()
                    refreshTick++
                } else {
                    storageError =
                        "目录 $resolvedPath 不可直接读写（原生推理需要 File/mmap）。请先授予「所有文件访问权限」再重新选择。"
                }
            }
        }
    }

    val permissionPreview = buildString {
        append(
            when {
                imeSelected -> "输入法已切换"
                imeEnabled -> "已启用，未设为默认"
                else -> "输入法未启用"
            },
        )
        append(" · ")
        append(if (hasMicPermission) "麦克风已授权" else "麦克风未授权")
        append(" · ")
        append(
            when {
                a11yConnected -> "截屏服务已连接"
                a11yEnabled -> "截屏服务已启用"
                else -> "截屏服务未开启"
            },
        )
    }

    val storagePreview = if (storageConfig.mode == StorageMode.APP) {
        "应用私有存储"
    } else {
        "共享目录：" + storageConfig.label.ifBlank { storageConfig.path }
    }

    val servicePreview = if (!inferenceState.bound) {
        "未连接 :inference 服务"
    } else {
        buildString {
            append(inferenceState.statusText)
            if (inferenceState.asrLoaded) {
                append(" · ")
                append(
                    ModelCatalog.findAsr(inferenceState.asrModelId)?.displayName
                        ?: inferenceState.asrModelId,
                )
            }
            if (inferenceState.llmLoaded) {
                append(" · ")
                append(
                    ModelCatalog.findLlm(inferenceState.llmModelId)?.displayName
                        ?: inferenceState.llmModelId,
                )
                append(" (${inferenceState.llmBackendLabel})")
            }
        }
    }

    val modelsPreview = buildString {
        append("ASR: ")
        append(ModelCatalog.findAsr(settings.activeAsrModelId)?.displayName ?: settings.activeAsrModelId)
        append(" · LLM: ")
        append(ModelCatalog.findLlm(settings.activeLlmModelId)?.displayName ?: settings.activeLlmModelId)
        if (settings.voiceCascadeEnabled) {
            append(" · 语音级联")
        }
    }

    val inputPreview = if (settings.stripTrailingPeriod) "句尾句号已去除" else "保留句尾句号"

    val traditionalInputPreview = buildString {
        append(if (settings.handwritingDualBoxEnabled) "双格手写" else "单格手写")
        append(" · ")
        append(String.format(Locale.US, "淡出 %.1fs", settings.handwritingFadeDelayMs / 1000f))
        append(" · ")
        append(if (settings.handwritingAutoCommitFirst) "首字上屏" else "手动选字")
        append(" · ")
        append(if (settings.keyboardShowNumberRow) "含数字行" else "标准 QWERTY")
    }

    val colorsPreview = if (settings.hasCustomKeyboardColors) {
        String.format(
            Locale.US,
            "强调一 #%06X · 强调二 #%06X · 背景 #%06X",
            settings.accentColor1 and 0xFFFFFF,
            settings.accentColor2 and 0xFFFFFF,
            settings.backgroundColor and 0xFFFFFF,
        )
    } else {
        "默认深色马卡龙配色"
    }

    val onlinePreview = if (!settings.onlineLlmPreferred) {
        "已关闭 · 使用本地 Gemma 4"
    } else {
        buildString {
            append("优先在线")
            if (settings.onlinePerModeModels) {
                append(" · 分模式模型")
            } else {
                append(" · ")
                append(settings.onlineModelName.ifBlank { "未填写模型" })
            }
        }
    }

    val customPolishPreview = when {
        !settings.customPolishEnabled -> "已关闭"
        settings.effectiveCustomPolishCount == 0 -> "已开启 · 未添加花瓣"
        else -> buildString {
            append("已开启 · ")
            append(settings.effectiveCustomPolishCount)
            append(" 个花瓣")
            val names = settings.normalizedCustomPolishSlots
                .take(settings.effectiveCustomPolishCount)
                .joinToString(" / ") { CustomPolishSlot.sanitizeName(it.name) }
            if (names.isNotBlank()) {
                append(" · ")
                append(names)
            }
        }
    }

    val debugPreview = buildString {
        append(if (settings.debugRequestLoggingEnabled) "记录已开启" else "记录已关闭")
        append(" · ")
        append(logEntries.size)
        append(" 条记录")
    }

    val promptsPreview = buildString {
        append(if (settings.systemPromptOverride.isBlank()) "系统 Prompt 默认" else "系统 Prompt 已自定义")
        append(" · ")
        append(
            if (settings.systemPromptScreenshotInstruction.isBlank()) {
                "指令 Prompt 默认"
            } else {
                "指令 Prompt 已自定义"
            },
        )
        append(" · ")
        append(
            if (settings.systemPromptScreenshotRebuttal.isBlank()) {
                "反驳 Prompt 默认"
            } else {
                "反驳 Prompt 已自定义"
            },
        )
        val customizedModes = VoiceMode.entries
            .filter { it != VoiceMode.CUSTOM_POLISH }
            .count { settings.userPromptOverride(it).isNotBlank() }
        append(" · ")
        append(
            if (customizedModes == 0) {
                "模式 Prompt 全部默认"
            } else {
                "模式 Prompt $customizedModes/${VoiceMode.entries.count { it != VoiceMode.CUSTOM_POLISH }} 已自定义"
            },
        )
    }

    LiteRtPastelTheme(
        accentColor1 = settings.accentColor1,
        accentColor2 = settings.accentColor2,
        backgroundColor = settings.backgroundColor,
    ) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(currentPage.title) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = Color(PastelPalette.TEXT_PRIMARY),
                ),
                navigationIcon = {
                    if (currentPage != SettingsPage.HOME) {
                        IconButton(onClick = { currentPage = SettingsPage.HOME }) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "返回",
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (currentPage == SettingsPage.HOME) {
                SettingsHomeItem(
                    icon = { Icon(Icons.Rounded.Keyboard, contentDescription = null) },
                    title = "输入法与系统权限",
                    preview = permissionPreview,
                    onClick = { currentPage = SettingsPage.PERMISSIONS },
                )
                SettingsHomeItem(
                    icon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                    title = "模型共享存储",
                    preview = storagePreview,
                    onClick = { currentPage = SettingsPage.STORAGE },
                )
                SettingsHomeItem(
                    icon = { Icon(Icons.Rounded.Memory, contentDescription = null) },
                    title = "独立推理引擎状态",
                    preview = servicePreview,
                    onClick = { currentPage = SettingsPage.SERVICE },
                )
                SettingsHomeItem(
                    icon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                    title = "模型下载与选择",
                    preview = modelsPreview,
                    onClick = { currentPage = SettingsPage.MODELS },
                )
                SettingsHomeItem(
                    icon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                    title = "输入设置",
                    preview = inputPreview,
                    onClick = { currentPage = SettingsPage.INPUT },
                )
                SettingsHomeItem(
                    icon = { Icon(Icons.Rounded.Draw, contentDescription = null) },
                    title = "手写与键盘设置",
                    preview = traditionalInputPreview,
                    onClick = { currentPage = SettingsPage.TRADITIONAL_INPUT },
                )
                SettingsHomeItem(
                    icon = { Icon(Icons.Rounded.Palette, contentDescription = null) },
                    title = "色彩自定义",
                    preview = colorsPreview,
                    onClick = { currentPage = SettingsPage.COLORS },
                )
                SettingsHomeItem(
                    icon = { Icon(Icons.Rounded.Cloud, contentDescription = null) },
                    title = "在线大模型设置",
                    preview = onlinePreview,
                    onClick = { currentPage = SettingsPage.ONLINE },
                )
                SettingsHomeItem(
                    icon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                    title = "自定义 AI 润色",
                    preview = customPolishPreview,
                    onClick = { currentPage = SettingsPage.CUSTOM_POLISH },
                )
                SettingsHomeItem(
                    icon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                    title = "提示词编辑",
                    preview = promptsPreview,
                    onClick = { currentPage = SettingsPage.PROMPTS },
                )
                SettingsHomeItem(
                    icon = { Icon(Icons.Rounded.BugReport, contentDescription = null) },
                    title = "AI 请求调试与回放",
                    preview = debugPreview,
                    onClick = { currentPage = SettingsPage.DEBUG },
                )
            }

            // 1. Setup & Permissions
            if (currentPage == SettingsPage.PERMISSIONS) {
            SectionCard(title = "1. 输入法与系统权限") {
                PermissionRow(
                    icon = { Icon(Icons.Rounded.Keyboard, contentDescription = null) },
                    title = "启用并切换输入法",
                    subtitle = when {
                        imeSelected -> "当前默认输入法已设为 LiteRT"
                        imeEnabled -> "已在系统启用，请切换为默认"
                        else -> "需在系统键盘设置中勾选启用"
                    },
                    granted = imeSelected,
                    actionLabel = if (!imeEnabled) "去启用" else "切换输入法",
                    onAction = {
                        if (!imeEnabled) {
                            context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                        } else {
                            val imm = context.getSystemService(InputMethodManager::class.java)
                            imm?.showInputMethodPicker()
                        }
                    },
                )
                PastelDivider()
                PermissionRow(
                    icon = { Icon(Icons.Rounded.Mic, contentDescription = null) },
                    title = "麦克风录音权限",
                    subtitle = if (hasMicPermission) "已授权" else "语音输入必需",
                    granted = hasMicPermission,
                    actionLabel = if (hasMicPermission) "已授权" else "授权",
                    enabled = !hasMicPermission,
                    onAction = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    PastelDivider()
                    PermissionRow(
                        icon = { Icon(Icons.Rounded.Memory, contentDescription = null) },
                        title = "通知栏常驻权限",
                        subtitle = if (hasNotifPermission) "已授权（用于显示已加载模型与卸载按钮）" else "用于显示模型加载状态",
                        granted = hasNotifPermission,
                        actionLabel = if (hasNotifPermission) "已授权" else "授权",
                        enabled = !hasNotifPermission,
                        onAction = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    )
                }
                PastelDivider()
                PermissionRow(
                    icon = { Icon(Icons.Rounded.Screenshot, contentDescription = null) },
                    title = "无障碍截屏服务",
                    subtitle = when {
                        a11yConnected -> "已连接（支持「截屏纠错」「截屏指令」「反驳」）"
                        a11yEnabled -> "系统已启用，等待连接"
                        else -> "使用 Gemma 4 截屏功能前需开启一次"
                    },
                    granted = a11yConnected || a11yEnabled,
                    actionLabel = if (a11yConnected) "已开启" else "去开启",
                    onAction = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                )
            }
            }

            // 2. Shared Model Storage (model-storage.md)
            if (currentPage == SettingsPage.STORAGE) {
            SectionCard(title = "2. 模型共享存储 (model-storage.md)") {
                Text(
                    text = "可与同目录规范的应用（如 nostalgiaPod）共用 llm-models/ 与 asr-models/ 权重，避免重复下载 2–4 GB。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PastelFilterChip(
                        selected = storageConfig.mode == StorageMode.APP,
                        onClick = {
                            storage.setAppStorageMode()
                            storageError = null
                            storageConfig = storage.getConfig()
                            refreshTick++
                        },
                        label = { Text("应用私有存储") },
                    )
                    PastelFilterChip(
                        selected = storageConfig.mode == StorageMode.ANDROID,
                        onClick = {
                            if (!hasAllFilesAccess) {
                                openAllFilesPermission(context)
                            } else {
                                folderPickerLauncher.launch(null)
                            }
                        },
                        label = { Text("安卓共享目录") },
                    )
                }

                Text(
                    text = "当前有效根目录：${storage.effectiveRootDir().absolutePath}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                )

                if (storageConfig.mode == StorageMode.ANDROID && !storage.isConfiguredSharedDirAccessible()) {
                    Text(
                        text = "提示：已选共享目录 (${storageConfig.path}) 当前不可写，未拿到权限前已下载模型可能显示为未安装。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (storageError != null) {
                    Text(
                        text = storageError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PastelTonalButton(
                        onClick = { openAllFilesPermission(context) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (hasAllFilesAccess) "所有文件权限已开" else "授予所有文件读写")
                    }
                    Button(
                        onClick = { folderPickerLauncher.launch(null) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("选择共享文件夹")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "LiteRT 编译缓存：${formatBytes(storage.litertCacheSizeBytes())}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(
                        onClick = {
                            storage.clearLitertCache()
                            refreshTick++
                            Toast.makeText(context, "编译缓存已清理", Toast.LENGTH_SHORT).show()
                        },
                    ) {
                        Text("清理缓存")
                    }
                }
            }
            }

            // 3. Resident Inference Service Status
            if (currentPage == SettingsPage.SERVICE) {
            SectionCard(title = "3. 独立推理引擎状态 (:inference)") {
                Text(
                    text = "状态：${inferenceState.statusText}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                val residentParts = buildList {
                    if (inferenceState.asrLoaded) {
                        val name = ModelCatalog.findAsr(inferenceState.asrModelId)?.displayName
                            ?: inferenceState.asrModelId
                        add("Whisper $name")
                    }
                    if (inferenceState.llmLoaded) {
                        val name = ModelCatalog.findLlm(inferenceState.llmModelId)?.displayName
                            ?: inferenceState.llmModelId
                        add("Gemma $name (${inferenceState.llmBackendLabel})")
                    }
                }
                val residentText = if (residentParts.isEmpty()) {
                    "(空)（Whisper 与 Gemma 可同时驻留，加载后不主动卸载）"
                } else {
                    residentParts.joinToString(" + ")
                }
                val pidText = if (inferenceState.inferencePid > 0) {
                    " · pid ${inferenceState.inferencePid}"
                } else {
                    ""
                }
                Text(
                    text = "当前驻留：$residentText$pidText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PastelTonalButton(
                        onClick = { inferenceClient.preloadModel("ASR", settings.activeAsrModelId) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("预加载 Whisper")
                    }
                    PastelTonalButton(
                        onClick = { inferenceClient.preloadModel("LLM", settings.activeLlmModelId) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("预加载 Gemma 4")
                    }
                    TextButton(onClick = { inferenceClient.unloadModel() }) {
                        Text("卸载")
                    }
                }
            }
            }

            // 4. Mirror & Model Management
            if (currentPage == SettingsPage.MODELS) {
            SectionCard(title = "4. 模型下载与选择") {
                Text("下载源", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DownloadMirror.entries.forEach { mirror ->
                        PastelFilterChip(
                            selected = settings.downloadMirror == mirror,
                            onClick = {
                                settings = settingsStore.update { it.copy(downloadMirror = mirror) }
                            },
                            label = { Text(mirror.displayName.substringBefore(" ")) },
                        )
                    }
                }

                PastelDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Gemma 4 使用 GPU 加速", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = if (LiteRtGemmaBackend.ENABLE_GPU_CRASH_MARKER &&
                                storage.hasGpuCrashMarker(BuildConfig.VERSION_CODE)
                            ) {
                                "检测到当前版本 GPU 崩溃标记，当前自动回退 CPU"
                            } else {
                                "文本/视觉优先走 GPU (OpenCL/ML Drift)，失败时仅本次回退 CPU；音频编码走 CPU"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    PastelSwitch(
                        checked = settings.useGpuForLlm,
                        onCheckedChange = { checked ->
                            settings = settingsStore.update { it.copy(useGpuForLlm = checked) }
                        },
                    )
                }
                if (LiteRtGemmaBackend.ENABLE_GPU_CRASH_MARKER &&
                    storage.hasGpuCrashMarker(BuildConfig.VERSION_CODE)
                ) {
                    TextButton(
                        onClick = {
                            storage.clearGpuCrashMarker()
                            refreshTick++
                        },
                    ) {
                        Text("清除 GPU 崩溃标记")
                    }
                }

                PastelDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("语音级联", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = if (settings.voiceCascadeEnabled) {
                                "AI 麦克风先用下方 Whisper/ASR 模型转写为文字，再把文字交给大模型处理；「截屏指令」「反驳」始终走这条文字通道"
                            } else {
                                "关闭时由 Gemma 4 直接理解语音（端到端多模态）；「截屏指令」「反驳」仍会先转写为文字"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    PastelSwitch(
                        checked = settings.voiceCascadeEnabled,
                        onCheckedChange = { checked ->
                            settings = settingsStore.update { it.copy(voiceCascadeEnabled = checked) }
                        },
                    )
                }
                if (settings.voiceCascadeEnabled) {
                    val cascadeAsrSpec = ModelCatalog.findAsr(settings.activeAsrModelId)
                    val cascadeAsrReady = cascadeAsrSpec != null && storage.isAsrInstalled(cascadeAsrSpec)
                    Text(
                        text = if (cascadeAsrReady) {
                            "级联 ASR：${cascadeAsrSpec?.displayName} · 提示词会自动改用识别文本版本"
                        } else {
                            "所选 ASR 模型尚未安装，级联时会自动回退到 Gemma 直接识别语音"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (cascadeAsrReady) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                }

                PastelDivider()
                Text("端侧 Gemma 4 多模态模型", style = MaterialTheme.typography.titleSmall)
                ModelCatalog.llmModels.forEach { spec ->
                    val installed = storage.isLlmInstalled(spec)
                    val dlState = downloadStates[spec.id] ?: DownloadState.Idle
                    ModelItemRow(
                        title = spec.displayName,
                        subtitle = "${formatBytes(spec.expectedSizeBytes)} · ${spec.description}",
                        selected = settings.activeLlmModelId == spec.id,
                        installed = installed,
                        loaded = inferenceState.llmLoaded && inferenceState.llmModelId == spec.id,
                        loadedBadgeColor = Color(PastelPalette.PINK_LIGHT),
                        loadedBadgeInk = Color(PastelPalette.INK_ON_PINK),
                        downloadState = dlState,
                        onSelect = {
                            settings = settingsStore.update { it.copy(activeLlmModelId = spec.id) }
                        },
                        onDownload = {
                            downloader.downloadLlm(spec, settings.downloadMirror) { refreshTick++ }
                        },
                        onCancelDownload = { downloader.cancel(spec.id) },
                        onDelete = {
                            if (inferenceState.llmModelId == spec.id) {
                                inferenceClient.unloadEngine("LLM")
                            }
                            storage.deleteLlmModel(spec.id)
                            refreshTick++
                        },
                    )
                }

                PastelDivider()
                Text("Whisper / ASR 语音识别模型", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("" to "自动语言", "zh" to "中文", "en" to "English").forEach { (code, label) ->
                        PastelFilterChip(
                            selected = settings.whisperLanguage == code,
                            onClick = {
                                settings = settingsStore.update { it.copy(whisperLanguage = code) }
                            },
                            label = { Text(label) },
                        )
                    }
                }
                ModelCatalog.asrModels.forEach { spec ->
                    val installed = storage.isAsrInstalled(spec)
                    val dlState = downloadStates[spec.id] ?: DownloadState.Idle
                    ModelItemRow(
                        title = spec.displayName,
                        subtitle = "${formatBytes(spec.totalApproxBytes)} · ${spec.languageSummary}",
                        selected = settings.activeAsrModelId == spec.id,
                        installed = installed,
                        loaded = inferenceState.asrLoaded && inferenceState.asrModelId == spec.id,
                        downloadState = dlState,
                        onSelect = {
                            settings = settingsStore.update { it.copy(activeAsrModelId = spec.id) }
                        },
                        onDownload = {
                            downloader.downloadAsr(spec, settings.downloadMirror) { refreshTick++ }
                        },
                        onCancelDownload = { downloader.cancel(spec.id) },
                        onDelete = {
                            if (inferenceState.asrModelId == spec.id) {
                                inferenceClient.unloadEngine("ASR")
                            }
                            storage.deleteAsrModel(spec.id)
                            refreshTick++
                        },
                    )
                }
            }
            }

            // 5. Input behaviour (text post-processing before commit)
            if (currentPage == SettingsPage.INPUT) {
            SectionCard(title = "输入设置") {
                Text(
                    text = "控制语音识别/润色结果写入输入框前的文本整理。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PastelDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("去掉句尾句号", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "自动删除结果末尾的「。」或「.」，句中的句号保留",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    PastelSwitch(
                        checked = settings.stripTrailingPeriod,
                        onCheckedChange = { checked ->
                            settings = settingsStore.update {
                                it.copy(stripTrailingPeriod = checked)
                            }
                        },
                    )
                }
            }
            }

            // Traditional input settings: Chinese handwriting + English QWERTY keyboard
            if (currentPage == SettingsPage.TRADITIONAL_INPUT) {
                SectionCard(title = "中文手写 (Handwritten)") {
                    Text(
                        text = String.format(
                            Locale.US,
                            "写完淡出延迟：%.1f 秒（默认 1.0 秒）",
                            settings.handwritingFadeDelayMs / 1000f,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "一笔一划停笔后等待多长时间自动淡出并准备写下一个字",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Slider(
                        value = settings.handwritingFadeDelayMs.toFloat(),
                        onValueChange = { raw ->
                            val snapped = ((raw / 100f).toInt() * 100).coerceIn(
                                ImeSettings.MIN_HANDWRITING_FADE_DELAY_MS,
                                ImeSettings.MAX_HANDWRITING_FADE_DELAY_MS,
                            )
                            settings = settingsStore.update { it.copy(handwritingFadeDelayMs = snapped) }
                        },
                        valueRange = ImeSettings.MIN_HANDWRITING_FADE_DELAY_MS.toFloat()..
                            ImeSettings.MAX_HANDWRITING_FADE_DELAY_MS.toFloat(),
                        steps = (ImeSettings.MAX_HANDWRITING_FADE_DELAY_MS -
                            ImeSettings.MIN_HANDWRITING_FADE_DELAY_MS) / 100 - 1,
                    )

                    PastelDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("默认首字自动上屏", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "淡出时自动将首选候选字写入输入框，之后仍可点选其他候选替换",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        PastelSwitch(
                            checked = settings.handwritingAutoCommitFirst,
                            onCheckedChange = { checked ->
                                settings = settingsStore.update { it.copy(handwritingAutoCommitFirst = checked) }
                            },
                        )
                    }

                    PastelDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("双格手写", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "左右双田字格交替书写，在另一格落笔时自动将上一格首选字上屏，无需等待淡出",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        PastelSwitch(
                            checked = settings.handwritingDualBoxEnabled,
                            onCheckedChange = { checked ->
                                settings = settingsStore.update { it.copy(handwritingDualBoxEnabled = checked) }
                            },
                        )
                    }

                    PastelDivider()
                    Text(
                        text = String.format(Locale.US, "笔迹粗细：%.1f dp", settings.handwritingStrokeWidthDp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Slider(
                        value = settings.handwritingStrokeWidthDp,
                        onValueChange = { raw ->
                            val snapped = ((raw * 2f).toInt() / 2f).coerceIn(
                                ImeSettings.MIN_HANDWRITING_STROKE_WIDTH_DP,
                                ImeSettings.MAX_HANDWRITING_STROKE_WIDTH_DP,
                            )
                            settings = settingsStore.update { it.copy(handwritingStrokeWidthDp = snapped) }
                        },
                        valueRange = ImeSettings.MIN_HANDWRITING_STROKE_WIDTH_DP..
                            ImeSettings.MAX_HANDWRITING_STROKE_WIDTH_DP,
                    )

                    PastelDivider()
                    Text("笔迹颜色", style = MaterialTheme.typography.bodyMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HandwritingInkColor.entries.forEach { ink ->
                            PastelFilterChip(
                                selected = settings.handwritingInkColor == ink,
                                onClick = {
                                    settings = settingsStore.update { it.copy(handwritingInkColor = ink) }
                                },
                                label = { Text(ink.displayName) },
                            )
                        }
                    }

                    PastelDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("显示田字格辅助线", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "在手写板中显示虚线十字参考线",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        PastelSwitch(
                            checked = settings.handwritingShowGrid,
                            onCheckedChange = { checked ->
                                settings = settingsStore.update { it.copy(handwritingShowGrid = checked) }
                            },
                        )
                    }

                    PastelDivider()
                    Text(
                        text = "手写板高度：${settings.handwritingPanelHeightDp} dp",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Slider(
                        value = settings.handwritingPanelHeightDp.toFloat(),
                        onValueChange = { raw ->
                            val snapped = ((raw / 10f).toInt() * 10).coerceIn(
                                ImeSettings.MIN_HANDWRITING_PANEL_HEIGHT_DP,
                                ImeSettings.MAX_HANDWRITING_PANEL_HEIGHT_DP,
                            )
                            settings = settingsStore.update { it.copy(handwritingPanelHeightDp = snapped) }
                        },
                        valueRange = ImeSettings.MIN_HANDWRITING_PANEL_HEIGHT_DP.toFloat()..
                            ImeSettings.MAX_HANDWRITING_PANEL_HEIGHT_DP.toFloat(),
                        steps = (ImeSettings.MAX_HANDWRITING_PANEL_HEIGHT_DP -
                            ImeSettings.MIN_HANDWRITING_PANEL_HEIGHT_DP) / 10 - 1,
                    )
                }

                SectionCard(title = "英文键盘 (FlorisBoard 方案)") {
                    Text(
                        text = "键盘高度：${settings.keyboardHeightDp} dp",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Slider(
                        value = settings.keyboardHeightDp.toFloat(),
                        onValueChange = { raw ->
                            val snapped = ((raw / 10f).toInt() * 10).coerceIn(
                                ImeSettings.MIN_KEYBOARD_HEIGHT_DP,
                                ImeSettings.MAX_KEYBOARD_HEIGHT_DP,
                            )
                            settings = settingsStore.update { it.copy(keyboardHeightDp = snapped) }
                        },
                        valueRange = ImeSettings.MIN_KEYBOARD_HEIGHT_DP.toFloat()..
                            ImeSettings.MAX_KEYBOARD_HEIGHT_DP.toFloat(),
                        steps = (ImeSettings.MAX_KEYBOARD_HEIGHT_DP -
                            ImeSettings.MIN_KEYBOARD_HEIGHT_DP) / 10 - 1,
                    )

                    PastelDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("显示顶部数字行 (1–0)", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "在 QWERTY 字母上方额外显示一行数字键",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        PastelSwitch(
                            checked = settings.keyboardShowNumberRow,
                            onCheckedChange = { checked ->
                                settings = settingsStore.update { it.copy(keyboardShowNumberRow = checked) }
                            },
                        )
                    }

                    PastelDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("按键振动反馈", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "按键、标点及手写选字时提供轻触震动",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        PastelSwitch(
                            checked = settings.keyboardHapticEnabled,
                            onCheckedChange = { checked ->
                                settings = settingsStore.update { it.copy(keyboardHapticEnabled = checked) }
                            },
                        )
                    }

                    PastelDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("按键弹窗预览", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "按下字母键时上方显示当前字符气泡（无长按符号）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        PastelSwitch(
                            checked = settings.keyboardKeyPopupEnabled,
                            onCheckedChange = { checked ->
                                settings = settingsStore.update { it.copy(keyboardKeyPopupEnabled = checked) }
                            },
                        )
                    }

                    PastelDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("句首自动大写", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "在句首自动切换为 Shift 大写状态",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        PastelSwitch(
                            checked = settings.keyboardAutoCapsEnabled,
                            onCheckedChange = { checked ->
                                settings = settingsStore.update { it.copy(keyboardAutoCapsEnabled = checked) }
                            },
                        )
                    }

                    PastelDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("双击空格输入句号", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "英文输入时连续按两次空格自动替换为「. 」",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        PastelSwitch(
                            checked = settings.keyboardDoubleSpacePeriod,
                            onCheckedChange = { checked ->
                                settings = settingsStore.update { it.copy(keyboardDoubleSpacePeriod = checked) }
                            },
                        )
                    }
                }
            }

            // Keyboard color customization: three base colors, everything else derived.
            if (currentPage == SettingsPage.COLORS) {
                SectionCard(title = "色彩自定义") {
                    Text(
                        text = "键盘只有三种基础颜色：强调色一（选中态天蓝）、强调色二（回车/已加载 AI 粉）、背景色。" +
                            "其他较浅的按键都由背景色叠加固定透明度的白色遮罩自动生成；全部使用默认值时不改变现有外观。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    KeyboardColorPreview(
                        accent1 = settings.accentColor1,
                        accent2 = settings.accentColor2,
                        background = settings.backgroundColor,
                    )

                    PastelDivider()
                    ColorSettingItem(
                        title = "强调色一",
                        description = "选中的「En / 中」模式、已加载 Whisper 麦克风、Caps Lock 与高亮候选字",
                        colorArgb = settings.accentColor1,
                        defaultArgb = PastelPalette.DEFAULT_ACCENT_1,
                        onColorChange = { color ->
                            settings = settingsStore.update { it.copy(accentColor1 = color) }
                        },
                    )

                    PastelDivider()
                    ColorSettingItem(
                        title = "强调色二",
                        description = "回车 / Done 键、已加载的 AI 麦克风、加载状态徽标",
                        colorArgb = settings.accentColor2,
                        defaultArgb = PastelPalette.DEFAULT_ACCENT_2,
                        onColorChange = { color ->
                            settings = settingsStore.update { it.copy(accentColor2 = color) }
                        },
                    )

                    PastelDivider()
                    ColorSettingItem(
                        title = "背景色",
                        description = "整个键盘的底色；所有按键表面、手写板与弹出气泡都由它派生",
                        colorArgb = settings.backgroundColor,
                        defaultArgb = PastelPalette.DEFAULT_BG_CANVAS,
                        onColorChange = { color ->
                            settings = settingsStore.update { it.copy(backgroundColor = color) }
                        },
                    )

                    PastelDivider()
                    PastelTonalButton(
                        onClick = {
                            settings = settingsStore.update {
                                it.copy(
                                    accentColor1 = PastelPalette.DEFAULT_ACCENT_1,
                                    accentColor2 = PastelPalette.DEFAULT_ACCENT_2,
                                    backgroundColor = PastelPalette.DEFAULT_BG_CANVAS,
                                )
                            }
                        },
                        enabled = settings.hasCustomKeyboardColors,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("全部恢复默认配色")
                    }
                }
            }

            // 5. Online LLM settings
            if (currentPage == SettingsPage.ONLINE) {
                OnlineLlmSettingsPage(
                    settings = settings,
                    onUpdate = { transform ->
                        settingsStore.update(transform).also { settings = it }
                    },
                )
            }

            // 5b. Custom AI-polish petals
            if (currentPage == SettingsPage.CUSTOM_POLISH) {
                CustomPolishSettingsPage(
                    settings = settings,
                    onUpdate = { transform ->
                        settingsStore.update(transform).also { settings = it }
                    },
                )
            }

            // 6. Prompt editing (system prompt + per-mode user prompts)
            if (currentPage == SettingsPage.PROMPTS) {
            SectionCard(title = "6. 提示词编辑") {
                Text(
                    text = "留空表示使用内置默认模板。修改会立即保存，并在下一次语音请求时生效。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("统一 System Prompt", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "除「截屏指令」「反驳」外的所有模式共用。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = settings.systemPromptOverride,
                    onValueChange = { value ->
                        settings = settingsStore.update { it.copy(systemPromptOverride = value) }
                    },
                    label = { Text("所有模式共用") },
                    placeholder = { Text(PromptTemplates.SYSTEM_PROMPT_VOICE_IME) },
                    minLines = 4,
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(
                        onClick = {
                            settings = settingsStore.update {
                                it.copy(systemPromptOverride = PromptTemplates.SYSTEM_PROMPT_VOICE_IME)
                            }
                        },
                    ) {
                        Text("填入默认模板")
                    }
                    TextButton(
                        enabled = settings.systemPromptOverride.isNotBlank(),
                        onClick = {
                            settings = settingsStore.update { it.copy(systemPromptOverride = "") }
                        },
                    ) {
                        Text("恢复默认")
                    }
                }

                PastelDivider()
                DedicatedSystemPromptEditor(
                    title = "指令模式 System Prompt",
                    description = "仅「截屏指令」使用。该模式的用户提示词固定为语音识别后的文本，模型按这段指令处理屏幕内容并输出可上屏结果。",
                    fieldLabel = "截屏指令专用",
                    value = settings.systemPromptScreenshotInstruction,
                    defaultTemplate = PromptTemplates.SYSTEM_PROMPT_SCREENSHOT_INSTRUCTION,
                    onValueChange = { value ->
                        settings = settingsStore.update {
                            it.copy(systemPromptScreenshotInstruction = value)
                        }
                    },
                    onFillDefault = {
                        settings = settingsStore.update {
                            it.copy(
                                systemPromptScreenshotInstruction =
                                    PromptTemplates.SYSTEM_PROMPT_SCREENSHOT_INSTRUCTION,
                            )
                        }
                    },
                    onReset = {
                        settings = settingsStore.update {
                            it.copy(systemPromptScreenshotInstruction = "")
                        }
                    },
                )

                PastelDivider()
                DedicatedSystemPromptEditor(
                    title = "反驳模式 System Prompt",
                    description = "仅「反驳」使用。用户提示词固定为语音识别后的文本（用户自己的立场或论据）；用户不说话时也可以直接反驳图中主要观点。",
                    fieldLabel = "截屏反驳专用",
                    value = settings.systemPromptScreenshotRebuttal,
                    defaultTemplate = PromptTemplates.SYSTEM_PROMPT_SCREENSHOT_REBUTTAL,
                    onValueChange = { value ->
                        settings = settingsStore.update {
                            it.copy(systemPromptScreenshotRebuttal = value)
                        }
                    },
                    onFillDefault = {
                        settings = settingsStore.update {
                            it.copy(
                                systemPromptScreenshotRebuttal =
                                    PromptTemplates.SYSTEM_PROMPT_SCREENSHOT_REBUTTAL,
                            )
                        }
                    },
                    onReset = {
                        settings = settingsStore.update {
                            it.copy(systemPromptScreenshotRebuttal = "")
                        }
                    },
                )

                PastelDivider()
                Text("各模式 User Prompt", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = if (settings.voiceCascadeEnabled) {
                        "「语音级联」已开启：下方默认模板与占位符为识别文本版本，模型收到 ASR 文本而非音频。已自定义的模板在开启/关闭级联时共用。"
                    } else {
                        "开启「语音级联」后，未自定义的模式会自动改用识别文本版本的默认模板（模型收到 ASR 文本，不再接收音频）。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                VoiceMode.entries
                    .filter { it != VoiceMode.CUSTOM_POLISH }
                    .forEach { mode ->
                    val savedPrompt = settings.userPromptOverride(mode)
                    val defaultPrompt = PromptTemplates.userPromptFor(
                        mode,
                        cascade = settings.voiceCascadeEnabled,
                    )
                    OutlinedTextField(
                        value = savedPrompt,
                        onValueChange = { value ->
                            settings = settingsStore.update { current ->
                                current.withUserPromptOverride(mode, value)
                            }
                        },
                        label = { Text(voiceModePromptLabel(mode)) },
                        placeholder = { Text(defaultPrompt) },
                        minLines = 3,
                        maxLines = 10,
                        supportingText = {
                            Text(
                                when {
                                    mode == VoiceMode.GEMMA_SCREENSHOT_REBUTTAL ->
                                        "反驳模式默认直接把识别文本作为用户提示词；语音为空或 ASR 不可用时改用此模板"
                                    mode == VoiceMode.GEMMA_SCREENSHOT_INSTRUCTION ->
                                        "指令模式默认直接把识别文本作为用户提示词；此模板仅在 ASR 不可用时兜底"
                                    savedPrompt.isBlank() -> "当前使用内置默认模板"
                                    else -> "已自定义"
                                },
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            onClick = {
                                settings = settingsStore.update { current ->
                                    current.withUserPromptOverride(mode, defaultPrompt)
                                }
                            },
                        ) {
                            Text("填入默认模板")
                        }
                        TextButton(
                            enabled = savedPrompt.isNotBlank(),
                            onClick = {
                                settings = settingsStore.update { current ->
                                    current.withUserPromptOverride(mode, "")
                                }
                            },
                        ) {
                            Text("恢复默认")
                        }
                    }
                }
            }
            }

            // 7. AI request logging & replay playground
            if (currentPage == SettingsPage.DEBUG) {
            SectionCard(title = "7. AI 请求调试与回放") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("记录每一次 AI 请求", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "开启后保存语音、截图（如有）、系统/用户 Prompt 与实际使用的模型",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    PastelSwitch(
                        checked = settings.debugRequestLoggingEnabled,
                        onCheckedChange = { checked ->
                            settings = settingsStore.update {
                                it.copy(debugRequestLoggingEnabled = checked)
                            }
                        },
                    )
                }
                Text(
                    text = "日志目录：${logStore.rootDir().absolutePath}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("共 ${logEntries.size} 条记录", style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = { refreshTick++ }) {
                        Text("刷新列表")
                    }
                }
                if (selectedLogEntry != null) {
                    PastelDivider()
                    Text(
                        text = "回放 ${formatLogTime(selectedLogEntry.timestamp)} · " +
                            "${selectedLogEntry.backendType} · ${selectedLogEntry.mode}",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "原始模型：${selectedLogEntry.modelDisplayName} " +
                            "(${selectedLogEntry.modelId}) · 状态：${logStatusLabel(selectedLogEntry.status)} · " +
                            "来源：${if (selectedLogEntry.origin == "playground") "回放" else "输入法"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (selectedLogEntry.replayOf.isNotBlank()) {
                        Text(
                            text = "回放自：${selectedLogEntry.replayOf}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = "原始输出：${selectedLogEntry.output.ifBlank { "(空)" }}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 8,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (selectedLogEntry.errorMessage.isNotBlank()) {
                        Text(
                            text = "原始错误：${selectedLogEntry.errorMessage}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Text(
                        text = "输入素材：语音 ${if (selectedLogEntry.hasAudio) "✓" else "✗"} · " +
                            "截图 ${if (selectedLogEntry.hasScreenshot) "✓" else "✗"}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (selectedLogEntry.transcript.isNotBlank()) {
                        Text(
                            text = "ASR 转写（语音级联输入）：${selectedLogEntry.transcript}",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (selectedLogEntry.hasScreenshot) {
                        val screenshot by produceState<ImageBitmap?>(
                            initialValue = null,
                            key1 = selectedLogEntry.id,
                        ) {
                            value = withContext(Dispatchers.IO) {
                                val file = File(
                                    selectedLogEntry.dir,
                                    selectedLogEntry.screenshotFileName,
                                )
                                runCatching {
                                    BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
                                }.getOrNull()
                            }
                        }
                        Text("输入截图（模型实际收到的画面）", style = MaterialTheme.typography.labelLarge)
                        val bitmap = screenshot
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = "输入截图",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 360.dp),
                                contentScale = ContentScale.Fit,
                            )
                        } else {
                            Text(
                                text = "截图加载中…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (selectedLogEntry.backendType == "ASR") {
                        Text(
                            text = "Whisper / ASR 由模型内部解码，不使用系统/用户 Prompt；回放时仅可切换 ASR 模型。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        OutlinedTextField(
                            value = draftSystemPrompt,
                            onValueChange = { draftSystemPrompt = it },
                            label = { Text("系统 Prompt") },
                            minLines = 2,
                            maxLines = 6,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = draftUserPrompt,
                            onValueChange = { draftUserPrompt = it },
                            label = { Text("用户 Prompt") },
                            minLines = 3,
                            maxLines = 10,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Text("回放模型", style = MaterialTheme.typography.labelLarge)
                    val isAsrLog = selectedLogEntry.backendType == "ASR"
                    val replayMode = runCatching { VoiceMode.valueOf(selectedLogEntry.mode) }
                        .getOrDefault(VoiceMode.WHISPER_RAW)
                    val currentOnlineConfig = settings.onlineConfigFor(replayMode)
                    val loggedOnlineConfig = if (selectedLogEntry.backendType == "ONLINE_LLM") {
                        ResolvedOnlineLlmConfig(
                            baseUrl = selectedLogEntry.onlineBaseUrl.ifBlank {
                                currentOnlineConfig.baseUrl
                            },
                            apiKey = if (selectedLogEntry.onlineBaseUrl.isNotBlank()) {
                                selectedLogEntry.onlineApiKey
                            } else {
                                currentOnlineConfig.apiKey
                            },
                            modelName = selectedLogEntry.modelId.ifBlank {
                                currentOnlineConfig.modelName
                            },
                            maxTokens = currentOnlineConfig.maxTokens,
                            temperature = currentOnlineConfig.temperature,
                            thinkingEnabled = currentOnlineConfig.thinkingEnabled,
                            thinkingEffort = currentOnlineConfig.thinkingEffort,
                            providerDialect = currentOnlineConfig.providerDialect,
                        )
                    } else {
                        currentOnlineConfig
                    }
                    val customOnlineConfig = ResolvedOnlineLlmConfig(
                        baseUrl = draftCustomOnlineBaseUrl.ifBlank { loggedOnlineConfig.baseUrl },
                        apiKey = if (draftCustomOnlineBaseUrl.isNotBlank()) {
                            draftCustomOnlineApiKey
                        } else {
                            loggedOnlineConfig.apiKey
                        },
                        modelName = draftCustomOnlineModelName.ifBlank {
                            loggedOnlineConfig.modelName
                        },
                        maxTokens = loggedOnlineConfig.maxTokens,
                        temperature = loggedOnlineConfig.temperature,
                        thinkingEnabled = loggedOnlineConfig.thinkingEnabled,
                        thinkingEffort = loggedOnlineConfig.thinkingEffort,
                        providerDialect = loggedOnlineConfig.providerDialect,
                    )
                    val replayBackendSelection = draftReplayBackendType
                        .ifBlank { selectedLogEntry.backendType }
                    val onlineReplaySelected = replayBackendSelection == "ONLINE_LLM"
                    val replayOnlineConfig = if (draftUseCustomOnline) {
                        customOnlineConfig
                    } else {
                        loggedOnlineConfig
                    }
                    val replayBackend = when {
                        isAsrLog -> "ASR"
                        onlineReplaySelected -> "ONLINE_LLM"
                        else -> "LLM"
                    }
                    val replayModelId = when {
                        isAsrLog -> draftModelId
                        replayBackend == "ONLINE_LLM" -> replayOnlineConfig.modelName
                        else -> draftModelId
                    }
                    val requestOnlineLabel = selectedLogEntry.modelDisplayName
                        .ifBlank { selectedLogEntry.modelId }
                        .ifBlank { currentOnlineConfig.modelName }
                        .ifBlank { "请求时在线模型" }
                    val candidateModels = if (isAsrLog) {
                        ModelCatalog.asrModels.map { it.id to it.displayName }
                    } else {
                        ModelCatalog.llmModels.map { it.id to it.displayName }
                    }

                    if (isAsrLog) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            candidateModels.forEach { (modelId, displayName) ->
                                val installed = ModelCatalog.findAsr(modelId)
                                    ?.let { storage.isAsrInstalled(it) } ?: false
                                PastelFilterChip(
                                    selected = draftModelId == modelId,
                                    onClick = {
                                        draftReplayBackendType = "ASR"
                                        draftModelId = modelId
                                    },
                                    label = {
                                        Text(if (installed) displayName else "$displayName (未安装)")
                                    },
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "云端模型",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (selectedLogEntry.backendType == "ONLINE_LLM") {
                                PastelFilterChip(
                                    selected = onlineReplaySelected && !draftUseCustomOnline,
                                    onClick = {
                                        draftReplayBackendType = "ONLINE_LLM"
                                        draftUseCustomOnline = false
                                    },
                                    label = { Text(requestOnlineLabel) },
                                )
                            }
                            PastelFilterChip(
                                selected = onlineReplaySelected && draftUseCustomOnline,
                                onClick = { showReplayOnlineDialog = true },
                                label = {
                                    Text(
                                        draftCustomOnlineModelName.ifBlank {
                                            "其他云端大模型"
                                        },
                                    )
                                },
                            )
                        }
                        Text(
                            text = "本地模型",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            candidateModels.forEach { (modelId, displayName) ->
                                val installed = ModelCatalog.findLlm(modelId)
                                    ?.let { storage.isLlmInstalled(it) } ?: false
                                PastelFilterChip(
                                    selected = !onlineReplaySelected && draftModelId == modelId,
                                    onClick = {
                                        draftReplayBackendType = "LLM"
                                        draftModelId = modelId
                                    },
                                    label = {
                                        Text(if (installed) displayName else "$displayName (未安装)")
                                    },
                                )
                            }
                        }
                    }
                    if (!isAsrLog && onlineReplaySelected) {
                        Text(
                            text = "回放将使用 ${replayOnlineConfig.modelName} · " +
                                replayOnlineConfig.baseUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(
                        onClick = {
                            draftSystemPrompt = selectedLogEntry.systemPrompt
                            draftUserPrompt = selectedLogEntry.userPrompt
                            draftModelId = selectedLogEntry.modelId
                            draftReplayBackendType = selectedLogEntry.backendType
                            draftUseCustomOnline = false
                            draftCustomOnlineBaseUrl = ""
                            draftCustomOnlineApiKey = ""
                            draftCustomOnlineModelName = ""
                            showReplayOnlineDialog = false
                        },
                    ) {
                        Text("恢复原始 Prompt 与模型")
                    }
                    if (showReplayOnlineDialog && !isAsrLog) {
                        val initialOnlineConfig =
                            if (draftCustomOnlineBaseUrl.isNotBlank() ||
                                draftCustomOnlineModelName.isNotBlank()
                            ) {
                                customOnlineConfig
                            } else {
                                loggedOnlineConfig
                            }
                        OnlineLlmReplayConfigDialog(
                            initial = initialOnlineConfig,
                            onDismiss = { showReplayOnlineDialog = false },
                            onConfirm = { config ->
                                draftCustomOnlineBaseUrl = config.baseUrl
                                draftCustomOnlineApiKey = config.apiKey
                                draftCustomOnlineModelName = config.modelName
                                draftUseCustomOnline = true
                                draftReplayBackendType = "ONLINE_LLM"
                                showReplayOnlineDialog = false
                            },
                        )
                    }

                    val replayVisible = playgroundRunState.sourceLogId == selectedLogEntry.id
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = {
                                debugScope.launch {
                                    val prepared = withContext(Dispatchers.IO) {
                                        logStore.prepareReplay(selectedLogEntry)
                                    }
                                    if (prepared == null) {
                                        Toast.makeText(
                                            context,
                                            "原始音频缺失，无法回放",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                        return@launch
                                    }
                                    val requestId = UUID.randomUUID().toString()
                                    playgroundRunState.start(requestId, selectedLogEntry.id)
                                    val extraJson = JSONObject().apply {
                                        put("language", selectedLogEntry.languageHint)
                                        if (replayBackend != "ASR") {
                                            put("systemPrompt", draftSystemPrompt)
                                            put("userPrompt", draftUserPrompt)
                                            if (selectedLogEntry.transcript.isNotBlank()) {
                                                put("asrTranscript", selectedLogEntry.transcript)
                                            }
                                        }
                                        if (replayBackend == "ONLINE_LLM") {
                                            put("onlineBaseUrl", replayOnlineConfig.baseUrl)
                                            put("onlineApiKey", replayOnlineConfig.apiKey)
                                            put("onlineModelName", replayOnlineConfig.modelName)
                                        }
                                        put("origin", "playground")
                                        put("replayOf", selectedLogEntry.id)
                                    }.toString()
                                    val dispatched = inferenceClient.runRequest(
                                        requestId = requestId,
                                        backendType = replayBackend,
                                        mode = selectedLogEntry.mode,
                                        modelId = replayModelId,
                                        audioWavFile = prepared.audioFile,
                                        screenshotFile = prepared.screenshotFile,
                                        extraJson = extraJson,
                                    )
                                    if (!dispatched) {
                                        playgroundRunState.fail("推理服务正在连接，请稍后重试")
                                    }
                                }
                            },
                            enabled = !playgroundRunState.running && selectedLogEntry.hasAudio,
                        ) {
                            Text(
                                if (playgroundRunState.running && replayVisible) {
                                    "推理中…"
                                } else {
                                    "用所选模型重新请求"
                                },
                            )
                        }
                        if (playgroundRunState.running && replayVisible) {
                            PastelTonalButton(
                                onClick = {
                                    playgroundRunState.requestId?.let {
                                        inferenceClient.cancelRequest(it)
                                    }
                                },
                            ) {
                                Text("取消")
                            }
                        }
                    }

                    if (replayVisible &&
                        (playgroundRunState.running ||
                            playgroundRunState.output.isNotBlank() ||
                            playgroundRunState.errorMessage != null)
                    ) {
                        Text("回放输出", style = MaterialTheme.typography.labelLarge)
                        if (playgroundRunState.statusLine.isNotBlank()) {
                            Text(
                                text = playgroundRunState.statusLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = playgroundRunState.output.ifBlank {
                                if (playgroundRunState.running) "(等待输出…)" else "(空)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                        playgroundRunState.errorMessage?.let { message ->
                            Text(
                                text = "回放错误：$message",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                PastelDivider()
                if (logEntries.isEmpty()) {
                    Text(
                        text = "暂无记录。开启开关后，下一次语音请求会被保存到这里。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text("选择一条记录进行回放", style = MaterialTheme.typography.labelLarge)
                    logEntries.take(40).forEach { entry ->
                        LogEntryRow(
                            entry = entry,
                            selected = entry.id == selectedLogId,
                            onClick = { selectedLogId = entry.id },
                        )
                    }
                    if (logEntries.size > 40) {
                        Text(
                            text = "仅显示最近 40 条，完整原始数据见日志目录。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
    }
}

@Composable
private fun KeyboardColorPreview(
    accent1: Int,
    accent2: Int,
    background: Int,
) {
    val colors = remember(accent1, accent2, background) {
        PastelPalette.colorsFor(accent1, accent2, background)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("实时预览", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ColorSwatch("背景", colors.bgCanvas, Modifier.weight(1f))
            ColorSwatch("按键", colors.surfaceCharKey, Modifier.weight(1f))
            ColorSwatch("强调一", colors.skyBlue, Modifier.weight(1f))
            ColorSwatch("强调二", colors.pinkLight, Modifier.weight(1f))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ColorSwatch("修饰键", colors.surfaceModKey, Modifier.weight(1f))
            ColorSwatch("按下", colors.surfaceKeyPressed, Modifier.weight(1f))
            ColorSwatch("手写板", colors.surfacePad, Modifier.weight(1f))
            ColorSwatch("危险", colors.roseDanger, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ColorSwatch(label: String, color: Int, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(color)),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ColorSettingItem(
    title: String,
    description: String,
    colorArgb: Int,
    defaultArgb: Int,
    onColorChange: (Int) -> Unit,
) {
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    val initialHsv = remember(title) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(colorArgb, it) }
    }
    var hue by rememberSaveable(title + "#hue") { mutableFloatStateOf(initialHsv[0]) }
    var saturation by rememberSaveable(title + "#sat") { mutableFloatStateOf(initialHsv[1]) }
    var valueBrightness by rememberSaveable(title + "#val") { mutableFloatStateOf(initialHsv[2]) }

    // Sync local HSV state when the color is changed externally (e.g. "全部恢复默认").
    LaunchedEffect(colorArgb) {
        val expected = android.graphics.Color.HSVToColor(
            floatArrayOf(hue, saturation, valueBrightness),
        )
        val rDiff = kotlin.math.abs(((expected shr 16) and 0xFF) - ((colorArgb shr 16) and 0xFF))
        val gDiff = kotlin.math.abs(((expected shr 8) and 0xFF) - ((colorArgb shr 8) and 0xFF))
        val bDiff = kotlin.math.abs((expected and 0xFF) - (colorArgb and 0xFF))
        if (rDiff > 2 || gDiff > 2 || bDiff > 2) {
            val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(colorArgb, it) }
            hue = hsv[0]
            saturation = hsv[1]
            valueBrightness = hsv[2]
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(colorArgb)),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = String.format(Locale.US, "#%06X", colorArgb and 0xFFFFFF),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "收起" else "调整")
            }
        }
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (expanded) {
            val hsvColor = Color(colorArgb)
            Text("色相 ${hue.toInt()}°", style = MaterialTheme.typography.bodySmall)
            GradientStrip(
                listOf(
                    Color(0xFFFF0000), Color(0xFFFFFF00), Color(0xFF00FF00),
                    Color(0xFF00FFFF), Color(0xFF0000FF), Color(0xFFFF00FF),
                    Color(0xFFFF0000),
                ),
            )
            Slider(
                value = hue,
                onValueChange = { next ->
                    hue = next
                    onColorChange(
                        android.graphics.Color.HSVToColor(
                            floatArrayOf(next, saturation, valueBrightness),
                        ),
                    )
                },
                valueRange = 0f..360f,
                colors = SliderDefaults.colors(
                    thumbColor = hsvColor,
                    activeTrackColor = hsvColor,
                    inactiveTrackColor = Color(PastelPalette.SURFACE_CHIP_IDLE),
                ),
            )

            Text("饱和度 ${(saturation * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
            GradientStrip(
                listOf(
                    Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 0f, valueBrightness))),
                    Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, valueBrightness))),
                ),
            )
            Slider(
                value = saturation,
                onValueChange = { next ->
                    saturation = next
                    onColorChange(
                        android.graphics.Color.HSVToColor(
                            floatArrayOf(hue, next, valueBrightness),
                        ),
                    )
                },
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = hsvColor,
                    activeTrackColor = hsvColor,
                    inactiveTrackColor = Color(PastelPalette.SURFACE_CHIP_IDLE),
                ),
            )

            Text("明度 ${(valueBrightness * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
            GradientStrip(
                listOf(
                    Color.Black,
                    Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, 1f))),
                ),
            )
            Slider(
                value = valueBrightness,
                onValueChange = { next ->
                    valueBrightness = next
                    onColorChange(
                        android.graphics.Color.HSVToColor(
                            floatArrayOf(hue, saturation, next),
                        ),
                    )
                },
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = hsvColor,
                    activeTrackColor = hsvColor,
                    inactiveTrackColor = Color(PastelPalette.SURFACE_CHIP_IDLE),
                ),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = {
                        val hsv = FloatArray(3).also {
                            android.graphics.Color.colorToHSV(defaultArgb, it)
                        }
                        hue = hsv[0]
                        saturation = hsv[1]
                        valueBrightness = hsv[2]
                        onColorChange(defaultArgb)
                    },
                ) {
                    Text("恢复默认值")
                }
            }
        }
    }
}

@Composable
private fun GradientStrip(colors: List<Color>) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Brush.horizontalGradient(colors)),
    )
}

@Composable
private fun PastelFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        border = null,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Color(PastelPalette.SURFACE_CHIP_IDLE),
            labelColor = Color(PastelPalette.TEXT_ON_DARK_SKY),
            selectedContainerColor = Color(PastelPalette.SKY_BLUE),
            selectedLabelColor = Color(PastelPalette.INK_ON_PASTEL),
        ),
    )
}

@Composable
private fun PastelSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color(PastelPalette.INK_ON_PASTEL),
            checkedTrackColor = Color(PastelPalette.SKY_BLUE),
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color(PastelPalette.TEXT_MUTED),
            uncheckedTrackColor = Color(PastelPalette.SURFACE_CHIP_IDLE),
            uncheckedBorderColor = Color.Transparent,
        ),
    )
}

@Composable
private fun PastelTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = Color(PastelPalette.SURFACE_CHIP_IDLE),
            contentColor = Color(PastelPalette.TEXT_PRIMARY),
            disabledContainerColor = Color(PastelPalette.SURFACE_MOD_KEY),
            disabledContentColor = Color(PastelPalette.TEXT_MUTED),
        ),
        content = content,
    )
}

@Composable
private fun PastelDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant,
        thickness = 0.75.dp,
    )
}

@Composable
private fun SettingsHomeItem(
    icon: @Composable () -> Unit,
    title: String,
    preview: String,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(PastelPalette.SURFACE_ICON_BADGE)),
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalContentColor provides Color(PastelPalette.TEXT_PRIMARY)) {
                    icon()
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LogEntryRow(
    entry: AiRequestLogEntry,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(formatLogTime(entry.timestamp), style = MaterialTheme.typography.labelMedium)
                Text(
                    text = if (entry.origin == "playground") "回放" else "输入法",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "${entry.modelDisplayName} · ${entry.mode} · ${logStatusLabel(entry.status)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = entry.output.ifBlank { "(无输出)" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DedicatedSystemPromptEditor(
    title: String,
    description: String,
    fieldLabel: String,
    value: String,
    defaultTemplate: String,
    onValueChange: (String) -> Unit,
    onFillDefault: () -> Unit,
    onReset: () -> Unit,
) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(fieldLabel) },
        placeholder = { Text(defaultTemplate) },
        minLines = 4,
        maxLines = 12,
        modifier = Modifier.fillMaxWidth(),
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextButton(onClick = onFillDefault) {
            Text("填入默认模板")
        }
        TextButton(
            enabled = value.isNotBlank(),
            onClick = onReset,
        ) {
            Text("恢复默认")
        }
    }
}

private fun voiceModePromptLabel(mode: VoiceMode): String = when (mode) {
    VoiceMode.WHISPER_RAW -> "普通纠错"
    VoiceMode.GEMMA_POLISH_FORMAL -> "正式润色"
    VoiceMode.GEMMA_SCREENSHOT_CORRECTION -> "截屏纠错"
    VoiceMode.GEMMA_SCREENSHOT_INSTRUCTION -> "截屏并执行指令"
    VoiceMode.GEMMA_SCREENSHOT_REBUTTAL -> "截屏并反驳观点"
    VoiceMode.CUSTOM_POLISH -> "自定义润色"
}

private fun formatLogTime(timestamp: Long): String =
    SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date(timestamp))

private fun logStatusLabel(status: String): String = when (status) {
    "completed" -> "已完成"
    "error" -> "失败"
    "cancelled" -> "已取消"
    "pending" -> "未完成"
    else -> status.ifBlank { "未知" }
}

@Composable
private fun CustomPolishSettingsPage(
    settings: ImeSettings,
    onUpdate: ((ImeSettings) -> ImeSettings) -> ImeSettings,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionCard(title = "自定义 AI 润色") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "启用自定义润色花瓣",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "开启后 AI 麦克风的扇形会变大，原来的五个花瓣保持原位，外侧新增最多 4 个自定义润色花瓣；「取消」会延伸到最外圈。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                PastelSwitch(
                    checked = settings.customPolishEnabled,
                    onCheckedChange = { checked ->
                        onUpdate { it.copy(customPolishEnabled = checked) }
                    },
                )
            }
            if (settings.customPolishEnabled) {
                Text(
                    text = "级联模式下用户提示词是 ASR 识别结果；关闭级联时直接把语音交给模型。System Prompt 留空使用内置默认模板。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        SectionCard(title = "花瓣数量") {
            Text(
                text = "外环可用角度平均分配：1 个花瓣占 144°，2 个各 72°，3 个各 48°，4 个各 36°。数量为 0 时不显示外环。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (0..CustomPolishSlot.MAX_SLOTS).forEach { count ->
                    PastelFilterChip(
                        selected = settings.customPolishCount == count,
                        onClick = {
                            onUpdate { it.withCustomPolishCount(count) }
                        },
                        label = { Text(count.toString()) },
                    )
                }
            }
        }

        for (index in 0 until CustomPolishSlot.MAX_SLOTS) {
            CustomPolishSlotCard(
                index = index,
                slot = settings.customPolishSlot(index),
                shown = settings.customPolishEnabled && index < settings.effectiveCustomPolishCount,
                settings = settings,
                onUpdate = onUpdate,
            )
        }
    }
}

@Composable
private fun CustomPolishSlotCard(
    index: Int,
    slot: CustomPolishSlot,
    shown: Boolean,
    settings: ImeSettings,
    onUpdate: ((ImeSettings) -> ImeSettings) -> ImeSettings,
) {
    val scope = rememberCoroutineScope()
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var showModelMenu by remember { mutableStateOf(false) }
    var modelsLoading by remember { mutableStateOf(false) }
    var modelsError by remember { mutableStateOf<String?>(null) }
    val effective = settings.onlineConfigForCustomSlot(slot)
    val nameLength = slot.name.codePointCount(0, slot.name.length)

    fun updateSlot(transform: (CustomPolishSlot) -> CustomPolishSlot) {
        onUpdate { current ->
            current.withCustomPolishSlot(index, transform(current.customPolishSlot(index)))
        }
    }

    fun fetchModels() {
        if (effective.baseUrl.isBlank()) {
            modelsError = "请先填写 Endpoint"
            return
        }
        scope.launch {
            modelsLoading = true
            modelsError = null
            runCatching { OnlineLlmApi.fetchModels(effective.baseUrl, effective.apiKey) }
                .onSuccess { fetched ->
                    if (fetched.isEmpty()) {
                        modelsError = "接口没有返回可用模型"
                    } else {
                        models = fetched
                        showModelMenu = true
                    }
                }
                .onFailure { error ->
                    modelsError = error.message ?: "获取模型失败"
                }
            modelsLoading = false
        }
    }

    SectionCard(title = "花瓣 ${index + 1}") {
        Text(
            text = if (shown) "当前显示在外环" else "当前未显示（数量调大后出现）",
            style = MaterialTheme.typography.bodySmall,
            color = if (shown) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        OutlinedTextField(
            value = slot.name,
            onValueChange = { value ->
                updateSlot { it.copy(name = CustomPolishSlot.truncateName(value)) }
            },
            label = { Text("名称") },
            supportingText = { Text("最多 6 个汉字 · $nameLength/6") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = slot.systemPrompt,
            onValueChange = { value ->
                updateSlot { it.copy(systemPrompt = value) }
            },
            label = { Text("System Prompt") },
            placeholder = { Text(PromptTemplates.SYSTEM_PROMPT_CUSTOM_POLISH) },
            minLines = 3,
            maxLines = 8,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(
                onClick = {
                    updateSlot {
                        it.copy(systemPrompt = PromptTemplates.SYSTEM_PROMPT_CUSTOM_POLISH)
                    }
                },
            ) {
                Text("填入默认模板")
            }
            TextButton(
                enabled = slot.systemPrompt.isNotBlank(),
                onClick = { updateSlot { it.copy(systemPrompt = "") } },
            ) {
                Text("恢复默认")
            }
        }

        PastelDivider()
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text("自定义模型", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = if (slot.customModelEnabled) {
                        "该花瓣使用下面的 Endpoint / API Key / Model；留空字段沿用统一配置。"
                    } else {
                        "关闭时跟随全局在线开关，未开启在线则使用本地 Gemma 4。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            PastelSwitch(
                checked = slot.customModelEnabled,
                onCheckedChange = { checked ->
                    updateSlot { it.copy(customModelEnabled = checked) }
                },
            )
        }
        if (slot.customModelEnabled) {
            OutlinedTextField(
                value = slot.baseUrl,
                onValueChange = { value -> updateSlot { it.copy(baseUrl = value) } },
                label = { Text("Endpoint") },
                placeholder = { Text(settings.onlineBaseUrl.ifBlank { "https://api.openai.com/v1" }) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = slot.apiKey,
                onValueChange = { value -> updateSlot { it.copy(apiKey = value) } },
                label = { Text("API Key") },
                placeholder = { Text("留空沿用统一配置") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = slot.modelName,
                    onValueChange = { value -> updateSlot { it.copy(modelName = value) } },
                    label = { Text("Model") },
                    placeholder = { Text(settings.onlineModelName.ifBlank { "例如 gpt-4o-mini" }) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Box {
                    TextButton(
                        enabled = !modelsLoading,
                        onClick = { fetchModels() },
                    ) {
                        Text(if (modelsLoading) "获取中…" else "获取模型")
                    }
                    DropdownMenu(
                        expanded = showModelMenu,
                        onDismissRequest = { showModelMenu = false },
                    ) {
                        models.forEach { model ->
                            DropdownMenuItem(
                                text = { Text(model) },
                                onClick = {
                                    updateSlot { it.copy(modelName = model) }
                                    showModelMenu = false
                                },
                            )
                        }
                    }
                }
            }
            if (modelsError != null) {
                Text(
                    text = modelsError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Text(
                text = if (effective.isConfigured) {
                    "在线：${effective.baseUrl} · ${effective.modelName}"
                } else {
                    "自定义模型尚未配置：请填写 Endpoint 与 Model"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                text = if (settings.onlineLlmPreferred && effective.isConfigured) {
                    "跟随全局在线：${effective.modelName}"
                } else {
                    "使用本地 Gemma 4"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            content()
        }
    }
}

@Composable
private fun PermissionRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    enabled: Boolean = true,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        icon()
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Icon(
                    imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = if (granted) Color(PastelPalette.MINT) else Color(PastelPalette.ROSE_DANGER),
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        PastelTonalButton(onClick = onAction, enabled = enabled) {
            Text(actionLabel)
        }
    }
}

@Composable
private fun ModelItemRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    installed: Boolean,
    loaded: Boolean = false,
    loadedBadgeColor: Color = Color(PastelPalette.SKY_BLUE),
    loadedBadgeInk: Color = Color(PastelPalette.INK_ON_PASTEL),
    downloadState: DownloadState,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = onSelect)
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    if (loaded) {
                        Text(
                            text = "已加载",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = loadedBadgeInk,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(loadedBadgeColor)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    } else if (installed) {
                        Text(
                            text = "已安装",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when (downloadState) {
                is DownloadState.Downloading -> {
                    TextButton(onClick = onCancelDownload) {
                        Text("取消")
                    }
                }
                else -> {
                    if (installed) {
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Rounded.Delete, contentDescription = "删除模型")
                        }
                    } else {
                        IconButton(onClick = onDownload) {
                            Icon(Icons.Rounded.Download, contentDescription = "下载模型")
                        }
                    }
                }
            }
        }
        if (downloadState is DownloadState.Downloading) {
            val progress = if (downloadState.totalBytes > 0L) {
                (downloadState.downloadedBytes.toFloat() / downloadState.totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Text(
                text = "正在下载 (${downloadState.fileIndex}/${downloadState.totalFiles}) ${downloadState.fileName}: " +
                    "${formatBytes(downloadState.downloadedBytes)}" +
                    if (downloadState.totalBytes > 0) " / ${formatBytes(downloadState.totalBytes)}" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (downloadState is DownloadState.Failed) {
            Text(
                text = "下载失败：${downloadState.error}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

private fun openAllFilesPermission(context: android.content.Context) {
    val intent = Intent(
        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
        Uri.parse("package:${context.packageName}"),
    )
    runCatching { context.startActivity(intent) }.onFailure {
        context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
    }
}

private fun isImeEnabled(context: android.content.Context): Boolean {
    val imm = context.getSystemService(InputMethodManager::class.java) ?: return false
    return imm.enabledInputMethodList.any { it.packageName == context.packageName }
}

private fun isImeSelected(context: android.content.Context): Boolean {
    val current = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.DEFAULT_INPUT_METHOD,
    ) ?: return false
    return current.startsWith("${context.packageName}/")
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    if (gb >= 1.0) return String.format(Locale.US, "%.2f GB", gb)
    val mb = bytes / (1024.0 * 1024.0)
    if (mb >= 1.0) return String.format(Locale.US, "%.1f MB", mb)
    val kb = bytes / 1024.0
    return String.format(Locale.US, "%.0f KB", kb)
}
