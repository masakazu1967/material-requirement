package app.materialrequest.item.search

import java.time.Duration

/** 索引と別名の操作（全件の作り直し、運用の手順、試験の準備に使う）。 */
class IndexAdmin(private val client: OpenSearchClient, private val alias: String) {
    private val mapper get() = client.mapper

    /** 別名が指す索引の名前の一覧。別名がないときは空。 */
    fun indicesOfAlias(): List<String> {
        val response = client.call("GET", "/_alias/$alias")
        if (response.status == HTTP_NOT_FOUND) return emptyList()
        if (!response.ok) throw SearchUnavailableException("別名を読めません（${response.status}）")
        return mapper.readTree(response.body).fieldNames().asSequence().toList()
    }

    /** 新しい索引を、書き込みの速さのために、複製なし・更新の間隔なしで作る。終わりの設定は finishLoad で行う。 */
    fun createForLoad(
        name: String,
        replicas: Int,
    ) {
        val body = ItemIndexDefinition.body(replicas).toMutableMap()
        @Suppress("UNCHECKED_CAST")
        val settings = (body["settings"] as Map<String, Any>).toMutableMap()
        settings["number_of_replicas"] = 0
        settings["refresh_interval"] = "-1"
        body["settings"] = settings
        client.callOk("PUT", "/$name", mapper.writeValueAsString(body), Duration.ofSeconds(TIMEOUT_SECONDS))
    }

    /** 書き終えた索引の、複製の数と更新の間隔を、本来の値にして、見えるようにする。 */
    fun finishLoad(
        name: String,
        replicas: Int,
    ) {
        client.callOk(
            "PUT",
            "/$name/_settings",
            mapper.writeValueAsString(mapOf("index" to mapOf("number_of_replicas" to replicas, "refresh_interval" to "1s"))),
            Duration.ofSeconds(TIMEOUT_SECONDS),
        )
        refresh(name)
    }

    fun refresh(target: String) {
        client.callOk("POST", "/$target/_refresh", null, Duration.ofSeconds(TIMEOUT_SECONDS))
    }

    fun count(target: String): Long =
        client.callOk("GET", "/$target/_count", null, Duration.ofSeconds(TIMEOUT_SECONDS)).path("count").asLong()

    /** 別名を、一度の操作で、新しい索引へ切り替える。 */
    fun swapAlias(
        oldIndices: List<String>,
        newIndex: String,
    ) {
        val actions = mutableListOf<Map<String, Any>>()
        oldIndices.forEach { actions += mapOf("remove" to mapOf("index" to it, "alias" to alias)) }
        actions += mapOf("add" to mapOf("index" to newIndex, "alias" to alias))
        client.callOk("POST", "/_aliases", mapper.writeValueAsString(mapOf("actions" to actions)), Duration.ofSeconds(TIMEOUT_SECONDS))
    }

    fun delete(index: String) {
        val response = client.call("DELETE", "/$index", null, Duration.ofSeconds(TIMEOUT_SECONDS))
        if (!response.ok && response.status != HTTP_NOT_FOUND) throw SearchUnavailableException("索引を消せません（${response.status}）")
    }

    private companion object {
        const val HTTP_NOT_FOUND = 404
        const val TIMEOUT_SECONDS = 30L
    }
}
