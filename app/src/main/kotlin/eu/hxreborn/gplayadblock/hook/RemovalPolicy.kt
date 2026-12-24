package eu.hxreborn.gplayadblock.hook

interface RemovalPolicy {
    fun classify(presentation: Any): Int

    fun isRemovable(case: Int): Boolean

    fun caseName(case: Int): String

    // Cases that come from the person's own filter switches, as opposed to ads.
    fun isUserFilter(case: Int): Boolean = false

    // Cases that match a card whose whole shelf the person wants gone.
    fun isShelfCard(case: Int): Boolean = false

    // Whether the presentation is a shelf, the only node a matched card takes with it.
    fun isShelf(presentation: Any): Boolean = false

    // Debug builds only: the node type and its readable strings, for ShelfRecorder.
    fun kindOf(presentation: Any): String = "?"

    fun describe(presentation: Any): String = ""

    fun orderingContext(parent: Any): Any? = null

    fun strippedPresentation(
        presentation: Any,
        editor: ProtoEditor,
    ): Any? = null

    fun orderedChildren(
        context: Any,
        nodeId: Any,
        presentation: Any?,
        childIds: List<Any>,
        nodeFor: (Any) -> Any?,
        childNodesFor: (Any) -> List<Any?> = { emptyList() },
    ): List<Any>? = null
}
