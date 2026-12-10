package app.materialrequest.item.search

import app.materialrequest.config.AppProperties
import app.materialrequest.item.ItemStatus
import app.materialrequest.item.SearchHit
import com.fasterxml.jackson.databind.JsonNode
import java.time.Duration
import java.util.UUID

/**
 * 検索のサービス（OpenSearch）の検索（NFR 設計 PD3、PD4）。
 *
 * - 1〜3 文字の語: n-gram の項目への完全一致（term）。
 * - 4 文字以上の語: 重なる三つ組のすべてを含む（絞り込み）うえで、keyword の項目へのワイルドカードで、連続して含むかを確かめる。
 * - 種類と状態は、完全一致のフィルタ（点数の計算はしない）。並びは、nameKey（文字コードの順）と itemNo だけで決める。
 * - ページ: cursor は search_after で 1 回。番号は、500 ページまでは from/size、それより深いときは、軽い呼び出しの連鎖（全体 2 秒）。
 * 問い合わせは、決まった形に値だけを入れて作る。利用者の文字は、値としてだけ使う（SD3）。
 */
class OpenSearchItemSearch(
    private val client: OpenSearchClient,
    private val settings: AppProperties.ItemSettings.Search,
    private val nanoTime: () -> Long = System::nanoTime,
) : ItemSearchPort {
    override val backend: String = "opensearch"

    override fun search(spec: SearchSpec): SearchPage {
        val query = buildQuery(spec)
        val cursor = spec.cursor
        return when {
            cursor == null -> byPage(spec, query)
            cursor.direction == CursorDirection.AFTER -> {
                val root = run(query, spec.pageSize + 1, null, listOf(cursor.nameKey, cursor.itemNo), ASC, true)
                val rows = hitsOf(root)
                SearchPage(rows.take(spec.pageSize), totalOf(root), hasNext = rows.size > spec.pageSize, hasPrev = rows.isNotEmpty())
            }
            else -> {
                val root = run(query, spec.pageSize + 1, null, listOf(cursor.nameKey, cursor.itemNo), DESC, true)
                val rows = hitsOf(root)
                SearchPage(rows.take(spec.pageSize).reversed(), totalOf(root), hasNext = rows.isNotEmpty(), hasPrev = rows.size > spec.pageSize)
            }
        }
    }

    /** 検索の語と、絞り込みから、問い合わせ（bool の filter）を作る。 */
    fun buildQuery(spec: SearchSpec): Map<String, Any> {
        val filters = mutableListOf<Map<String, Any>>()
        spec.words.forEach { word -> filters += wordFilters(word) }
        spec.categoryKey?.let { filters += mapOf("term" to mapOf("categoryKey" to it)) }
        spec.status?.let { filters += mapOf("term" to mapOf("status" to it.value)) }
        return if (filters.isEmpty()) mapOf("match_all" to emptyMap<String, Any>()) else mapOf("bool" to mapOf("filter" to filters))
    }

    private fun wordFilters(word: String): List<Map<String, Any>> {
        val points = word.codePoints().toArray()
        if (points.size <= ItemIndexDefinition.NGRAM_MAX) {
            return listOf(mapOf("term" to mapOf(ItemIndexDefinition.FIELD_NAME_KEY to word)))
        }
        val trigrams = LinkedHashSet<String>()
        for (start in 0..points.size - ItemIndexDefinition.NGRAM_MAX) {
            trigrams += String(points, start, ItemIndexDefinition.NGRAM_MAX)
        }
        val filters = mutableListOf<Map<String, Any>>()
        trigrams.forEach { filters += mapOf("term" to mapOf(ItemIndexDefinition.FIELD_NAME_KEY to it)) }
        filters += mapOf("wildcard" to mapOf(ItemIndexDefinition.FIELD_NAME_KEY_RAW to mapOf("value" to "*${escapeWildcard(word)}*")))
        return filters
    }

    private fun byPage(
        spec: SearchSpec,
        query: Map<String, Any>,
    ): SearchPage {
        val skip = (spec.page - 1).toLong() * spec.pageSize
        val root =
            if (skip + spec.pageSize <= MAX_RESULT_WINDOW) {
                run(query, spec.pageSize, skip.toInt(), null, ASC, true)
            } else {
                deepPage(spec, query, skip)
            }
        val hits = hitsOf(root)
        val total = totalOf(root)
        return SearchPage(hits, total, hasNext = hits.isNotEmpty() && skip + spec.pageSize < total, hasPrev = hits.isNotEmpty() && spec.page > 1)
    }

    /**
     * 番号で飛ぶ道（500 ページより深いとき）: 並びの値だけを取得する軽い呼び出し（本文なし、1 回に 1 万件）を連ねて、
     * 出発点を求め、そのあと 20 件を取得する。連鎖の全体の時間切れは 2 秒で、遮断の失敗に数えない（PD4）。
     */
    private fun deepPage(
        spec: SearchSpec,
        query: Map<String, Any>,
        skip: Long,
    ): JsonNode {
        val deadline = nanoTime() + settings.deepChainTimeout.toNanos()
        var after: List<Any>? = null
        var remaining = skip
        try {
            while (remaining > 0) {
                val batch = minOf(remaining, MAX_RESULT_WINDOW.toLong()).toInt()
                val root = run(query, batch, null, after, ASC, false, timeout = remainingTime(deadline))
                val hits = root.path("hits").path("hits")
                if (hits.size() < batch) {
                    // 件数より深い。取得するのは、空のページと、件数。
                    return run(query, 1, 0, null, ASC, true, timeout = remainingTime(deadline)).also { emptyHits(it) }
                }
                after = sortValuesOf(hits.get(hits.size() - 1))
                remaining -= batch
            }
            return run(query, spec.pageSize, null, after, ASC, true, timeout = remainingTime(deadline))
        } catch (e: SearchTimeoutException) {
            throw DeepPageTimeoutException("深いページの連鎖が時間切れです: ${e.message}")
        }
    }

    private fun emptyHits(root: JsonNode) {
        (root.path("hits") as com.fasterxml.jackson.databind.node.ObjectNode).putArray("hits")
    }

    private fun remainingTime(deadline: Long): Duration {
        val left = deadline - nanoTime()
        if (left <= 0) throw SearchTimeoutException("深いページの連鎖が時間切れです")
        return Duration.ofNanos(left)
    }

    @Suppress("LongParameterList")
    private fun run(
        query: Map<String, Any>,
        size: Int,
        from: Int?,
        searchAfter: List<Any>?,
        order: String,
        withSource: Boolean,
        timeout: Duration = settings.requestTimeout,
    ): JsonNode {
        val body = linkedMapOf<String, Any>("size" to size, "query" to query)
        body["sort"] = listOf(mapOf(ItemIndexDefinition.FIELD_NAME_KEY_RAW to order), mapOf("itemNo" to order))
        body["track_total_hits"] = withSource
        body["_source"] = if (withSource) ItemIndexDefinition.SOURCE_FIELDS else false
        from?.takeIf { it > 0 }?.let { body["from"] = it }
        searchAfter?.let { body["search_after"] = it }
        val path = "/${settings.indexAlias}/_search?ignore_unavailable=false&allow_no_indices=false"
        return client.callOk("POST", path, client.mapper.writeValueAsString(body), timeout)
    }

    private fun hitsOf(root: JsonNode): List<SearchHit> =
        root.path("hits").path("hits").map { hit ->
            val source = hit.path("_source")
            SearchHit(
                itemId = UUID.fromString(source.path("itemId").asText()),
                itemNo = source.path("itemNo").asLong(),
                name = source.path("name").asText(),
                nameKey = source.path("nameKey").asText(),
                category = source.path("category").asText(),
                unit = source.path("unit").asText(),
                status = ItemStatus.fromValue(source.path("status").asText()) ?: throw SearchUnavailableException("検索のサービスの文書の状態が不正です"),
                version = source.path("version").asInt(),
            )
        }

    private fun totalOf(root: JsonNode): Long = root.path("hits").path("total").path("value").asLong()

    private fun sortValuesOf(hit: JsonNode): List<Any> = hit.path("sort").map { if (it.isNumber) it.asLong() else it.asText() }

    companion object {
        const val ASC = "asc"
        const val DESC = "desc"

        /** 取得できる件数の上限（既定の 1 万件）。 */
        const val MAX_RESULT_WINDOW = 10_000

        /** ワイルドカードの記号（`*`、`?`、`\`）を、記号として扱う（SD3）。 */
        fun escapeWildcard(word: String): String = word.replace("\\", "\\\\").replace("*", "\\*").replace("?", "\\?")
    }
}
