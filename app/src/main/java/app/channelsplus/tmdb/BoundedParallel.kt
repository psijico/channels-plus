package app.channelsplus.tmdb

import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** Maps items concurrently with a fixed worker ceiling, preserving input order in the result. */
internal fun <T, R> mapBounded(items: List<T>, maxConcurrency: Int, transform: (T) -> R): List<R> {
    require(maxConcurrency > 0)
    if (items.isEmpty()) return emptyList()
    val executor = Executors.newFixedThreadPool(maxConcurrency)
    return try {
        items.map { item -> executor.submit(Callable { transform(item) }) }.map { it.get() }
    } finally {
        executor.shutdownNow()
    }
}
