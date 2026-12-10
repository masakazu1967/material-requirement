package app.materialrequest.item.persistence

import org.springframework.jdbc.core.JdbcTemplate
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID

/** 検索への反映待ちの 1 件。 */
data class PendingEntry(
    val seq: Long,
    val itemId: UUID,
    val version: Int,
    val operation: String,
    val attempts: Int,
    val createdAt: Instant,
)

data class PendingStats(val pending: Long, val failed: Long)

/**
 * 反映待ちの記録（item_index_pending。V5）。業務の側は、物品と同じ取引で追加する。
 * 反映の処理は、送信係の役割の接続で、行のロック（スキップして読む）で読む（RL3）。
 */
class IndexPendingRepository(private val jdbc: JdbcTemplate) {
    fun add(
        itemId: UUID,
        version: Int,
    ) {
        jdbc.update("INSERT INTO item_index_pending (item_id, version, operation) VALUES (?, ?, 'upsert')", itemId, version)
    }

    /** 反映の時期が来た記録を、通し番号の順に、行を押さえて読む。取引の中で呼ぶ。他のインスタンスが持つ行は飛ばす。 */
    fun lockDue(limit: Int): List<PendingEntry> =
        jdbc.query(
            """
            SELECT seq, item_id, version, operation, attempts, created_at FROM item_index_pending
            WHERE status = 'pending' AND next_attempt_at <= now()
            ORDER BY seq LIMIT ? FOR UPDATE SKIP LOCKED
            """.trimIndent(),
            { rs, _ ->
                PendingEntry(
                    rs.getLong("seq"),
                    rs.getObject("item_id", UUID::class.java),
                    rs.getInt("version"),
                    rs.getString("operation"),
                    rs.getInt("attempts"),
                    rs.getTimestamp("created_at").toInstant(),
                )
            },
            limit,
        )

    @Suppress("SpreadOperator") // JdbcTemplate の可変長の引数。1 回の反映の件数だけ
    fun delete(seqs: Collection<Long>) {
        if (seqs.isEmpty()) return
        jdbc.update("DELETE FROM item_index_pending WHERE seq IN (${seqs.joinToString(",") { "?" }})", *seqs.toTypedArray())
    }

    /** 個別の拒否: 試行を数え、次の試行の日時を決める。上限を超えたら failed にする（NFR3.6）。 */
    fun recordRejection(
        seq: Long,
        nextAttemptAt: Instant,
        failed: Boolean,
    ) {
        jdbc.update(
            "UPDATE item_index_pending SET attempts = attempts + 1, next_attempt_at = ?, status = ? WHERE seq = ?",
            Timestamp.from(nextAttemptAt),
            if (failed) "failed" else "pending",
            seq,
        )
    }

    fun stats(): PendingStats {
        var pending = 0L
        var failed = 0L
        jdbc.query("SELECT status, count(*) AS n FROM item_index_pending GROUP BY status") { rs ->
            if (rs.getString("status") == "failed") failed = rs.getLong("n") else pending = rs.getLong("n")
        }
        return PendingStats(pending, failed)
    }

    /** 全件の作り直しの開始の位置（SC5）。 */
    fun maxSeq(): Long = jdbc.queryForObject("SELECT COALESCE(max(seq), 0) FROM item_index_pending", Long::class.java) ?: 0

    /** 運用の手順: failed を pending に戻して、再反映する。 */
    fun requeueFailed(): Int = jdbc.update("UPDATE item_index_pending SET status = 'pending', attempts = 0, next_attempt_at = now() WHERE status = 'failed'")
}
