package eu.hxreborn.gplayadblock.hook

import eu.hxreborn.gplayadblock.Logger
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.Collections
import java.util.WeakHashMap

/**
 * EXPERIMENT, Play Store 55.0.19 (85501940) only; names are hard-coded from that build.
 *
 * Play's stream screen builds its UI from a stream state (bgra) holding the loaded root children
 * (b) and whether more pages exist (c). When the list is empty it shows the empty-stream page and
 * never asks for more, because the next page is requested only when a child is shown. This hook
 * runs before both UI builders (agoe.e and ytb.d): if the list is empty but more pages exist, it
 * asks the stream for the next page, so no placeholder shelf has to be kept.
 */
internal object EmptyPageRescue {
    const val TARGET_VERSION_CODE = 85501940L

    @Volatile var disableFallback = true

    private val asked = Collections.synchronizedMap(WeakHashMap<Any, Boolean>())

    fun install(
        module: XposedModule,
        classLoader: ClassLoader,
    ) {
        val aaowB = field(classLoader, "aaow", "b")
        val stateClass = classLoader.loadClass("bgra")
        val items = field(classLoader, "bgra", "b")
        val hasMore = field(classLoader, "bgra", "c")
        val stream = field(classLoader, "bgrb", "h")
        val legacyStore = classLoader.loadClass("bgfm")
        val legacyNextPage = method(legacyStore, "r")
        val fetchMore = method(classLoader.loadClass("bgqv"), "g")
        val builders =
            listOf("agoe" to "e", "ytb" to "d").mapNotNull { (cls, name) ->
                runCatching {
                    classLoader.loadClass(cls).declaredMethods.single {
                        it.name == name && it.parameterTypes.size == 4
                    }
                }.onFailure { Logger.warn("DIAG rescue builder $cls.$name not found", it) }
                    .getOrNull()
            }
        for (builder in builders) {
            module
                .hook(builder)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    try {
                        val state = aaowB.get(chain.getArg(0))
                        if (state != null && stateClass.isInstance(state)) {
                            val list = items.get(state) as? List<*>
                            val more = hasMore.getBoolean(state)
                            if (list != null && list.isEmpty()) {
                                val target = stream.get(state)
                                val name = builder.declaringClass.name
                                Logger.info(
                                    "DIAG rescue empty page builder=$name more=$more " +
                                        "stream=${target?.javaClass?.name}",
                                )
                                val first = asked.put(state, true) == null
                                if (more && target != null && first) {
                                    if (legacyStore.isInstance(target)) {
                                        legacyNextPage.invoke(target)
                                    } else {
                                        fetchMore.invoke(target)
                                    }
                                    Logger.info("DIAG rescue asked for the next page")
                                }
                            }
                        }
                    } catch (exception: Exception) {
                        Logger.warn("DIAG rescue failed", exception)
                    }
                    chain.proceed()
                }
        }
        Logger.info("DIAG rescue installed builders=${builders.size}")
    }

    private fun field(
        classLoader: ClassLoader,
        cls: String,
        name: String,
    ): Field = classLoader.loadClass(cls).getDeclaredField(name).apply { isAccessible = true }

    private fun method(
        cls: Class<*>,
        name: String,
    ): Method =
        cls.declaredMethods
            .first { it.name == name && it.parameterTypes.isEmpty() }
            .apply { isAccessible = true }
}
