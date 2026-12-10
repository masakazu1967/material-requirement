package app.materialrequest.item.steps

import app.materialrequest.item.ItemInput
import app.materialrequest.item.service.ItemService
import app.materialrequest.item.support.ItemTestData
import app.materialrequest.port.ItemPort
import app.materialrequest.steps.World
import com.fasterxml.jackson.databind.JsonNode
import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import org.assertj.core.api.Assertions.assertThat
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** 物品の登録・更新・検索の手順（U2 の振る舞いの例）。 */
class ItemSteps(
    @Autowired private val world: World,
    @Autowired private val item: ItemWorld,
    @Autowired private val jdbc: JdbcTemplate,
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val items: ItemService,
    @Autowired private val port: ItemPort,
) {
    // ---- 登録 ----

    @When("物品 {string} 種類 {string} 単位 {string} を登録する")
    fun register(
        name: String,
        category: String,
        unit: String,
    ) {
        item.register(item.registerBody(name, category, unit))
    }

    @Given("物品 {string} 種類 {string} 単位 {string} が登録されている")
    fun registered(
        name: String,
        category: String,
        unit: String,
    ) {
        val result = item.register(item.registerBody(name, category, unit, confirm = true))
        assertThat(result.response.status).describedAs(result.response.contentAsString).isEqualTo(201)
    }

    @Given("次の物品が登録されている")
    fun registeredTable(table: DataTable) {
        table.asMaps().forEach { row ->
            val result = item.register(item.registerBody(row.getValue("名前"), row.getValue("種類"), row.getValue("単位"), confirm = true))
            assertThat(result.response.status).describedAs(result.response.contentAsString).isEqualTo(201)
            if (row["状態"] == "inactive") stop(item.last.itemId.toString())
        }
    }

    @Given("名前が {string} で始まる物品を {int} 件登録する")
    fun bulk(
        prefix: String,
        count: Int,
    ) {
        val actor = ItemTestData.applicantActor()
        (1..count).forEach { n -> items.register(actor, ItemInput("$prefix ${"%03d".format(n)}", prefix, "個", null, confirmDuplicate = true)) }
    }

    @When("同じ内容を、確認の印つきで登録する")
    fun registerConfirmed() {
        val node = world.mapper.readTree(item.lastRegisterBody)
        (node as com.fasterxml.jackson.databind.node.ObjectNode).put("confirmDuplicate", true)
        item.register(world.mapper.writeValueAsString(node))
    }

    @When("同じ内容の登録を、同時に {int} 回送る")
    fun registerConcurrently(times: Int) {
        val body = item.registerBody("ボルト", "金具", "個")
        val token = world.token
        val pool = Executors.newFixedThreadPool(times)
        try {
            val tasks =
                (1..times).map {
                    Callable {
                        mockMvc
                            .perform(post("/v1/items").contentType(MediaType.APPLICATION_JSON).content(body).header("Authorization", "Bearer $token"))
                            .andReturn()
                            .response
                            .status
                    }
                }
            val statuses = pool.invokeAll(tasks).map { it.get() }
            // 1 つだけが登録され、残りは、同名の確認（409）になる。
            assertThat(statuses.count { it == 201 }).describedAs("状態コード: $statuses").isEqualTo(1)
            assertThat(statuses.count { it == 409 }).describedAs("状態コード: $statuses").isEqualTo(times - 1)
        } finally {
            pool.shutdownNow()
        }
    }

    @Then("登録した物品を取得できる")
    fun fetchRegistered() {
        val result = item.getItem(item.last.itemId.toString())
        assertThat(result.response.status).isEqualTo(200)
        assertThat(result.response.getHeader("ETag")).isEqualTo("\"1\"")
        assertThat(world.json().get("name").asText()).isEqualTo(item.last.name)
    }

    @When("登録した物品を取得する")
    fun fetchRegisteredWhen() {
        item.getItem(item.last.itemId.toString())
    }

    @Then("物品は {int} 件保存されている")
    fun savedCount(expected: Int) {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM items", Int::class.java)).isEqualTo(expected)
    }

    @Then("反映待ちの記録は {int} 件ある")
    fun pendingCount(expected: Int) {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM item_index_pending WHERE status = 'pending'", Int::class.java)).isEqualTo(expected)
    }

    @Then("失敗の反映待ちの記録は {int} 件ある")
    fun failedCount(expected: Int) {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM item_index_pending WHERE status = 'failed'", Int::class.java)).isEqualTo(expected)
    }

    @Then("応答の duplicates は {int} 件である")
    fun duplicates(expected: Int) {
        assertThat(world.json().get("duplicates").size()).isEqualTo(expected)
    }

    @Then("2 件の物品番号は異なる")
    fun distinctItemNos() {
        assertThat(jdbc.queryForObject("SELECT count(DISTINCT item_no) = count(*) FROM items", Boolean::class.java)).isTrue()
    }

    // ---- 更新 ----

    @When("その物品を、版番号 {string} で、名前 {string} 種類 {string} 単位 {string} に更新する")
    fun updateWhen(
        version: String,
        name: String,
        category: String,
        unit: String,
    ) {
        item.update(item.last.itemId.toString(), version, item.registerBody(name, category, unit))
    }

    @Given("その物品を、版番号 {string} で、名前 {string} 種類 {string} 単位 {string} に更新している")
    fun updateGiven(
        version: String,
        name: String,
        category: String,
        unit: String,
    ) {
        val result = item.update(item.last.itemId.toString(), version, item.registerBody(name, category, unit))
        assertThat(result.response.status).describedAs(result.response.contentAsString).isEqualTo(200)
    }

    @When("存在しない物品を、版番号 {string} で、名前 {string} 種類 {string} 単位 {string} に更新する")
    fun updateMissing(
        version: String,
        name: String,
        category: String,
        unit: String,
    ) {
        item.update(UUID.randomUUID().toString(), version, item.registerBody(name, category, unit))
    }

    @When("その物品を、版番号なしで、名前 {string} 種類 {string} 単位 {string} に更新する")
    fun updateWithoutVersion(
        name: String,
        category: String,
        unit: String,
    ) {
        item.update(item.last.itemId.toString(), null, item.registerBody(name, category, unit))
    }

    @When("その物品を、版番号 {string} で、状態 {string} に更新する")
    fun updateStatus(
        version: String,
        status: String,
    ) {
        item.update(item.last.itemId.toString(), version, bodyWithCurrentValues(status))
    }

    @When("その物品を、版番号 {string} で、状態を省略して、名前 {string} 種類 {string} 単位 {string} に更新する")
    fun updateWithoutStatus(
        version: String,
        name: String,
        category: String,
        unit: String,
    ) {
        item.update(item.last.itemId.toString(), version, item.registerBody(name, category, unit))
    }

    @Given("その物品を使用停止にしている")
    fun stopGiven() = stop(item.last.itemId.toString())

    private fun stop(itemId: String) {
        val version = jdbc.queryForObject("SELECT version FROM items WHERE item_id = ?::uuid", String::class.java, itemId)
        val result = item.update(itemId, version, bodyWithCurrentValues("inactive", itemId))
        assertThat(result.response.status).describedAs(result.response.contentAsString).isEqualTo(200)
    }

    private fun bodyWithCurrentValues(
        status: String,
        itemId: String = item.last.itemId.toString(),
    ): String {
        val row = jdbc.queryForMap("SELECT name, category, unit FROM items WHERE item_id = ?::uuid", itemId)
        val node = world.mapper.createObjectNode()
        node.put("name", row["name"] as String)
        node.put("category", row["category"] as String)
        node.put("unit", row["unit"] as String)
        node.put("status", status)
        return world.mapper.writeValueAsString(node)
    }

    @Then("応答の物品番号は、登録のときと同じである")
    fun sameItemNo() {
        assertThat(world.json().get("itemNo").asLong()).isEqualTo(item.last.itemNo)
    }

    @Then("その物品の今の版番号は {int} である")
    fun currentVersion(expected: Int) {
        assertThat(jdbc.queryForObject("SELECT version FROM items WHERE item_id = ?", Int::class.java, item.last.itemId)).isEqualTo(expected)
    }

    @Then("その物品の今の名前は {string} である")
    fun currentName(expected: String) {
        assertThat(jdbc.queryForObject("SELECT name FROM items WHERE item_id = ?", String::class.java, item.last.itemId)).isEqualTo(expected)
    }

    // ---- 申請との関係、物品の窓口 ----

    @Given("明細に、登録した物品を数量 {string} で足す")
    fun addLine(quantity: String) {
        world.draft.lines += item.last.itemId.toString() to quantity
    }

    @Then("物品の窓口の searchItems で {string} を探すと {int} 件である")
    fun portSearch(
        q: String,
        expected: Int,
    ) {
        assertThat(port.searchItems(q, null, 1)).hasSize(expected)
    }

    @Then("物品の窓口の getItemNames は、その物品の名前 {string}、単位 {string}、状態 {string} を返す")
    fun portNames(
        name: String,
        unit: String,
        status: String,
    ) {
        val found = port.getItemNames(listOf(item.last.itemId)).getValue(item.last.itemId)
        assertThat(found.name).isEqualTo(name)
        assertThat(found.unit).isEqualTo(unit)
        assertThat(found.status).isEqualTo(status)
    }

    // ---- 入力の選択肢 ----

    @When("入力の選択肢を求める")
    fun options() {
        world.fetch("/v1/items/options")
    }

    @Then("選択肢の種類は {string} と {string} である")
    fun optionCategories(
        a: String,
        b: String,
    ) {
        assertThat(world.json().get("categories").map { it.asText() }).containsExactlyInAnyOrder(a, b)
    }

    @Then("選択肢の単位に {string} と {string} がある")
    fun optionUnits(
        a: String,
        b: String,
    ) {
        assertThat(world.json().get("units").map { it.asText() }).contains(a, b)
    }

    // ---- 検索 ----

    @When("物品を次の条件で検索する")
    fun search(table: DataTable) {
        runSearch(pairs(table))
    }

    /** 2 列の表（項目、値）を、問い合わせに直す。 */
    private fun pairs(table: DataTable): Map<String, String> = table.asLists().associate { it[0] to item.placeholder(it[1]) }

    private fun runSearch(query: Map<String, String>) {
        item.lastQuery = query
        val builder = get("/v1/items")
        query.forEach { (k, v) -> builder.param(k, v) }
        world.perform(builder)
        if (world.status() == 200) item.lastSearch = world.json()
    }

    private val searched: JsonNode get() = world.json()

    private fun quoted(text: String): List<String> = QUOTED.findAll(text).map { it.groupValues[1] }.toList()

    @Then("^結果の物品名は順に (.+) である$")
    fun namesInOrder(quotedNames: String) {
        assertThat(searched.get("items").map { it.get("name").asText() }).containsExactlyElementsOf(quoted(quotedNames))
    }

    @Then("^結果の状態は順に (.+) である$")
    fun statusesInOrder(quotedStatuses: String) {
        assertThat(searched.get("items").map { it.get("status").asText() }).containsExactlyElementsOf(quoted(quotedStatuses))
    }

    @Then("結果は 0 件で、ページ数は 0 である")
    fun emptyResult() {
        assertThat(searched.get("items").size()).isZero()
        assertThat(searched.get("totalPages").asInt()).isZero()
    }

    @Then("結果は {int} 件で、ページは {int}、ページ数は {int} である")
    fun pageResult(
        count: Int,
        page: Int,
        totalPages: Int,
    ) {
        assertThat(searched.get("items").size()).isEqualTo(count)
        assertThat(searched.get("page").asInt()).isEqualTo(page)
        assertThat(searched.get("totalPages").asInt()).isEqualTo(totalPages)
    }

    @Then("結果の物品番号は昇順で、重ならない")
    fun itemNosAscending() {
        val nos = searched.get("items").map { it.get("itemNo").asLong() }
        assertThat(nos).isSorted().doesNotHaveDuplicates()
    }

    @Then("結果の identifier は物品番号の文字列である")
    fun identifierIsItemNo() {
        searched.get("items").forEach { assertThat(it.get("identifier").asText()).isEqualTo(it.get("itemNo").asLong().toString()) }
    }

    @Then("次のページの cursor がある")
    fun hasNext() = assertThat(searched.get("nextCursor")?.asText()).isNotBlank()

    @Then("次のページの cursor はない")
    fun noNext() = assertThat(searched.get("nextCursor")).isNull()

    @Then("前のページの cursor がある")
    fun hasPrev() = assertThat(searched.get("prevCursor")?.asText()).isNotBlank()

    @Then("前のページの cursor はない")
    fun noPrev() = assertThat(searched.get("prevCursor")).isNull()

    @When("次のページの cursor で、ページ {int} を求める")
    fun followNext(page: Int) = follow("nextCursor", page, tamper = false)

    @When("前のページの cursor で、ページ {int} を求める")
    fun followPrev(page: Int) = follow("prevCursor", page, tamper = false)

    @When("次のページの cursor を、一部書き換えて、ページ {int} を求める")
    fun followTampered(page: Int) = follow("nextCursor", page, tamper = true)

    @When("次のページの cursor を、別の条件 {string} の検索に付ける")
    fun followWithOtherQuery(q: String) {
        val cursor = item.lastSearch!!.get("nextCursor").asText()
        runSearch(mapOf("q" to q, "cursor" to cursor, "page" to "2"))
    }

    private fun follow(
        field: String,
        page: Int,
        tamper: Boolean,
    ) {
        var cursor = item.lastSearch!!.get(field).asText()
        if (tamper) cursor = cursor.replaceRange(2, 3, if (cursor[2] == 'A') "B" else "A")
        runSearch(item.lastQuery.filterKeys { it != "cursor" && it != "page" } + mapOf("cursor" to cursor, "page" to page.toString()))
    }

    @Then("結果の物品名は {string} から {string} である")
    fun namesRange(
        from: String,
        to: String,
    ) {
        val prefix = from.substringBeforeLast(' ')
        val start = from.substringAfterLast(' ').toInt()
        val end = to.substringAfterLast(' ').toInt()
        assertThat(searched.get("items").map { it.get("name").asText() }).containsExactlyElementsOf((start..end).map { "$prefix ${"%03d".format(it)}" })
    }

    private companion object {
        val QUOTED = Regex("\"([^\"]*)\"")
    }
}
