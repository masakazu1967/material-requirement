package app.materialrequest.steps

import app.materialrequest.adapter.EventPayload
import app.materialrequest.relay.OutboxRelay
import app.materialrequest.support.InMemoryFifoQueue
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import org.assertj.core.api.Assertions.assertThat
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID

private val QUOTED_KINDS = Regex("\"([^\"]*)\"")

/** S5 出来事の送信と、申請の中身を読む窓口。 */
class EventSteps(
    @Autowired private val world: World,
    @Autowired private val jdbc: JdbcTemplate,
    @Autowired private val relay: OutboxRelay,
    @Autowired private val queue: InMemoryFifoQueue,
) {
    private fun runUntilIdle() {
        repeat(10) { if (relay.runOnce() == 0) return }
    }

    private fun requestUuid() = UUID.fromString(world.submittedRequestId)

    @When("出来事の送信係を動かす")
    fun runRelay() = runUntilIdle()

    @Given("キューへの送信が失敗する状態である")
    fun queueFails() {
        queue.failing = true
    }

    @Given("キューへの送信の失敗を解消する")
    fun queueRepaired() {
        queue.failing = false
    }

    @Given("次の送信の時刻を過ぎたことにする")
    fun expireBackoff() {
        jdbc.update("UPDATE outbox_delivery SET next_attempt_at = now() - interval '1 second'")
    }

    @Given("出来事を送ったあと、渡しの状況を更新する前に、送信係が止まった")
    fun crashAfterPublish() {
        queue.failAfterAccepting = true
    }

    @Then("^キューの申請ごとのグループに、種類が順に (.+) で届いている$")
    fun kindsInOrder(quoted: String) {
        val expected = QUOTED_KINDS.findAll(quoted).map { it.groupValues[1] }.toList()
        val delivered = queue.forRequest(requestUuid())
        assertThat(delivered.map { it.kind.value }).containsExactlyElementsOf(expected)
        assertThat(delivered.map { it.sequence }).isSorted
        assertThat(delivered.map { it.eventId }).doesNotHaveDuplicates()
    }

    @Then("送信された出来事は、定めた項目だけを持ち、氏名やメールアドレスを含まない")
    fun payloadHasOnlyContractFields() {
        val allowed = setOf("eventId", "sequence", "kind", "requestId", "submissionRound", "actorId", "recipientIds", "occurredAt")
        queue.delivered.forEach { event ->
            val json = world.mapper.readTree(EventPayload.toJson(world.mapper, event))
            assertThat(json.fieldNames().asSequence().toSet()).isEqualTo(allowed)
            val text = json.toString()
            assertThat(text).doesNotContain("申請 太郎", "承認 一郎", "@example", "chat-")
        }
    }

    @Then("渡しの状況は、すべて送信済みである")
    fun allSent() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_delivery WHERE status <> 'sent'", Int::class.java)).isZero()
    }

    @Then("キューには何も届いていない")
    fun nothingDelivered() {
        assertThat(queue.delivered).isEmpty()
    }

    @Then("最初の出来事の送信の回数は {int} で、次の送信の時刻が未来である")
    fun firstEventRetry(attempts: Int) {
        val row =
            jdbc.queryForMap(
                """
                SELECT d.attempts, d.next_attempt_at > now() AS in_future, d.status FROM outbox_delivery d
                JOIN outbox_event e ON e.event_id = d.event_id ORDER BY e.sequence LIMIT 1
                """.trimIndent(),
            )
        assertThat(row["attempts"]).isEqualTo(attempts)
        assertThat(row["in_future"]).isEqualTo(true)
        assertThat(row["status"]).isEqualTo("unsent")
    }

    @Then("キューには、同じ eventId の出来事が 1 件だけ残っている")
    fun deduplicated() {
        // 記録の前に止まったので、渡しの状況は未送信のまま。再開すると、同じ出来事が送り直される。
        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_delivery WHERE status = 'unsent'", Int::class.java)).isEqualTo(1)
        queue.failAfterAccepting = false
        expireBackoff()
        runUntilIdle()
        assertThat(queue.delivered).hasSize(1)
        assertThat(queue.publishAttempts.getValue(queue.delivered[0].eventId).get()).isEqualTo(2)
        allSent()
    }

    // ---- 申請の中身を読む窓口（C2） ----

    @When("提出した申請の第 {int} 回の中身を、内側の窓口から読む")
    fun readRound(round: Int) {
        world.fetch("/internal/v1/requests/${world.submittedRequestId}/rounds/$round")
    }

    @Then("内側の窓口の応答に、氏名、メールアドレス、チャットの識別子は含まれない")
    fun internalHasNoPii() {
        val text = world.result!!.response.contentAsString
        assertThat(text).doesNotContain("申請 太郎", "承認 一郎", "@example", "chat-")
        val fields =
            world
                .json()
                .fieldNames()
                .asSequence()
                .toSet()
        assertThat(fields).doesNotContain("applicantName", "email", "chatId")
    }

    @Then("応答の決定に、承認者の識別子 {string} の pending がある")
    fun internalDecision(approverId: String) {
        val decisions = world.json().get("decisions")
        val expected =
            app.materialrequest.support.Personas
                .resolveText(approverId)
        assertThat(decisions.any { it.get("approverId").asText() == expected && it.get("result").asText() == "pending" }).isTrue()
    }
}
