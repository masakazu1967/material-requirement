package app.materialrequest.item.reindex

import app.materialrequest.item.ItemMetrics
import app.materialrequest.item.persistence.ItemRepository
import app.materialrequest.item.search.IndexAdmin
import app.materialrequest.item.search.OpenSearchClient
import org.slf4j.LoggerFactory
import java.io.ByteArrayInputStream
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.time.Clock
import java.time.Duration
import java.time.temporal.ChronoUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * 検索のサービスの健康の確認（監視の設計。1 分ごと）と、物品の件数の差の確認（OB5。1 日に 1 回）。
 * サーバーの健康の確認（readiness）には含めない（RL7）。確認が止まったことは、心拍の数値が来なくなることで分かる。
 *
 * 数値: item_search_cluster_status（0 緑、1 黄、2 赤、-1 確認できない）、item_search_nodes、item_search_disk_used_percent、
 * item_search_heap_used_percent、item_search_ca_days_remaining、item_search_monitor_heartbeat、item_index_count_mismatch。
 */
class ItemSearchMonitor(
    private val client: OpenSearchClient,
    private val admin: IndexAdmin,
    private val items: ItemRepository,
    private val alias: String,
    private val caPem: String,
    private val clock: Clock,
    metrics: ItemMetrics,
) {
    private val log = LoggerFactory.getLogger(ItemSearchMonitor::class.java)
    private val clusterStatus = AtomicLong(STATUS_UNKNOWN)
    private val nodes = AtomicLong(0)
    private val diskUsed = AtomicLong(0)
    private val heapUsed = AtomicLong(0)
    private val caDays = AtomicLong(Long.MAX_VALUE)
    private val heartbeat = AtomicLong(0)
    private val mismatch = AtomicLong(0)

    init {
        metrics.gauge("item_search_cluster_status", clusterStatus)
        metrics.gauge("item_search_nodes", nodes)
        metrics.gauge("item_search_disk_used_percent", diskUsed)
        metrics.gauge("item_search_heap_used_percent", heapUsed)
        metrics.gauge("item_search_ca_days_remaining", caDays)
        metrics.gauge("item_search_monitor_heartbeat", heartbeat)
        metrics.gauge("item_index_count_mismatch", mismatch)
    }

    /** 1 分ごとの確認。失敗しても、例外を外へ出さない（確認の失敗は、数値で見える）。 */
    @Suppress("TooGenericExceptionCaught")
    fun checkHealth() {
        try {
            val health = client.callOk("GET", "/_cluster/health", null, TIMEOUT)
            clusterStatus.set(
                when (health.path("status").asText()) {
                    "green" -> 0
                    "yellow" -> 1
                    else -> 2
                },
            )
            nodes.set(health.path("number_of_nodes").asLong())
            val stats = client.callOk("GET", "/_nodes/stats/fs,jvm", null, TIMEOUT).path("nodes")
            var disk = 0L
            var heap = 0L
            stats.forEach { node ->
                val total = node.path("fs").path("total").path("total_in_bytes").asLong()
                val available = node.path("fs").path("total").path("available_in_bytes").asLong()
                if (total > 0) disk = maxOf(disk, (total - available) * PERCENT / total)
                heap = maxOf(heap, node.path("jvm").path("mem").path("heap_used_percent").asLong())
            }
            diskUsed.set(disk)
            heapUsed.set(heap)
        } catch (e: RuntimeException) {
            clusterStatus.set(STATUS_UNKNOWN)
            log.warn("search health check failed. type={}", e.javaClass.simpleName)
        }
        caDays.set(caDaysRemaining())
        heartbeat.set(clock.instant().epochSecond)
    }

    /** 1 日に 1 回: データベースの物品の件数と、検索のサービスの文書数を比べる（OB5）。差があるときは数値で知らせる。 */
    @Suppress("TooGenericExceptionCaught")
    fun checkCounts() {
        try {
            val database = items.count()
            val index = admin.count(alias)
            mismatch.set(kotlin.math.abs(database - index))
            if (database != index) log.warn("item_index_count_mismatch database={} index={}", database, index)
        } catch (e: RuntimeException) {
            log.warn("count check failed. type={}", e.javaClass.simpleName)
        }
    }

    /** 設定した内部の認証局の証明書の、残り日数。ノードの証明書の残り日数の代わりの指標（認証局の期限が、ノードの証明書の期限を超えないため）。 */
    private fun caDaysRemaining(): Long {
        if (caPem.isBlank()) return Long.MAX_VALUE
        return runCatching {
            val certs = CertificateFactory.getInstance("X.509").generateCertificates(ByteArrayInputStream(caPem.toByteArray(Charsets.UTF_8)))
            certs.filterIsInstance<X509Certificate>().minOf { ChronoUnit.DAYS.between(clock.instant(), it.notAfter.toInstant()) }
        }.getOrDefault(0L)
    }

    private companion object {
        const val STATUS_UNKNOWN = -1L
        const val PERCENT = 100
        val TIMEOUT: Duration = Duration.ofSeconds(5)
    }
}
