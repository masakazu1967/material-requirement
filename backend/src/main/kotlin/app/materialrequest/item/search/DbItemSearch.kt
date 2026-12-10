package app.materialrequest.item.search

import app.materialrequest.item.ItemStatus
import app.materialrequest.item.SearchHit
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import java.util.UUID

/**
 * データベースの検索（正の値。検索のサービスの切り替え先でもある）。
 * 畳んだ語のすべてを含む（AND）、種類と状態の絞り込み、並び（nameKey を文字コードの順、itemNo）、20 件の区切り（BR10.9、BR10.10）。
 * 問い合わせは、パラメータつき。`%`、`_`、`\` は、記号として扱う（SD3）。
 */
class DbItemSearch(private val jdbc: JdbcTemplate) : ItemSearchPort {
    override val backend: String = "database"

    private val mapper =
        RowMapper { rs, _ ->
            SearchHit(
                itemId = rs.getObject("item_id", UUID::class.java),
                itemNo = rs.getLong("item_no"),
                name = rs.getString("name"),
                nameKey = rs.getString("name_key"),
                category = rs.getString("category"),
                unit = rs.getString("unit"),
                status = ItemStatus.fromValue(rs.getString("status")) ?: error("未知の状態"),
                version = rs.getInt("version"),
            )
        }

    override fun search(spec: SearchSpec): SearchPage {
        val where = StringBuilder("TRUE")
        val params = mutableListOf<Any?>()
        spec.words.forEach { word ->
            where.append(" AND name_key LIKE ? ESCAPE '\\'")
            params += "%${escapeLike(word)}%"
        }
        spec.categoryKey?.let {
            where.append(" AND category_key = ?")
            params += it
        }
        spec.status?.let {
            where.append(" AND status = ?")
            params += it.value
        }
        val total = jdbc.queryForObject("SELECT count(*) FROM items WHERE $where", Long::class.java, *params.toTypedArray()) ?: 0L

        val cursor = spec.cursor
        return when {
            cursor == null -> byOffset(spec, where.toString(), params, total)
            cursor.direction == CursorDirection.AFTER -> after(spec, cursor, where.toString(), params, total)
            else -> before(spec, cursor, where.toString(), params, total)
        }
    }

    private fun byOffset(
        spec: SearchSpec,
        where: String,
        params: List<Any?>,
        total: Long,
    ): SearchPage {
        val offset = (spec.page - 1).toLong() * spec.pageSize
        val hits = query("$where ORDER BY $ORDER_ASC LIMIT ? OFFSET ?", params + spec.pageSize + offset)
        return SearchPage(hits, total, hasNext = hits.isNotEmpty() && offset + spec.pageSize < total, hasPrev = hits.isNotEmpty() && spec.page > 1)
    }

    private fun after(
        spec: SearchSpec,
        cursor: CursorPosition,
        where: String,
        params: List<Any?>,
        total: Long,
    ): SearchPage {
        val rows = query("$where AND $AFTER ORDER BY $ORDER_ASC LIMIT ?", params + cursor.nameKey + cursor.itemNo + (spec.pageSize + 1))
        val hits = rows.take(spec.pageSize)
        return SearchPage(hits, total, hasNext = rows.size > spec.pageSize, hasPrev = hits.isNotEmpty())
    }

    private fun before(
        spec: SearchSpec,
        cursor: CursorPosition,
        where: String,
        params: List<Any?>,
        total: Long,
    ): SearchPage {
        val rows = query("$where AND $BEFORE ORDER BY $ORDER_DESC LIMIT ?", params + cursor.nameKey + cursor.itemNo + (spec.pageSize + 1))
        val hits = rows.take(spec.pageSize).reversed()
        return SearchPage(hits, total, hasNext = hits.isNotEmpty(), hasPrev = rows.size > spec.pageSize)
    }

    @Suppress("SpreadOperator") // JdbcTemplate の可変長の引数。条件の数だけ
    private fun query(
        tail: String,
        params: List<Any?>,
    ): List<SearchHit> = jdbc.query("SELECT * FROM items WHERE $tail", mapper, *params.toTypedArray())

    private companion object {
        const val ORDER_ASC = "name_key COLLATE \"C\" ASC, item_no ASC"
        const val ORDER_DESC = "name_key COLLATE \"C\" DESC, item_no DESC"
        const val AFTER = "(name_key COLLATE \"C\", item_no) > (?::text, ?::bigint)"
        const val BEFORE = "(name_key COLLATE \"C\", item_no) < (?::text, ?::bigint)"

        fun escapeLike(word: String): String = word.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
    }
}
