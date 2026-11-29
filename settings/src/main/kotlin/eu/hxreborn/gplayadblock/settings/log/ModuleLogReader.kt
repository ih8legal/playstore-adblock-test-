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
                LogRead.Lines(
                    output
                        .filter { MODULE_LOG_TAG in it && it != SHELL_STARTED }
                        .distinct(),
                )
            } finally {
                process.destroyForcibly()
            }
        }

    companion object {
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
