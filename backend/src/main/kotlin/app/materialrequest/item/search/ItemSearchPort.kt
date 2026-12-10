package app.materialrequest.item.search

import app.materialrequest.item.ItemStatus
import app.materialrequest.item.SearchHit

enum class CursorDirection { AFTER, BEFORE }

/** cursor が指す位置。並びの値の組（nameKey、itemNo）で、どちらの方式でも通用する（RL2）。 */
data class CursorPosition(val nameKey: String, val itemNo: Long, val direction: CursorDirection)

const val PAGE_SIZE = 20

/**
 * 検索の条件。words は畳んだ語（すべてを含む）、categoryKey は畳んだ種類、status が null のときは「すべて」。
 * cursor があるときは、page より優先する（SD3）。
 */
data class SearchSpec(
    val words: List<String>,
    val categoryKey: String?,
    val status: ItemStatus?,
    val page: Int,
    val cursor: CursorPosition? = null,
    val pageSize: Int = PAGE_SIZE,
)

/** 検索の結果の 1 ページ。hits は、画面に出す順（nameKey、itemNo の昇順）。 */
data class SearchPage(
    val hits: List<SearchHit>,
    val totalCount: Long,
    val hasNext: Boolean,
    val hasPrev: Boolean,
)

/** 検索の窓口（NFR 設計 PD1）。実装は、検索のサービスと、データベースの 2 つ。並びと区切りは同じ。 */
interface ItemSearchPort {
    /** 方式の名前（指標とログの区別）。 */
    val backend: String

    fun search(spec: SearchSpec): SearchPage
}

/** 検索のサービスが使えない（接続の失敗、時間切れ、5xx、索引がない）。切り替えと遮断の対象になる。 */
open class SearchUnavailableException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

/** 1 回の呼び出しの時間切れ。 */
class SearchTimeoutException(message: String, cause: Throwable? = null) : SearchUnavailableException(message, cause)

/** 深いページの連鎖の全体の時間切れ。検索のサービスの健康とは関係がないため、遮断の失敗に数えない（PD4）。 */
class DeepPageTimeoutException(message: String) : RuntimeException(message)

fun totalPages(
    totalCount: Long,
    pageSize: Int = PAGE_SIZE,
): Int = ((totalCount + pageSize - 1) / pageSize).toInt()
