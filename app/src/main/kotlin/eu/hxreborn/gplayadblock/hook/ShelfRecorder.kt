package eu.hxreborn.gplayadblock.hook

import eu.hxreborn.gplayadblock.Logger

/**
 * Debug builds only: logs one line for every shelf Play Store loads, on every tab, with the filter
 * that hides it. Each different line is logged once per process.
 */
internal object ShelfRecorder {
    private val seen = HashSet<String>()

    /** [presentations] and [children] describe the page before any filter changed it. */
    fun <T : Any> record(
        policy: RemovalPolicy,
        presentations: Map<T, Any>,
        children: Map<T, RemovableNodes.Parent<T>>,
    ) {
        try {
            lines(policy, presentations, children).forEach(::logOnce)
        } catch (exception: Exception) {
            Logger.warn("SHELF recording failed", exception)
        }
    }

    internal fun <T : Any> lines(
        policy: RemovalPolicy,
        presentations: Map<T, Any>,
        children: Map<T, RemovableNodes.Parent<T>>,
    ): List<String> =
        presentations.filterValues(policy::isShelf).map { (id, shelf) ->
            val parent = children[id]
            val cards = parent?.childIds.orEmpty().map(presentations::get)
            val kinds =
                cards
                    .groupingBy { card -> card?.let(policy::kindOf) ?: "later" }
                    .eachCount()
                    .entries
                    .joinToString(" ") { (kind, count) -> "${count}x$kind" }
            val case = policy.classify(shelf)
            val hiddenBy =
                when {
                    policy.isRemovable(case) -> policy.caseName(case)
                    cards.isNotEmpty() && cards.all { isHidden(policy, it) } -> "cards"
                    else -> "-"
                }
            "SHELF ${policy.kindOf(shelf)} ${policy.describe(shelf)} holds=[$kinds] " +
                "more=${parent?.paginated == true} hiddenBy=$hiddenBy"
        }

    private fun isHidden(
        policy: RemovalPolicy,
        card: Any?,
    ): Boolean = card != null && policy.isRemovable(policy.classify(card))

    @Synchronized
    private fun logOnce(line: String) {
        if (seen.size < MAX_LINES && seen.add(line)) Logger.info(line)
    }

    private const val MAX_LINES = 3_000
}
