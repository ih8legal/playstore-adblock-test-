package eu.hxreborn.gplayadblock.settings.log

data class LogEntry(
    val time: String,
    val pid: Int,
    val level: Char,
    val body: String,
    val raw: String,
)

data class ModuleLogState(
    val loading: Boolean = true,
    val denied: Boolean = false,
    val entries: List<LogEntry> = emptyList(),
)

const val MODULE_LOG_TAG = "PlayStoreAdblock"
const val MODULE_PACKAGE = "eu.hxreborn.gplayadblock"

// logcat: "11-20 12:00:00.000  1234  1234 I PlayStoreAdblock: message"
private val logcatHead =
    Regex("""^(?:\d\d-\d\d )?(\d\d:\d\d:\d\d)\.\d+\s+(\d+)\s+\d+\s+([VDIWEF])\s""")

// Framework module log: "[ 2026-11-20T11:00:01.000 1000: 123: 123 I/VectorContext ] ..."
private val fileHead =
    Regex("""(\d\d:\d\d:\d\d)\.\d+\s+\d+:\s*(\d+):\s*\d+\s+([VDIWEF])/""")
private val fileTag = Regex("""\b$MODULE_LOG_TAG,[^]]*]\s""")

// Month, day and time are the part both formats share, so lines from every source sort together.
private val timestamp = Regex("""(\d\d-\d\d)[T ](\d\d:\d\d:\d\d)\.(\d{3})""")

/** Parses every line, then merges the sources: sorted by time, without repeated messages. */
fun parseModuleLog(lines: List<String>): List<LogEntry> {
    var lastKey = ""
    return lines
        .mapNotNull { line ->
            parseModuleLogLine(line)?.let { entry ->
                timestamp.find(line)?.let { lastKey = it.value.replace('T', ' ') }
                lastKey to entry
            }
        }.distinctBy { (key, entry) -> Triple(key.substringBefore('.'), entry.pid, entry.body) }
        .sortedBy { (key, _) -> key }
        .map { (_, entry) -> entry }
}

/** What the reader found, shown after the newest line so it is copied along with the log. */
fun statusEntry(status: String): LogEntry =
    LogEntry(time = "", pid = 0, level = 'I', body = "[viewer] $status", raw = "[viewer] $status")

fun isModuleLine(line: String): Boolean = MODULE_LOG_TAG in line || MODULE_PACKAGE in line

fun parseModuleLogLine(line: String): LogEntry? {
    if (!isModuleLine(line)) return null
    val head = logcatHead.find(line) ?: fileHead.find(line)
    val tagEnd = fileTag.find(line)?.range?.last
    val body =
        when {
            tagEnd != null -> line.substring(tagEnd + 1)
            "$MODULE_LOG_TAG:" in line -> line.substringAfter("$MODULE_LOG_TAG:").trim()
            else -> line.substringAfter(" ] ").trim()
        }
    if (head == null) {
        // Keep lines whose header format is unknown instead of hiding them.
        return LogEntry(time = "", pid = 0, level = 'I', body = body.ifEmpty { line }, raw = line)
    }
    val (time, pid, level) = head.destructured
    return LogEntry(time, pid.toInt(), level[0], body, line)
}
