package app.materialrequest.item.search

import app.materialrequest.config.AppProperties
import app.materialrequest.item.ItemMetrics
import io.github.resilience4j.circuitbreaker.CircuitBreaker
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig
import org.slf4j.LoggerFactory
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * 検索のサービスの呼び出しに付ける遮断の仕組み（RL2、RL3）。
 * 5 秒の窓で、失敗（時間切れを含む）が 5 割を超え、かつ 10 回以上で開き、30 秒のあいだ呼ばない。30 秒後に 3 回で試し、成功すれば閉じる。
 */
class SearchBreaker(
    name: String,
    settings: AppProperties.ItemSettings.Breaker,
) {
    private val breaker: CircuitBreaker =
        CircuitBreaker.of(
            name,
            CircuitBreakerConfig
                .custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.TIME_BASED)
                .slidingWindowSize(settings.windowSeconds)
                .minimumNumberOfCalls(settings.minimumCalls)
                .failureRateThreshold(settings.failureRatePercent)
                .waitDurationInOpenState(settings.openDuration)
                .permittedNumberOfCallsInHalfOpenState(settings.halfOpenCalls)
                .automaticTransitionFromOpenToHalfOpenEnabled(false)
                .build(),
        )

    /** 呼んでよいときに true。遮断が開いているときは false（呼ばない）。 */
    fun tryAcquire(): Boolean = breaker.tryAcquirePermission()

    fun success(elapsed: Duration) = breaker.onSuccess(elapsed.toNanos(), TimeUnit.NANOSECONDS)

    fun failure(
        elapsed: Duration,
        cause: Throwable,
    ) = breaker.onError(elapsed.toNanos(), TimeUnit.NANOSECONDS, cause)

    /** 成功にも失敗にも数えない（深いページの時間切れなど）。 */
    fun neutral() = breaker.releasePermission()

    /** 0 閉、1 開、2 試し。 */
    fun stateCode(): Int =
        when (breaker.state) {
            CircuitBreaker.State.CLOSED -> 0
            CircuitBreaker.State.OPEN, CircuitBreaker.State.FORCED_OPEN -> 1
            CircuitBreaker.State.HALF_OPEN -> 2
            else -> 0
        }

    val isOpen: Boolean get() = stateCode() == 1
}

/**
 * 検索の窓口。検索のサービスを先に呼び、時間切れ、失敗、遮断のときは、データベースの検索へ切り替える（NFR2.6、NFR3.3）。
 * 2 方式の並びと区切りと cursor は同じなので、切り替えても、利用者に見える形は変わらない。
 * primary が null のとき（検索のサービスを使わない設定）は、データベースだけで動く。
 */
class ResilientItemSearch(
    private val primary: ItemSearchPort?,
    private val fallback: ItemSearchPort,
    private val breaker: SearchBreaker?,
    private val metrics: ItemMetrics,
    private val nanoTime: () -> Long = System::nanoTime,
) : ItemSearchPort {
    private val log = LoggerFactory.getLogger(ResilientItemSearch::class.java)

    override val backend: String get() = if (primary == null) fallback.backend else primary.backend

    override fun search(spec: SearchSpec): SearchPage {
        if (primary == null || breaker == null) return timed(fallback, spec)
        if (!breaker.tryAcquire()) {
            metrics.fallback("breaker")
            return timed(fallback, spec)
        }
        val start = nanoTime()
        try {
            val page = timed(primary, spec)
            breaker.success(Duration.ofNanos(nanoTime() - start))
            return page
        } catch (e: DeepPageTimeoutException) {
            breaker.neutral()
            log.warn("deep page chain timed out; falling back to database. reason=timeout")
            metrics.fallback("timeout")
        } catch (e: SearchTimeoutException) {
            breaker.failure(Duration.ofNanos(nanoTime() - start), e)
            log.warn("search service timed out; falling back to database. reason=timeout")
            metrics.fallback("timeout")
        } catch (@Suppress("TooGenericExceptionCaught") e: RuntimeException) {
            // 検索の文字は、ログに残さない。例外の種類と、構造のある理由だけ。
            breaker.failure(Duration.ofNanos(nanoTime() - start), e)
            log.warn("search service failed; falling back to database. reason=failure type={}", e.javaClass.simpleName)
            metrics.fallback("failure")
        }
        return timed(fallback, spec)
    }

    private fun timed(
        port: ItemSearchPort,
        spec: SearchSpec,
    ): SearchPage {
        val start = nanoTime()
        try {
            return port.search(spec)
        } finally {
            metrics.searchBackend(port.backend, Duration.ofNanos(nanoTime() - start))
        }
    }
}
