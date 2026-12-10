package app.materialrequest.item.service

import app.materialrequest.config.AppProperties
import com.github.benmanes.caffeine.cache.Caffeine
import java.time.Duration
import java.util.concurrent.TimeUnit
import kotlin.math.ceil

/**
 * 利用者ごと（資格の利用者の識別子）の検索の頻度の制限。トークンバケット（SD7、NFR5.8）。
 * 数えるのは、サーバーのインスタンスごと（簡単さを優先。実効の上限は、インスタンスの数だけ増えうる）。
 */
class RateLimiter(
    private val settings: AppProperties.ItemSettings.RateLimit,
    private val nanoTime: () -> Long = System::nanoTime,
) {
    private class Bucket(var tokens: Double, var lastNanos: Long)

    private val buckets =
        Caffeine
            .newBuilder()
            .expireAfterAccess(Duration.ofMinutes(10))
            .maximumSize(MAX_USERS)
            .build<String, Bucket>()

    /** 1 回分を使えたら null。使えないときは、待つ秒数（Retry-After）を返す。 */
    fun tryAcquire(userId: String): Int? {
        val now = nanoTime()
        val bucket = buckets.get(userId) { Bucket(settings.burst.toDouble(), now) }
        synchronized(bucket) {
            val elapsedSeconds = (now - bucket.lastNanos).coerceAtLeast(0) / NANOS_PER_SECOND
            bucket.tokens = minOf(settings.burst.toDouble(), bucket.tokens + elapsedSeconds * settings.permitsPerSecond)
            bucket.lastNanos = now
            if (bucket.tokens >= 1.0) {
                bucket.tokens -= 1.0
                return null
            }
            val wait = (1.0 - bucket.tokens) / settings.permitsPerSecond
            return ceil(wait).toInt().coerceAtLeast(1)
        }
    }

    private companion object {
        val NANOS_PER_SECOND = TimeUnit.SECONDS.toNanos(1).toDouble()
        const val MAX_USERS = 10_000L
    }
}
