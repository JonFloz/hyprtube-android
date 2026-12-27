package dev.jon.hyprtube.extractor

import java.io.IOException

/**
 * Typed exception raised when the upstream host signals temporary IP/request throttling
 * (HTTP 429 Too Many Requests, ReCaptcha challenge, or anti-bot LOGIN_REQUIRED block).
 * Allows StreamResolver and download workers to stop immediately instead of hammering
 * additional tiers or retrying in a tight loop.
 */
class RateLimitException(
    val statusCode: Int = 429,
    val retryAfterSec: Long? = null,
    message: String = "HTTP $statusCode: límite temporal de peticiones",
    cause: Throwable? = null,
) : IOException(message, cause)
