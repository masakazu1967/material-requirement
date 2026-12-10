package app.materialrequest.item.search

import app.materialrequest.config.AppProperties
import app.materialrequest.item.Item
import java.time.Duration
import java.util.UUID

/** バルクの書き込みの結果。written は成功（版の衝突を含む）、rejected は個別の拒否、transient は検索のサービスの不調（再試行の回数に数えない）。 */
data class BulkOutcome(val written: Set<UUID>, val rejected: Set<UUID>, val transient: Set<UUID>)

/**
 * 版番号つきのバルクの書き込み（RL3）。物品の版番号を外部の版番号（external）として書く。
 * 版の衝突（同じ版、または、より新しい版が、すでにある）は、成功として扱う。同じ書き込みを繰り返しても、結果は同じ（冪等）。
 */
class BulkWriter(
    private val client: OpenSearchClient,
    private val settings: AppProperties.ItemSettings.Search,
) {
    /**
     * @param index 書き込み先（別名、または作り直しの新しい索引）
     * @throws SearchUnavailableException 呼び出し全体の失敗（時間切れ、接続、符号）
     */
    fun write(
        index: String,
        docs: Collection<Item>,
        timeout: Duration = settings.writeTimeout,
    ): BulkOutcome {
        if (docs.isEmpty()) return BulkOutcome(emptySet(), emptySet(), emptySet())
        val mapper = client.mapper
        val body = StringBuilder()
        docs.forEach { item ->
            body.append(
                mapper.writeValueAsString(
                    mapOf("index" to mapOf("_index" to index, "_id" to item.itemId.toString(), "version" to item.version, "version_type" to "external")),
                ),
            ).append('\n')
            body.append(mapper.writeValueAsString(ItemIndexDefinition.document(item))).append('\n')
        }
        val root = client.callOk("POST", "/_bulk", body.toString(), timeout, "application/x-ndjson")
        val written = mutableSetOf<UUID>()
        val rejected = mutableSetOf<UUID>()
        val transient = mutableSetOf<UUID>()
        root.path("items").forEach { entry ->
            val result = entry.path("index")
            val id = UUID.fromString(result.path("_id").asText())
            val status = result.path("status").asInt()
            when {
                status in HTTP_OK || status == HTTP_CONFLICT -> written += id
                status == HTTP_TOO_MANY || status >= HTTP_SERVER_ERROR -> transient += id
                else -> rejected += id
            }
        }
        return BulkOutcome(written, rejected, transient)
    }

    private companion object {
        val HTTP_OK = 200..299
        const val HTTP_CONFLICT = 409
        const val HTTP_TOO_MANY = 429
        const val HTTP_SERVER_ERROR = 500
    }
}
