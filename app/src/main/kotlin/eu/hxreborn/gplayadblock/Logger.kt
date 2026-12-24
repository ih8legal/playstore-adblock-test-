package eu.hxreborn.gplayadblock

import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Logger {
    const val TAG = "PlayStoreAdblock"

    fun log(
        level: Int,
        msg: String,
        t: Throwable? = null,
    ) {
        val text = if (t == null) msg else "$msg | ${flatten(t)}"
        // Vector writes only its own tags to its module log, and a null tag becomes one of them.
        module.log(level, null, "$TAG: $text")
        appendToFile(level, text)
    }

    fun info(msg: String) = log(Log.INFO, msg)

    fun warn(
        msg: String,
        t: Throwable? = null,
    ) = log(Log.WARN, msg, t)

    fun error(
        msg: String,
        t: Throwable? = null,
    ) = log(Log.ERROR, msg, t)

    inline fun debug(msg: () -> String) {
        if (BuildConfig.DEBUG) log(Log.DEBUG, msg())
    }

    // One line per message, because the log viewer reads line by line.
    private fun flatten(t: Throwable): String =
        generateSequence(t) { it.cause }
            .take(MAX_CAUSES)
            .joinToString(" <- ") { cause ->
                "$cause at ${cause.stackTrace.take(MAX_FRAMES).joinToString(" < ")}"
            }

    // Debug builds only: a second copy in Play Store's own data directory, in logcat's format, for
    // devices where the framework log and logcat are unavailable or already overwritten.
    @Synchronized
    private fun appendToFile(
        level: Int,
        text: String,
    ) {
        if (!BuildConfig.DEBUG) return
        try {
            val dir = File(LOG_DIR).apply { mkdirs() }
            val file = File(dir, LOG_FILE)
            if (file.length() > MAX_BYTES) {
                val old = File(dir, "$LOG_FILE.1")
                old.delete()
                file.renameTo(old)
            }
            val time = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
            val pid = android.os.Process.myPid()
            val name = LEVELS.getOrElse(level) { 'I' }
            file.appendText("$time $pid $pid $name $TAG: $text\n")
        } catch (_: Exception) {
            // Best effort only.
        }
    }

    private const val LOG_DIR = "/data/data/com.android.vending/files"
    private const val LOG_FILE = "gplayadblock-discovery.log"
    private const val MAX_BYTES = 8_000_000L
    private const val MAX_CAUSES = 4
    private const val MAX_FRAMES = 6
    private const val LEVELS = "??VDIWEF"
}
