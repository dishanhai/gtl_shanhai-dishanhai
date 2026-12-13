package com.dishanhai.uge

/** Stable destinations shared by archive entry points and their navigation history. */
internal sealed interface NexusRoute {
    data object Home : NexusRoute
    data class Archive(val destination: GuideDestination, val projection: Boolean = false) : NexusRoute
    data class Organization(val id: String) : NexusRoute
    data class Product(val item: GuideId?) : NexusRoute
    data class Records(val sequence: Long?) : NexusRoute
    data class Civilization(val document: GuideId?, val entry: String?) : NexusRoute
    data object Personal : NexusRoute
}

internal class NexusRouter<State> {
    data class Visit<State>(val route: NexusRoute, val state: State)

    private val previous = ArrayDeque<Visit<State>>()
    private val following = ArrayDeque<Visit<State>>()
    val canGoBack get() = previous.isNotEmpty()
    val canGoForward get() = following.isNotEmpty()

    fun opened(origin: Visit<State>, destination: NexusRoute) {
        if (origin.route == destination) return
        previous.addLast(origin)
        if (previous.size > 128) previous.removeFirst()
        following.clear()
    }

    fun traverse(
        back: Boolean,
        current: Visit<State>,
        canRestore: (NexusRoute) -> Boolean,
    ): Visit<State>? {
        val source = if (back) previous else following
        val target = if (back) following else previous
        while (source.isNotEmpty()) {
            val destination = source.removeLast()
            if (destination.route == current.route || !canRestore(destination.route)) continue
            target.addLast(current)
            return destination
        }
        return null
    }

    fun explored(current: NexusRoute): List<NexusRoute> = previous.map { it.route } + current
}
