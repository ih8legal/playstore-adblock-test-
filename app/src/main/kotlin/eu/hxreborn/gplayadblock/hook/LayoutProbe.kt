package eu.hxreborn.gplayadblock.hook

import eu.hxreborn.gplayadblock.Logger
import java.lang.reflect.Modifier

/** Temporary: logs the integer fields of each shelf's payload once, to find its layout field. */
internal object LayoutProbe {
    private val seen = HashSet<String>()

    fun log(presentation: Any) {
        val type = presentation.javaClass
        for (field in type.declaredFields) {
            if (Modifier.isStatic(field.modifiers)) continue
            field.isAccessible = true
            val payload = field.get(presentation) ?: continue
            if (payload is List<*> || payload.javaClass == type) continue
            if (payload.javaClass.superclass != type.superclass) continue
            val ints =
                payload.javaClass.declaredFields
                    .filter { !Modifier.isStatic(it.modifiers) && it.type == Int::class.java }
                    .mapNotNull {
                        it.isAccessible = true
                        val value = it.getInt(payload)
                        val skip = it.name == "bl" || it.name == "b" || value == 0
                        if (skip) null else "${it.name}=$value"
                    }.joinToString(" ")
            val line = "${payload.javaClass.simpleName} $ints"
            if (seen.add(line)) Logger.info("DIAG layout $line")
        }
    }
}
