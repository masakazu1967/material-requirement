package app.materialrequest.item.reindex

import app.materialrequest.config.AppProperties
import app.materialrequest.item.ItemMetrics
import app.materialrequest.item.persistence.IndexPendingRepository
import app.materialrequest.item.persistence.ItemRepository
import app.materialrequest.item.search.BulkWriter
import app.materialrequest.item.search.SearchBreaker
import app.materialrequest.item.search.SearchUnavailableException
import org.slf4j.LoggerFactory
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlin.math.min

/**
 * 反映の処理（NFR 設計 RL3、SC4）。反映待ちの記録を、行のロック（スキップして読む）で読み、
 * 物品の今の値を、版番号つきのバルクで、検索のサービスへ書く。
 *
 * - 版の衝突は、成功として扱う（冪等）。
 * - 個別の拒否は、2 秒、4 秒、8 秒…（上限 5 分）の間隔で、最大 10 回まで再試行し、超えたら failed にする。
 * - 検索のサービスの不調（時間切れ、接続の失敗、429、5xx）は、試行を数えず、状態を pending のままにする。
 *   書き込みの遮断が開いている間は、一時停止し、閉じたら通し番号の順に再開する。
 * 反映の失敗は、登録と更新を取り消さない（物品は、すでにデータベースに成立している）。
 */
class ItemIndexer(
    private val pending: IndexPendingRepository,
    private val items: ItemRepository,
    private val writer: BulkWriter,
    private val breaker: SearchBreaker,
    private val tx: TransactionTemplate,
    private val settings: AppProperties.ItemSettings,
    private val metrics: ItemMetrics,
    private val clock: Clock,
) {
    private val log = LoggerFactory.getLogger(ItemIndexer::class.java)

    /** 1 回分の反映。反映できた記録の数を返す。 */
    fun runOnce(): Int = tx.execute { deliver() } ?: 0

    private fun deliver(): Int {
        val due = pending.lockDue(settings.indexer.batchSize)
        if (due.isEmpty()) return 0
        if (!breaker.tryAcquire()) return 0 // 書き込みの遮断が開いている間は、一時停止（試行を数えない）。
        val started = System.nanoTime()
        val docs = items.findByIds(due.map { it.itemId })
        val outcome =
            try {
                writer.write(settings.search.indexAlias, docs).also { breaker.success(Duration.ofNanos(System.nanoTime() - started)) }
            } catch (e: SearchUnavailableException) {
                breaker.failure(Duration.ofNanos(System.nanoTime() - started), e)
                log.warn("index write failed; records stay pending. type={}", e.javaClass.simpleName)
                return 0
            }
        val existing = docs.map { it.itemId }.toSet()
        val now = clock.instant()
        val done = mutableListOf<Long>()
        due.forEach { entry ->
            when {
                // 物品が見つからない記録は、反映するものがない。
                entry.itemId !in existing -> done += entry.seq
                entry.itemId in outcome.written -> {
                    done += entry.seq
                    metrics.indexLag(Duration.between(entry.createdAt, now).coerceAtLeast(Duration.ZERO))
                }
                entry.itemId in outcome.rejected -> reject(entry.seq, entry.attempts, now)
                else -> Unit // 不調（429、5xx）: 試行を数えず、次の周期で、もう一度。
            }
        }
        pending.delete(done)
        return done.size
    }

    private fun reject(
        seq: Long,
        attempts: Int,
        now: Instant,
    ) {
        val next = attempts + 1
        val failed = next >= settings.indexer.maxAttempts
        metrics.indexRetries.increment()
        pending.recordRejection(seq, now.plus(backoff(attempts)), failed)
        if (failed) log.error("index record moved to failed. seq={} attempts={}", seq, next)
    }

    /** 2 秒、4 秒、8 秒…、上限 5 分。 */
    fun backoff(attempts: Int): Duration {
        val factor = 1L shl min(attempts, MAX_SHIFT)
        val delay = settings.indexer.baseBackoff.multipliedBy(factor)
        return if (delay > settings.indexer.maxBackoff) settings.indexer.maxBackoff else delay
    }

    fun requeueFailed(): Int = pending.requeueFailed()

    private companion object {
        const val MAX_SHIFT = 20
    }
}
