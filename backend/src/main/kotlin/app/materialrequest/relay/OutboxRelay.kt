package app.materialrequest.relay

import app.materialrequest.config.AppProperties
import app.materialrequest.domain.EventKind
import app.materialrequest.domain.OutboxEventRecord
import app.materialrequest.port.EventQueuePort
import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Profile
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DataSourceTransactionManager
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate
import javax.sql.DataSource

/**
 * 出来事の送信係。別の接続の溜まり（送信係の役割）で、取り出し（貸し出し）、送信（取引の外）、記録の
 * 3 つの短い取引を、1 秒ごとに行う。失敗は回数と次の送信の時刻を更新し、同じ申請の後続を止める（SC4、RL6）。
 */
@Component
@Profile("!migrate")
class OutboxRelay(
    @Qualifier("relayJdbcTemplate") private val jdbc: JdbcTemplate,
    @Qualifier("relayDataSource") dataSource: DataSource,
    private val queue: EventQueuePort,
    private val properties: AppProperties,
    private val meters: MeterRegistry,
) {
    private val log = LoggerFactory.getLogger(OutboxRelay::class.java)
    private val tx = TransactionTemplate(DataSourceTransactionManager(dataSource))

    init {
        Gauge
            .builder("outbox.unsent.count") { unsentStats().first }
            .description("未送信の出来事の数")
            .register(meters)
        Gauge
            .builder("outbox.unsent.oldest.age.seconds") { unsentStats().second }
            .description("最も古い未送信の出来事の経過時間（秒）")
            .register(meters)
    }

    @Scheduled(fixedDelayString = "\${app.relay.interval-ms:1000}")
    fun tick() {
        if (!properties.relay.enabled) return
        runCatching { runOnce() }.onFailure { log.error("outbox relay failed", it) }
    }

    /** 1 回分の送信。送った件数を返す。 */
    fun runOnce(): Int {
        val claimed = tx.execute { claim() }.orEmpty()
        var sent = 0
        claimed.forEach { event ->
            val published = runCatching { queue.publish(event) }
            if (published.isSuccess) {
                tx.execute { markSent(event) }
                sent++
            } else {
                log.warn("outbox publish failed: requestId={} sequence={}", event.requestId, event.sequence, published.exceptionOrNull())
                tx.execute { markFailed(event) }
            }
        }
        return sent
    }

    private fun claim(): List<OutboxEventRecord> {
        val events =
            jdbc.query(
                """
                SELECT e.event_id, e.request_id, e.sequence, e.kind, e.submission_round, e.actor_id, e.recipient_ids, e.occurred_at
                FROM outbox_delivery d JOIN outbox_event e ON e.event_id = d.event_id
                WHERE d.status = 'unsent' AND d.next_attempt_at <= now() AND (d.lease_until IS NULL OR d.lease_until < now())
                  AND NOT EXISTS (
                    SELECT 1 FROM outbox_event e2 JOIN outbox_delivery d2 ON d2.event_id = e2.event_id
                    WHERE e2.request_id = e.request_id AND e2.sequence < e.sequence AND d2.status <> 'sent')
                ORDER BY e.occurred_at, e.request_id, e.sequence LIMIT ? FOR UPDATE OF d SKIP LOCKED
                """.trimIndent(),
                { rs, _ ->
                    OutboxEventRecord(
                        rs.getObject("event_id", java.util.UUID::class.java),
                        rs.getObject("request_id", java.util.UUID::class.java),
                        rs.getInt("sequence"),
                        EventKind.entries.first { it.value == rs.getString("kind") },
                        rs.getInt("submission_round"),
                        rs.getString("actor_id"),
                        (rs.getArray("recipient_ids").array as Array<*>).map { it as String },
                        rs.getTimestamp("occurred_at").toInstant(),
                    )
                },
                properties.relay.batchSize,
            )
        events.forEach { event ->
            jdbc.update(
                "UPDATE outbox_delivery SET lease_until = now() + (? * interval '1 second') WHERE event_id = ?",
                properties.relay.leaseSeconds,
                event.eventId,
            )
        }
        return events
    }

    private fun markSent(event: OutboxEventRecord) {
        jdbc.update("UPDATE outbox_delivery SET status = 'sent', sent_at = now(), lease_until = NULL WHERE event_id = ?", event.eventId)
    }

    private fun markFailed(event: OutboxEventRecord) {
        jdbc.update(
            """
            UPDATE outbox_delivery SET attempts = attempts + 1, lease_until = NULL,
              next_attempt_at = now() + (LEAST(power(2, attempts + 1), ?) * interval '1 second')
            WHERE event_id = ?
            """.trimIndent(),
            properties.relay.maxBackoffSeconds,
            event.eventId,
        )
    }

    private fun unsentStats(): Pair<Double, Double> =
        runCatching {
            jdbc.queryForObject(
                """
                SELECT count(*), COALESCE(EXTRACT(EPOCH FROM now() - min(e.occurred_at)), 0)
                FROM outbox_delivery d JOIN outbox_event e ON e.event_id = d.event_id WHERE d.status = 'unsent'
                """.trimIndent(),
            ) { rs, _ -> rs.getDouble(1) to rs.getDouble(2) }
        }.getOrNull() ?: (Double.NaN to Double.NaN)
}
