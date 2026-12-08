package app.materialrequest.steps

import app.materialrequest.support.Personas
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import org.assertj.core.api.Assertions.assertThat
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.math.BigDecimal
import java.util.UUID

private val QUOTED = Regex("\"([^\"]*)\"")

/** S3 一覧と内容、S4 承認待ちと承認の手順。 */
class QueryAndApproveSteps(
    @Autowired private val world: World,
    @Autowired private val jdbc: JdbcTemplate,
) {
    private fun submitAs(
        label: String,
        construction: String,
        date: String = "2027-01-05",
    ): String {
        val draft =
            Draft().apply {
                constructionNumber = construction
                desiredDeliveryDate = date
                lines += Hooks.ITEM_IDS.getValue("ボルト M8") to "3"
            }
        val response = world.submit(Hooks.tokenFor(label), UUID.randomUUID().toString(), world.submitBody(draft))
        assertThat(response.response.status).describedAs(response.response.contentAsString).isEqualTo(201)
        val id = world.json().get("requestId").asText()
        world.submittedRequestId = id
        return id
    }

    @Given("{string} が、工事番号 {string} の申請を提出済みである")
    fun submitted(
        label: String,
        construction: String,
    ) {
        submitAs(label, construction)
    }

    @Given("{string} が、工事番号 {string} 希望納期 {string} の申請を提出済みである")
    fun submittedWithDate(
        label: String,
        construction: String,
        date: String,
    ) {
        submitAs(label, construction, date)
    }

    @Given("{string} が、{int} 件の申請を提出済みである")
    fun submittedMany(
        label: String,
        count: Int,
    ) {
        repeat(count) { submitAs(label, "K-%03d".format(it)) }
    }

    @When("自分の申請の一覧を求める")
    fun listMine() {
        world.fetch("/v1/requests")
    }

    @When("自分の申請の一覧の {int} ページ目を求める")
    fun listMinePage(page: Int) {
        world.fetch("/v1/requests?page=$page")
    }

    @When("承認待ちの一覧を求める")
    fun listPending() {
        world.fetch("/v1/approvals")
    }

    @When("提出した申請の内容を求める")
    fun detail() {
        world.fetch("/v1/requests/${world.submittedRequestId}")
    }

    @When("存在しない申請の内容を求める")
    fun detailMissing() {
        world.fetch("/v1/requests/${UUID.randomUUID()}")
    }

    @When("申請の識別子 {string} の内容を求める")
    fun detailOf(id: String) {
        world.fetch("/v1/requests/$id")
    }

    @When("選べるワークフローを求める")
    fun workflows() {
        world.fetch("/v1/workflows")
    }

    @When("物品の一覧を求める")
    fun items() {
        world.fetch("/v1/items")
    }

    @Then("一覧は空である")
    fun listEmpty() {
        assertThat(world.json().get("items").size()).isZero()
    }

    @Then("承認待ちの一覧は空である")
    fun pendingEmpty() = listEmpty()

    @Then("一覧の件数は {int} である")
    fun listCount(count: Int) {
        assertThat(world.json().get("items").size()).isEqualTo(count)
    }

    @Then("^一覧の工事番号は順に (.+) である$")
    fun constructionOrder(quoted: String) = checkConstructions(quoted)

    @Then("^承認待ちの工事番号は順に (.+) である$")
    fun pendingOrder(quoted: String) = checkConstructions(quoted)

    private fun checkConstructions(quoted: String) {
        val expected = QUOTED.findAll(quoted).map { it.groupValues[1] }.toList()
        assertThat(world.json().get("items").map { it.get("constructionNumber").asText() }).containsExactlyElementsOf(expected)
    }

    @Then("一覧の 1 行目の状況は {string}、物品数は {int}、1 行目の物品名は {string} である")
    fun firstRow(
        status: String,
        lineCount: Int,
        itemName: String,
    ) {
        val row = world.json().get("items").get(0)
        assertThat(row.get("status").asText()).isEqualTo(status)
        assertThat(row.get("lineCount").asInt()).isEqualTo(lineCount)
        assertThat(row.get("firstItemName").asText()).isEqualTo(itemName)
    }

    @Then("承認待ちの {int} 行目の申請者の氏名は {string}、物品数は {int} である")
    fun pendingRow(
        row: Int,
        name: String,
        lineCount: Int,
    ) {
        val item = world.json().get("items").get(row - 1)
        assertThat(item.get("applicantName").asText()).isEqualTo(name)
        assertThat(item.get("lineCount").asInt()).isEqualTo(lineCount)
        assertThat(item.get("etag").asText()).isEqualTo("1")
    }

    @Then("内容の明細の 1 行目は物品名 {string}、単位 {string}、数量 {string} である")
    fun detailLine(
        name: String,
        unit: String,
        quantity: String,
    ) {
        val line = world.json().get("lines").get(0)
        assertThat(line.get("itemName").asText()).isEqualTo(name)
        assertThat(line.get("unitName").asText()).isEqualTo(unit)
        assertThat(line.get("quantity").decimalValue()).isEqualByComparingTo(BigDecimal(quantity))
    }

    @Then("内容の承認の決定に、承認者の氏名 {string} の未決がある")
    fun detailDecision(name: String) {
        val decisions = world.json().get("decisions")
        assertThat(decisions.any { it.get("approverName").asText() == name && it.get("result").asText() == "pending" }).isTrue()
    }

    @Then("ワークフローの一覧は {int} 件で、受け付け中である")
    fun workflowList(count: Int) {
        val list = world.json()
        assertThat(list.size()).isEqualTo(count)
        assertThat(list.get(0).get("accepting").asBoolean()).isTrue()
        assertThat(list.get(0).get("approverNames").map { it.asText() }).containsExactly(Personas.approver1.name)
    }

    @Then("物品の一覧に、同じ名前で識別子が違う物品が含まれる")
    fun duplicateItems() {
        val items = world.json().get("items")
        val sameName = items.groupBy { it.get("name").asText() }.filterValues { it.size > 1 }
        assertThat(sameName).isNotEmpty
        sameName.values.first().let { pair -> assertThat(pair.map { it.get("identifier").asText() }.distinct()).hasSize(pair.size) }
    }

    // ---- 承認 ----

    private fun currentVersion(): String =
        jdbc.queryForObject("SELECT version FROM requests WHERE request_id = ?::uuid", Int::class.java, world.submittedRequestId).toString()

    @When("提出した申請を承認する")
    fun approve() {
        world.approve(world.token, world.submittedRequestId!!, currentVersion(), UUID.randomUUID().toString())
    }

    @When("提出した申請を、版番号 {string} で承認する")
    fun approveWithVersion(version: String) {
        world.approve(world.token, world.submittedRequestId!!, version, UUID.randomUUID().toString())
    }

    @When("提出した申請を、版番号なしで承認する")
    fun approveWithoutVersion() {
        world.approve(world.token, world.submittedRequestId!!, null, UUID.randomUUID().toString())
    }

    @When("提出した申請を、冪等キー {string} で承認する")
    fun approveWithKey(key: String) {
        world.approve(world.token, world.submittedRequestId!!, currentVersionForKey(key), key)
    }

    /** 同じキーの 2 回目は、画面が最初に持っていた版番号（1）を、そのまま送る。 */
    private fun currentVersionForKey(key: String): String =
        if (world.results.any { it.request.getHeader("Idempotency-Key") == key }) "1" else currentVersion()

    @When("提出した申請を、冪等キーなしで承認する")
    fun approveWithoutKey() {
        world.approve(world.token, world.submittedRequestId!!, currentVersion(), null)
    }

    @Then("申請の状態は {string} で、承認済みの日時が入っている")
    fun approvedState(status: String) {
        val row = jdbc.queryForMap("SELECT status, approved_at FROM requests WHERE request_id = ?::uuid", world.submittedRequestId)
        assertThat(row["status"]).isEqualTo(status)
        assertThat(row["approved_at"]).isNotNull
    }

    @Then("申請の状態は {string} である")
    fun state(status: String) {
        val row = jdbc.queryForMap("SELECT status, approved_at FROM requests WHERE request_id = ?::uuid", world.submittedRequestId)
        assertThat(row["status"]).isEqualTo(status)
        if (status == "pending") assertThat(row["approved_at"]).isNull()
    }
}
