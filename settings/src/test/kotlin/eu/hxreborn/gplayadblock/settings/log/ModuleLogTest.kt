package eu.hxreborn.gplayadblock.settings.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ModuleLogTest {
    @Test
    fun `parses an LSPosed module log line`() {
        val line =
            "[ 2026-11-20T11:00:01.000 1000: 4321: 4321 E/LSPosedFramework ] " +
                "(system)[eu.hxreborn.gplayadblock,PlayStoreAdblock,0,1] hook failed"
        val entry = requireNotNull(parseModuleLogLine(line))
        assertEquals("11:00:01", entry.time)
        assertEquals(4321, entry.pid)
        assertEquals('E', entry.level)
        assertEquals("hook failed", entry.body)
        assertEquals(line, entry.raw)
    }

    @Test
    fun `parses a logcat line`() {
        val line = "11-20 12:00:00.000  1234  1234 W PlayStoreAdblock: DISCOVERY cluster case=2"
        val entry = requireNotNull(parseModuleLogLine(line))
        assertEquals("12:00:00", entry.time)
        assertEquals(1234, entry.pid)
        assertEquals('W', entry.level)
        assertEquals("DISCOVERY cluster case=2", entry.body)
    }

    @Test
    fun `ignores lines from other tags`() {
        assertNull(parseModuleLogLine("11-20 12:00:00.000 1 1 I SomethingElse: hello"))
    }

    @Test
    fun `keeps tagged lines with an unknown header instead of dropping them`() {
        val entry = parseModuleLogLine("odd format PlayStoreAdblock: still useful")
        assertNotNull(entry)
        assertEquals("still useful", entry?.body)
        assertEquals("", entry?.time)
    }

    @Test
    fun `parseModuleLog skips unrelated lines`() {
        val lines =
            listOf(
                "11-20 12:00:00.000 1 1 I PlayStoreAdblock: one",
                "11-20 12:00:01.000 1 1 I Other: two",
            )
        assertEquals(listOf("one"), parseModuleLog(lines).map { it.body })
    }

    @Test
    fun `parses a line written under Vector's default tag`() {
        val line =
            "[ 2026-12-23T21:30:01.500 10234: 4321: 4400 I/VectorContext   ] " +
                "eu.hxreborn.gplayadblock: PlayStoreAdblock: empty page loader installed"
        val entry = requireNotNull(parseModuleLogLine(line))
        assertEquals("21:30:01", entry.time)
        assertEquals(4321, entry.pid)
        assertEquals("empty page loader installed", entry.body)
    }

    @Test
    fun `keeps the framework's own lines about the module`() {
        val line =
            "[ 2026-12-23T21:30:00.000 10234: 4321: 4321 E/VectorModuleManager ] " +
                "Failed to load eu.hxreborn.gplayadblock"
        assertEquals("Failed to load eu.hxreborn.gplayadblock", parseModuleLogLine(line)?.body)
    }

    @Test
    fun `merges the sources by time and drops the copies`() {
        val lines =
            listOf(
                "[ 2026-12-23T21:30:02.000 10234: 7: 7 I/VectorContext ] " +
                    "eu.hxreborn.gplayadblock: PlayStoreAdblock: second",
                "12-23 21:30:01.000 7 7 I PlayStoreAdblock: first",
                "12-23 21:30:02.001 7 7 I PlayStoreAdblock: second",
            )
        assertEquals(listOf("first", "second"), parseModuleLog(lines).map { it.body })
    }
}
