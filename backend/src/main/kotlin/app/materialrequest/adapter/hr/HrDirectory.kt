package app.materialrequest.adapter.hr

import app.materialrequest.config.AppProperties
import app.materialrequest.domain.Employee
import app.materialrequest.domain.EmployeeNotFoundException
import app.materialrequest.domain.UpstreamUnavailableException
import app.materialrequest.port.HrDirectoryPort
import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.github.benmanes.caffeine.cache.Caffeine
import io.github.resilience4j.circuitbreaker.CallNotPermittedException
import io.github.resilience4j.circuitbreaker.CircuitBreaker
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig
import io.github.resilience4j.core.IntervalFunction
import io.github.resilience4j.retry.Retry
import io.github.resilience4j.retry.RetryConfig
import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.RestClient
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** 人事の情報への 1 回の読み取り。失敗は例外で表す（従業員がいないときは EmployeeNotFoundException）。 */
fun interface HrDirectoryClient {
    fun fetchEmployee(employeeId: String): Employee
}

@JsonIgnoreProperties(ignoreUnknown = true)
private data class HrEmployeeDto(
    val employeeId: String? = null,
    val name: String? = null,
    val departmentId: String? = null,
    val email: String? = null,
    val chatId: String? = null,
)

/**
 * 人事の情報の HTTP の呼び出し。1 回 3 秒で時間切れ。
 * 具体の API は未決（契約 C5）のため、GET {baseUrl}/employees/{employeeId} の JSON を仮定する。
 */
class HttpHrDirectoryClient(hr: AppProperties.Hr, builder: RestClient.Builder = RestClient.builder()) : HrDirectoryClient {
    private val client: RestClient =
        builder
            .baseUrl(hr.baseUrl)
            .requestFactory(
                SimpleClientHttpRequestFactory().apply {
                    setConnectTimeout(hr.timeout)
                    setReadTimeout(hr.timeout)
                },
            ).build()

    override fun fetchEmployee(employeeId: String): Employee =
        try {
            val dto =
                client
                    .get()
                    .uri("/employees/{id}", employeeId)
                    .retrieve()
                    .body(HrEmployeeDto::class.java)
                    ?: throw UpstreamUnavailableException("人事の情報の応答が空です")
            Employee(
                employeeId = dto.employeeId ?: employeeId,
                name = dto.name ?: throw UpstreamUnavailableException("人事の情報の応答に氏名がありません"),
                departmentId = dto.departmentId ?: "",
                email = dto.email,
                chatId = dto.chatId,
            )
        } catch (
            @Suppress("SwallowedException") e: HttpClientErrorException.NotFound,
        ) {
            throw EmployeeNotFoundException(employeeId)
        }
}

/**
 * 人事の情報の窓口。使い回し（15 分、書き込み後の期限、期限切れは使わない）、再試行 2 回（0.2 秒、0.4 秒）、
 * 全体の期限 10 秒、遮断（時間窓 5 分、最低 5 回、失敗 50% 以上で遮断、30 秒後に 3 回試す）を持つ。
 * 遮断器は、再試行の外側に置く（PD4、PD5、RL4）。
 */
