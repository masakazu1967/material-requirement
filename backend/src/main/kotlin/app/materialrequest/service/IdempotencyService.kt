package app.materialrequest.service

import app.materialrequest.domain.ApiErrors
import app.materialrequest.domain.FieldError
import app.materialrequest.persistence.IdempotencyRepository
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration

/** 保存した、または返す応答。本体は、識別子と状態だけで、個人情報を含めない（RL7）。 */
data class StoredResponse(val status: Int, val body: String)

/**
 * 冪等キー（BR3.2）。記録を inProgress で作り、処理が成功したとき、処理の取引の中で done にする。
 * 失敗したときは、記録を消して、同じキーで再試行できるようにする。
 */
@Service
class IdempotencyService(
    private val repository: IdempotencyRepository,
    private val clock: Clock,
    private val meters: MeterRegistry,
) {
    fun execute(
        actorId: String,
        key: String?,
        operation: String,
        digest: String,
        work: () -> StoredResponse,
    ): StoredResponse {
        val validKey = requireKey(key)
        replayOrBegin(actorId, validKey, operation, digest)?.let { return it }
        try {
            return work()
        } catch (e: Throwable) {
            runCatching { repository.delete(actorId, validKey) }
            throw e
        }
    }

    fun requireKey(key: String?): String {
        if (key.isNullOrBlank() || key.length > MAX_KEY_LENGTH) {
            throw ApiErrors.validation(
                listOf(FieldError("Idempotency-Key", "Idempotency-Key の見出しが必要です。", "The Idempotency-Key header is required.")),
            )
        }
        return key
    }

    /** 先の結果があればそれを返す。なければ、記録を作って null を返す。 */
    private fun replayOrBegin(
        actorId: String,
        key: String,
        operation: String,
        digest: String,
    ): StoredResponse? {
        repeat(2) {
            if (repository.tryBegin(actorId, key, operation, digest, clock.instant())) return null
            val record = repository.find(actorId, key) ?: return@repeat
            if (record.operation != operation || record.requestDigest != digest) {
                throw ApiErrors.validation(
                    listOf(
                        FieldError(
                            "Idempotency-Key",
                            "この冪等キーは、別の内容の操作に使われています。",
                            "This idempotency key was used for a different operation.",
                        ),
                    ),
                )
            }
            if (record.outcome == "done" && record.responseStatus != null && record.responseBody != null) {
                meters.counter("idempotency.reuse").increment()
                return StoredResponse(record.responseStatus, record.responseBody)
            }
            if (Duration.between(record.createdAt, clock.instant()) < IN_PROGRESS_LEASE) throw ApiErrors.requestInProgress()
            // 処理が途中で止まった古い記録は、引き継ぐ。
            repository.delete(actorId, key)
        }
        throw ApiErrors.requestInProgress()
    }

    /** 7 日を過ぎた記録を、日次で消す（RL7）。 */
    @Scheduled(cron = "0 30 3 * * *", zone = "Asia/Tokyo")
    fun cleanup() {
        repository.deleteOlderThan(clock.instant().minus(RETENTION))
    }

    companion object {
        val IN_PROGRESS_LEASE: Duration = Duration.ofSeconds(60)
        val RETENTION: Duration = Duration.ofDays(7)
        const val MAX_KEY_LENGTH = 200

        fun sha256(text: String): String =
            MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
