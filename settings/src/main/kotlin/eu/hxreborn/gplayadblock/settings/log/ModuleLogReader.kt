package eu.hxreborn.gplayadblock.settings.log

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface LogRead {
    data object Denied : LogRead

    data class Lines(
        val lines: List<String>,
    ) : LogRead
}

/** Reads the LSPosed module log and logcat as root and keeps only this module's lines. */
class ModuleLogReader(
    private val startProcess: (String) -> java.lang.Process = { script ->
        ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
    },
    private val timeoutSeconds: Long = TIMEOUT_SECONDS,
    private val store: java.io.File? = null,
) {
    suspend fun read(): LogRead =
        runInterruptible(Dispatchers.IO) {
            val process =
                try {
                    startProcess(SCRIPT)
                } catch (exception: IOException) {
                    Log.w(TAG, "starting su failed", exception)
                    return@runInterruptible LogRead.Denied
                }
            try {
                val output = process.inputStream.bufferedReader().readLines()
                if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                    Log.w(TAG, "module log read timed out")
                    return@runInterruptible LogRead.Denied
                }
                if (SHELL_STARTED !in output) return@runInterruptible LogRead.Denied
                val fresh = output.filter { MODULE_LOG_TAG in it && it != SHELL_STARTED }
                LogRead.Lines(mergeWithStore(fresh))
            } finally {
                process.destroyForcibly()
            }
        }

    /** Empties the saved history and every source the reader merges from. */
    suspend fun clear() =
        runInterruptible(Dispatchers.IO) {
            try {
                store?.delete()
            } catch (exception: SecurityException) {
                Log.w(TAG, "clearing the log store failed", exception)
            }
            try {
                val process = startProcess(CLEAR_SCRIPT)
                process.inputStream.bufferedReader().readLines()
                process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
                process.destroyForcibly()
            } catch (exception: IOException) {
                Log.w(TAG, "clearing the module log failed", exception)
            }
        }

    // The source files get wiped (Play Store housekeeping, log rotation), so every successful read
    // is merged into a copy kept in this app's own storage and history survives.
    private fun mergeWithStore(fresh: List<String>): List<String> {
        val file = store ?: return fresh.distinct()
        return try {
            val old = if (file.exists()) file.readLines() else emptyList()
            val merged =
                LinkedHashSet<String>(old).apply { addAll(fresh) }.toList().takeLast(MAX_LINES)
            if (merged.size != old.size || merged.lastOrNull() != old.lastOrNull()) {
                file.writeText(merged.joinToString("\n", postfix = "\n"))
            }
            merged
        } catch (exception: IOException) {
            Log.w(TAG, "log store failed", exception)
            fresh.distinct()
        }
    }

    companion object {
        // Truncate in place so the writers keep their file handles and permissions.
        private const val CLEAR_SCRIPT =
            "for f in /data/adb/*/log/modules_*.log " +
                "/data/data/com.android.vending/files/gplayadblock-discovery.log; do " +
                ": > \"\$f\" 2>/dev/null; done; " +
                "rm -f /data/data/com.android.vending/files/gplayadblock-discovery.log.1; " +
                "logcat -c 2>/dev/null"
        private const val MAX_LINES = 40_000
        private const val TAG = "GPlayAdblock"
        private const val SHELL_STARTED = "GPLAY_ADBLOCK_LOG_SHELL_STARTED"
        private const val TIMEOUT_SECONDS = 20L

        // The LSPosed directory name differs between forks, hence the glob.
        private const val SCRIPT =
            "echo $SHELL_STARTED; " +
                "cat /data/adb/*/log/modules_*.log 2>/dev/null; " +
                "cat /data/data/com.android.vending/files/gplayadblock-discovery.log.1 " +
                "2>/dev/null; " +
                "cat /data/data/com.android.vending/files/gplayadblock-discovery.log " +
                "2>/dev/null; " +
                "logcat -d -s $MODULE_LOG_TAG:V 2>/dev/null"
    }
}
