package com.voiceglass.app.core.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.voiceglass.app.MainActivity
import com.voiceglass.app.R
import com.voiceglass.app.VoiceGlassApp
import com.voiceglass.app.core.model.VoiceUiState
import com.voiceglass.app.core.speech.VoiceSessionController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Microphone foreground service complying with Android 14+ (API 34+)
 * FOREGROUND_SERVICE_MICROPHONE and while-in-use rules.
 */
class MicCaptureForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var sessionObserverJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as VoiceGlassApp
        val controller = app.voiceSessionController

        when (intent?.action) {
            ACTION_STOP -> {
                app.pendingFgsHandshake?.complete(false)
                app.pendingFgsHandshake = null
                sessionObserverJob?.cancel()
                sessionObserverJob = null
                controller.stopListening()
                stopSelfSafely(startId)
                return START_NOT_STICKY
            }

            ACTION_CANCEL -> {
                app.pendingFgsHandshake?.complete(false)
                app.pendingFgsHandshake = null
                sessionObserverJob?.cancel()
                sessionObserverJob = null
                controller.cancelListening()
                stopSelfSafely(startId)
                return START_NOT_STICKY
            }

            ACTION_START -> {
                val pushToTalk = intent.getBooleanExtra(EXTRA_PUSH_TO_TALK, false)
                val notification = buildNotification()
                val startedForeground = startForegroundSafely(notification)
                if (!startedForeground) {
                    app.pendingFgsHandshake?.complete(false)
                    app.pendingFgsHandshake = null
                    controller.clearExternalStartPending()
                    controller.reportExternalError(
                        "অ্যান্ড্রয়েড মাইক্রোফোন সার্ভিস অনুমতি দেয়নি। VoiceGlass অ্যাপ একবার খুলে আবার চেষ্টা করুন।"
                    )
                    stopSelf(startId)
                    return START_NOT_STICKY
                }

                app.pendingFgsHandshake?.complete(true)
                app.pendingFgsHandshake = null
                controller.startListening(pushToTalk = pushToTalk)
                observeSessionForAutoStop(controller, startId)
            }

            else -> {
                // Defensive startForeground if restarted with null/unknown intent
                val notification = buildNotification()
                startForegroundSafely(notification)
                stopSelfSafely(startId)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        sessionObserverJob?.cancel()
        sessionObserverJob = null
        (application as? VoiceGlassApp)?.let { app ->
            app.pendingFgsHandshake?.complete(false)
            app.pendingFgsHandshake = null
        }
        scope.cancel()
        super.onDestroy()
    }

    private fun startForegroundSafely(notification: Notification): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        }.getOrDefault(false)
    }

    private fun observeSessionForAutoStop(controller: VoiceSessionController, startId: Int) {
        sessionObserverJob?.cancel()
        sessionObserverJob = scope.launch {
            controller.uiState.collect { state ->
                if (state !is VoiceUiState.Listening && state !is VoiceUiState.Processing) {
                    stopSelfSafely(startId)
                    sessionObserverJob?.cancel()
                    sessionObserverJob = null
                }
            }
        }
    }

    private fun stopSelfSafely(startId: Int? = null) {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        if (startId != null) {
            stopSelf(startId)
        } else {
            stopSelf()
        }
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.mic_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, MicCaptureForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mic_notification)
            .setContentTitle(getString(R.string.mic_notification_title))
            .setContentText(getString(R.string.mic_notification_text))
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .addAction(0, getString(R.string.mic_notification_stop), stopIntent)
            .build()
    }

    companion object {
        const val ACTION_START = "com.voiceglass.app.action.MIC_START"
        const val ACTION_STOP = "com.voiceglass.app.action.MIC_STOP"
        const val ACTION_CANCEL = "com.voiceglass.app.action.MIC_CANCEL"
        const val EXTRA_PUSH_TO_TALK = "extra_push_to_talk"
        private const val CHANNEL_ID = "voiceglass_mic_channel"
        private const val NOTIFICATION_ID = 2047

        fun startFromOverlay(context: Context, pushToTalk: Boolean): Boolean {
            val app = context.applicationContext as VoiceGlassApp
            // On Android 12+ (API 31+), avoid starting a microphone FGS from background:
            // Android 14+ throws SecurityException / ForegroundServiceDidNotStartInTimeException,
            // and Android 12-13 devices (e.g. Realme UI / ColorOS) can block background FGS or mic capture.
            // Launch MicTrampolineActivity from the active AccessibilityService so the app
            // enters TOP/while-in-use state before calling startForegroundService().
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !app.isUiInForeground) {
                return MicTrampolineActivity.launch(context, pushToTalk)
            }

            val intent = Intent(context, MicCaptureForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PUSH_TO_TALK, pushToTalk)
            }
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrElse {
                MicTrampolineActivity.launch(context, pushToTalk)
            }
        }
    }
}
