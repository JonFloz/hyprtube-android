package dev.jon.hyprtube.player

import dev.jon.hyprtube.model.VideoItem
import kotlin.random.Random

enum class ShuffleActionResult {
    PLAYLIST_SHUFFLED,
    PLAYLIST_RESTORED_ORIGINAL,
    QUEUE_SHUFFLED,
    NOT_ENOUGH_ITEMS,
}

data class PlaylistShuffleMeta(
    val isPlaylist: Boolean = false,
    val isShuffled: Boolean = false,
    val originalOrder: List<VideoItem> = emptyList(),
    val lastShuffledOrder: List<VideoItem> = emptyList(),
)

data class ShuffleOperationOutput(
    val queue: List<VideoItem>,
    val currentIndex: Int,
    val meta: PlaylistShuffleMeta,
    val result: ShuffleActionResult,
)

/**
 * Pure, deterministic-testable queue shuffle engine implementing:
 * - Guaranteed visibly different shuffle permutations (never silently returning the same order).
 * - Toggleable Playlist Shuffle rule (offline & online playlists):
 *   * Turning Shuffle OFF restores the exact original playlist order without interrupting playback.
 *   * Turning Shuffle ON again generates a fresh random order different from the previous shuffle.
 * - Normal ad-hoc queues shuffle all remaining items around the currently playing track cleanly.
 */
object QueueShuffleEngine {

    fun trackKey(item: VideoItem): String =
        item.onlineTrackId.ifBlank { item.videoId }

    fun hasSameOrder(a: List<VideoItem>, b: List<VideoItem>): Boolean {
        if (a.size != b.size) return false
        for (i in a.indices) {
            if (trackKey(a[i]) != trackKey(b[i])) return false
        }
        return true
    }

    /**
     * Shuffles [items] ensuring the returned permutation differs from [forbiddenOrders]
     * whenever mathematically possible (at least 2 distinct tracks).
     * Priority is given to differing from `forbiddenOrders.first()` (the immediately previous order).
     */
    fun shuffleDifferentFrom(
        items: List<VideoItem>,
        forbiddenOrders: List<List<VideoItem>> = emptyList(),
        random: Random = Random.Default,
    ): List<VideoItem> {
        if (items.size <= 1) return items
        val firstKey = trackKey(items[0])
        val hasDistinctTracks = items.any { trackKey(it) != firstKey }
        if (!hasDistinctTracks) return items

        val activeForbidden = forbiddenOrders.filter { it.size == items.size }
        if (activeForbidden.isEmpty()) return items.shuffled(random)

        // Try up to 24 independent Fisher-Yates shuffles to avoid ALL forbidden orders
        var fallbackCandidate: List<VideoItem>? = null
        val primaryForbidden = activeForbidden.first()

        repeat(24) {
            val candidate = items.shuffled(random)
            if (activeForbidden.none { hasSameOrder(candidate, it) }) {
                return candidate
            }
            if (fallbackCandidate == null && !hasSameOrder(candidate, primaryForbidden)) {
                fallbackCandidate = candidate
            }
        }

        // If e.g. only 2 distinct items exist and both permutations were listed, prefer differing from primaryForbidden
        if (fallbackCandidate != null) return fallbackCandidate

        // Deterministic guaranteed swap so result ALWAYS differs from primaryForbidden
        val forced = items.toMutableList()
        val swapIdx = (1 until forced.size).firstOrNull { trackKey(forced[it]) != trackKey(forced[0]) } ?: return forced
        val tmp = forced[0]
        forced[0] = forced[swapIdx]
        forced[swapIdx] = tmp
        return if (!hasSameOrder(forced, primaryForbidden)) {
            forced
        } else {
            forced.reversed()
        }
    }

    fun startPlaylist(
        items: List<VideoItem>,
        startIndex: Int,
        shuffle: Boolean,
        random: Random = Random.Default,
    ): ShuffleOperationOutput {
        if (items.isEmpty()) {
            return ShuffleOperationOutput(
                queue = emptyList(),
                currentIndex = -1,
                meta = PlaylistShuffleMeta(),
                result = ShuffleActionResult.NOT_ENOUGH_ITEMS,
            )
        }
        val safeStart = startIndex.coerceIn(0, items.lastIndex)
        if (!shuffle) {
            return ShuffleOperationOutput(
                queue = items,
                currentIndex = safeStart,
                meta = PlaylistShuffleMeta(
                    isPlaylist = true,
                    isShuffled = false,
                    originalOrder = items,
                    lastShuffledOrder = emptyList(),
                ),
                result = ShuffleActionResult.PLAYLIST_RESTORED_ORIGINAL,
            )
        }
        val shuffled = shuffleDifferentFrom(items, forbiddenOrders = listOf(items), random = random)
        return ShuffleOperationOutput(
            queue = shuffled,
            currentIndex = 0,
            meta = PlaylistShuffleMeta(
                isPlaylist = true,
                isShuffled = true,
                originalOrder = items,
                lastShuffledOrder = shuffled,
            ),
            result = ShuffleActionResult.PLAYLIST_SHUFFLED,
        )
    }

