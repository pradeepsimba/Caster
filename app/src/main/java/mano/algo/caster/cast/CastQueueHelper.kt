package mano.algo.caster.cast

import kotlin.random.Random

/**
 * Pure queue-manipulation utilities for Cast / Watch Party playlists.
 */
object CastQueueHelper {
    /** Returns a new list with the element at [fromIndex] moved to [toIndex]. */
    fun <T> move(items: List<T>, fromIndex: Int, toIndex: Int): List<T> {
        if (items.isEmpty()) return items
        if (fromIndex !in items.indices || toIndex !in items.indices || fromIndex == toIndex) return items
        val mutable = items.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        return mutable
    }

    /** Shuffles [items] while keeping the item at [currentIndex] anchored at index 0. */
    fun <T> shuffleKeepingCurrent(
        items: List<T>,
        currentIndex: Int = 0,
        random: Random = Random.Default,
    ): List<T> {
        if (items.size <= 1) return items
        val idx = currentIndex.coerceIn(0, items.lastIndex)
        val current = items[idx]
        val rest = items.filterIndexed { i, _ -> i != idx }.shuffled(random)
        return listOf(current) + rest
    }
}
