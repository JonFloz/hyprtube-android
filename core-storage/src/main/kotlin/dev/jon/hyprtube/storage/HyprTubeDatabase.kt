package dev.jon.hyprtube.storage

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.jon.hyprtube.storage.dao.ApiCacheDao
import dev.jon.hyprtube.storage.dao.AppStateDao
import dev.jon.hyprtube.storage.dao.DownloadDao
import dev.jon.hyprtube.storage.dao.FavoriteDao
import dev.jon.hyprtube.storage.dao.HistoryDao
import dev.jon.hyprtube.storage.dao.LocalPlaylistDao
import dev.jon.hyprtube.storage.dao.OnlinePlaylistDao
import dev.jon.hyprtube.storage.dao.PlaylistImportDao
import dev.jon.hyprtube.storage.dao.QueueDao
import dev.jon.hyprtube.storage.dao.RecentSearchDao
import dev.jon.hyprtube.storage.dao.TrackFingerprintDao
import dev.jon.hyprtube.storage.entity.ApiCacheEntity
import dev.jon.hyprtube.storage.entity.AppStateEntity
import dev.jon.hyprtube.storage.entity.DownloadEntity
import dev.jon.hyprtube.storage.entity.FavoriteEntity
import dev.jon.hyprtube.storage.entity.HistoryEntity
import dev.jon.hyprtube.storage.entity.LocalPlaylistEntity
import dev.jon.hyprtube.storage.entity.LocalPlaylistItemEntity
import dev.jon.hyprtube.storage.entity.OnlinePlaylistEntity
import dev.jon.hyprtube.storage.entity.OnlinePlaylistItemEntity
import dev.jon.hyprtube.storage.entity.PlaylistImportJobEntity
import dev.jon.hyprtube.storage.entity.PlaylistImportTrackEntity
import dev.jon.hyprtube.storage.entity.QueueItemEntity
import dev.jon.hyprtube.storage.entity.RecentSearchEntity
import dev.jon.hyprtube.storage.entity.TrackFingerprintEntity

