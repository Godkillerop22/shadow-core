package ai.shadowcore.core.connectors

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast

/**
 * Receives the shadowcore://oauth/callback redirect from the provider's
 * authorization server and hands the code over to [ConnectorRepository].
 * The activity itself shows nothing — it finishes right away.
 */
class OAuthCallbackActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handle(intent?.data)
        finish()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent.data)
        finish()
    }

    private fun handle(data: Uri?) {
        val state = data?.getQueryParameter("state")
        val code = data?.getQueryParameter("code")
        val error = data?.getQueryParameter("error")
        val handled = ConnectorRepository.getInstance(this).onOAuthCallback(state, code, error)
        if (!handled) {
            Toast.makeText(this, "Shadow Core: unknown OAuth callback (stale or expired request)", Toast.LENGTH_SHORT).show()
        }
    }
}
