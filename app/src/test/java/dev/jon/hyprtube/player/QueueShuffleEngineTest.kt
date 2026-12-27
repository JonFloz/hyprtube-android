package dev.jon.hyprtube.player

import dev.jon.hyprtube.model.VideoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class QueueShuffleEngineTest {

    private fun track(id: String, onlineTrackId: String = "", local: Boolean = true): VideoItem = VideoItem(
        videoId = id,
        title = "Song $id",
        channel = "Artist",
        isMusic = true,
        isLocal = local,
        isLocalVideo = false,
        localUri = if (local) "content://media/external/audio/media/$id" else "",
        onlineTrackId = onlineTrackId,
    )

    @Test
    fun `playlist shuffle OFF restores exact original order and re-enabling shuffles differently`() {
        val original = (1..8).map { track("trk_$it") }
        val rng = Random(42)

        // 1. Start playlist in normal order at track 3 (index 2)
        val started = QueueShuffleEngine.startPlaylist(original, startIndex = 2, shuffle = false, random = rng)
        assertTrue(started.meta.isPlaylist)
        assertFalse(started.meta.isShuffled)
        assertEquals(2, started.currentIndex)
        assertEquals(original, started.queue)

        // 2. Toggle Shuffle ON -> keeps current track (trk_3) at index 0 and shuffles all other 7 tracks
        val shuffle1 = QueueShuffleEngine.toggleOrShuffle(started.queue, started.currentIndex, started.meta, random = rng)
        assertEquals(ShuffleActionResult.PLAYLIST_SHUFFLED, shuffle1.result)
        assertTrue(shuffle1.meta.isShuffled)
        assertEquals(0, shuffle1.currentIndex)
        assertEquals("trk_3", shuffle1.queue[0].videoId)
        assertEquals(original.size, shuffle1.queue.size)
        assertEquals(original.map { it.videoId }.toSet(), shuffle1.queue.map { it.videoId }.toSet())
        assertFalse("Shuffled order must differ from original", QueueShuffleEngine.hasSameOrder(shuffle1.queue, original))

        // Simulate advancing to index 4 in shuffled playlist (some track X)
        val playingTrackId = shuffle1.queue[4].videoId

        // 3. Toggle Shuffle OFF -> restores EXACT original playlist order keeping playingTrackId active!
        val restored = QueueShuffleEngine.toggleOrShuffle(shuffle1.queue, currentIndex = 4, shuffle1.meta, random = rng)
        assertEquals(ShuffleActionResult.PLAYLIST_RESTORED_ORIGINAL, restored.result)
        assertFalse(restored.meta.isShuffled)
        assertTrue(QueueShuffleEngine.hasSameOrder(restored.queue, original))
        assertEquals(playingTrackId, restored.queue[restored.currentIndex].videoId)

        // 4. Toggle Shuffle ON again -> MUST produce a DIFFERENT shuffled order from shuffle1!
        val shuffle2 = QueueShuffleEngine.toggleOrShuffle(restored.queue, restored.currentIndex, restored.meta, random = rng)
        assertEquals(ShuffleActionResult.PLAYLIST_SHUFFLED, shuffle2.result)
        assertTrue(shuffle2.meta.isShuffled)
        assertEquals(0, shuffle2.currentIndex)
        assertEquals(playingTrackId, shuffle2.queue[0].videoId)
        assertFalse(
            "Re-enabling shuffle must generate a different order from the previous shuffle",
            QueueShuffleEngine.hasSameOrder(shuffle2.queue, shuffle1.queue),
        )
        assertFalse(
            "Re-enabling shuffle must differ from original order",
            QueueShuffleEngine.hasSameOrder(shuffle2.queue, original),
        )
    }

    @Test
    fun `starting playlist with shuffle=true still preserves original order for turning shuffle OFF`() {
        val original = (1..6).map { track("sp_$it", onlineTrackId = "ot_$it", local = false) }
        val rng = Random(7)

        val started = QueueShuffleEngine.startPlaylist(original, startIndex = 0, shuffle = true, random = rng)
        assertTrue(started.meta.isPlaylist)
        assertTrue(started.meta.isShuffled)
        assertEquals(0, started.currentIndex)
        assertFalse(QueueShuffleEngine.hasSameOrder(started.queue, original))

        val activeOnlineId = started.queue[0].onlineTrackId

        // Turning shuffle OFF restores exact original order and locates active track
        val restored = QueueShuffleEngine.toggleOrShuffle(started.queue, 0, started.meta, random = rng)
        assertEquals(ShuffleActionResult.PLAYLIST_RESTORED_ORIGINAL, restored.result)
        assertFalse(restored.meta.isShuffled)
        assertTrue(QueueShuffleEngine.hasSameOrder(restored.queue, original))
        assertEquals(activeOnlineId, restored.queue[restored.currentIndex].onlineTrackId)
    }

    @Test
    fun `lazy resolved online playlist track keeps identity across shuffle OFF restore`() {
        val original = listOf(
            track("sp_1", onlineTrackId = "ot_1", local = false),
            track("sp_2", onlineTrackId = "ot_2", local = false),
            track("sp_3", onlineTrackId = "ot_3", local = false),
            track("sp_4", onlineTrackId = "ot_4", local = false),
        )
        val started = QueueShuffleEngine.startPlaylist(original, startIndex = 0, shuffle = true, random = Random(99))
        val cur = started.queue[0]
        val resolvedCur = cur.copy(videoId = "dQw4w9WgXcQ", url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ")

        val patchedQueue = started.queue.toMutableList().apply { this[0] = resolvedCur }
        val patchedMeta = QueueShuffleEngine.patchTrackInMeta(
            meta = started.meta,
            oldVideoId = cur.videoId,
            onlineTrackId = cur.onlineTrackId,
            updated = resolvedCur,
        )

        val restored = QueueShuffleEngine.toggleOrShuffle(patchedQueue, 0, patchedMeta, random = Random(99))
        assertEquals(ShuffleActionResult.PLAYLIST_RESTORED_ORIGINAL, restored.result)
        assertEquals("dQw4w9WgXcQ", restored.queue[restored.currentIndex].videoId)
        assertEquals(cur.onlineTrackId, restored.queue[restored.currentIndex].onlineTrackId)
    }

    @Test
    fun `small 3-track queue always shuffles visibly differently on repeated taps`() {
        val q = listOf(track("a"), track("b"), track("c"))
        val meta = PlaylistShuffleMeta(isPlaylist = false)

        val s1 = QueueShuffleEngine.toggleOrShuffle(q, currentIndex = 0, meta = meta, random = Random(1))
        assertEquals(ShuffleActionResult.QUEUE_SHUFFLED, s1.result)
        assertEquals("a", s1.queue[0].videoId)
        assertEquals(listOf("a", "c", "b"), s1.queue.map { it.videoId })

        val s2 = QueueShuffleEngine.toggleOrShuffle(s1.queue, currentIndex = 0, meta = meta, random = Random(1))
        assertEquals(ShuffleActionResult.QUEUE_SHUFFLED, s2.result)
        assertEquals(listOf("a", "b", "c"), s2.queue.map { it.videoId })
        assertNotEquals(s1.queue.map { it.videoId }, s2.queue.map { it.videoId })
    }

    @Test
    fun `removing and appending tracks syncs playlist originalOrder cleanly`() {
        val original = (1..5).map { track("t$it") }
        val started = QueueShuffleEngine.startPlaylist(original, 0, shuffle = true, random = Random(5))

        val removedItem = started.queue.last()
        var meta = QueueShuffleEngine.removeTrackFromOriginal(started.meta, removedItem)
        val appendedItem = track("t99")
        meta = QueueShuffleEngine.appendTrackToOriginal(meta, appendedItem)

        val currentQueue = started.queue.dropLast(1) + appendedItem
        val restored = QueueShuffleEngine.toggleOrShuffle(currentQueue, 0, meta, random = Random(5))

        assertEquals(5, restored.queue.size)
        assertFalse(restored.queue.any { it.videoId == removedItem.videoId })
        assertEquals("t99", restored.queue.last().videoId)
    }

    @Test
    fun `single item queue returns NOT_ENOUGH_ITEMS without crashing`() {
        val q = listOf(track("only_one"))
        val out = QueueShuffleEngine.toggleOrShuffle(q, 0, PlaylistShuffleMeta())
        assertEquals(ShuffleActionResult.NOT_ENOUGH_ITEMS, out.result)
        assertEquals(q, out.queue)
        assertEquals(0, out.currentIndex)
    }
}
