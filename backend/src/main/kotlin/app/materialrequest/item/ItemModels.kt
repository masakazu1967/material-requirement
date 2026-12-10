package app.materialrequest.item

import app.materialrequest.domain.ApiException
import app.materialrequest.domain.FieldError
import java.time.Instant
import java.util.UUID

/** 物品の状態（BR10.8）。使用中と使用停止の 2 つ。削除はしない。 */
enum class ItemStatus(val value: String) {
    ACTIVE("active"),
    INACTIVE("inactive"),
    ;

    companion object {
        fun fromValue(value: String): ItemStatus? = entries.firstOrNull { it.value == value }
    }
}

/** データベース（正）の物品 1 件（entities.md の Item）。 */
data class Item(
    val itemId: UUID,
    val itemNo: Long,
    val name: String,
    val nameKey: String,
    val category: String,
    val categoryKey: String,
    val unit: String,
    val status: ItemStatus,
    val version: Int,
    val createdAt: Instant,
    val createdBy: String,
    val updatedAt: Instant,
    val updatedBy: String,
)

/** 検索の結果の 1 件。検索のサービスと、データベースの、どちらからも同じ形で返す。nameKey は cursor を作るために持つ。 */
data class SearchHit(
    val itemId: UUID,
    val itemNo: Long,
    val name: String,
    val nameKey: String,
    val category: String,
    val unit: String,
    val status: ItemStatus,
    val version: Int,
)

/** 応答に載せる物品。identifier は、同名の物品を見分ける表示で、物品番号を入れる（契約の追加）。 */
data class ItemView(
    val itemId: String,
    val itemNo: Long,
    val identifier: String,
    val name: String,
    val category: String,
    val unit: String,
    val status: String,
    val version: Int,
)

fun Item.toView() = ItemView(itemId.toString(), itemNo, itemNo.toString(), name, category, unit, status.value, version)

fun SearchHit.toView() = ItemView(itemId.toString(), itemNo, itemNo.toString(), name, category, unit, status.value, version)

/** 登録・更新の入力（検査の前）。 */
data class ItemInput(
    val name: String?,
    val category: String?,
    val unit: String?,
    val status: String?,
    val confirmDuplicate: Boolean = false,
)

/** 登録・更新の入力の検査の結果（前後の空白を除いたあと）。 */
data class ValidItemInput(val name: String, val category: String, val unit: String, val status: ItemStatus?)

object ItemErrors {
    fun duplicate(duplicates: List<ItemView>) =
        ApiException(
            409,
            "duplicate-item",
            "同じ名前と種類の物品が、すでにあります。",
            "An item with the same name and category already exists.",
            extras = mapOf("duplicates" to duplicates),
        )

    fun notFound() = ApiException(404, "item-not-found", "物品が見つかりません。", "The item was not found.")

    fun staleVersion() =
        ApiException(
            412,
            "stale-version",
            "ほかの人が先に更新しました。最新の内容を読み直して、もう一度操作してください。",
            "Someone else updated this item first. Reload and try again.",
        )

    fun rateLimited(retryAfterSeconds: Int) =
        ApiException(
            429,
            "rate-limited",
            "検索の回数が多すぎます。少し待ってからもう一度お試しください。",
            "Too many searches. Please wait a moment and try again.",
            retryAfterSeconds = retryAfterSeconds,
        )

    fun invalidQuery(
        field: String,
        ja: String,
        en: String,
    ) = ApiException(400, "validation", "入力に誤りがあります。", "The input is invalid.", listOf(FieldError(field, ja, en)))
}
