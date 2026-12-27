package dev.jon.hyprtube.download

import dev.jon.hyprtube.model.VideoItem

/**
 * Lightweight decoupled callback bridge (same pattern as PlaybackBridge) so `:core-download`
 * can notify `:app` (LocalMediaRepository incremental registration + PlayerController live queue)
 * without introducing a circular module dependency.
 */
object PlaylistImportBridge {
    @Volatile
    var onTrackReady: ((playlistId: String, item: VideoItem) -> Unit)? = null
}
