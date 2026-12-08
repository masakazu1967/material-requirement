package app.materialrequest.web

import app.materialrequest.config.AppProperties
import app.materialrequest.domain.Actor
import app.materialrequest.domain.ApiErrors
import app.materialrequest.domain.RequestStatus
import app.materialrequest.port.HrDirectoryPort
import app.materialrequest.port.ItemPort
import app.materialrequest.port.WorkflowPort
import app.materialrequest.service.ApproveService
import app.materialrequest.service.InternalReadService
import app.materialrequest.service.InternalRound
import app.materialrequest.service.MeInfo
import app.materialrequest.service.PageResult
import app.materialrequest.service.RequestQueryService
import app.materialrequest.service.StoredResponse
import app.materialrequest.service.SubmitInput
import app.materialrequest.service.SubmitLineInput
import app.materialrequest.service.SubmitService
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.MDC
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.stereotype.Component
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.math.BigDecimal
import java.util.UUID

/** 資格から、ログインした人を決める。人事の情報にいない人は、利用できない（403）（BR6.2、BR6.3）。 */
@Component
class ActorResolver(
    private val hr: HrDirectoryPort,
    private val properties: AppProperties,
) {
    fun resolve(jwt: Jwt): Actor {
        val employeeId = jwt.getClaimAsString(properties.auth.employeeIdClaim)?.takeIf { it.isNotBlank() } ?: throw ApiErrors.unauthenticated()
        MDC.put("employeeId", employeeId)
        return Actor(employeeId, hr.getEmployee(employeeId))
    }
}

data class LineDto(val itemId: String? = null, val quantity: BigDecimal? = null)

data class SubmitRequestDto(
    val constructionNumber: String? = null,
    val desiredDeliveryDate: String? = null,
    val workflowId: String? = null,
    val lines: List<LineDto>? = null,
) {
    fun toInput() = SubmitInput(constructionNumber, desiredDeliveryDate, workflowId, lines?.map { SubmitLineInput(it.itemId, it.quantity) })
}

private fun StoredResponse.toEntity(mapper: ObjectMapper): ResponseEntity<Any> {
    val tree = mapper.readTree(body)
    return ResponseEntity
        .status(status)
        .header(HttpHeaders.ETAG, "\"${tree.get("version").asText()}\"")
        .contentType(MediaType.APPLICATION_JSON)
        .body(tree)
}

private fun <T> PageResult<T>.toBody() = mapOf("items" to items, "page" to page, "totalPages" to totalPages)

@RestController
@RequestMapping("/v1")
class MeController(private val actors: ActorResolver, private val queries: RequestQueryService) {
    @GetMapping("/me")
    fun me(
        @AuthenticationPrincipal jwt: Jwt,
    ): MeInfo = queries.me(actors.resolve(jwt))
}

@RestController
@RequestMapping("/v1")
class RequestController(
    private val actors: ActorResolver,
    private val submit: SubmitService,
    private val queries: RequestQueryService,
    private val mapper: ObjectMapper,
) {
    @PostMapping("/requests")
    fun submit(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestHeader(name = "Idempotency-Key", required = false) key: String?,
        @RequestBody body: SubmitRequestDto,
    ): ResponseEntity<Any> = submit.submit(actors.resolve(jwt), key, body.toInput()).toEntity(mapper)

    @GetMapping("/requests")
    fun mine(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestParam(required = false) status: String?,
        @RequestParam(defaultValue = "1") page: Int,
    ): Map<String, Any> {
        val parsed =
            status?.let { s -> RequestStatus.entries.firstOrNull { it.value == s } ?: throw ApiErrors.validation(emptyList()) }
        return queries.listMine(actors.resolve(jwt), parsed, page.coerceAtLeast(1)).toBody()
    }

    @GetMapping("/requests/{requestId}")
    fun detail(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable requestId: String,
    ): ResponseEntity<Any> {
        val actor = actors.resolve(jwt)
        val detail = queries.detail(actor, parseId(requestId))
        return ResponseEntity.ok().header(HttpHeaders.ETAG, "\"${detail.version}\"").body(detail)
    }
}

@RestController
@RequestMapping("/v1")
class ApprovalController(
    private val actors: ActorResolver,
    private val approve: ApproveService,
    private val queries: RequestQueryService,
    private val mapper: ObjectMapper,
) {
    @GetMapping("/approvals")
    fun pending(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestParam(defaultValue = "1") page: Int,
    ): Map<String, Any> = queries.listPending(actors.resolve(jwt), page.coerceAtLeast(1)).toBody()

    @PostMapping("/requests/{requestId}/approve")
    fun approve(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable requestId: String,
        @RequestHeader(name = "If-Match", required = false) ifMatch: String?,
        @RequestHeader(name = "Idempotency-Key", required = false) key: String?,
    ): ResponseEntity<Any> = approve.approve(actors.resolve(jwt), parseId(requestId), ifMatch, key).toEntity(mapper)
}

@RestController
@RequestMapping("/v1")
class CatalogController(
    private val actors: ActorResolver,
    private val workflows: WorkflowPort,
    private val items: ItemPort,
    private val hr: HrDirectoryPort,
) {
    @GetMapping("/workflows")
    fun workflows(
        @AuthenticationPrincipal jwt: Jwt,
    ): List<Map<String, Any?>> {
        val actor = actors.resolve(jwt)
        return workflows.listAvailableWorkflows(actor.employee.departmentId).map { w ->
            val approverIds = workflows.getWorkflowForSubmission(w.workflowId).approverIds
            val names = hr.getEmployeeNames(approverIds)
            mapOf(
                "workflowId" to w.workflowId,
                "name" to w.name,
                "departmentId" to w.departmentId,
                "accepting" to w.accepting,
                "stopReason" to w.stopReason,
                "approverNames" to approverIds.mapNotNull { names[it] },
            )
        }
    }

    /** U1 は固定の数件のため、1 ページに収まる。U2 が検索と件数の区切りを完成させる。 */
    @GetMapping("/items")
    fun items(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestParam(required = false) q: String?,
        @RequestParam(required = false) category: String?,
        @RequestParam(defaultValue = "1") page: Int,
    ): Map<String, Any> {
        actors.resolve(jwt)
        val found = items.searchItems(q, category, page.coerceAtLeast(1))
        return mapOf(
            "items" to
                found.map {
                    mapOf(
                        "itemId" to it.itemId.toString(),
                        "name" to it.name,
                        "category" to it.category,
                        "unit" to it.unit,
                        "identifier" to it.itemId.toString().takeLast(8),
                    )
                },
            "page" to page.coerceAtLeast(1),
            "totalPages" to 1,
        )
    }
}

/** 申請の中身を読む窓口（契約 C2）。サーバーの内側からだけ（役割 Internal.Read の資格）（BR9.1）。 */
@RestController
@RequestMapping("/internal/v1")
class InternalController(private val reader: InternalReadService) {
    @GetMapping("/requests/{requestId}/rounds/{submissionRound}")
    fun round(
        @PathVariable requestId: String,
        @PathVariable submissionRound: Int,
    ): InternalRound = reader.readRound(parseId(requestId), submissionRound)
}

/** 識別子は UUID。形が違うものは、存在しないものとして 404 にする（NFR5.6）。 */
private fun parseId(raw: String): UUID = runCatching { UUID.fromString(raw) }.getOrNull() ?: throw ApiErrors.notFound()