@Database(
    entities = [
        AppStateEntity::class,
        QueueItemEntity::class,
        HistoryEntity::class,
        FavoriteEntity::class,
        RecentSearchEntity::class,
        ApiCacheEntity::class,
        DownloadEntity::class,
        LocalPlaylistEntity::class,
        LocalPlaylistItemEntity::class,
        OnlinePlaylistEntity::class,
        OnlinePlaylistItemEntity::class,
        PlaylistImportJobEntity::class,
        PlaylistImportTrackEntity::class,
        TrackFingerprintEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class HyprTubeDatabase : RoomDatabase() {
    abstract fun appStateDao(): AppStateDao
    abstract fun queueDao(): QueueDao
    abstract fun historyDao(): HistoryDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun recentSearchDao(): RecentSearchDao
    abstract fun apiCacheDao(): ApiCacheDao
    abstract fun downloadDao(): DownloadDao
    abstract fun localPlaylistDao(): LocalPlaylistDao
    abstract fun onlinePlaylistDao(): OnlinePlaylistDao
    abstract fun playlistImportDao(): PlaylistImportDao
    abstract fun trackFingerprintDao(): TrackFingerprintDao

    companion object {
        @Volatile
        private var instance: HyprTubeDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (table in listOf("queue_items", "history", "favorites")) {
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `isLocal` INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `isLocalVideo` INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `localUri` TEXT NOT NULL DEFAULT ''")
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `localPath` TEXT NOT NULL DEFAULT ''")
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `album` TEXT NOT NULL DEFAULT ''")
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `albumId` INTEGER NOT NULL DEFAULT -1")
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `folderPath` TEXT NOT NULL DEFAULT ''")
                }

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_playlists` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_local_playlists_updatedAtMs` ON `local_playlists` (`updatedAtMs`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_playlist_items` (
                        `playlistId` TEXT NOT NULL,
                        `videoId` TEXT NOT NULL,
                        `position` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `channel` TEXT NOT NULL,
                        `album` TEXT NOT NULL,
                        `albumId` INTEGER NOT NULL,
                        `durationSec` INTEGER NOT NULL,
                        `durationText` TEXT NOT NULL,
                        `thumbnailUrl` TEXT NOT NULL,
                        `isMusic` INTEGER NOT NULL,
                        `isLocal` INTEGER NOT NULL,
                        `isLocalVideo` INTEGER NOT NULL,
                        `localUri` TEXT NOT NULL,
                        `localPath` TEXT NOT NULL,
                        `folderPath` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `addedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`playlistId`, `videoId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_local_playlist_items_playlistId_position` ON `local_playlist_items` (`playlistId`, `position`)"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `queue_items_v3` (
                        `queueType` TEXT NOT NULL,
                        `position` INTEGER NOT NULL,
                        `videoId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `channel` TEXT NOT NULL,
                        `durationSec` INTEGER NOT NULL,
                        `durationText` TEXT NOT NULL,
                        `viewsText` TEXT NOT NULL,
                        `thumbnailUrl` TEXT NOT NULL,
                        `isMusic` INTEGER NOT NULL,
                        `url` TEXT NOT NULL,
                        `isLocal` INTEGER NOT NULL,
                        `isLocalVideo` INTEGER NOT NULL,
                        `localUri` TEXT NOT NULL,
                        `localPath` TEXT NOT NULL,
                        `album` TEXT NOT NULL,
                        `albumId` INTEGER NOT NULL,
                        `folderPath` TEXT NOT NULL,
                        PRIMARY KEY(`queueType`, `position`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_queue_items_v3_queueType_position` ON `queue_items_v3` (`queueType`, `position`)"
                )

                // Split legacy shared queue cleanly: offline audio -> 'offline_music', online & local videos -> 'media'
                var offlinePos = 0
                var mediaPos = 0
                db.query(
                    """
                    SELECT videoId, title, channel, durationSec, durationText, viewsText, thumbnailUrl,
                           isMusic, url, isLocal, isLocalVideo, localUri, localPath, album, albumId, folderPath
                    FROM queue_items ORDER BY position ASC
                    """.trimIndent()
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val isLocal = cursor.getInt(9) != 0
                        val isLocalVideo = cursor.getInt(10) != 0
                        val type = if (isLocal && !isLocalVideo) "offline_music" else "media"
                        val pos = if (type == "offline_music") offlinePos++ else mediaPos++
                        db.execSQL(
                            """
                            INSERT OR REPLACE INTO queue_items_v3 (
                                queueType, position, videoId, title, channel, durationSec, durationText, viewsText,
                                thumbnailUrl, isMusic, url, isLocal, isLocalVideo, localUri, localPath, album, albumId, folderPath
                            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """.trimIndent(),
                            arrayOf<Any>(
                                type,
                                pos,
                                cursor.getString(0),
                                cursor.getString(1),
                                cursor.getString(2),
                                cursor.getInt(3),
                                cursor.getString(4),
                                cursor.getString(5),
                                cursor.getString(6),
                                cursor.getInt(7),
                                cursor.getString(8),
                                cursor.getInt(9),
                                cursor.getInt(10),
                                cursor.getString(11),
                                cursor.getString(12),
                                cursor.getString(13),
                                cursor.getLong(14),
                                cursor.getString(15),
                            )
                        )
                    }
                }

                db.execSQL("DROP TABLE `queue_items`")
                db.execSQL("ALTER TABLE `queue_items_v3` RENAME TO `queue_items`")
                db.execSQL("DROP INDEX IF EXISTS `index_queue_items_v3_queueType_position`")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_queue_items_queueType_position` ON `queue_items` (`queueType`, `position`)"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `online_playlists` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `sourceId` TEXT NOT NULL,
                        `coverUrl` TEXT NOT NULL,
                        `isTruncated` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_online_playlists_updatedAtMs` ON `online_playlists` (`updatedAtMs`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `online_playlist_items` (
                        `id` TEXT NOT NULL,
                        `playlistId` TEXT NOT NULL,
                        `position` INTEGER NOT NULL,
                        `spotifyTrackId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artists` TEXT NOT NULL,
                        `album` TEXT NOT NULL,
                        `durationSec` INTEGER NOT NULL,
                        `fingerprint` TEXT NOT NULL,
                        `searchQuery` TEXT NOT NULL,
                        `resolvedVideoId` TEXT NOT NULL,
                        `resolvedUrl` TEXT NOT NULL,
                        `thumbnailUrl` TEXT NOT NULL,
                        `matchFailed` INTEGER NOT NULL,
                        `matchError` TEXT NOT NULL,
                        `addedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_online_playlist_items_playlistId_position` ON `online_playlist_items` (`playlistId`, `position`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_online_playlist_items_resolvedVideoId` ON `online_playlist_items` (`resolvedVideoId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_online_playlist_items_fingerprint` ON `online_playlist_items` (`fingerprint`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `playlist_import_jobs` (
                        `playlistId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `sourceId` TEXT NOT NULL,
                        `mode` TEXT NOT NULL,
                        `quality` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `totalCount` INTEGER NOT NULL,
                        `completedCount` INTEGER NOT NULL,
                        `linkedExistingCount` INTEGER NOT NULL,
                        `failedCount` INTEGER NOT NULL,
                        `cancelledCount` INTEGER NOT NULL,
                        `isTruncated` INTEGER NOT NULL,
                        `pauseReason` TEXT NOT NULL,
                        `consecutiveRateLimits` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`playlistId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_playlist_import_jobs_status_updatedAtMs` ON `playlist_import_jobs` (`status`, `updatedAtMs`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `playlist_import_tracks` (
                        `id` TEXT NOT NULL,
                        `playlistId` TEXT NOT NULL,
                        `position` INTEGER NOT NULL,
                        `spotifyTrackId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artists` TEXT NOT NULL,
                        `album` TEXT NOT NULL,
                        `durationSec` INTEGER NOT NULL,
                        `fingerprint` TEXT NOT NULL,
                        `searchQuery` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `progress` REAL NOT NULL,
                        `speed` TEXT NOT NULL,
                        `eta` TEXT NOT NULL,
                        `priority` INTEGER NOT NULL,
                        `attemptCount` INTEGER NOT NULL,
                        `resolvedVideoId` TEXT NOT NULL,
                        `resolvedUrl` TEXT NOT NULL,
                        `thumbnailUrl` TEXT NOT NULL,
                        `localItemVideoId` TEXT NOT NULL,
                        `localUri` TEXT NOT NULL,
                        `localPath` TEXT NOT NULL,
                        `errorMessage` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_playlist_import_tracks_playlistId_position` ON `playlist_import_tracks` (`playlistId`, `position`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_playlist_import_tracks_status_priority_position` ON `playlist_import_tracks` (`status`, `priority`, `position`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_playlist_import_tracks_resolvedVideoId` ON `playlist_import_tracks` (`resolvedVideoId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_playlist_import_tracks_fingerprint` ON `playlist_import_tracks` (`fingerprint`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `track_fingerprints` (
                        `id` TEXT NOT NULL,
                        `fingerprint` TEXT NOT NULL,
                        `artistNorm` TEXT NOT NULL,
                        `titleNorm` TEXT NOT NULL,
                        `editionKey` TEXT NOT NULL,
                        `videoId` TEXT NOT NULL,
                        `spotifyTrackId` TEXT NOT NULL,
                        `mediaStoreId` INTEGER NOT NULL,
                        `localItemVideoId` TEXT NOT NULL,
                        `contentUri` TEXT NOT NULL,
                        `localPath` TEXT NOT NULL,
                        `durationSec` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `album` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_track_fingerprints_fingerprint` ON `track_fingerprints` (`fingerprint`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_track_fingerprints_videoId` ON `track_fingerprints` (`videoId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_track_fingerprints_spotifyTrackId` ON `track_fingerprints` (`spotifyTrackId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_track_fingerprints_mediaStoreId` ON `track_fingerprints` (`mediaStoreId`)"
                )
            }
        }

        fun getInstance(context: Context): HyprTubeDatabase =
            instance ?: synchronized(this) {
                instance ?: buildDatabase(context.applicationContext).also { instance = it }
            }

        private fun buildDatabase(context: Context): HyprTubeDatabase =
            Room.databaseBuilder(context, HyprTubeDatabase::class.java, "hyprtube.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addCallback(object : Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        // Strict ~2 MB SQLite page cache budget matching desktop storage.py.
                        // Use query().close() because PRAGMAs that return rows throw on Android execSQL().
                        runCatching { db.query("PRAGMA synchronous=NORMAL;").close() }
                        runCatching { db.query("PRAGMA cache_size=-2000;").close() }
                        runCatching { db.query("PRAGMA temp_store=MEMORY;").close() }
                        runCatching { db.query("PRAGMA mmap_size=0;").close() }
                    }
                })
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
