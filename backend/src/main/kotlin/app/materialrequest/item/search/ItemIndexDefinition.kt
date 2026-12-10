package app.materialrequest.item.search

import app.materialrequest.item.Item

/**
 * 索引の形（NFR 設計 PD3、SD5）。文書は、許可した項目だけ（許可の一覧方式）。createdBy、updatedBy、日時は書かない。
 *
 * - nameKey: 1〜3 文字の n-gram で分割した項目。1〜3 文字の検索は、この項目だけで部分一致が成り立つ。
 *   サブ項目 raw は keyword で、4 文字以上の確認（ワイルドカード）と並びに使う。
 * - 文字の分析器は、畳む処理を持たない（畳みは、サーバーの Fold が決める）。
 */
object ItemIndexDefinition {
    const val NGRAM_MAX = 3
    const val MAX_RESULT_WINDOW = 250_000
    const val FIELD_NAME_KEY = "nameKey"
    const val FIELD_NAME_KEY_RAW = "nameKey.raw"

    val SOURCE_FIELDS = listOf("itemId", "itemNo", "name", "nameKey", "category", "unit", "status", "version")

    fun body(replicas: Int): Map<String, Any> =
        mapOf(
            "settings" to
                mapOf(
                    "number_of_shards" to 1,
                    "number_of_replicas" to replicas,
                    "max_ngram_diff" to NGRAM_MAX - 1,
                    // 設計の目安 10 万件の 2 倍以上（NFR2.15）。既定の 1 万件では、500 ページ目以降の from/size が失敗する。
                    "max_result_window" to MAX_RESULT_WINDOW,
                    "analysis" to
                        mapOf(
                            "tokenizer" to mapOf("item_ngram" to mapOf("type" to "ngram", "min_gram" to 1, "max_gram" to NGRAM_MAX)),
                            "analyzer" to mapOf("item_ngram_analyzer" to mapOf("type" to "custom", "tokenizer" to "item_ngram")),
                        ),
                ),
            "mappings" to
                mapOf(
                    "dynamic" to "strict",
                    "properties" to
                        mapOf(
                            "itemId" to mapOf("type" to "keyword"),
                            "itemNo" to mapOf("type" to "long"),
                            "name" to mapOf("type" to "keyword", "index" to false, "doc_values" to false),
                            "nameKey" to
                                mapOf(
                                    "type" to "text",
                                    "analyzer" to "item_ngram_analyzer",
                                    "norms" to false,
                                    "index_options" to "docs",
                                    "fields" to mapOf("raw" to mapOf("type" to "keyword", "ignore_above" to RAW_IGNORE_ABOVE)),
                                ),
                            "category" to mapOf("type" to "keyword", "index" to false, "doc_values" to false),
                            "categoryKey" to mapOf("type" to "keyword"),
                            "unit" to mapOf("type" to "keyword", "index" to false, "doc_values" to false),
                            "status" to mapOf("type" to "keyword"),
                            "version" to mapOf("type" to "integer"),
                        ),
                ),
        )

    /** 索引に書く文書。 */
    fun document(item: Item): Map<String, Any> =
        linkedMapOf(
            "itemId" to item.itemId.toString(),
            "itemNo" to item.itemNo,
            "name" to item.name,
            "nameKey" to item.nameKey,
            "category" to item.category,
            "categoryKey" to item.categoryKey,
            "unit" to item.unit,
            "status" to item.status.value,
            "version" to item.version,
        )

    private const val RAW_IGNORE_ABOVE = 4096
}
