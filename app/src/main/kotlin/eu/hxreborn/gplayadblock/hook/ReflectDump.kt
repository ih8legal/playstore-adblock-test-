package eu.hxreborn.gplayadblock.hook

import java.lang.reflect.Modifier

/** Temporary: a readable dump of a message object so a header field can be located. */
internal object ReflectDump {
    fun dump(
        value: Any?,
        depth: Int = 0,
    ): String {
        if (value == null) return "null"
        if (value is String) return "\"${value.take(MAX_TEXT)}\""
        if (value is Number || value is Boolean) return value.toString()
        if (value is List<*>) {
            return "[${value.size}:${value.firstOrNull()?.let { dump(it, depth + 1) }}]"
        }
        val name = value.javaClass.simpleName
        if (value.javaClass.name.startsWith("java.")) return name
        if (name.contains("ByteString")) return "bytes"
        if (depth >= MAX_DEPTH) return name
        val fields =
            generateSequence<Class<*>>(value.javaClass) { it.superclass }
                .takeWhile { it != Any::class.java }
                .flatMap { it.declaredFields.asSequence() }
                .filter { !Modifier.isStatic(it.modifiers) }
                .mapNotNull { field ->
                    try {
                        field.isAccessible = true
                        val text = dump(field.get(value), depth + 1)
                        if (text in EMPTY) null else "${field.name}=$text"
                    } catch (_: Exception) {
                        null
                    }
                }.toList()
        return "$name{${fields.joinToString(", ")}}"
    }

    private val EMPTY = setOf("null", "0", "false")
    private const val MAX_DEPTH = 5
    private const val MAX_TEXT = 80
}
