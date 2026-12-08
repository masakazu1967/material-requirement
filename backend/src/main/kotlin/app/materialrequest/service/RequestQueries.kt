package app.materialrequest.service

import app.materialrequest.config.AppProperties
import app.materialrequest.domain.Actor
import app.materialrequest.domain.ApiErrors
import app.materialrequest.domain.RequestStatus
import app.materialrequest.domain.Role
import app.materialrequest.persistence.RequestRepository
import app.materialrequest.persistence.RequestSummaryRow
import app.materialrequest.port.HrDirectoryPort
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

data class PageResult<T>(val items: List<T>, val page: Int, val totalPages: Int)

data class MyRequestItem(
    val requestId: String,
    val submittedAt: Instant,
    val constructionNumber: String,
    val firstItemName: String,
    val lineCount: Int,
    val desiredDeliveryDate: LocalDate,
    val status: String,
)

data class ApprovalItem(
    val requestId: String,
    val etag: String,
    val applicantName: String?,
    val constructionNumber: String,
    val firstItemName: String,
    val lineCount: Int,
    val desiredDeliveryDate: LocalDate,
)

data class DetailLine(val itemName: String, val unitName: String, val quantity: BigDecimal)

data class DetailDecision(val approverName: String?, val result: String, val reason: String?, val decidedAt: Instant?)

data class RequestDetail(
    val requestId: String,
    val status: String,
    val version: String,
    val submissionRound: Int,
    val applicantName: String?,
    val constructionNumber: String,
    val desiredDeliveryDate: LocalDate,
    val workflowName: String,
    val lines: List<DetailLine>,
    val decisions: List<DetailDecision>,
)

data class MeInfo(val employeeId: String, val name: String, val departmentId: String, val roles: List<String>)

/** 一覧と内容。氏名は、人事の情報を並行に読む。読めないときは、操作を中止する（503）（BR5.x、PD1）。 */
@Service
class RequestQueryService(
    private val requests: RequestRepository,
    private val hr: HrDirectoryPort,
    private val jdbc: JdbcTemplate,
    private val properties: AppProperties,
) {
    fun me(actor: Actor): MeInfo {
        val roles = mutableListOf<String>()
        val isApprover =
            jdbc.queryForObject(
                "SELECT count(*) FROM workflow_approvers WHERE employee_id = ?",
                Int::class.java,
                actor.employeeId,
            )!! > 0
        if (isApprover) roles += Role.APPROVER.value
        if (actor.employeeId in properties.adminEmployeeIds) roles += Role.ADMIN.value
        return MeInfo(actor.employeeId, actor.employee.name, actor.employee.departmentId, roles)
    }

    fun listMine(
        actor: Actor,
        status: RequestStatus?,
        page: Int,
    ): PageResult<MyRequestItem> {
        val total = requests.countMine(actor.employeeId, status)
        val rows = requests.listMine(actor.employeeId, status, PAGE_SIZE, offset(page))
        return PageResult(rows.map { it.toMine() }, page, totalPages(total))
    }

    fun listPending(
        actor: Actor,
        page: Int,
    ): PageResult<ApprovalItem> {
        val total = requests.countPendingFor(actor.employeeId)
        val rows = requests.listPendingFor(actor.employeeId, PAGE_SIZE, offset(page))
        val names = hr.getEmployeeNames(rows.map { it.request.applicantId }.distinct())
        return PageResult(rows.map { it.toApproval(names[it.request.applicantId]) }, page, totalPages(total))
    }

    fun detail(
        actor: Actor,
        requestId: UUID,
    ): RequestDetail {
        val request = requests.findRequest(requestId) ?: throw ApiErrors.notFound()
        val decisions = requests.findDecisions(requestId, request.submissionRound)
        val allowed = request.applicantId == actor.employeeId || decisions.any { it.approverId == actor.employeeId }
        if (!allowed) throw ApiErrors.forbidden() // [BR5.3]
        val names = hr.getEmployeeNames((decisions.map { it.approverId } + request.applicantId).distinct())
        return RequestDetail(
            requestId = request.requestId.toString(),
            status = request.status.value,
            version = request.version.toString(),
            submissionRound = request.submissionRound,
            applicantName = names[request.applicantId],
            constructionNumber = request.constructionNumber,
            desiredDeliveryDate = request.desiredDeliveryDate,
            workflowName = request.workflowName,
            lines = requests.findLines(requestId).map { DetailLine(it.itemName, it.unitName, it.quantity) },
            decisions = decisions.map { DetailDecision(names[it.approverId], it.result.value, it.reason, it.decidedAt) },
        )
    }

    private fun RequestSummaryRow.toMine() =
        MyRequestItem(
            request.requestId.toString(),
            request.firstSubmittedAt,
            request.constructionNumber,
            firstItemName,
            lineCount,
            request.desiredDeliveryDate,
            request.status.value,
        )

    private fun RequestSummaryRow.toApproval(applicantName: String?) =
        ApprovalItem(
            request.requestId.toString(),
            request.version.toString(),
            applicantName,
            request.constructionNumber,
            firstItemName,
            lineCount,
            request.desiredDeliveryDate,
        )

    private fun offset(page: Int) = (page.coerceAtLeast(1) - 1) * PAGE_SIZE

    private fun totalPages(total: Int) = (total + PAGE_SIZE - 1) / PAGE_SIZE

    companion object {
        const val PAGE_SIZE = 20
    }
}

data class InternalLine(val itemName: String, val unitName: String, val quantity: BigDecimal)

data class InternalDecision(val approverId: String, val result: String, val reason: String?, val decidedAt: Instant?)

data class InternalRound(
    val requestId: String,
    val submissionRound: Int,
    val applicantId: String,
    val constructionNumber: String,
    val desiredDeliveryDate: LocalDate,
    val workflowName: String,
    val lines: List<InternalLine>,
    val decisions: List<InternalDecision>,
)

/** 申請の中身を読む窓口（契約 C2）。識別子だけを返し、状態は変えない（BR9.1）。 */
@Service
class InternalReadService(private val requests: RequestRepository) {
    fun readRound(
        requestId: UUID,
        round: Int,
    ): InternalRound {
        val request = requests.findRequest(requestId) ?: throw ApiErrors.notFound()
        // U1 の回は 1 だけ。再提出で回が増えたときの、前の回の保管は U4 が足す。
        if (round != request.submissionRound) throw ApiErrors.notFound()
        return InternalRound(
            request.requestId.toString(),
            round,
            request.applicantId,
            request.constructionNumber,
            request.desiredDeliveryDate,
            request.workflowName,
            requests.findLines(requestId).map { InternalLine(it.itemName, it.unitName, it.quantity) },
            requests.findDecisions(requestId, round).map { InternalDecision(it.approverId, it.result.value, it.reason, it.decidedAt) },
        )
    }
}