    fun toggleOrShuffle(
        currentQueue: List<VideoItem>,
        currentIndex: Int,
        meta: PlaylistShuffleMeta,
        random: Random = Random.Default,
    ): ShuffleOperationOutput {
        if (currentQueue.size <= 1 || currentIndex !in currentQueue.indices) {
            return ShuffleOperationOutput(
                queue = currentQueue,
                currentIndex = currentIndex,
                meta = meta,
                result = ShuffleActionResult.NOT_ENOUGH_ITEMS,
            )
        }

        val currentItem = currentQueue[currentIndex]
        val curKey = trackKey(currentItem)

        if (meta.isPlaylist) {
            if (meta.isShuffled) {
                // Turning Shuffle OFF -> restore exact original playlist order keeping current track playing
                val restored = meta.originalOrder.ifEmpty { currentQueue }
                val restoredIdx = restored.indexOfFirst { trackKey(it) == curKey }
                    .takeIf { it >= 0 }
                    ?: 0
                return ShuffleOperationOutput(
                    queue = restored,
                    currentIndex = restoredIdx,
                    meta = meta.copy(
                        isPlaylist = true,
                        isShuffled = false,
                        originalOrder = restored,
                        lastShuffledOrder = currentQueue,
                    ),
                    result = ShuffleActionResult.PLAYLIST_RESTORED_ORIGINAL,
                )
            } else {
                // Turning Shuffle ON -> keep current track at index 0 & shuffle all other tracks differently
                val original = meta.originalOrder.ifEmpty { currentQueue }
                val others = currentQueue.filterIndexed { i, _ -> i != currentIndex }
                val prevShuffledOthers = removeFirstMatching(meta.lastShuffledOrder, curKey)
                val origOthers = removeFirstMatching(original, curKey)
                val forbidden = buildList {
                    if (prevShuffledOthers.size == others.size) add(prevShuffledOthers)
                    if (origOthers.size == others.size) add(origOthers)
                    add(others)
                }
                val shuffledOthers = shuffleDifferentFrom(others, forbiddenOrders = forbidden, random = random)
                val newQueue = listOf(currentItem) + shuffledOthers
                return ShuffleOperationOutput(
                    queue = newQueue,
                    currentIndex = 0,
                    meta = meta.copy(
                        isPlaylist = true,
                        isShuffled = true,
                        originalOrder = original,
                        lastShuffledOrder = newQueue,
                    ),
                    result = ShuffleActionResult.PLAYLIST_SHUFFLED,
                )
            }
        }

        // Ad-hoc queue (non-playlist): keep current track at index 0 and shuffle all other tracks cleanly
        val others = currentQueue.filterIndexed { i, _ -> i != currentIndex }
        val shuffledOthers = shuffleDifferentFrom(others, forbiddenOrders = listOf(others), random = random)
        val newQueue = listOf(currentItem) + shuffledOthers
        return ShuffleOperationOutput(
            queue = newQueue,
            currentIndex = 0,
            meta = meta,
            result = ShuffleActionResult.QUEUE_SHUFFLED,
        )
    }

    fun removeTrackFromOriginal(meta: PlaylistShuffleMeta, removedItem: VideoItem): PlaylistShuffleMeta {
        if (!meta.isPlaylist || meta.originalOrder.isEmpty()) return meta
        val key = trackKey(removedItem)
        val nextOrig = removeFirstMatching(meta.originalOrder, key)
        return meta.copy(
            isPlaylist = nextOrig.isNotEmpty(),
            isShuffled = if (nextOrig.isEmpty()) false else meta.isShuffled,
            originalOrder = nextOrig,
        )
    }

    fun appendTrackToOriginal(meta: PlaylistShuffleMeta, item: VideoItem): PlaylistShuffleMeta {
        if (!meta.isPlaylist) return meta
        return meta.copy(originalOrder = meta.originalOrder + item)
    }

    fun patchTrackInMeta(
        meta: PlaylistShuffleMeta,
        oldVideoId: String,
        onlineTrackId: String,
        updated: VideoItem,
    ): PlaylistShuffleMeta {
        if (!meta.isPlaylist) return meta
        fun patchList(list: List<VideoItem>): List<VideoItem> = list.map { entry ->
            val matches = (onlineTrackId.isNotBlank() && entry.onlineTrackId == onlineTrackId) ||
                entry.videoId == oldVideoId
            if (matches) updated else entry
        }
        return meta.copy(
            originalOrder = patchList(meta.originalOrder),
            lastShuffledOrder = patchList(meta.lastShuffledOrder),
        )
    }

    private fun removeFirstMatching(list: List<VideoItem>, key: String): List<VideoItem> {
        if (list.isEmpty()) return emptyList()
        val idx = list.indexOfFirst { trackKey(it) == key }
        if (idx < 0) return list
        return list.filterIndexed { i, _ -> i != idx }
    }
}
