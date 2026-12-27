package dev.jon.hyprtube.extractor

interface ApiCacheStore {
    suspend fun get(key: String): String?
    suspend fun put(key: String, payload: String, ttlMs: Long = 600_000L)
}
