package app.materialrequest.item.web

import app.materialrequest.item.reindex.ItemIndexer
import app.materialrequest.item.reindex.ItemReindexer
import app.materialrequest.item.reindex.RebuildAlreadyRunningException
import app.materialrequest.item.reindex.RebuildResult
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

/**
 * 運用の操作（サーバーの内側からだけ。役割 Internal.Read の資格。公開しない）。
 * 全件の作り直し（NFR3.7）と、failed になった反映の再反映。手順は docs/operations/item-search.md にある。
 */
@RestController
@ConditionalOnProperty(name = ["app.item.search.open-search-enabled"], havingValue = "true")
@RequestMapping("/internal/v1/items")
class ItemAdminController(
    private val reindexer: ItemReindexer,
    private val indexer: ItemIndexer,
) {
    private val log = LoggerFactory.getLogger(ItemAdminController::class.java)
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { Thread(it, "item-reindex").apply { isDaemon = true } }
    private val last = AtomicReference<Any?>(null)

    /** 全件の作り直しを始める（非同期。10 万件で 15 分以内が目標）。実行中は 409。 */
    @PostMapping("/reindex")
    fun reindex(): ResponseEntity<Map<String, Any?>> {
        if (reindexer.isRunning()) return ResponseEntity.status(HttpStatus.CONFLICT).body(mapOf("status" to "running"))
        last.set(null)
        executor.submit {
            @Suppress("TooGenericExceptionCaught")
            try {
                last.set(reindexer.rebuild())
            } catch (e: RebuildAlreadyRunningException) {
                log.warn("rebuild already running")
            } catch (e: RuntimeException) {
                last.set(mapOf("error" to e.javaClass.simpleName))
            }
        }
        return ResponseEntity.accepted().body(mapOf("status" to "started"))
    }

    @GetMapping("/reindex")
    fun status(): Map<String, Any?> {
        val result = last.get()
        return mapOf("running" to reindexer.isRunning(), "last" to result as? RebuildResult, "error" to (result as? Map<*, *>)?.get("error"))
    }

    /** failed の反映を、pending に戻す。 */
    @PostMapping("/index/requeue-failed")
    fun requeueFailed(): Map<String, Int> = mapOf("requeued" to indexer.requeueFailed())
}
