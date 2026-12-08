package app.materialrequest.persistence

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID

data class IdempotencyRecord(
    val actorId: String,
    val key: String,
    val operation: String,
    val requestId: UUID?,
    val outcome: String,
    val responseStatus: Int?,
    val requestDigest: String,
    val responseBody: String?,
    val createdAt: Instant,
)

@Repository
class IdempotencyRepository(private val jdbc: JdbcTemplate) {
    /** 記録を inProgress で作る。作れたら true、すでにあれば false。 */
    fun tryBegin(
        actorId: String,
        key: String,
        operation: String,
        digest: String,
        now: Instant,
    ): Boolean =
        jdbc.update(
            """
            INSERT INTO idempotency_records (actor_id, idempotency_key, operation, outcome, request_digest, created_at)
            VALUES (?, ?, ?, 'inProgress', ?, ?) ON CONFLICT (actor_id, idempotency_key) DO NOTHING
            """.trimIndent(),
            actorId,
            key,
            operation,
            digest,
            Timestamp.from(now),
        ) == 1

    fun find(
        actorId: String,
        key: String,
    ): IdempotencyRecord? =
        jdbc
            .query(
                "SELECT * FROM idempotency_records WHERE actor_id = ? AND idempotency_key = ?",
                { rs, _ ->
                    IdempotencyRecord(
                        rs.getString("actor_id"),
                        rs.getString("idempotency_key"),
                        rs.getString("operation"),
                        rs.getObject("request_id", UUID::class.java),
                        rs.getString("outcome"),
                        rs.getObject("response_status") as Int?,
                        rs.getString("request_digest"),
                        rs.getString("response_body"),
                        rs.getTimestamp("created_at").toInstant(),
                    )
                },
                actorId,
                key,
            ).firstOrNull()

    /** 処理の取引の中で、記録を done にする。 */
    fun markDone(
        actorId: String,
        key: String,
        requestId: UUID,
        responseStatus: Int,
        responseBody: String,
    ) {
        jdbc.update(
            """
            UPDATE idempotency_records SET outcome = 'done', request_id = ?, response_status = ?, response_body = ?
            WHERE actor_id = ? AND idempotency_key = ?
            """.trimIndent(),
            requestId,
            responseStatus,
            responseBody,
            actorId,
            key,
        )
    }

    /** 失敗したとき、または古い inProgress を引き継ぐとき、記録を消す。 */
    fun delete(
        actorId: String,
        key: String,
    ) {
        jdbc.update("DELETE FROM idempotency_records WHERE actor_id = ? AND idempotency_key = ?", actorId, key)
    }

    fun deleteOlderThan(threshold: Instant): Int =
        jdbc.update("DELETE FROM idempotency_records WHERE created_at < ?", Timestamp.from(threshold))
}
