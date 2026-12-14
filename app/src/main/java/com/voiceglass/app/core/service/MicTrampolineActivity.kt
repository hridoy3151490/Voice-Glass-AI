package com.voiceglass.app.core.service

import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import androidx.core.content.ContextCompat
import com.voiceglass.app.VoiceGlassApp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Invisible 1x1 translucent trampoline activity launched from VoiceGlassAccessibilityService
 * when Android 14+ requires an active TOP/while-in-use foreground state to start a
 * microphone foreground service. Stays alive only for the ~30-50 ms FGS handshake,
 * then finishes without animation so focus returns cleanly to Gboard / target app.
 */
class MicTrampolineActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var launchedService = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        disableTransitionAnimations()
        setContentView(android.view.View(this))
        window.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout(1, 1)
            setGravity(Gravity.TOP or Gravity.START)
            addFlags(
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            )
        }
    }

    override fun onResume() {
        super.onResume()
        if (launchedService) return
        launchedService = true

        val app = application as VoiceGlassApp
        val pushToTalk = intent.getBooleanExtra(MicCaptureForegroundService.EXTRA_PUSH_TO_TALK, false)

        val handshake = CompletableDeferred<Boolean>()
        app.pendingFgsHandshake?.complete(false)
        app.pendingFgsHandshake = handshake

        val serviceIntent = Intent(this, MicCaptureForegroundService::class.java).apply {
            action = MicCaptureForegroundService.ACTION_START
            putExtra(MicCaptureForegroundService.EXTRA_PUSH_TO_TALK, pushToTalk)
        }

        val queued = runCatching {
            ContextCompat.startForegroundService(this, serviceIntent)
            true
        }.getOrElse {
            handshake.complete(false)
            if (app.pendingFgsHandshake === handshake) {
                app.pendingFgsHandshake = null
            }
            app.voiceSessionController.clearExternalStartPending()
            app.voiceSessionController.reportExternalError("মাইক্রোফোন সার্ভিস চালু করা যায়নি।")
            false
        }

        if (!queued) {
            finishCleanly()
            return
        }

        scope.launch {
            val completed = withTimeoutOrNull(1500L) {
                handshake.await()
            }
            if (completed == null) {
                handshake.complete(false)
                if (app.pendingFgsHandshake === handshake) {
                    app.pendingFgsHandshake = null
                }
                app.voiceSessionController.clearExternalStartPending()
                app.voiceSessionController.reportExternalError(
                    "মাইক্রোফোন সার্ভিস শুরু হতে সময় বেশি নিচ্ছে। আবার চেষ্টা করুন।"
                )
            }
            finishCleanly()
        }
    }

    override fun onDestroy() {
        (application as? VoiceGlassApp)?.let { app ->
            val pending = app.pendingFgsHandshake
            if (pending != null && !pending.isCompleted) {
                pending.complete(false)
                app.pendingFgsHandshake = null
                app.voiceSessionController.clearExternalStartPending()
            }
        }
        scope.cancel()
        super.onDestroy()
    }

    private fun finishCleanly() {
        if (!isFinishing) {
            finish()
            disableTransitionAnimations()
        }
    }

    private fun disableTransitionAnimations() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    companion object {
        fun launch(context: Context, pushToTalk: Boolean): Boolean {
            val intent = Intent(context, MicTrampolineActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
                putExtra(MicCaptureForegroundService.EXTRA_PUSH_TO_TALK, pushToTalk)
            }
            val options = ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle()
            return runCatching {
                context.startActivity(intent, options)
                true
            }.getOrDefault(false)
        }
    }
}
