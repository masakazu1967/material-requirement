package app.materialrequest.item.web

import app.materialrequest.config.AppProperties
import app.materialrequest.domain.ApiErrors
import app.materialrequest.domain.ApiException
import app.materialrequest.domain.EmployeeNotFoundException
import app.materialrequest.domain.FieldError
import app.materialrequest.item.Item
import app.materialrequest.item.ItemErrors
import app.materialrequest.item.ItemInput
import app.materialrequest.item.ItemMetrics
import app.materialrequest.item.ItemView
import app.materialrequest.item.service.ItemOptions
import app.materialrequest.item.service.ItemSearchResult
import app.materialrequest.item.service.ItemSearchService
import app.materialrequest.item.service.ItemService
import app.materialrequest.item.service.RateLimiter
import app.materialrequest.item.toView
import app.materialrequest.web.ActorResolver
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.net.URI
import java.time.Duration
import java.util.UUID

/** 登録・更新の本文。契約の ItemInput に、status（更新）と confirmDuplicate（登録）を足したもの。 */
data class ItemRequestDto(
    val name: String? = null,
    val category: String? = null,
    val unit: String? = null,
    val status: String? = null,
    val confirmDuplicate: Boolean? = null,
) {
    fun toInput() = ItemInput(name, category, unit, status, confirmDuplicate == true)
}

/** 検索の応答。契約の ItemPage に、続きを探す方式の cursor を足したもの。 */
data class ItemPageResponse(
    val items: List<ItemView>,
    val page: Int,
    val totalPages: Int,
    val nextCursor: String?,
    val prevCursor: String?,
)

/**
 * 物品の経路（契約 C1 の /items）。すべて、入り口で資格を検証する（SD1）。
 * 登録と更新は、人事の情報の窓口で従業員を確かめる（読めないときは 503）。検索と取得と選択肢は、人事の情報を読まない。
 */
@RestController
@RequestMapping("/v1/items")
class ItemController(
    private val actors: ActorResolver,
    private val items: ItemService,
    private val search: ItemSearchService,
    private val limiter: RateLimiter,
    private val metrics: ItemMetrics,
    private val properties: AppProperties,
) {
    @GetMapping
    fun search(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestParam(required = false) q: String?,
        @RequestParam(required = false) category: String?,
        @RequestParam(required = false) status: String?,
        @RequestParam(required = false) page: String?,
        @RequestParam(required = false) cursor: String?,
    ): ItemPageResponse =
        measured("search") {
            val userId = employeeIdOf(jwt)
            limiter.tryAcquire(userId)?.let {
                metrics.rateLimited.increment()
                throw ItemErrors.rateLimited(it)
            }
            val result: ItemSearchResult = search.search(q, category, status, page, cursor)
            metrics.searchResultCount(result.items.size.toLong())
            ItemPageResponse(result.items, result.page, result.totalPages, result.nextCursor, result.prevCursor)
        }

    @GetMapping("/options")
    fun options(
        @AuthenticationPrincipal jwt: Jwt,
    ): ItemOptions =
        measured("options") {
            employeeIdOf(jwt)
            items.options()
        }

    @GetMapping("/{itemId}")
    fun get(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable itemId: String,
    ): ResponseEntity<ItemView> =
        measured("get") {
            employeeIdOf(jwt)
            etagged(HttpStatus.OK, items.get(parseId(itemId)))
        }

    @PostMapping
    fun register(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestBody body: ItemRequestDto,
    ): ResponseEntity<ItemView> =
        measured("register") {
            val created = items.register(actors.resolve(jwt), body.toInput())
            etagged(HttpStatus.CREATED, created, URI.create("/v1/items/${created.itemId}"))
        }

    @PutMapping("/{itemId}")
    fun update(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable itemId: String,
        @RequestHeader(name = "If-Match", required = false) ifMatch: String?,
        @RequestBody body: ItemRequestDto,
    ): ResponseEntity<ItemView> =
        measured("update") {
            val actor = actors.resolve(jwt)
            val expected = parseVersion(ifMatch)
            etagged(HttpStatus.OK, items.update(actor, parseId(itemId), expected, body.toInput()))
        }

    private fun etagged(
        status: HttpStatus,
        item: Item,
        location: URI? = null,
    ): ResponseEntity<ItemView> {
        val builder = ResponseEntity.status(status).header(HttpHeaders.ETAG, "\"${item.version}\"")
        location?.let { builder.location(it) }
        return builder.body(item.toView())
    }

    /** 資格の利用者の識別子（人事の情報は読まない）。 */
    private fun employeeIdOf(jwt: Jwt): String =
        jwt.getClaimAsString(properties.auth.employeeIdClaim)?.takeIf { it.isNotBlank() } ?: throw ApiErrors.unauthenticated()

    /** 識別子は UUID。形が違うものは、存在しないものとして 404 にする。 */
    private fun parseId(raw: String): UUID = runCatching { UUID.fromString(raw) }.getOrNull() ?: throw ItemErrors.notFound()

    /** If-Match は、`"3"`、`W/"3"`、`3` のどれでもよい。 */
    private fun parseVersion(ifMatch: String?): Int =
        ifMatch?.trim()?.removePrefix("W/")?.trim('"')?.toIntOrNull()?.takeIf { it >= 1 }
            ?: throw ApiErrors.validation(
                listOf(FieldError("If-Match", "If-Match の見出しに、版番号が必要です。", "The If-Match header with the version is required.")),
            )

    /** 呼び出しの種類と結果の区分ごとに、応答時間を数値にする（OB1）。検索の文字は、数値にもログにも残さない。 */
    @Suppress("TooGenericExceptionCaught")
    private inline fun <T> measured(
        kind: String,
        block: () -> T,
    ): T {
        val start = System.nanoTime()
        var outcome = "success"
        try {
            return block()
        } catch (e: ApiException) {
            outcome = if (e.status >= SERVER_ERROR) "server_error" else "client_error"
            throw e
        } catch (e: EmployeeNotFoundException) {
            outcome = "client_error"
            throw e
        } catch (e: Exception) {
            outcome = "server_error"
            throw e
        } finally {
            metrics.request(kind, outcome, Duration.ofNanos(System.nanoTime() - start))
        }
    }

    private companion object {
        const val SERVER_ERROR = 500
    }
}
