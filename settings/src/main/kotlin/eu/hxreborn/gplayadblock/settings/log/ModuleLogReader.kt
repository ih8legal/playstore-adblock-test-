package eu.hxreborn.gplayadblock.settings.log

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface LogRead {
    data object Denied : LogRead

    /** [status] says what the reader found, so an empty log explains itself. */
    data class Lines(
        val lines: List<String>,
        val status: List<String>,
    ) : LogRead
}

/** Reads this module's lines as root from every place they can end up. */
class ModuleLogReader(
    private val startProcess: (String) -> java.lang.Process = { script ->
        ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
    },
    private val timeoutSeconds: Long = TIMEOUT_SECONDS,
    private val store: File? = null,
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
                val output = process.inputStream.bufferedReader().useLines(::collect)
                if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                    Log.w(TAG, "module log read timed out")
                    return@runInterruptible LogRead.Denied
                }
                if (!output.started) return@runInterruptible LogRead.Denied
                val counts =
                    SOURCES.joinToString(", ") { "$it=${output.counts[it] ?: 0}" }
                LogRead.Lines(
                    mergeWithStore(output.lines),
                    output.status + "module lines per source: $counts",
                )
            } finally {
                process.destroyForcibly()
            }
        }

    private class Output(
        val started: Boolean,
        val lines: List<String>,
        val status: List<String>,
        val counts: Map<String, Int>,
    )

    private fun collect(raw: Sequence<String>): Output {
        var started = false
        var source = ""
        val lines = mutableListOf<String>()
        val status = mutableListOf<String>()
        val counts = mutableMapOf<String, Int>()
        for (padded in raw) {
            // A log truncated under its writer starts with NUL padding.
            val line = padded.trimStart('\u0000')
            when {
                line == SHELL_STARTED -> {
                    started = true
                }

                line.startsWith(SOURCE_PREFIX) -> {
                    source = line.removePrefix(SOURCE_PREFIX)
                }

                line.startsWith(STATUS_PREFIX) -> {
                    status += line.removePrefix(STATUS_PREFIX).trim()
                }

                isModuleLine(line) -> {
                    lines += line
                    counts[source] = (counts[source] ?: 0) + 1
                }
            }
        }
        return Output(started, lines, status, counts)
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
        private const val MAX_LINES = 40_000
        private const val TAG = "GPlayAdblock"
        private const val TIMEOUT_SECONDS = 20L
        internal const val SHELL_STARTED = "GPLAY_ADBLOCK_LOG_SHELL_STARTED"
        internal const val SOURCE_PREFIX = "GPLAY_ADBLOCK_LOG_SOURCE "
        internal const val STATUS_PREFIX = "GPLAY_ADBLOCK_LOG_STATUS "
        private val SOURCES = listOf("framework", "file", "logcat")
        private const val LOG_FILE = "gplayadblock-discovery.log"

        // An app's root shell can inherit a mount namespace in which other apps' data directories
        // are hidden, so /data/data alone looks empty. The mirror and init's root are not hidden.
        private const val FIND_FILES_DIR =
            "D=''; for b in /data_mirror/data_ce/null/0 /data_mirror/data_ce/0 " +
                "/proc/1/root/data/user/0 /data/user/0 /data/data; do " +
                "if [ -d \"\$b/com.android.vending/files\" ]; then " +
                "D=\"\$b/com.android.vending/files\"; break; fi; done; "

        // Truncate in place so the writers keep their file handles and permissions.
        private const val CLEAR_SCRIPT =
            FIND_FILES_DIR +
                "for f in /data/adb/*/log/modules_*.log \"\$D/$LOG_FILE\"; do " +
                "[ -f \"\$f\" ] && : > \"\$f\"; done 2>/dev/null; " +
                "[ -n \"\$D\" ] && rm -f \"\$D/$LOG_FILE.1\"; " +
                "logcat -c 2>/dev/null"

        // The framework's directory name differs between forks, hence the glob. Vector keeps only
        // its own tags in modules_*.log, so the module logs under the framework's default tag.
        private const val SCRIPT =
            "echo $SHELL_STARTED; " +
                FIND_FILES_DIR +
                "echo '${SOURCE_PREFIX}framework'; " +
                "cat /data/adb/*/log/modules_*.log 2>/dev/null; echo; " +
                "echo '${SOURCE_PREFIX}file'; " +
                "[ -n \"\$D\" ] && cat \"\$D/$LOG_FILE.1\" \"\$D/$LOG_FILE\" 2>/dev/null; echo; " +
                "echo '${SOURCE_PREFIX}logcat'; " +
                "logcat -d -v threadtime -s $MODULE_LOG_TAG:V VectorContext:V " +
                "VectorModuleManager:V VectorLegacyBridge:V LSPosed-Bridge:V " +
                "LSPosedFramework:V LSPosedContext:V 2>/dev/null; echo; " +
                "echo \"${STATUS_PREFIX}read at \$(date) as uid \$(id -u)\"; " +
                "echo \"${STATUS_PREFIX}framework logs: " +
                "\$(ls /data/adb/*/log/modules_*.log 2>/dev/null | tr '\\n' ' ')\"; " +
                "echo \"${STATUS_PREFIX}module log file: \${D:-Play Store data not visible} " +
                "\$(ls -l \"\$D/$LOG_FILE\" 2>&1)\"; " +
                "echo \"${STATUS_PREFIX}Play Store: " +
                "\$(dumpsys package com.android.vending 2>/dev/null | " +
                "grep -E 'versionName|versionCode' | head -n 2 | tr -s '\\n ' ' ') " +
                "running pid: \$(pidof com.android.vending)\""
    }
}
