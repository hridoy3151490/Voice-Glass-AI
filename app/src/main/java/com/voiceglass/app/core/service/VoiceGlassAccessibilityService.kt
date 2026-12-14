package com.voiceglass.app.core.service

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.graphics.Rect
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import androidx.core.content.ContextCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.voiceglass.app.VoiceGlassApp
import com.voiceglass.app.core.insertion.AccessibilityTextInserter
import com.voiceglass.app.core.insertion.KeyboardVisibilityTracker
import com.voiceglass.app.core.insertion.PasswordFieldDetector
import com.voiceglass.app.core.insertion.WindowBounds
import com.voiceglass.app.core.model.AppSettings
import com.voiceglass.app.core.model.VoiceUiState
import com.voiceglass.app.ui.glass.FloatingVoiceOverlay
import com.voiceglass.app.ui.theme.VoiceGlassTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class VoiceGlassAccessibilityService : AccessibilityService(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var windowManager: WindowManager
    private lateinit var textInserter: AccessibilityTextInserter
    private var overlayView: ComposeView? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var collectorsJob: Job? = null

    private var isImeVisible by mutableStateOf(false)
    private var lastImeBounds: WindowBounds? = null
    private var currentSettings by mutableStateOf(AppSettings())

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        lifecycleRegistry.currentState = Lifecycle.State.STARTED
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED

        windowManager = getSystemService(WindowManager::class.java)
        textInserter = AccessibilityTextInserter(this)

        val app = application as VoiceGlassApp
        val controller = app.voiceSessionController

        attachOverlay()

        collectorsJob?.cancel()
        collectorsJob = serviceScope.launch {
            launch {
                app.settingsRepository.settings.collectLatest { settings ->
                    currentSettings = settings
                    updateOverlayVisibilityAndPosition(
                        controller.uiState.value,
                        controller.externalStartPending.value
                    )
                }
            }

            launch {
                combine(controller.uiState, controller.externalStartPending) { state, isPending ->
                    state to isPending
                }.collectLatest { (state, isPending) ->
                    updateOverlayVisibilityAndPosition(state, isPending)
                }
            }

            launch {
                controller.overlayTranscripts.collect { segment ->
                    val result = textInserter.insertText(segment)
                    if (result == AccessibilityTextInserter.InsertionResult.BlockedPasswordField) {
                        controller.reportExternalError("নিরাপত্তার জন্য পাসওয়ার্ড ফিল্ডে ভয়েস টাইপিং বন্ধ।")
                    } else if (result == AccessibilityTextInserter.InsertionResult.Failed) {
                        controller.reportExternalError("টেক্সট বক্সে লেখা সম্ভব হয়নি।")
                    }
                }
            }
        }

        refreshKeyboardVisibility()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        collectorsJob?.cancel()
        collectorsJob = null
        detachOverlay()
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.currentState = Lifecycle.State.CREATED
        }
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOWS_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_VIEW_FOCUSED -> refreshKeyboardVisibility()
        }
    }

    override fun onInterrupt() {
        (application as VoiceGlassApp).voiceSessionController.cancelListening()
    }

    override fun onDestroy() {
        collectorsJob?.cancel()
        collectorsJob = null
        detachOverlay()
        serviceScope.cancel()
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.CREATED)) {
            lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        }
        store.clear()
        super.onDestroy()
    }

    private fun detachOverlay() {
        overlayView?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        overlayView = null
        overlayParams = null
    }

    private fun attachOverlay() {
        detachOverlay()
        val density = resources.displayMetrics.density
        val defaultSizePx = (64 * density).toInt()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (resources.displayMetrics.widthPixels - defaultSizePx - (20 * density).toInt())
            y = (resources.displayMetrics.heightPixels / 2)
        }
        overlayParams = params

        val app = application as VoiceGlassApp
        val controller = app.voiceSessionController

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@VoiceGlassAccessibilityService)
            setViewTreeViewModelStoreOwner(this@VoiceGlassAccessibilityService)
            setViewTreeSavedStateRegistryOwner(this@VoiceGlassAccessibilityService)
            visibility = View.GONE
            setContent {
                val settings by app.settingsRepository.settings.collectAsStateWithLifecycle(
                    initialValue = currentSettings
                )
                val uiState by controller.uiState.collectAsStateWithLifecycle()

                VoiceGlassTheme(
                    themePreference = settings.themePreference,
                    glassTransparency = settings.glassTransparency,
                    reducedMotion = settings.reducedMotion,
                    reducedTransparency = settings.reducedTransparency
                ) {
                    FloatingVoiceOverlay(
                        uiState = uiState,
                        onTap = { handleOverlayTap() },
                        onLongPressStart = { handleOverlayStart(pushToTalk = true) },
                        onLongPressRelease = { controller.stopListening() },
                        onSwipeCancel = { controller.cancelListening() },
                        onDragDelta = { dx, dy -> shiftOverlayPosition(dx, dy) },
                        onDragEnd = { persistOverlayPosition() }
                    )
                }
            }
        }
        overlayView = view
        runCatching {
            windowManager.addView(view, params)
        }.onFailure {
            overlayView = null
            overlayParams = null
        }
    }

    private fun handleOverlayTap() {
        val controller = (application as VoiceGlassApp).voiceSessionController
        if (controller.externalStartPending.value) return
        when (controller.uiState.value) {
            is VoiceUiState.Listening -> controller.stopListening()
            is VoiceUiState.Processing -> controller.cancelListening()
            else -> handleOverlayStart(pushToTalk = false)
        }
    }

    private fun handleOverlayStart(pushToTalk: Boolean) {
        val app = application as VoiceGlassApp
        val controller = app.voiceSessionController

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            controller.reportExternalError("মাইক্রোফোন অনুমতি নেই — VoiceGlass অ্যাপ থেকে অনুমতি দিন।")
            return
        }

        if (!app.apiKeyVault.hasApiKey()) {
            controller.reportExternalError("সেটিংসে গিয়ে আগে Gemini API কী দিন।")
            return
        }

        val focused = runCatching {
            rootInActiveWindow?.findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT)
        }.getOrNull()
        if (PasswordFieldDetector.isPasswordNode(focused)) {
            controller.reportExternalError(
                "নিরাপত্তার জন্য পাসওয়ার্ড ফিল্ডে ভয়েস টাইপিং নিষিদ্ধ।"
            )
            return
        }

        controller.markExternalStartPending()
        val launched = MicCaptureForegroundService.startFromOverlay(this, pushToTalk = pushToTalk)
        if (!launched) {
            controller.clearExternalStartPending()
            controller.reportExternalError(
                "ব্যাকগ্রাউন্ড থেকে মাইক্রোফোন চালু করা যায়নি। অ্যাপের সেটিংস থেকে পপ-আপ অনুমতি দিন।"
            )
        }
    }

    private fun refreshKeyboardVisibility() {
        val rawWindows = runCatching { windows }.getOrNull().orEmpty()
        val rect = Rect()
        val mapped = rawWindows.map { win ->
            win.getBoundsInScreen(rect)
            WindowBounds(
                left = rect.left,
                top = rect.top,
                right = rect.right,
                bottom = rect.bottom,
                isInputMethod = win.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD
            )
        }
        val ime = KeyboardVisibilityTracker.findVisibleImeBounds(mapped)
        val controller = (application as VoiceGlassApp).voiceSessionController
        val state = controller.uiState.value
        val isPending = controller.externalStartPending.value
        if (ime != null) {
            lastImeBounds = ime
            isImeVisible = true
        } else {
            isImeVisible = false
            if (state is VoiceUiState.Idle && !isPending) {
                lastImeBounds = null
            }
        }
        updateOverlayVisibilityAndPosition(state, isPending)
    }

    private fun updateOverlayVisibilityAndPosition(state: VoiceUiState, isExternalPending: Boolean) {
        val view = overlayView ?: return
        val params = overlayParams ?: return
        val shouldShow = isImeVisible || state !is VoiceUiState.Idle || isExternalPending

        view.visibility = if (shouldShow) View.VISIBLE else View.GONE
        if (!shouldShow) return

        val metrics = resources.displayMetrics
        val density = metrics.density
        val approxWidth = when (state) {
            VoiceUiState.Idle -> (60 * density).toInt()
            is VoiceUiState.Done -> (160 * density).toInt()
            is VoiceUiState.Listening,
            is VoiceUiState.Processing,
            is VoiceUiState.Error -> (260 * density).toInt()
        }
        val approxHeight = (60 * density).toInt()
        val pos = KeyboardVisibilityTracker.computeOverlayPosition(
            screenWidth = metrics.widthPixels,
            screenHeight = metrics.heightPixels,
            imeBounds = lastImeBounds,
            overlayWidth = approxWidth,
            overlayHeight = approxHeight,
            savedOffsetX = currentSettings.overlayOffsetX,
            savedOffsetY = currentSettings.overlayOffsetY,
            marginPx = (16 * density).toInt()
        )
        if (params.x != pos.x || params.y != pos.y) {
            params.x = pos.x
            params.y = pos.y
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    private fun shiftOverlayPosition(dx: Int, dy: Int) {
        val view = overlayView ?: return
        val params = overlayParams ?: return
        val metrics = resources.displayMetrics
        val maxX = (metrics.widthPixels - view.width.coerceAtLeast(100)).coerceAtLeast(0)
        val maxY = (metrics.heightPixels - view.height.coerceAtLeast(100)).coerceAtLeast(0)
        params.x = (params.x + dx).coerceIn(0, maxX)
        params.y = (params.y + dy).coerceIn(0, maxY)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun persistOverlayPosition() {
        val params = overlayParams ?: return
        val repo = (application as VoiceGlassApp).settingsRepository
        serviceScope.launch {
            repo.setOverlayPosition(params.x, params.y)
        }
    }

    companion object {
        fun isServiceEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val target = ComponentName(context, VoiceGlassAccessibilityService::class.java)
            return enabled.split(':').any {
                ComponentName.unflattenFromString(it) == target
            }
        }
    }
}
