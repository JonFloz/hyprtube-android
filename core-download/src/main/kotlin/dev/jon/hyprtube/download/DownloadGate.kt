package dev.jon.hyprtube.download

import kotlinx.coroutines.sync.Semaphore

/**
 * Shared process-wide concurrency gate (permits = 1) ensuring standalone downloads
 * (MediaDownloadWorker) and playlist import tracks (PlaylistImportWorker) NEVER
 * hammer googlevideo.com / InnerTube simultaneously from the same IP.
 *
 * Also exposes a lightweight, lock-free playback probe (`isOnlinePlaybackActive`) so
 * ChunkedDownloader cooperates with active online playback (smaller chunks + brief yield)
 * instead of starving ExoPlayer's stream buffer.
 */
object DownloadGate {
    val semaphore = Semaphore(permits = 1)

    @Volatile
    var isOnlinePlaybackActive: () -> Boolean = { false }
}
