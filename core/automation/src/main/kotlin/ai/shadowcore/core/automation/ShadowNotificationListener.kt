package ai.shadowcore.core.automation

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.LinkedBlockingDeque

/**
 * Reads incoming notifications once the user grants Notification listener
 * access, keeps a small in-memory list, and can reply through a
 * notification's own RemoteInput reply action. The reply mechanism is
 * generic — it works with any app that exposes a reply button, because it
 * simply fills in the app's own reply input.
 */
class ShadowNotificationListener : NotificationListenerService() {

    data class CapturedNotification(
        val key: String,
        val packageName: String,
        val title: String,
        val text: String,
        val postedAt: Long,
        val replyable: Boolean,
    )

    override fun onListenerConnected() {
        super.onListenerConnected()
        current = this
    }

    override fun onListenerDisconnected() {
        current = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val extras = notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        val replyable = notification.actions?.any { !it.remoteInputs.isNullOrEmpty() } == true
        recent.offerFirst(
            CapturedNotification(
                key = sbn.key.orEmpty(),
                packageName = sbn.packageName.orEmpty(),
                title = title,
                text = text,
                postedAt = sbn.postTime,
                replyable = replyable,
            ),
        )
        while (recent.size > CAPACITY) {
            recent.removeLast()
        }
    }

    fun recentNotifications(): List<CapturedNotification> = recent.toList()

    /** Replies to a captured notification through its own reply action. */
    fun reply(notificationKey: String, message: String): Boolean {
        val sbn = activeNotifications?.firstOrNull { it.key == notificationKey }
            ?: return false
        val action = sbn.notification.actions
            ?.firstOrNull { !it.remoteInputs.isNullOrEmpty() }
            ?: return false
        val remoteInput = action.remoteInputs.first()
        val fillIn = Intent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val results = Bundle().apply {
            putCharSequence(remoteInput.resultKey, message)
        }
        RemoteInput.addResultsToIntent(action.remoteInputs, fillIn, results)
        return runCatching {
            action.actionIntent.send(applicationContext, 0, fillIn)
        }.isSuccess
    }

    companion object {
        private const val CAPACITY = 50

        @Volatile
        var current: ShadowNotificationListener? = null
            private set

        val isReady: Boolean get() = current != null
    }

    private val recent = LinkedBlockingDeque<CapturedNotification>(CAPACITY)
}