class ResilientHrDirectory(
    private val client: HrDirectoryClient,
    private val hr: AppProperties.Hr,
    private val meters: MeterRegistry,
) : HrDirectoryPort {
    private val cache =
        Caffeine
            .newBuilder()
            .expireAfterWrite(hr.cacheTtl)
            .maximumSize(hr.cacheMaxSize)
            .build<String, Employee>()

    private val executor = Executors.newVirtualThreadPerTaskExecutor()

    private val retry: Retry =
        Retry.of(
            "hr-directory",
            RetryConfig
                .custom<Employee>()
                .maxAttempts(hr.retryBackoffs.size + 1)
                .intervalFunction(IntervalFunction { attempt -> hr.retryBackoffs[(attempt - 1).coerceAtMost(hr.retryBackoffs.size - 1)].toMillis() })
                .ignoreExceptions(EmployeeNotFoundException::class.java)
                .build(),
        )

    private val breaker: CircuitBreaker =
        CircuitBreaker.of(
            "hr-directory",
            CircuitBreakerConfig
                .custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.TIME_BASED)
                .slidingWindowSize(300)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50f)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .permittedNumberOfCallsInHalfOpenState(3)
                .ignoreExceptions(EmployeeNotFoundException::class.java)
                .build(),
        )

    init {
        Gauge
            .builder("hr.circuit.state") {
                when (breaker.state) {
                    CircuitBreaker.State.CLOSED -> 0.0
                    CircuitBreaker.State.HALF_OPEN -> 1.0
                    else -> 2.0
                }
            }.description("人事の情報の遮断器の状態（0 閉、1 半開、2 開）")
            .register(meters)
    }

    override fun getEmployee(employeeId: String): Employee {
        cache.getIfPresent(employeeId)?.let {
            meters.counter("hr.cache", "result", "hit").increment()
            return it
        }
        meters.counter("hr.cache", "result", "miss").increment()
        return await(listOf(employeeId)).getValue(employeeId) ?: throw EmployeeNotFoundException(employeeId)
    }

    override fun getEmployeeNames(employeeIds: Collection<String>): Map<String, String> {
        val ids = employeeIds.distinct()
        if (ids.isEmpty()) return emptyMap()
        val resolved = mutableMapOf<String, Employee?>()
        val missing = mutableListOf<String>()
        ids.forEach { id ->
            val cached = cache.getIfPresent(id)
            if (cached != null) {
                meters.counter("hr.cache", "result", "hit").increment()
                resolved[id] = cached
            } else {
                meters.counter("hr.cache", "result", "miss").increment()
                missing += id
            }
        }
        if (missing.isNotEmpty()) resolved += await(missing)
        return resolved.mapNotNull { (id, employee) -> employee?.let { id to it.name } }.toMap()
    }

    /** 読み取りを並行に行い、全体の期限（10 秒）を共有する。従業員がいない識別子は null で返す。 */
    private fun await(ids: List<String>): Map<String, Employee?> {
        val deadline = System.nanoTime() + hr.overallDeadline.toNanos()
        val futures = ids.associateWith { id -> CompletableFuture.supplyAsync({ load(id) }, executor) }
        return futures.mapValues { (_, future) ->
            val remaining = (deadline - System.nanoTime()).coerceAtLeast(0)
            try {
                future.get(remaining, TimeUnit.NANOSECONDS)
            } catch (e: TimeoutException) {
                futures.values.forEach { it.cancel(true) }
                throw UpstreamUnavailableException("人事の情報の全体の期限（${hr.overallDeadline.seconds} 秒）を超えました", e)
            } catch (
                @Suppress("SwallowedException") e: ExecutionException,
            ) {
                when (val cause = e.cause) {
                    is EmployeeNotFoundException -> null
                    is UpstreamUnavailableException -> throw cause
                    else -> throw UpstreamUnavailableException("人事の情報が読めません", cause)
                }
            }
        }
    }

    private fun load(employeeId: String): Employee {
        val supplier = Retry.decorateSupplier(retry) { client.fetchEmployee(employeeId) }
        val guarded = CircuitBreaker.decorateSupplier(breaker, supplier)
        return try {
            guarded.get().also { cache.put(employeeId, it) }
        } catch (e: CallNotPermittedException) {
            meters.counter("hr.lookup.failure", "reason", "circuit-open").increment()
            throw UpstreamUnavailableException("人事の情報の遮断中です", e)
        } catch (e: EmployeeNotFoundException) {
            throw e
        } catch (e: UpstreamUnavailableException) {
            meters.counter("hr.lookup.failure", "reason", "error").increment()
            throw e
        } catch (e: Exception) {
            meters.counter("hr.lookup.failure", "reason", "error").increment()
            throw UpstreamUnavailableException("人事の情報が読めません", e)
        }
    }

    /** 試験のために、使い回しと遮断器の状態を初期に戻す。 */
    fun resetState() {
        cache.invalidateAll()
        breaker.reset()
    }

    /** 試験のために、使い回しだけを空にする。 */
    fun clearCache() = cache.invalidateAll()
}
