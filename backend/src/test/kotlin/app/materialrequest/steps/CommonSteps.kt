package app.materialrequest.steps

import app.materialrequest.adapter.FixedWorkflowSynchronizer
import app.materialrequest.support.Personas
import app.materialrequest.support.TestHr
import app.materialrequest.support.TestJwt
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import org.assertj.core.api.Assertions.assertThat
import org.springframework.beans.factory.annotation.Autowired
import java.time.Instant

/** ログイン、応答の確認など、どの機能でも使う手順。 */
class CommonSteps(
    @Autowired private val world: World,
    @Autowired private val hr: TestHr,
    @Autowired private val synchronizer: FixedWorkflowSynchronizer,
) {
    @Given("人事の情報に、固定の従業員がいる")
    fun fixedEmployees() {
        assertThat(hr.client.employees).containsKeys(Personas.applicant.employeeId, Personas.approver1.employeeId)
    }

    @Given("{string} としてログインしている")
    fun login(label: String) {
        world.token = Hooks.tokenFor(label)
    }

    @Given("内部の資格でログインしている")
    fun internalLogin() {
        world.token = TestJwt.token("svc-notification", roles = listOf("Internal.Read"))
    }

    @Given("資格が {string} である")
    fun credential(kind: String) {
        val id = Personas.applicant.employeeId
        world.token =
            when (kind) {
                "なし" -> null
                "期限切れ" -> TestJwt.token(id, expiresAt = Instant.now().minusSeconds(300))
                "署名が違う" -> TestJwt.token(id, signWithOtherKey = true)
                "宛先が違う" -> TestJwt.token(id, audience = "api://other")
                "発行者が違う" -> TestJwt.token(id, issuer = "https://evil.example.invalid/")
                else -> error("未知の資格: $kind")
            }
    }

    @Given("人事の情報が止まっている")
    fun hrDown() {
        hr.client.down = true
    }

    @Given("人事の情報の使い回しを空にして、人事の情報が止まっている")
    fun hrDownWithoutCache() {
        hr.resilient.clearCache()
        hr.client.down = true
    }

    @Given("人事の情報で、氏名の取得だけが失敗する")
    fun namesFail() {
        hr.namesFail = true
    }

    @Given("固定のワークフローの承認者は {string} である")
    fun approvers1(a: String) = setApprovers(listOf(a))

    @Given("固定のワークフローの承認者は {string} と {string} である")
    fun approvers2(
        a: String,
        b: String,
    ) = setApprovers(listOf(a, b))

    private fun setApprovers(labels: List<String>) {
        synchronizer.sync(Hooks.defaultWorkflow(labels.map { Personas.byLabel(it).employeeId }))
    }

    @Given("固定のワークフローは受け付けを停止している")
    fun workflowStopped() {
        synchronizer.sync(Hooks.defaultWorkflow(accepting = false))
    }

    @When("自分の情報を求める")
    fun me() {
        world.fetch("/v1/me")
    }

    @Then("応答の状態コードは {int}")
    fun statusIs(expected: Int) {
        assertThat(world.status()).describedAs("応答: ${world.result!!.response.contentAsString}").isEqualTo(expected)
    }

    @Then("応答の {string} は {string}")
    fun fieldIsString(
        field: String,
        expected: String,
    ) {
        assertThat(world.json().get(field)?.asText()).isEqualTo(Personas.resolveText(expected))
    }

    @Then("応答の {string} は {int}")
    fun fieldIsInt(
        field: String,
        expected: Int,
    ) {
        assertThat(world.json().get(field)?.asInt()).isEqualTo(expected)
    }

    @Then("応答の {string} は空である")
    fun fieldIsEmpty(field: String) {
        assertThat(world.json().get(field).size()).isZero()
    }

    @Then("応答の {string} に {string} がある")
    fun arrayContains(
        field: String,
        value: String,
    ) {
        assertThat(world.json().get(field).map { it.asText() }).contains(value)
    }

    @Then("応答に {string} は含まれない")
    fun fieldAbsent(field: String) {
        assertThat(world.json().has(field)).isFalse()
    }

    @Then("応答の問題の種類は {string}")
    fun problemType(type: String) {
        assertThat(world.result!!.response.contentType).startsWith("application/problem+json")
        assertThat(world.json().get("type").asText()).isEqualTo("urn:material-request:problem:$type")
    }

    @Then("応答の errors に {string} がある")
    fun errorsContain(field: String) {
        val fields = world.json().get("errors").map { it.get("field").asText() }
        assertThat(fields).contains(field)
        // 項目の誤りは、日本語と英語の文を持つ。
        world.json().get("errors").forEach {
            assertThat(it.get("messages").get("ja").asText()).isNotBlank()
            assertThat(it.get("messages").get("en").asText()).isNotBlank()
        }
    }

    @Then("応答の ETag は {string}")
    fun etag(version: String) {
        assertThat(world.result!!.response.getHeader("ETag")).isEqualTo("\"$version\"")
    }

    @Then("応答の見出し {string} は {string}")
    fun headerIs(
        name: String,
        value: String,
    ) {
        assertThat(world.result!!.response.getHeader(name)).isEqualTo(value)
    }

    @Then("応答の見出し {string} に {string} を含む")
    fun headerContains(
        name: String,
        value: String,
    ) {
        assertThat(world.result!!.response.getHeader(name)).contains(value)
    }

    @Then("応答に Access-Control-Allow-Origin の見出しはない")
    fun noCors() {
        assertThat(world.result!!.response.getHeader("Access-Control-Allow-Origin")).isNull()
    }

    @Then("応答の conflict の currentStatus は {string}")
    fun conflictStatus(status: String) {
        assertThat(
            world
                .json()
                .get("conflict")
                .get("currentStatus")
                .asText(),
        ).isEqualTo(status)
    }

    @Then("応答の conflict の changedByName は {string}")
    fun conflictName(name: String) {
        assertThat(
            world
                .json()
                .get("conflict")
                .get("changedByName")
                .asText(),
        ).isEqualTo(name)
    }

    @Then("応答の conflict に changedByName はない")
    fun conflictNoName() {
        assertThat(world.json().get("conflict").has("changedByName")).isFalse()
    }
}
