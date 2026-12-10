package app.materialrequest.item.adapter

import app.materialrequest.domain.ItemInfo
import app.materialrequest.domain.ItemNameAndUnit
import app.materialrequest.item.persistence.ItemRepository
import app.materialrequest.item.service.ItemSearchService
import app.materialrequest.port.ItemPort
import java.util.UUID

/**
 * 物品の窓口（契約 C4）の実装（BR10.13）。U1 の固定の物品の実装（DbItemAdapter）を置き換えた。
 * searchItems は、使用中の物品だけを、画面 8 と同じ並びと区切りで返す。
 * getItemNames は、指定された物品のすべて（使用停止も含む）について、データベースの今の値で、名前、単位、状態を返す。
 * 見つからない識別子は、結果に含まれない（U1 の窓口の形のまま）。
 */
class ItemPortAdapter(
    private val search: ItemSearchService,
    private val items: ItemRepository,
) : ItemPort {
    override fun searchItems(
        q: String?,
        category: String?,
        page: Int,
    ): List<ItemInfo> =
        search.search(q, category, "active", page.coerceAtLeast(1).toString(), null).items.map {
            ItemInfo(UUID.fromString(it.itemId), it.name, it.category, it.unit, it.status)
        }

    override fun getItemNames(itemIds: Collection<UUID>): Map<UUID, ItemNameAndUnit> = items.findNames(itemIds)
}
