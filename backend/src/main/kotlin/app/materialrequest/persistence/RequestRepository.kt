package app.materialrequest.persistence

import app.materialrequest.domain.DecisionResult
import app.materialrequest.domain.DecisionRow
import app.materialrequest.domain.LineRow
import app.materialrequest.domain.RequestRow
import app.materialrequest.domain.RequestStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Repository
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** 一覧の 1 行。 */
data class RequestSummaryRow(val request: RequestRow, val firstItemName: String, val lineCount: Int)

@Repository
class RequestRepository(private val jdbc: JdbcTemplate) {
    private val requestMapper =
        RowMapper { rs, _ ->
            RequestRow(
                requestId = rs.getObject("request_id", UUID::class.java),
                applicantId = rs.getString("applicant_id"),
                constructionNumber = rs.getString("construction_number"),
                desiredDeliveryDate = rs.getObject("desired_delivery_date", LocalDate::class.java),
                status = RequestStatus.fromValue(rs.getString("status")),
                version = rs.getInt("version"),
                submissionRound = rs.getInt("submission_round"),
                firstSubmittedAt = rs.getTimestamp("first_submitted_at").toInstant(),
                latestSubmittedAt = rs.getTimestamp("latest_submitted_at").toInstant(),
                approvedAt = rs.getTimestamp("approved_at")?.toInstant(),
                workflowId = rs.getObject("workflow_id", UUID::class.java),
                workflowName = rs.getString("workflow_name"),
            )
        }

    private val summaryMapper =
        RowMapper { rs, i ->
            RequestSummaryRow(requestMapper.mapRow(rs, i)!!, rs.getString("first_item_name") ?: "", rs.getInt("line_count"))
        }

