package eu.hxreborn.gplayadblock.hook

import java.lang.reflect.Modifier

/**
 * A copy of a shelf presentation with the text fields of its header cleared, so a shelf kept only
 * to give the page a root child shows no title. The fields are obfuscated, so this walks the
 * message tree by type instead of by name.
 */
internal object HeaderBlanker {
    fun blank(
        message: Any,
        editor: ProtoEditor,
        depth: Int = 0,
    ): Any? {
        if (depth > MAX_DEPTH) return null
        val type = message.javaClass
        val edits = mutableListOf<Pair<java.lang.reflect.Field, Any>>()
        for (field in type.declaredFields) {
            if (Modifier.isStatic(field.modifiers)) continue
            field.isAccessible = true
            val value = field.get(message) ?: continue
            if (value is String) {
                if (value.isNotEmpty()) edits += field to ""
            } else if (value !is List<*> && isMessage(value, type)) {
                blank(value, editor, depth + 1)?.let { edits += field to it }
            }
        }
        if (edits.isEmpty()) return null
        return editor.copy(message) { mutable ->
            for ((field, value) in edits) field.set(mutable, value)
        }
    }

    private fun isMessage(
        value: Any,
        sibling: Class<*>,
    ): Boolean = value.javaClass != sibling && value.javaClass.superclass == sibling.superclass

    private const val MAX_DEPTH = 5
}
