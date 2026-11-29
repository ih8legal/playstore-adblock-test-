package eu.hxreborn.gplayadblock.hook

interface RemovalPolicy {
    fun classify(presentation: Any): Int

    fun isRemovable(case: Int): Boolean

    fun caseName(case: Int): String

    fun orderingContext(parent: Any): Any? = null

    // Shelves keep a continuation token, so they never collapse once emptied unless this is on.
    val collapsesPaginatedParents: Boolean get() = false

    // Temporary discovery hooks.
    fun label(presentation: Any): String = ""

    fun dumpNode(
        index: Int,
        node: Any,
        hasPresentation: Boolean,
    ) = Unit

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
