package app.materialrequest.persistence

import app.materialrequest.domain.OutboxEventRecord
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.sql.Timestamp

/** 出来事の保存（追加のみ）。業務の取引の中で呼ぶ（BR8.2、SD11）。 */
@Repository
class OutboxRepository(private val jdbc: JdbcTemplate) {
    fun append(event: OutboxEventRecord) {
        jdbc.update(
            """
            INSERT INTO outbox_event (event_id, request_id, sequence, kind, submission_round, actor_id, recipient_ids, occurred_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
        ) { ps ->
            ps.setObject(1, event.eventId)
            ps.setObject(2, event.requestId)
            ps.setInt(3, event.sequence)
            ps.setString(4, event.kind.value)
            ps.setInt(5, event.submissionRound)
            ps.setString(6, event.actorId)
            ps.setArray(7, ps.connection.createArrayOf("text", event.recipientIds.toTypedArray()))
            ps.setTimestamp(8, Timestamp.from(event.occurredAt))
        }
        jdbc.update(
            "INSERT INTO outbox_delivery (event_id, status, attempts, next_attempt_at) VALUES (?, 'unsent', 0, ?)",
            event.eventId,
            Timestamp.from(event.occurredAt),
        )
    }
}
