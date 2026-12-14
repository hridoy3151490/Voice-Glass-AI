package com.voiceglass.app

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.voiceglass.app.core.data.HistoryRepository
import com.voiceglass.app.core.data.SettingsRepository
import com.voiceglass.app.core.security.KeystoreApiKeyVault
import com.voiceglass.app.core.service.MicTrampolineActivity
import com.voiceglass.app.core.speech.VoiceSessionController
import kotlinx.coroutines.CompletableDeferred

class VoiceGlassApp : Application() {
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var historyRepository: HistoryRepository
        private set
    lateinit var apiKeyVault: KeystoreApiKeyVault
        private set
    lateinit var voiceSessionController: VoiceSessionController
        private set

    @Volatile
    var isUiInForeground: Boolean = false
        private set

    @Volatile
    var pendingFgsHandshake: CompletableDeferred<Boolean>? = null

    private var resumedUiActivities = 0

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        historyRepository = HistoryRepository(this)
        apiKeyVault = KeystoreApiKeyVault(this)
        voiceSessionController = VoiceSessionController(
            settingsRepository = settingsRepository,
            historyRepository = historyRepository,
            apiKeyVault = apiKeyVault
        )

        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) {
                if (activity !is MicTrampolineActivity) {
                    resumedUiActivities++
                    isUiInForeground = resumedUiActivities > 0
                }
            }

            override fun onActivityPaused(activity: Activity) {
                if (activity !is MicTrampolineActivity) {
                    resumedUiActivities = (resumedUiActivities - 1).coerceAtLeast(0)
                    isUiInForeground = resumedUiActivities > 0
                }
            }

            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}
