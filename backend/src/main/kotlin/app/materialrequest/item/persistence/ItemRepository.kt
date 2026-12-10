package app.materialrequest.item.persistence

import app.materialrequest.domain.ItemNameAndUnit
import app.materialrequest.item.Item
import app.materialrequest.item.ItemStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Repository
import java.sql.ResultSet
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID

/** 物品（正）の保存と読み取り。検索の仕組みの値ではなく、ここの値で判定する（SD6、BR10.7）。 */
@Repository
class ItemRepository(private val jdbc: JdbcTemplate) {
    private val mapper = RowMapper { rs, _ -> rs.toItem() }

    fun findById(itemId: UUID): Item? = jdbc.query("SELECT * FROM items WHERE item_id = ?", mapper, itemId).firstOrNull()

    /** 更新のために行を押さえる（同じ物品の同時の更新を、順に並べる）。取引の中で呼ぶ。 */
    fun lockById(itemId: UUID): Item? = jdbc.query("SELECT * FROM items WHERE item_id = ? FOR UPDATE", mapper, itemId).firstOrNull()

    /**
     * 同名の確認の同時実行の保証（機能の設計からの持ち越しの決定）: 名前と種類の組に対する勧告ロック。
     * 取引の終わりまで保持するので、同じ組の登録は順に並び、2 つ目は、1 つ目の保存を見て、同名の確認になる（BR10.5）。
     */
    fun lockNameAndCategory(
        nameKey: String,
        categoryKey: String,
    ) {
        jdbc.queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", Long::class.java, "$nameKey\u0001$categoryKey")
    }

    /** 登録済みの種類の綴り（BR10.3）。excludeId は、更新する物品自身を除く。 */
    fun findCategorySpelling(
        categoryKey: String,
        excludeId: UUID? = null,
    ): String? =
        jdbc
            .query(
                "SELECT category FROM items WHERE category_key = ? AND (?::uuid IS NULL OR item_id <> ?) ORDER BY item_no LIMIT 1",
                { rs, _ -> rs.getString(1) },
                categoryKey,
                excludeId,
                excludeId,
            ).firstOrNull()

    /** 同名で同じ種類の物品（使用停止も含む）。 */
    fun findDuplicates(
        nameKey: String,
        categoryKey: String,
    ): List<Item> =
        jdbc.query(
            "SELECT * FROM items WHERE name_key = ? AND category_key = ? ORDER BY item_no LIMIT $DUPLICATE_LIMIT",
            mapper,
            nameKey,
            categoryKey,
        )

    fun insert(
        itemId: UUID,
        name: String,
        nameKey: String,
        category: String,
        categoryKey: String,
        unit: String,
        actorId: String,
        now: Instant,
    ): Item =
        jdbc.queryForObject(
            """
            INSERT INTO items (item_id, name, name_key, category, category_key, unit, status, version,
              created_at, created_by, updated_at, updated_by)
            VALUES (?, ?, ?, ?, ?, ?, 'active', 1, ?, ?, ?, ?)
            RETURNING *
            """.trimIndent(),
            mapper,
            itemId,
            name,
            nameKey,
            category,
            categoryKey,
            unit,
            Timestamp.from(now),
            actorId,
            Timestamp.from(now),
            actorId,
        )!!

    /** 版番号を 1 つ増やして更新する。物品番号と登録の日時は変えない（BR10.7）。 */
    fun update(
        itemId: UUID,
        name: String,
        nameKey: String,
        category: String,
        categoryKey: String,
        unit: String,
        status: ItemStatus,
        actorId: String,
        now: Instant,
    ): Item =
        jdbc.queryForObject(
            """
            UPDATE items SET name = ?, name_key = ?, category = ?, category_key = ?, unit = ?, status = ?,
              version = version + 1, updated_at = ?, updated_by = ?
            WHERE item_id = ?
            RETURNING *
            """.trimIndent(),
            mapper,
            name,
            nameKey,
            category,
            categoryKey,
            unit,
            status.value,
            Timestamp.from(now),
            actorId,
            itemId,
        )!!

    /** 登録済みの種類の綴りの一覧（種類の索引つきの集計。入力の選択肢）。 */
    fun listCategories(): List<String> =
        jdbc.query("SELECT DISTINCT ON (category_key) category FROM items ORDER BY category_key, item_no", { rs, _ -> rs.getString(1) })
            .sortedWith(compareBy({ it.lowercase() }, { it }))

    @Suppress("SpreadOperator") // JdbcTemplate の可変長の引数。物品の識別子の数だけ
    fun findNames(itemIds: Collection<UUID>): Map<UUID, ItemNameAndUnit> {
        if (itemIds.isEmpty()) return emptyMap()
        val ids = itemIds.distinct()
        val placeholders = ids.joinToString(",") { "?" }
        return jdbc
            .query("SELECT item_id, name, unit, status FROM items WHERE item_id IN ($placeholders)", { rs, _ ->
                rs.getObject("item_id", UUID::class.java) to ItemNameAndUnit(rs.getString("name"), rs.getString("unit"), rs.getString("status"))
            }, *ids.toTypedArray())
            .toMap()
    }

    fun count(): Long = jdbc.queryForObject("SELECT count(*) FROM items", Long::class.java) ?: 0

    /** 全件の作り直しのために、主キーの順で、afterId より後の物品を limit 件読む（SC5）。 */
    fun pageByPrimaryKey(
        afterId: UUID?,
        limit: Int,
    ): List<Item> =
        if (afterId == null) {
            jdbc.query("SELECT * FROM items ORDER BY item_id LIMIT ?", mapper, limit)
        } else {
            jdbc.query("SELECT * FROM items WHERE item_id > ? ORDER BY item_id LIMIT ?", mapper, afterId, limit)
        }

    /** 作り直しの追いつきのために、since 以後に更新された物品を読む。 */
    fun updatedSince(
        since: Instant,
        afterId: UUID?,
        limit: Int,
    ): List<Item> =
        jdbc.query(
            "SELECT * FROM items WHERE updated_at >= ? AND (?::uuid IS NULL OR item_id > ?) ORDER BY item_id LIMIT ?",
            mapper,
            Timestamp.from(since),
            afterId,
            afterId,
            limit,
        )

    @Suppress("SpreadOperator") // JdbcTemplate の可変長の引数。1 回の反映の件数だけ
    fun findByIds(itemIds: Collection<UUID>): List<Item> {
        if (itemIds.isEmpty()) return emptyList()
        val ids = itemIds.distinct()
        return jdbc.query("SELECT * FROM items WHERE item_id IN (${ids.joinToString(",") { "?" }})", mapper, *ids.toTypedArray())
    }

    private fun ResultSet.toItem() =
        Item(
            itemId = getObject("item_id", UUID::class.java),
            itemNo = getLong("item_no"),
            name = getString("name"),
            nameKey = getString("name_key"),
            category = getString("category"),
            categoryKey = getString("category_key"),
            unit = getString("unit"),
            status = ItemStatus.fromValue(getString("status")) ?: error("未知の状態: ${getString("status")}"),
            version = getInt("version"),
            createdAt = getTimestamp("created_at").toInstant(),
            createdBy = getString("created_by"),
            updatedAt = getTimestamp("updated_at").toInstant(),
            updatedBy = getString("updated_by"),
        )

    private companion object {
        const val DUPLICATE_LIMIT = 20
    }
}
