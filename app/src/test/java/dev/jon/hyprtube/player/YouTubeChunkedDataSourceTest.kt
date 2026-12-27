package dev.jon.hyprtube.player

import androidx.media3.common.C
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException

class YouTubeChunkedDataSourceTest {

    private fun makePayload(size: Int): ByteArray = ByteArray(size) { i -> ((i * 31 + 17) and 0xFF).toByte() }

    private fun readAll(reader: ChunkedRangeReader, readBufSize: Int = 32 * 1024): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(readBufSize)
        while (true) {
            val n = reader.read(buf, 0, buf.size)
            if (n == C.RESULT_END_OF_INPUT) break
            assertTrue("read() returned non-positive non-EOF value: $n", n > 0)
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    @Test
    fun streamsMultiChunkPayloadWithExactIntegrityAndAudioChunkCap() {
        // 3 MB audio-sized stream (<= 12 MB threshold) should cap sustained chunk requests to 512 KB
        val payload = makePayload(3 * 1024 * 1024)
        val requestedLengths = mutableListOf<Long>()
        var cursor = 0
        var chunkEnd = 0

        val reader = ChunkedRangeReader(
            chunkSizeBytes = 1024L * 1024L,
            sleeper = {},
            openRange = { pos, len ->
                requestedLengths.add(len)
                if (pos >= payload.size) {
                    ChunkedRangeReader.RangeOpenResult.EndOfInput416
                } else {
                    cursor = pos.toInt()
                    chunkEnd = minOf(payload.size, (pos + len).toInt())
                    ChunkedRangeReader.RangeOpenResult.Opened(payload.size.toLong())
                }
            },
            readRange = { buf, off, len ->
                if (cursor >= chunkEnd) {
                    C.RESULT_END_OF_INPUT
                } else {
                    val toCopy = minOf(len, chunkEnd - cursor)
                    System.arraycopy(payload, cursor, buf, off, toCopy)
                    cursor += toCopy
                    toCopy
                }
            },
            closeRange = {},
            isFatalError = { false },
        )

        val total = reader.open(0L)
        assertEquals(payload.size.toLong(), total)
        val actual = readAll(reader)
        assertArrayEquals(payload, actual)

        // First chunk = 256 KB, all sustained chunks <= 512 KB because payload <= 12 MB
        assertEquals(256L * 1024L, requestedLengths.first())
        assertTrue("Expected all sustained chunks <= 512 KB, got $requestedLengths", requestedLengths.all { it <= 512L * 1024L })
    }

    @Test
    fun recoversMidChunkIoExceptionWithoutLosingOrDuplicatingBytes() {
        val payload = makePayload(1_500_000)
        var cursor = 0
        var chunkEnd = 0
        var readCallCount = 0
        val sleepDelays = mutableListOf<Long>()

        val reader = ChunkedRangeReader(
            chunkSizeBytes = 512L * 1024L,
            sleeper = { sleepDelays.add(it) },
            openRange = { pos, len ->
                cursor = pos.toInt()
                chunkEnd = minOf(payload.size, (pos + len).toInt())
                ChunkedRangeReader.RangeOpenResult.Opened(payload.size.toLong())
            },
            readRange = { buf, off, len ->
                readCallCount++
                // Inject two consecutive transient socket resets mid-stream
                if (readCallCount == 5 || readCallCount == 6 || readCallCount == 25) {
                    throw IOException("Connection reset by peer")
                }
                if (cursor >= chunkEnd) {
                    C.RESULT_END_OF_INPUT
                } else {
                    val toCopy = minOf(len, chunkEnd - cursor)
                    System.arraycopy(payload, cursor, buf, off, toCopy)
                    cursor += toCopy
                    toCopy
                }
            },
            closeRange = {},
            isFatalError = { false },
        )

        reader.open(0L)
        val actual = readAll(reader)
        assertArrayEquals(payload, actual)
        assertEquals(listOf(250L, 600L, 250L), sleepDelays)
    }

    @Test
    fun recoversPrematureTcpEofMidChunkWithoutEarlyTermination() {
        val payload = makePayload(1_200_000)
        var cursor = 0
        var chunkEnd = 0
        var truncatedOnce = false

        val reader = ChunkedRangeReader(
            chunkSizeBytes = 512L * 1024L,
            sleeper = {},
            openRange = { pos, len ->
                cursor = pos.toInt()
                val fullEnd = minOf(payload.size, (pos + len).toInt())
                // Simulate CDN dropping TCP socket halfway through chunk #2
                chunkEnd = if (!truncatedOnce && pos > 0L) {
                    truncatedOnce = true
                    minOf(fullEnd, cursor + 100_000)
                } else {
                    fullEnd
                }
                ChunkedRangeReader.RangeOpenResult.Opened(payload.size.toLong())
            },
            readRange = { buf, off, len ->
                if (cursor >= chunkEnd) {
                    C.RESULT_END_OF_INPUT
                } else {
                    val toCopy = minOf(len, chunkEnd - cursor)
                    System.arraycopy(payload, cursor, buf, off, toCopy)
                    cursor += toCopy
                    toCopy
                }
            },
            closeRange = {},
            isFatalError = { false },
        )

        reader.open(0L)
        val actual = readAll(reader)
        assertArrayEquals(payload, actual)
        assertTrue(truncatedOnce)
    }

    @Test
    fun fatalHttpErrorPropagatesImmediatelyWithZeroRetries() {
        class Fatal403 : IOException("HTTP 403 Forbidden")

        var openCount = 0
        val sleepDelays = mutableListOf<Long>()
        val reader = ChunkedRangeReader(
            sleeper = { sleepDelays.add(it) },
            openRange = { _, _ ->
                openCount++
                throw Fatal403()
            },
            readRange = { _, _, _ -> C.RESULT_END_OF_INPUT },
            closeRange = {},
            isFatalError = { it is Fatal403 },
        )

        try {
            reader.open(0L)
            fail("Expected Fatal403 to propagate")
        } catch (_: Fatal403) {
            assertEquals(1, openCount)
            assertTrue(sleepDelays.isEmpty())
        }
    }

    @Test
    fun safeResumePositionNeverJumpsBackToZeroWhenExoReportsZeroAfterError() {
        // Simulates PlaybackException resetting ExoPlayer.currentPosition to 0L mid-video at 02:05
        val resumed = PlayerController.computeSafeResumePositionMs(
            exoPositionMs = 0L,
            statePositionMs = 125_000L,
            durationMs = 240_000L,
        )
        assertEquals(125_000L, resumed)

        // When ExoPlayer is slightly ahead of UI ticker state, prefer the fresher ExoPlayer timestamp
        val fresher = PlayerController.computeSafeResumePositionMs(
            exoPositionMs = 125_450L,
            statePositionMs = 125_000L,
            durationMs = 240_000L,
        )
        assertEquals(125_450L, fresher)

        // Clamp safely below track end so recovery doesn't immediately fire STATE_ENDED
        val nearEnd = PlayerController.computeSafeResumePositionMs(
            exoPositionMs = 239_800L,
            statePositionMs = 239_500L,
            durationMs = 240_000L,
        )
        assertEquals(238_500L, nearEnd)
    }
}
