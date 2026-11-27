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

// logcat: "11-20 12:00:00.000  1234  1234 I PlayStoreAdblock: message"
private val logcatHead =
    Regex("""^(?:\d\d-\d\d )?(\d\d:\d\d:\d\d)\.\d+\s+(\d+)\s+\d+\s+([VDIWEF])\s""")

// LSPosed module log: "[ 2026-11-20T11:00:01.000 1000: 123: 123 I/LSPosed-Bridge ] ..."
private val fileHead =
    Regex("""(\d\d:\d\d:\d\d)\.\d+\s+\d+:\s*(\d+):\s*\d+\s+([VDIWEF])/""")
private val fileTag = Regex("""\b$MODULE_LOG_TAG,[^]]*]\s""")

fun parseModuleLog(lines: List<String>): List<LogEntry> = lines.mapNotNull(::parseModuleLogLine)

fun parseModuleLogLine(line: String): LogEntry? {
    if (MODULE_LOG_TAG !in line) return null
    val head = logcatHead.find(line) ?: fileHead.find(line)
    val body =
        fileTag.find(line)?.let { line.substring(it.range.last + 1) }
            ?: line.substringAfter(MODULE_LOG_TAG).removePrefix(":").trim()
    if (head == null) {
        // Keep lines whose header format is unknown instead of hiding them.
        return LogEntry(time = "", pid = 0, level = 'I', body = body.ifEmpty { line }, raw = line)
    }
    val (time, pid, level) = head.destructured
    return LogEntry(time, pid.toInt(), level[0], body, line)
}
