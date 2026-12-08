package app.materialrequest.service

import app.materialrequest.domain.Actor
import app.materialrequest.domain.ApiErrors
import app.materialrequest.domain.ConflictInfo
import app.materialrequest.domain.DecisionResult
import app.materialrequest.domain.EventKind
import app.materialrequest.domain.FieldError
import app.materialrequest.domain.LineRow
import app.materialrequest.domain.OutboxEventRecord
import app.materialrequest.domain.RequestRow
import app.materialrequest.domain.RequestStatus
import app.materialrequest.persistence.IdempotencyRepository
import app.materialrequest.persistence.OutboxRepository
import app.materialrequest.persistence.RequestRepository
import app.materialrequest.port.ItemPort
import app.materialrequest.port.WorkflowPort
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock
import java.util.UUID

private fun ObjectMapper.responseBody(
    requestId: UUID,
    status: RequestStatus,
    version: Int,
): String = writeValueAsString(linkedMapOf("requestId" to requestId.toString(), "status" to status.value, "version" to version))

/** 申請の提出（BR1.x、BR2.x、BR3.1、BR3.2、BR8.2）。 */
@Service
class SubmitService(
    private val workflows: WorkflowPort,
    private val items: ItemPort,
    private val requests: RequestRepository,
    private val outbox: OutboxRepository,
    private val idempotencyRecords: IdempotencyRepository,
    private val idempotency: IdempotencyService,
    private val tx: TransactionTemplate,
    private val clock: Clock,
    private val mapper: ObjectMapper,
) {
    fun submit(
        actor: Actor,
        idempotencyKey: String?,
        input: SubmitInput,
    ): StoredResponse {
        idempotency.requireKey(idempotencyKey)
        val (valid, errors) = SubmitValidator.validate(input)
        val itemErrors = mutableListOf<FieldError>()
        var itemInfo = emptyMap<UUID, app.materialrequest.domain.ItemNameAndUnit>()
        if (valid != null) {
            itemInfo = items.getItemNames(valid.lines.map { it.itemId })
            valid.lines.forEachIndexed { index, line ->
                if (line.itemId !in itemInfo) {
                    itemErrors += FieldError("lines[$index].itemId", "物品が見つかりません。選び直してください。", "The item was not found. Select it again.")
                }
            }
        }
        if (valid == null || itemErrors.isNotEmpty()) throw ApiErrors.validation(errors + itemErrors)

        val digest = IdempotencyService.sha256(mapper.writeValueAsString(valid))
        return idempotency.execute(actor.employeeId, idempotencyKey, "submit", digest) {
            val workflow = workflows.getWorkflowForSubmission(valid.workflowId)
            if (!workflow.accepting) throw ApiErrors.workflowStopped()
            // 申請者自身は、承認者から除く。除いて 0 人なら、提出を拒否する。[BR2.4、BR2.5]
            val approvers = workflow.approverIds.filter { it != actor.employeeId }
            if (approvers.isEmpty()) {
                throw ApiErrors.validation(
                    listOf(
                        FieldError("workflowId", "このワークフローには、申請者以外の承認者がいません。", "This workflow has no approver other than the applicant."),
                    ),
                )
            }
            persist(actor, idempotencyKey!!, valid, workflow.workflowId, workflow.name, approvers, itemInfo)
        }
    }

    private fun persist(
        actor: Actor,
        key: String,
        valid: ValidSubmit,
        workflowId: String,
        workflowName: String,
        approvers: List<String>,
        itemInfo: Map<UUID, app.materialrequest.domain.ItemNameAndUnit>,
    ): StoredResponse =
        tx.execute {
            val requestId = UUID.randomUUID()
            val now = clock.instant()
            requests.insertRequest(
                RequestRow(
                    requestId,
                    actor.employeeId,
                    valid.constructionNumber,
                    valid.desiredDeliveryDate,
                    RequestStatus.PENDING,
                    version = 1,
                    submissionRound = 1,
                    firstSubmittedAt = now,
                    latestSubmittedAt = now,
                    approvedAt = null,
                    workflowId = UUID.fromString(workflowId),
                    workflowName = workflowName,
                ),
            )
            requests.insertLines(
                requestId,
                valid.lines.mapIndexed { index, line ->
                    val item = itemInfo.getValue(line.itemId)
                    LineRow(index + 1, line.itemId, item.name, item.unit, line.quantity)
                },
            )
            requests.insertPendingDecisions(requestId, 1, approvers)
            val sequence = requests.allocateEventSequences(requestId, 1)
            outbox.append(OutboxEventRecord(UUID.randomUUID(), requestId, sequence, EventKind.SUBMITTED, 1, actor.employeeId, approvers, now))
            val response = StoredResponse(201, mapper.responseBody(requestId, RequestStatus.PENDING, 1))
            idempotencyRecords.markDone(actor.employeeId, key, requestId, response.status, response.body)
            response
        } ?: error("取引が結果を返しませんでした")
}

