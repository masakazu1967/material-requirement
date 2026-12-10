package app.materialrequest.item.reindex

import app.materialrequest.config.AppProperties
import app.materialrequest.item.Item
import app.materialrequest.item.ItemMetrics
import app.materialrequest.item.persistence.IndexPendingRepository
import app.materialrequest.item.persistence.ItemRepository
import app.materialrequest.item.search.BulkOutcome
import app.materialrequest.item.search.BulkWriter
import app.materialrequest.item.search.IndexAdmin
import org.slf4j.LoggerFactory
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/** 全件の作り直しの結果。 */
data class RebuildResult(
    val newIndex: String,
    val replacedIndices: List<String>,
    val databaseCount: Long,
    val indexCount: Long,
    val startPendingSeq: Long,
    val durationMillis: Long,
    /** データベースの件数と、新しい索引の文書数が一致し、古い索引を消したとき true。 */
    val verified: Boolean,
)

class RebuildAlreadyRunningException : IllegalStateException("全件の作り直しは、すでに実行中です。")

/**
 * 全件の作り直し（NFR 設計 SC5、RL4）。
 *
 * 1. 新しい索引を、別の名前で作る（開始時点の反映待ちの通し番号を記録する）。
 * 2. データベースの物品を、主キーの順に、1000 件ずつ、版番号つきのバルクで書く。
 * 3. 書いている間に更新された物品を、新しい索引へ追いつかせる（版番号で、古いものは捨てられる）。
 * 4. 別名を、新しい索引へ、一度の操作で切り替える。切り替えのあと、もう一度、追いつかせる。
 * 5. 件数が合えば、古い索引を消す。
 * 作り直しの間も、検索は古い索引か、データベースの検索で応答し、通常の反映は別名（古い索引）へ続く。
 * 追いつきは、反映待ちの記録（成功すると消える）ではなく、物品の更新の日時で行う。
 */
class ItemReindexer(
    private val items: ItemRepository,
    private val pending: IndexPendingRepository,
    private val writer: BulkWriter,
    private val admin: IndexAdmin,
    private val settings: AppProperties.ItemSettings,
    private val metrics: ItemMetrics,
    private val clock: Clock,
) {
    private val log = LoggerFactory.getLogger(ItemReindexer::class.java)
    private val running = AtomicBoolean(false)

    fun isRunning(): Boolean = running.get()

    @Suppress("TooGenericExceptionCaught")
    fun rebuild(): RebuildResult {
        if (!running.compareAndSet(false, true)) throw RebuildAlreadyRunningException()
        val started = clock.instant()
        val startNanos = System.nanoTime()
        val startSeq = pending.maxSeq()
        val newIndex = "${settings.search.indexAlias}-${started.toEpochMilli()}"
        log.info("item index rebuild started. newIndex={} startPendingSeq={}", newIndex, startSeq)
        try {
            admin.createForLoad(newIndex, settings.search.replicas)
            loadAll(newIndex)
            catchUp(newIndex, started)
            admin.finishLoad(newIndex, settings.search.replicas)
            val old = admin.indicesOfAlias()
            admin.swapAlias(old, newIndex)
            catchUp(settings.search.indexAlias, started)
            admin.refresh(settings.search.indexAlias)
            val dbCount = items.count()
            val indexCount = admin.count(settings.search.indexAlias)
            val verified = dbCount == indexCount
            if (verified) old.forEach { admin.delete(it) } else log.error("item index count mismatch after rebuild. db={} index={}", dbCount, indexCount)
            val elapsed = Duration.ofNanos(System.nanoTime() - startNanos)
            metrics.rebuildDuration(elapsed)
            log.info("item index rebuild finished. newIndex={} count={} millis={}", newIndex, indexCount, elapsed.toMillis())
            return RebuildResult(newIndex, old, dbCount, indexCount, startSeq, elapsed.toMillis(), verified)
        } catch (e: RuntimeException) {
            log.error("item index rebuild failed. newIndex={} type={}", newIndex, e.javaClass.simpleName)
            runCatching { admin.delete(newIndex) } // 失敗した新しい索引は残さない。別名は、まだ古い索引を指している。
            throw e
        } finally {
            running.set(false)
        }
    }

    private fun loadAll(index: String) {
        var after: UUID? = null
        do {
            val page = items.pageByPrimaryKey(after, BATCH)
            writeStrict(index, page)
            after = page.lastOrNull()?.itemId
        } while (page.size == BATCH)
    }

    private fun catchUp(
        index: String,
        started: Instant,
    ) {
        val since = started.minus(CATCH_UP_MARGIN)
        var after: UUID? = null
        do {
            val page = items.updatedSince(since, after, BATCH)
            writeStrict(index, page)
            after = page.lastOrNull()?.itemId
        } while (page.size == BATCH)
    }

    private fun writeStrict(
        index: String,
        docs: List<Item>,
    ) {
        val outcome: BulkOutcome = writer.write(index, docs, WRITE_TIMEOUT)
        check(outcome.rejected.isEmpty() && outcome.transient.isEmpty()) {
            "作り直しの書き込みが拒否されました（拒否 ${outcome.rejected.size} 件、不調 ${outcome.transient.size} 件）"
        }
    }

    private companion object {
        const val BATCH = 1000
        val WRITE_TIMEOUT: Duration = Duration.ofSeconds(60)
        val CATCH_UP_MARGIN: Duration = Duration.ofSeconds(60)
    }
}
