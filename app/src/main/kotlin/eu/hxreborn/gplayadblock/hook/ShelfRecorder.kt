package eu.hxreborn.gplayadblock.hook

import eu.hxreborn.gplayadblock.Logger
import java.lang.reflect.Modifier

/**
 * Debug builds only: logs one line for every shelf Play Store loads, on every tab, with the page it
 * came from and the filter that hides it. Each different line is logged once per process.
 */
internal object ShelfRecorder {
    private val seen = HashSet<String>()

    /** [presentations] and [children] describe the page before any filter changed it. */
    fun <T : Any> record(
        page: String,
        policy: RemovalPolicy,
        presentations: Map<T, Any>,
        children: Map<T, RemovableNodes.Parent<T>>,
    ) {
        try {
            lines(policy, presentations, children).forEach { line -> logOnce("$line page=$page") }
        } catch (exception: Exception) {
            Logger.warn("SHELF recording failed", exception)
        }
    }

    internal fun <T : Any> lines(
        policy: RemovalPolicy,
        presentations: Map<T, Any>,
        children: Map<T, RemovableNodes.Parent<T>>,
    ): List<String> {
        val inShelf = HashSet<T>()
        for ((id, presentation) in presentations) {
            if (policy.isShelf(presentation)) children[id]?.childIds?.let(inShelf::addAll)
        }
        return presentations.filterKeys { it !in inShelf }.map { (id, presentation) ->
            val parent = children[id]
            val cards =
                parent
                    ?.childIds
                    .orEmpty()
                    .map { child -> presentations[child]?.let(policy::kindOf) ?: "later" }
                    .groupingBy { it }
                    .eachCount()
                    .entries
                    .joinToString(" ") { (kind, count) -> "${count}x$kind" }
            val case = policy.classify(presentation)
            val hiddenBy = if (policy.isRemovable(case)) policy.caseName(case) else "-"
            "SHELF ${policy.kindOf(presentation)} ${policy.describe(presentation)} " +
                "holds=[$cards] more=${parent?.paginated == true} hiddenBy=$hiddenBy"
        }
    }

    /** What the text fields of [callback] say about the page it loads. */
    fun pageOf(callback: Any?): String {
        if (callback == null) return "?"
        return try {
            page(
                callback.javaClass.declaredFields
                    .filter { it.type == String::class.java && !Modifier.isStatic(it.modifiers) }
                    .map { field ->
                        field.isAccessible = true
                        field.get(callback)
                    },
            )
        } catch (_: Exception) {
            "?"
        }
    }

    /** Account names and long tokens stay out of the log. */
    fun page(values: List<Any?>): String =
        values
            .filterIsInstance<String>()
            .filter { it.isNotBlank() && '@' !in it && ('?' in it || it.length <= MAX_NAME) }
            .distinct()
            .joinToString(" | ", "[", "]") { it.take(MAX_URL) }

    @Synchronized
    private fun logOnce(line: String) {
        if (seen.size < MAX_LINES && seen.add(line)) Logger.info(line)
    }

    private const val MAX_NAME = 60
    private const val MAX_URL = 160
    private const val MAX_LINES = 3_000
}
