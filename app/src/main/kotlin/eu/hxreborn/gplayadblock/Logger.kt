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
        if (t != null) module.log(level, TAG, msg, t) else module.log(level, TAG, msg)
        appendDiscovery("${t?.let { "$msg: $it" } ?: msg}")
    }

    fun info(msg: String) {
        module.log(Log.INFO, TAG, msg)
        appendDiscovery(msg)
    }

    // Temporary: LSPosed's log buffer rotates and drops lines, so discovery lines also go to a file
    // in the Play Store's own data directory, which the settings app reads as root.
    @Synchronized
    private fun appendDiscovery(msg: String) {
        try {
            val dir = File(DISCOVERY_DIR).apply { mkdirs() }
            val file = File(dir, DISCOVERY_FILE)
            if (file.length() > DISCOVERY_MAX_BYTES) {
                // Rotate instead of deleting so history survives; the viewer reads both files.
                val old = File(dir, "$DISCOVERY_FILE.1")
                old.delete()
                file.renameTo(old)
            }
            val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
            val pid = android.os.Process.myPid()
            file.appendText("$time $pid $pid I $TAG: $msg\n")
        } catch (_: Exception) {
            // Best effort only.
        }
    }

    private const val DISCOVERY_DIR = "/data/data/com.android.vending/files"
    private const val DISCOVERY_FILE = "gplayadblock-discovery.log"
    private const val DISCOVERY_MAX_BYTES = 8_000_000L

    fun warn(
        msg: String,
        t: Throwable? = null,
    ) = log(Log.WARN, msg, t)

    fun error(
        msg: String,
        t: Throwable? = null,
    ) = log(Log.ERROR, msg, t)

    inline fun debug(msg: () -> String) {
        if (BuildConfig.DEBUG) module.log(Log.DEBUG, TAG, msg())
    }
}
