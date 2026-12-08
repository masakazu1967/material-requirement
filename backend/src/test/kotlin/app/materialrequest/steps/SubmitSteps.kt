package app.materialrequest.steps

import app.materialrequest.support.Personas
import app.materialrequest.support.TEST_WORKFLOW_ID
import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import org.assertj.core.api.Assertions.assertThat
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.math.BigDecimal
import java.util.UUID

/** S2 提出、S4 の承認の準備、出来事の確認。 */
class SubmitSteps(
    @Autowired private val world: World,
    @Autowired private val jdbc: JdbcTemplate,
) {
    @Given("工事番号 {string} と希望納期 {string} の申請を用意する")
    fun prepare(
        construction: String,
        date: String,
    ) {
        world.draft =
            Draft().apply {
                constructionNumber = placeholder(construction)
                desiredDeliveryDate = date
            }
    }

    @Given("工事番号 {string} の申請を、希望納期なしで用意する")
    fun prepareWithoutDate(construction: String) {
        world.draft =
            Draft().apply {
                constructionNumber = construction
                desiredDeliveryDate = null
            }
    }

    @Given("明細に物品 {string} を数量 {string} で足す")
    fun addLine(
        item: String,
        quantity: String,
    ) {
        world.draft.lines += Hooks.ITEM_IDS.getValue(item) to quantity
    }

    @Given("明細に物品 {string} を数量 {string} で {int} 行足す")
    fun addLines(
        item: String,
        quantity: String,
        count: Int,
    ) {
        repeat(count) { world.draft.lines += Hooks.ITEM_IDS.getValue(item) to quantity }
    }

    @Given("存在しない物品を数量 {string} で明細に足す")
    fun addMissingItem(quantity: String) {
        world.draft.lines += UUID.randomUUID().toString() to quantity
    }

    @Given("ワークフローを {string} にする")
    fun chooseWorkflow(kind: String) {
        world.draft.workflowId =
            when (kind) {
                "未選択" -> null
                "存在しない" -> UUID.randomUUID().toString()
                "固定" -> TEST_WORKFLOW_ID
                else -> error("未知の指定: $kind")
            }
    }

    @When("提出する")
    fun submit() {
        world.submit(world.token, UUID.randomUUID().toString())
    }

    @When("冪等キー {string} で提出する")
    fun submitWithKey(key: String) {
        world.submit(world.token, key)
    }

    @When("冪等キーなしで提出する")
    fun submitWithoutKey() {
        world.submit(world.token, null)
    }

    @Given("出来事の保存が失敗する状態である")
    fun failOutbox() {
        jdbc.execute(
            """
            CREATE FUNCTION fail_outbox() RETURNS trigger AS ${'$'}${'$'}
            BEGIN RAISE EXCEPTION '出来事の保存の失敗（試験）'; END
            ${'$'}${'$'} LANGUAGE plpgsql
            """.trimIndent(),
        )
        jdbc.execute("CREATE TRIGGER fail_outbox BEFORE INSERT ON outbox_event FOR EACH ROW EXECUTE FUNCTION fail_outbox()")
    }

    @Given("出来事の保存の失敗を解消する")
    fun repairOutbox() {
        jdbc.execute("DROP TRIGGER IF EXISTS fail_outbox ON outbox_event")
        jdbc.execute("DROP FUNCTION IF EXISTS fail_outbox()")
    }

    @Then("申請は {int} 件保存されている")
    fun requestCount(expected: Int) {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM requests", Int::class.java)).isEqualTo(expected)
    }

    @Then("出来事は {int} 件保存されている")
    fun eventCount(expected: Int) {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_event", Int::class.java)).isEqualTo(expected)
    }

    @Then("提出した申請の提出の回は {int} である")
    fun round(expected: Int) {
        assertThat(jdbc.queryForObject("SELECT submission_round FROM requests WHERE request_id = ?::uuid", Int::class.java, requestId())).isEqualTo(expected)
    }

    @Then("提出した申請の工事番号は {string} である")
    fun construction(expected: String) {
        assertThat(jdbc.queryForObject("SELECT construction_number FROM requests WHERE request_id = ?::uuid", String::class.java, requestId())).isEqualTo(expected)
    }

    @Then("提出した申請の明細は {int} 行で、1 行目は物品名 {string}、単位 {string}、数量 {string} である")
    fun firstLine(
        count: Int,
        name: String,
        unit: String,
        quantity: String,
    ) {
        val lines = jdbc.queryForList("SELECT item_name, unit_name, quantity FROM request_lines WHERE request_id = ?::uuid ORDER BY line_no", requestId())
        assertThat(lines).hasSize(count)
        assertThat(lines[0]["item_name"]).isEqualTo(name)
        assertThat(lines[0]["unit_name"]).isEqualTo(unit)
        assertThat(lines[0]["quantity"] as BigDecimal).isEqualByComparingTo(BigDecimal(quantity))
    }

    @Then("提出した申請の明細は {int} 行である")
    fun lineCount(count: Int) {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM request_lines WHERE request_id = ?::uuid", Int::class.java, requestId())).isEqualTo(count)
    }

    @Then("提出した申請の承認の決定は、承認者 {string} と {string} の未決である")
    fun decisions2(
        a: String,
        b: String,
    ) = decisions(listOf(a, b))

    @Then("提出した申請の承認の決定は、承認者 {string} の未決である")
    fun decisions1(a: String) = decisions(listOf(a))

    private fun decisions(labels: List<String>) {
        val rows = jdbc.queryForList("SELECT approver_id, result, decided_at FROM approval_decisions WHERE request_id = ?::uuid ORDER BY approver_id", requestId())
        assertThat(rows.map { it["approver_id"] }).containsExactlyInAnyOrderElementsOf(labels.map { Personas.byLabel(it).employeeId })
        assertThat(rows.map { it["result"] }).containsOnly("pending")
        assertThat(rows.map { it["decided_at"] }).containsOnlyNulls()
    }

    @Then("出来事が次の順で保存されている")
    fun events(table: DataTable) {
        val rows =
            jdbc.queryForList(
                "SELECT sequence, kind, recipient_ids FROM outbox_event WHERE request_id = ?::uuid ORDER BY sequence",
                requestId(),
            )
        val expected = table.asMaps()
        assertThat(rows).hasSameSizeAs(expected)
        expected.forEachIndexed { i, row ->
            assertThat(rows[i]["sequence"]).isEqualTo(row.getValue("sequence").toInt())
            assertThat(rows[i]["kind"]).isEqualTo(row.getValue("kind"))
            val recipients = (rows[i]["recipient_ids"] as java.sql.Array).array as Array<*>
            val wanted =
                row["recipients"]
                    .orEmpty()
                    .split(",")
                    .filter { it.isNotBlank() }
                    .map { Personas.byLabel(it.trim()).employeeId }
            assertThat(recipients.toList()).containsExactlyInAnyOrderElementsOf(wanted)
        }
    }

    @Then("2 回の応答の申請の識別子は同じである")
    fun sameRequestId() {
        val ids =
            world.results.takeLast(2).map {
                world.mapper
                    .readTree(it.response.contentAsString)
                    .get("requestId")
                    .asText()
            }
        assertThat(ids).hasSize(2)
        assertThat(ids[0]).isEqualTo(ids[1])
    }

    private fun requestId(): String =
        world.result?.takeIf { it.response.status == 201 }?.let { world.json().get("requestId").asText() }
            ?: world.submittedRequestId
            ?: jdbc.queryForObject("SELECT request_id::text FROM requests ORDER BY first_submitted_at DESC LIMIT 1", String::class.java)!!

    private fun placeholder(text: String) =
        when (text) {
            "(空)" -> ""
            "(空白のみ)" -> "   "
            else -> text
        }
}
