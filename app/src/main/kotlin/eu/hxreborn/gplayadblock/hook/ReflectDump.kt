package eu.hxreborn.gplayadblock.hook

import java.lang.reflect.Modifier

/** Temporary: a readable dump of a message object so a header field can be located. */
internal object ReflectDump {
    fun dump(
        value: Any?,
        depth: Int = 0,
    ): String =
        when {
            value == null -> "null"
            value is String -> "\"${value.take(MAX_TEXT)}\""
            value is Number || value is Boolean -> value.toString()
            value is List<*> -> {
                "[${value.size}:${value.firstOrNull()?.let { dump(it, depth + 1) }}]"
            }
            value.javaClass.name.startsWith("java.") -> value.javaClass.simpleName
            value.javaClass.simpleName.contains("ByteString") -> "bytes"
            depth >= MAX_DEPTH -> value.javaClass.simpleName
            else -> {
                val fields =
                    generateSequence<Class<*>>(value.javaClass) { it.superclass }
                        .takeWhile { it != Any::class.java }
                        .flatMap { it.declaredFields.asSequence() }
                        .filter { !Modifier.isStatic(it.modifiers) }
                        .mapNotNull { field ->
                            try {
                                field.isAccessible = true
                                val text = dump(field.get(value), depth + 1)
                                if (text == "null" || text == "0" || text == "false") {
                                    null
                                } else {
                                    "${field.name}=$text"
                                }
                            } catch (_: Exception) {
                                null
                            }
                        }.toList()
                "${value.javaClass.simpleName}{${fields.joinToString(", ")}}"
            }
        }

    private const val MAX_DEPTH = 5
    private const val MAX_TEXT = 80
}
