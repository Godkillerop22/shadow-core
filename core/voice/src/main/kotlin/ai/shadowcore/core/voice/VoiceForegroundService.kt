package ai.shadowcore.core.voice

import ai.shadowcore.core.memory.SecurePrefs
import ai.shadowcore.core.voice.data.VoiceHistoryDb
import ai.shadowcore.core.voice.data.VoiceTurnEntity
import ai.shadowcore.core.voice.live.LiveSessionController
import ai.shadowcore.core.voice.overlay.OverlayController
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service (microphone type) that owns the whole voice loop:
 * wake-phrase spotting, the floating orb overlay and live duplex sessions.
 */
class VoiceForegroundService : Service() {

    private lateinit var settings: VoiceSettings
    private var wake: WakeWordListener? = null
    private var overlay: OverlayController? = null
    private var session: LiveSessionController? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var sessionId = System.currentTimeMillis()

    override fun onCreate() {
        super.onCreate()
        settings = VoiceSettings(this)
        createChannel()
        startForegroundCompat()
        VoiceForegroundService.isRunning = true

        overlay = OverlayController(
            context = this,
            onTap = {
                if (session == null) startLiveSession() else endLiveSession()
            },
            onLongPress = { stopSelf() },
        )
        if (settings.orbEnabled && Settings.canDrawOverlays(this)) {
            overlay?.show()
        }
        startWakeWord()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_REFRESH_SETTINGS) {
            if (session == null) startWakeWord()
            if (settings.orbEnabled && Settings.canDrawOverlays(this) && overlay?.isShowing == false) {
                overlay?.show()
            } else if (!settings.orbEnabled) {
                overlay?.dismiss()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        endLiveSession(notifyUpdate = false)
        wake?.stop()
        wake = null
        overlay?.dismiss()
        overlay = null
        VoiceForegroundService.isRunning = false
        scope.cancel()
        super.onDestroy()
    }

    // ---- wake word ----

    private fun startWakeWord() {
        if (!hasMicPermission()) {
            updateNotification("Microphone permission missing — grant it in Settings")
            return
        }
        if (settings.wakePhrase.isBlank()) {
            updateNotification("Set a wake phrase in Voice settings")
            return
        }
        wake?.stop()
        wake = WakeWordListener(
            context = this,
            localeTag = settings.language.bcp47,
            wakePhrase = settings.wakePhrase,
            onWake = { startLiveSession() },
        ).also { it.start() }
        updateNotification("Listening for \u201C${settings.wakePhrase}\u201D")
    }

    // ---- live session ----

    private fun startLiveSession() {
        if (session != null) return
        if (!hasMicPermission()) {
            updateNotification("Microphone permission missing — grant it in Settings")
            return
        }
        val apiKey = SecurePrefs.get(this)
            .getString(SecurePrefs.KEY_GEMINI_API_KEY, null).orEmpty()
        if (apiKey.isBlank()) {
            updateNotification("Add your Gemini API key in Settings first")
            return
        }
        wake?.stop()
        wake = null
        sessionId = System.currentTimeMillis()
        overlay?.setActive(true)
        updateNotification("Live session active — speak freely")
        session = LiveSessionController(
            apiKey = apiKey,
            modelId = settings.modelId,
            persona = settings.persona,
            language = settings.language,
            localBargeIn = settings.localBargeIn,
            callbacks = object : LiveSessionController.Callbacks {
                override fun onStateChanged(state: LiveSessionController.SessionState) = Unit
                override fun onTranscript(role: String, text: String) {
                    scope.launch {
                        VoiceHistoryDb.get(this@VoiceForegroundService).turnDao().insert(
                            VoiceTurnEntity(
                                sessionId = sessionId,
                                role = role,
                                text = text,
                                createdAt = System.currentTimeMillis(),
                            ),
                        )
                    }
                }

                override fun onError(message: String) {
                    updateNotification(message)
                }

                override fun onMicLevel(rms: Double) = Unit
            },
        ).also { it.start() }
    }

    private fun endLiveSession(notifyUpdate: Boolean = true) {
        session?.stop()
        session = null
        overlay?.setActive(false)
        if (notifyUpdate) startWakeWord()
    }

    // ---- notifications ----

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun startForegroundCompat() {
        val notification = buildNotification("Starting\u2026")
        if (Build.VERSION.SDK_INT >= 30) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Shadow Core voice")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Voice assistant",
            NotificationManager.IMPORTANCE_LOW,
        ).apply { description = "Wake-word listening and live voice sessions" }
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "shadow_voice"
        const val NOTIFICATION_ID = 42
        const val ACTION_REFRESH_SETTINGS = "ai.shadowcore.core.voice.REFRESH_SETTINGS"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, VoiceForegroundService::class.java),
            )
        }

        fun refresh(context: Context) {
            context.startService(
                Intent(context, VoiceForegroundService::class.java)
                    .setAction(ACTION_REFRESH_SETTINGS),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, VoiceForegroundService::class.java))
        }
    }
}