    fun insertRequest(row: RequestRow) {
        jdbc.update(
            """
            INSERT INTO requests (request_id, applicant_id, construction_number, desired_delivery_date, status, version,
              submission_round, first_submitted_at, latest_submitted_at, approved_at, workflow_id, workflow_name)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            row.requestId,
            row.applicantId,
            row.constructionNumber,
            java.sql.Date.valueOf(row.desiredDeliveryDate),
            row.status.value,
            row.version,
            row.submissionRound,
            Timestamp.from(row.firstSubmittedAt),
            Timestamp.from(row.latestSubmittedAt),
            row.approvedAt?.let { Timestamp.from(it) },
            row.workflowId,
            row.workflowName,
        )
    }

    fun insertLines(
        requestId: UUID,
        lines: List<LineRow>,
    ) {
        jdbc.batchUpdate(
            "INSERT INTO request_lines (line_id, request_id, line_no, item_id, item_name, unit_name, quantity) VALUES (?, ?, ?, ?, ?, ?, ?)",
            lines,
            lines.size,
        ) { ps, line ->
            ps.setObject(1, UUID.randomUUID())
            ps.setObject(2, requestId)
            ps.setInt(3, line.lineNo)
            ps.setObject(4, line.itemId)
            ps.setString(5, line.itemName)
            ps.setString(6, line.unitName)
            ps.setBigDecimal(7, line.quantity)
        }
    }

    fun insertPendingDecisions(
        requestId: UUID,
        round: Int,
        approverIds: List<String>,
    ) {
        jdbc.batchUpdate(
            "INSERT INTO approval_decisions (decision_id, request_id, submission_round, approver_id, result) VALUES (?, ?, ?, ?, 'pending')",
            approverIds,
            approverIds.size,
        ) { ps, approverId ->
            ps.setObject(1, UUID.randomUUID())
            ps.setObject(2, requestId)
            ps.setInt(3, round)
            ps.setString(4, approverId)
        }
    }

    /** 承認のために、申請の行をロックして読む。 */
    fun lockRequest(requestId: UUID): RequestRow? =
        jdbc.query("SELECT * FROM requests WHERE request_id = ? FOR UPDATE", requestMapper, requestId).firstOrNull()

    fun findRequest(requestId: UUID): RequestRow? =
        jdbc.query("SELECT * FROM requests WHERE request_id = ?", requestMapper, requestId).firstOrNull()

    fun findLines(requestId: UUID): List<LineRow> =
        jdbc.query(
            "SELECT line_no, item_id, item_name, unit_name, quantity FROM request_lines WHERE request_id = ? ORDER BY line_no",
            { rs, _ ->
                LineRow(
                    rs.getInt("line_no"),
                    rs.getObject("item_id", UUID::class.java),
                    rs.getString("item_name"),
                    rs.getString("unit_name"),
                    rs.getBigDecimal("quantity"),
                )
            },
            requestId,
        )

    fun findDecisions(
        requestId: UUID,
        round: Int,
    ): List<DecisionRow> =
        jdbc.query(
            """
            SELECT approver_id, submission_round, result, reason, decided_at FROM approval_decisions
            WHERE request_id = ? AND submission_round = ? ORDER BY approver_id
            """.trimIndent(),
            { rs, _ ->
                DecisionRow(
                    rs.getString("approver_id"),
                    rs.getInt("submission_round"),
                    DecisionResult.fromValue(rs.getString("result")),
                    rs.getString("reason"),
                    rs.getTimestamp("decided_at")?.toInstant(),
                )
            },
            requestId,
            round,
        )

    /** 出来事の連番を、count 個、取る。最初の連番を返す。申請の行をロックしている取引の中で呼ぶ（SC4）。 */
    fun allocateEventSequences(
        requestId: UUID,
        count: Int,
    ): Int {
        val last =
            jdbc.queryForObject(
                "UPDATE requests SET event_seq = event_seq + ? WHERE request_id = ? RETURNING event_seq",
                Int::class.java,
                count,
                requestId,
            ) ?: error("申請が見つかりません")
        return last - count + 1
    }

    fun markApproved(
        requestId: UUID,
        round: Int,
        approverId: String,
        at: Instant,
    ): Boolean =
        jdbc.update(
            """
            UPDATE approval_decisions SET result = 'approved', decided_at = ?
            WHERE request_id = ? AND submission_round = ? AND approver_id = ? AND result = 'pending'
            """.trimIndent(),
            Timestamp.from(at),
            requestId,
            round,
            approverId,
        ) == 1

    fun bumpVersion(
        requestId: UUID,
        newStatus: RequestStatus,
        approvedAt: Instant?,
    ): Int =
        jdbc.queryForObject(
            "UPDATE requests SET version = version + 1, status = ?, approved_at = ? WHERE request_id = ? RETURNING version",
            Int::class.java,
            newStatus.value,
            approvedAt?.let { Timestamp.from(it) },
            requestId,
        ) ?: error("申請が見つかりません")

    /** 現在の提出の回で、最後に決定した承認者の識別子（変えた人）。 */
    fun latestDeciderId(
        requestId: UUID,
        round: Int,
    ): String? =
        jdbc
            .query(
                """
                SELECT approver_id FROM approval_decisions
                WHERE request_id = ? AND submission_round = ? AND decided_at IS NOT NULL
                ORDER BY decided_at DESC, approver_id LIMIT 1
                """.trimIndent(),
                { rs, _ -> rs.getString(1) },
                requestId,
                round,
            ).firstOrNull()

    fun countMine(
        applicantId: String,
        status: RequestStatus?,
    ): Int =
        jdbc.queryForObject(
            "SELECT count(*) FROM requests WHERE applicant_id = ? AND (?::text IS NULL OR status = ?)",
            Int::class.java,
            applicantId,
            status?.value,
            status?.value,
        ) ?: 0

    fun listMine(
        applicantId: String,
        status: RequestStatus?,
        limit: Int,
        offset: Int,
    ): List<RequestSummaryRow> =
        jdbc.query(
            """
            SELECT r.*, $FIRST_ITEM AS first_item_name, $LINE_COUNT AS line_count FROM requests r
            WHERE r.applicant_id = ? AND (?::text IS NULL OR r.status = ?)
            ORDER BY r.first_submitted_at DESC, r.request_id LIMIT ? OFFSET ?
            """.trimIndent(),
            summaryMapper,
            applicantId,
            status?.value,
            status?.value,
            limit,
            offset,
        )

    fun countPendingFor(approverId: String): Int =
        jdbc.queryForObject(
            """
            SELECT count(*) FROM requests r JOIN approval_decisions d
              ON d.request_id = r.request_id AND d.submission_round = r.submission_round
            WHERE d.approver_id = ? AND d.result = 'pending' AND r.status = 'pending'
            """.trimIndent(),
            Int::class.java,
            approverId,
        ) ?: 0

    fun listPendingFor(
        approverId: String,
        limit: Int,
        offset: Int,
    ): List<RequestSummaryRow> =
        jdbc.query(
            """
            SELECT r.*, $FIRST_ITEM AS first_item_name, $LINE_COUNT AS line_count FROM requests r JOIN approval_decisions d
              ON d.request_id = r.request_id AND d.submission_round = r.submission_round
            WHERE d.approver_id = ? AND d.result = 'pending' AND r.status = 'pending'
            ORDER BY r.desired_delivery_date, r.first_submitted_at, r.request_id LIMIT ? OFFSET ?
            """.trimIndent(),
            summaryMapper,
            approverId,
            limit,
            offset,
        )

    private companion object {
        const val FIRST_ITEM =
            "(SELECT l.item_name FROM request_lines l WHERE l.request_id = r.request_id ORDER BY l.line_no LIMIT 1)"
        const val LINE_COUNT = "(SELECT count(*) FROM request_lines l WHERE l.request_id = r.request_id)"
    }
}
