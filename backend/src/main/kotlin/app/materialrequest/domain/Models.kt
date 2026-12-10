package app.materialrequest.domain

import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** 申請の状態。U1 が使うのは pending と approved だけ（BR3.3）。 */
enum class RequestStatus(val value: String) {
    PENDING("pending"),
    APPROVED("approved"),
    RETURNED("returned"),
    WITHDRAWN("withdrawn"),
    ;

    companion object {
        fun fromValue(value: String): RequestStatus =
            entries.firstOrNull { it.value == value } ?: error("未知の状態: $value")
    }
}

enum class DecisionResult(val value: String) {
    PENDING("pending"),
    APPROVED("approved"),
    RETURNED("returned"),
    ;

    companion object {
        fun fromValue(value: String): DecisionResult =
            entries.firstOrNull { it.value == value } ?: error("未知の結果: $value")
    }
}

/** 出来事の種類は 6 つに限る。U1 が出すのは submitted、approved、fullyApproved（BR8.1）。 */
enum class EventKind(val value: String) {
    SUBMITTED("submitted"),
    RESUBMITTED("resubmitted"),
    APPROVED("approved"),
    RETURNED("returned"),
    FULLY_APPROVED("fullyApproved"),
    WITHDRAWN("withdrawn"),
}

/** 人事の情報から読んだ従業員。このサービスのデータベースには保存しない（SD10）。 */
data class Employee(
    val employeeId: String,
    val name: String,
    val departmentId: String,
    val email: String? = null,
    val chatId: String? = null,
)

data class WorkflowSummary(
    val workflowId: String,
    val name: String,
    val departmentId: String,
    val accepting: Boolean,
    val stopReason: String? = null,
)

data class WorkflowForSubmission(
    val workflowId: String,
    val name: String,
    val accepting: Boolean,
    val approverIds: List<String>,
)

data class ItemInfo(
    val itemId: UUID,
    val name: String,
    val category: String,
    val unit: String,
    /** active（使用中）か inactive（使用停止）。searchItems は使用中だけを返す（BR10.13）。 */
    val status: String = "active",
)

/** 提出のときに、明細へ写す名前と単位。status は、使用停止の判定のために U4 が使う（BR10.13）。 */
data class ItemNameAndUnit(val name: String, val unit: String, val status: String = "active")

data class RequestRow(
    val requestId: UUID,
    val applicantId: String,
    val constructionNumber: String,
    val desiredDeliveryDate: LocalDate,
    val status: RequestStatus,
    val version: Int,
    val submissionRound: Int,
    val firstSubmittedAt: Instant,
    val latestSubmittedAt: Instant,
    val approvedAt: Instant?,
    val workflowId: UUID,
    val workflowName: String,
)

data class LineRow(
    val lineNo: Int,
    val itemId: UUID,
    val itemName: String,
    val unitName: String,
    val quantity: BigDecimal,
)

data class DecisionRow(
    val approverId: String,
    val submissionRound: Int,
    val result: DecisionResult,
    val reason: String?,
    val decidedAt: Instant?,
)

/** 出来事。氏名、メールアドレス、チャットの識別子、理由、物品名などの中身は含めない（BR8.1）。 */
data class OutboxEventRecord(
    val eventId: UUID,
    val requestId: UUID,
    val sequence: Int,
    val kind: EventKind,
    val submissionRound: Int,
    val actorId: String,
    val recipientIds: List<String>,
    val occurredAt: Instant,
)

/** ログインした人。 */
data class Actor(val employeeId: String, val employee: Employee)

enum class Role(val value: String) { APPROVER("approver"), ADMIN("admin") }
