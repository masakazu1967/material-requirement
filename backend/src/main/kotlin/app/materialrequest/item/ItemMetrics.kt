package app.materialrequest.item

import io.micrometer.core.instrument.Counter
import io.micrometer.core.instrument.DistributionSummary
import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.Timer
import java.time.Duration
import java.util.concurrent.atomic.AtomicLong
import java.util.function.Supplier

/**
 * U2 の数値（観測の設計 OB1、監視の設計）。名前は、観測の設計のとおり。検索の文字は、数値にもログにも残さない（OB2、SD5）。
 * 95、99 パーセンタイルは、分布の指標として出す。
 */
class ItemMetrics(private val registry: MeterRegistry) {
    val indexRetries: Counter = Counter.builder("item_index_retry_total").description("反映の再試行の回数").register(registry)
    val rateLimited: Counter = Counter.builder("item_rate_limited_total").description("頻度の制限で拒否した回数").register(registry)
    private val resultCount: DistributionSummary =
        DistributionSummary.builder("item_search_result_count").description("検索の結果の件数").register(registry)
    private val indexLag: Timer =
        Timer.builder("item_index_lag_seconds").description("登録・更新から検索への反映までの時間").publishPercentiles(P95, P99).register(registry)
    private val rebuild: Timer =
        Timer.builder("item_index_rebuild_duration").description("全件の作り直しの時間").publishPercentiles(P95, P99).register(registry)

    /** 呼び出しの種類（search、register、update、get、options）と結果の区分（success、client_error、server_error）別の応答時間。 */
    fun request(
        kind: String,
        outcome: String,
        duration: Duration,
    ) {
        Timer
            .builder("item_request_duration")
            .tag("kind", kind)
            .tag("outcome", outcome)
            .publishPercentiles(P95, P99)
            .register(registry)
            .record(duration)
    }

    /** 方式（opensearch、database）別の応答時間。 */
    fun searchBackend(
        backend: String,
        duration: Duration,
    ) {
        Timer
            .builder("item_search_backend_duration")
            .tag("backend", backend)
            .publishPercentiles(P95, P99)
            .register(registry)
            .record(duration)
    }

    /** 切り替えの回数。理由は、timeout（時間切れ）、failure（失敗）、breaker（遮断）。 */
    fun fallback(reason: String) {
        Counter.builder("item_search_fallback_total").tag("reason", reason).register(registry).increment()
    }

    fun searchResultCount(count: Long) = resultCount.record(count.toDouble())

    fun indexLag(duration: Duration) = indexLag.record(duration)

    fun rebuildDuration(duration: Duration) = rebuild.record(duration)

    /** 遮断の状態（0 閉、1 開、2 試し）。name は、読み（search）か、書き（index）。 */
    fun breakerState(
        name: String,
        state: Supplier<Number>,
    ) {
        Gauge.builder("item_search_breaker_state", state).tag("breaker", name).register(registry)
    }

    /** 反映待ちの件数（待ち、失敗）。 */
    fun pendingCount(
        state: String,
        count: Supplier<Number>,
    ) {
        Gauge.builder("item_index_pending_count", count).tag("state", state).register(registry)
    }

    /** 検索のサービスの健康（クラスターの状態、ノード、ディスク、ヒープ、証明書、件数の差）。 */
    fun gauge(
        name: String,
        holder: AtomicLong,
    ) {
        Gauge.builder(name, holder) { it.get().toDouble() }.register(registry)
    }

    private companion object {
        const val P95 = 0.95
        const val P99 = 0.99
    }
}
