package app.materialrequest.item.service

import app.materialrequest.item.ItemErrors
import app.materialrequest.item.ItemStatus
import app.materialrequest.item.SearchHit
import app.materialrequest.item.toView
import app.materialrequest.item.ItemView
import app.materialrequest.item.search.CursorDirection
import app.materialrequest.item.search.CursorPosition
import app.materialrequest.item.search.ItemSearchPort
import app.materialrequest.item.search.SearchSpec
import app.materialrequest.item.search.totalPages

/** 検索の結果（応答の ItemPage）。nextCursor と prevCursor は、続きを探す方式の出発点（PD4）。 */
data class ItemSearchResult(
    val items: List<ItemView>,
    val page: Int,
    val totalPages: Int,
    val nextCursor: String?,
    val prevCursor: String?,
)

/** 状態の指定（BR10.8）。省略は active。 */
enum class StatusFilter(val value: String, val status: ItemStatus?) {
    ACTIVE("active", ItemStatus.ACTIVE),
    INACTIVE("inactive", ItemStatus.INACTIVE),
    ALL("all", null),
    ;

    companion object {
        fun fromValue(value: String?): StatusFilter? = if (value == null) ACTIVE else entries.firstOrNull { it.value == value }
    }
}

/**
 * 検索の入口（NFR 設計 PD1）。入力を検査し、畳み、検索の窓口へ渡す。
 * 窓口は、検索のサービスと、データベースの切り替えを持つ（ResilientItemSearch）。
 */
class ItemSearchService(
    private val port: ItemSearchPort,
    private val cursors: CursorCodec,
) {
    /**
     * @param page 文字列のまま受ける（整数でないときは 400）。省略は 1。
     * @throws app.materialrequest.domain.ApiException 400 validation
     */
    fun search(
        q: String?,
        category: String?,
        status: String?,
        page: String?,
        cursor: String?,
    ): ItemSearchResult {
        val trimmedQ = q?.trim().orEmpty()
        if (trimmedQ.codePointCount(0, trimmedQ.length) > MAX_Q) {
            throw ItemErrors.invalidQuery("q", "検索の文字は、100文字以内にしてください。", "The search text must be 100 characters or fewer.")
        }
        val trimmedCategory = category?.trim()?.takeIf { it.isNotEmpty() }
        if (trimmedCategory != null && trimmedCategory.codePointCount(0, trimmedCategory.length) > MAX_CATEGORY) {
            throw ItemErrors.invalidQuery("category", "種類は、50文字以内にしてください。", "The category must be 50 characters or fewer.")
        }
        val filter =
            StatusFilter.fromValue(status?.takeIf { it.isNotEmpty() })
                ?: throw ItemErrors.invalidQuery("status", "状態は、active、inactive、all のどれかにしてください。", "The status must be active, inactive or all.")
        val pageNo = parsePage(page)

        val words = Fold.words(trimmedQ)
        val categoryKey = trimmedCategory?.let { Fold.fold(it) }
        val fingerprint = fingerprint(words, categoryKey, filter)
        val position = cursor?.takeIf { it.isNotEmpty() }?.let { cursors.decode(it, fingerprint) }

        val result = port.search(SearchSpec(words, categoryKey, filter.status, pageNo, position))
        return toResult(result.hits, result.totalCount, result.hasNext, result.hasPrev, pageNo, fingerprint)
    }

    private fun toResult(
        hits: List<SearchHit>,
        totalCount: Long,
        hasNext: Boolean,
        hasPrev: Boolean,
        pageNo: Int,
        fingerprint: String,
    ): ItemSearchResult {
        val first = hits.firstOrNull()
        val last = hits.lastOrNull()
        val next = if (hasNext && last != null) cursors.encode(CursorPosition(last.nameKey, last.itemNo, CursorDirection.AFTER), fingerprint) else null
        val prev = if (hasPrev && first != null) cursors.encode(CursorPosition(first.nameKey, first.itemNo, CursorDirection.BEFORE), fingerprint) else null
        return ItemSearchResult(hits.map { it.toView() }, pageNo, totalPages(totalCount), next, prev)
    }

    private fun parsePage(page: String?): Int {
        if (page.isNullOrEmpty()) return 1
        val parsed = page.toIntOrNull()
        if (parsed == null || parsed < 1) {
            throw ItemErrors.invalidQuery("page", "page は、1 以上の整数にしてください。", "page must be an integer of 1 or more.")
        }
        return parsed
    }

    /** cursor を問い合わせに結びつける値（SD3）。 */
    private fun fingerprint(
        words: List<String>,
        categoryKey: String?,
        filter: StatusFilter,
    ): String = words.joinToString(" ") + "\u0000" + (categoryKey ?: "") + "\u0000" + filter.value

    companion object {
        const val MAX_Q = 100
        const val MAX_CATEGORY = 50
    }
}
