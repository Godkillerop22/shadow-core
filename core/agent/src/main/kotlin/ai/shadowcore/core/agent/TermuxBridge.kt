package ai.shadowcore.core.agent

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Runs command-line tools inside Termux through its official RUN_COMMAND
 * bridge — the same thing a terminal emulator does. Shadow Core only ever
 * *launches* whatever CLI the user installed and signed into themselves;
 * it never bundles, patches, cracks or bypasses any tool's own licensing,
 * accounts or keys.
 */
class TermuxBridge(private val context: Context) {

    data class Result(
        val exitCode: Int?,
        val stdout: String,
        val stderr: String,
        val timedOut: Boolean,
    ) {
        val ok: Boolean get() = exitCode == 0
        fun formatted(toolLabel: String): String = buildString {
            append("$toolLabel finished")
            if (timedOut) append(" (timed out after ${COMMAND_TIMEOUT_MS / 1000}s)")
            else append(" with exit code ${exitCode ?: "?"}")
            if (stdout.isNotBlank()) append("\n\n— output —\n").append(stdout.trim())
            if (stderr.isNotBlank()) append("\n\n— stderr —\n").append(stderr.trim())
        }
    }

    interface Listener {
        fun onCommandStarted(toolId: String)
        fun onCommandFinished(toolId: String, result: Result)
    }

    companion object {
        const val RUN_COMMAND_ACTION = "com.termux.RUN_COMMAND"
        const val RUN_COMMAND_PERMISSION = "com.termux.permission.RUN_COMMAND"
        const val RUN_COMMAND_PATH = "com.termux.RUN_COMMAND_PATH"
        const val RUN_COMMAND_ARGUMENTS = "com.termux.RUN_COMMAND_ARGUMENTS"
        const val RUN_COMMAND_WORKDIR = "com.termux.RUN_COMMAND_WORKDIR"
        const val RUN_COMMAND_BACKGROUND = "com.termux.RUN_COMMAND_BACKGROUND"
        const val RUN_COMMAND_PENDING_INTENT = "com.termux.RUN_COMMAND_PENDING_INTENT"
        const val TERMUX_PACKAGE = "com.termux"
        const val TERMUX_PREFIX = "/data/data/com.termux/files"
        const val RESULT_ACTION = "ai.shadowcore.core.agent.TERMUX_RESULT"
        const val EXTRA_STDOUT = "stdout"
        const val EXTRA_STDERR = "stderr"
        const val EXTRA_EXIT_CODE = "exitCode"
        const val COMMAND_TIMEOUT_MS = 120_000L

        fun isTermuxInstalled(context: Context): Boolean = runCatching {
            context.packageManager.getPackageInfo(TERMUX_PACKAGE, 0)
        }.isSuccess

        fun hasRunCommandPermission(context: Context): Boolean =
            context.checkSelfPermission(RUN_COMMAND_PERMISSION) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Runs [binaryName] with [args] inside Termux and returns the captured
     * output. One command at a time — Termux's bridge returns results for
     * the most recent pending intent, so concurrent runs are rejected.
     */
    suspend fun run(binaryName: String, args: List<String>, listener: Listener?, toolId: String): Result {
        if (!isTermuxInstalled(context)) {
            return Result(null, "", "Termux is not installed. Install the official build (F-Droid or GitHub releases) and add your CLIs there.", false)
        }
        if (!hasRunCommandPermission(context)) {
            return Result(null, "", "The com.termux.permission.RUN_COMMAND permission was not granted to Shadow Core.", false)
        }
        listener?.onCommandStarted(toolId)
        val result = withTimeoutOrNull(COMMAND_TIMEOUT_MS) { execute(binaryName, args) }
            ?: Result(null, "", "Command timed out after ${COMMAND_TIMEOUT_MS / 1000}s.", true)
        listener?.onCommandFinished(toolId, result)
        return result
    }

    private suspend fun execute(binaryName: String, args: List<String>): Result =
        suspendCancellableCoroutine { continuation ->
            val requestCode = (System.nanoTime() and 0x7FFFFFFF).toInt()

            val resultPendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                Intent(RESULT_ACTION).setPackage(context.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )

            val receiver = object : BroadcastReceiver() {
                override fun onReceive(receivedContext: Context, intent: Intent) {
                    runCatching { context.unregisterReceiver(this) }
                    val stdout = intent.getStringExtra(EXTRA_STDOUT).orEmpty()
                    val stderr = intent.getStringExtra(EXTRA_STDERR).orEmpty()
                    val exitCode = if (intent.hasExtra(EXTRA_EXIT_CODE)) intent.getIntExtra(EXTRA_EXIT_CODE, -1) else null
                    if (continuation.isActive) continuation.resume(Result(exitCode, stdout, stderr, false))
                }
            }

            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(receiver, IntentFilter(RESULT_ACTION), Context.RECEIVER_EXPORTED)
            } else {
                context.registerReceiver(receiver, IntentFilter(RESULT_ACTION))
            }

            val command = Intent(RUN_COMMAND_ACTION)
                .setClassName(TERMUX_PACKAGE, "com.termux.app.RunCommandService")
                .putExtra(RUN_COMMAND_PATH, "$TERMUX_PREFIX/usr/bin/$binaryName")
                .putExtra(RUN_COMMAND_ARGUMENTS, args.toTypedArray())
                .putExtra(RUN_COMMAND_WORKDIR, "$TERMUX_PREFIX/home")
                .putExtra(RUN_COMMAND_BACKGROUND, true)
                .putExtra(RUN_COMMAND_PENDING_INTENT, resultPendingIntent)

            val started = runCatching { context.startService(command) }.isSuccess
            if (!started) {
                runCatching { context.unregisterReceiver(receiver) }
                if (continuation.isActive) {
                    continuation.resume(Result(null, "", "Could not reach Termux's RUN_COMMAND service. Is Termux running?", false))
                }
            }
        }
}