/** 承認（BR4.1〜BR4.5、BR3.2、BR8.2）。 */
@Service
class ApproveService(
    private val requests: RequestRepository,
    private val outbox: OutboxRepository,
    private val idempotencyRecords: IdempotencyRepository,
    private val idempotency: IdempotencyService,
    private val tx: TransactionTemplate,
    private val clock: Clock,
    private val mapper: ObjectMapper,
) {
    fun approve(
        actor: Actor,
        requestId: UUID,
        ifMatch: String?,
        idempotencyKey: String?,
    ): StoredResponse {
        idempotency.requireKey(idempotencyKey)
        val expectedVersion = parseVersion(ifMatch)
        val digest = IdempotencyService.sha256("approve:$requestId")
        return idempotency.execute(actor.employeeId, idempotencyKey, "approve", digest) {
            tx.execute { applyApproval(actor, requestId, expectedVersion, idempotencyKey!!) } ?: error("取引が結果を返しませんでした")
        }
    }

    private fun applyApproval(
        actor: Actor,
        requestId: UUID,
        expectedVersion: Int,
        key: String,
    ): StoredResponse {
        val request = requests.lockRequest(requestId) ?: throw ApiErrors.notFound()
        val round = request.submissionRound
        val mine =
            requests.findDecisions(requestId, round).firstOrNull { it.approverId == actor.employeeId }
                ?: throw ApiErrors.forbidden() // [BR4.1]
        if (request.status != RequestStatus.PENDING || mine.result != DecisionResult.PENDING) {
            throw ApiErrors.conflict(ConflictInfo(request.status.value, requests.latestDeciderId(requestId, round)))
        }
        if (request.version != expectedVersion) throw ApiErrors.staleVersion()

        val now = clock.instant()
        check(requests.markApproved(requestId, round, actor.employeeId, now)) { "承認の決定を更新できませんでした" }
        val allApproved = requests.findDecisions(requestId, round).all { it.result == DecisionResult.APPROVED }
        val newStatus = if (allApproved) RequestStatus.APPROVED else RequestStatus.PENDING
        val newVersion = requests.bumpVersion(requestId, newStatus, if (allApproved) now else null)

        val firstSequence = requests.allocateEventSequences(requestId, if (allApproved) 2 else 1)
        outbox.append(OutboxEventRecord(UUID.randomUUID(), requestId, firstSequence, EventKind.APPROVED, round, actor.employeeId, emptyList(), now))
        if (allApproved) {
            outbox.append(
                OutboxEventRecord(
                    UUID.randomUUID(),
                    requestId,
                    firstSequence + 1,
                    EventKind.FULLY_APPROVED,
                    round,
                    actor.employeeId,
                    listOf(request.applicantId),
                    now,
                ),
            )
        }
        val response = StoredResponse(200, mapper.responseBody(requestId, newStatus, newVersion))
        idempotencyRecords.markDone(actor.employeeId, key, requestId, response.status, response.body)
        return response
    }

    /** If-Match は、`"3"`、`W/"3"`、`3` のどれでもよい。 */
    private fun parseVersion(ifMatch: String?): Int =
        ifMatch
            ?.trim()
            ?.removePrefix("W/")
            ?.trim('"')
            ?.toIntOrNull()
            ?: throw ApiErrors.validation(
                listOf(FieldError("If-Match", "If-Match の見出しに、版番号が必要です。", "The If-Match header with the version is required.")),
            )
}
