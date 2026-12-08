package app.materialrequest

import app.materialrequest.config.AppProperties
import app.materialrequest.config.ConfigValidator
import app.materialrequest.config.JwtSupport
import app.materialrequest.service.IdempotencyService
import app.materialrequest.service.SubmitInput
import app.materialrequest.service.SubmitLineInput
import app.materialrequest.service.SubmitValidator
import app.materialrequest.support.TestJwt
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.security.oauth2.jwt.JwtException
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

class ConfigValidatorTest {
    private fun workflow(
        id: String = UUID.randomUUID().toString(),
        name: String = "標準",
        approvers: List<String> = listOf("a"),
    ) = AppProperties(workflow = AppProperties.Workflow(id, name, "ALL", true, approvers))

    @Test
    fun `固定のワークフローが無いときは、設定の誤りになる`() {
        assertThat(ConfigValidator.validate(AppProperties())).isNotEmpty()
    }

    @Test
    fun `識別子が UUID でないときは、誤りになる`() {
        assertThat(ConfigValidator.validate(workflow(id = "not-a-uuid"))).anyMatch { it.contains("UUID") }
    }

    @Test
    fun `承認者が 0 人のときは、誤りになる`() {
        assertThat(ConfigValidator.validate(workflow(approvers = emptyList()))).anyMatch { it.contains("0 人") }
    }

    @Test
    fun `承認者が 6 人以上のときは、誤りになる`() {
        assertThat(ConfigValidator.validate(workflow(approvers = (1..6).map { "a$it" }))).anyMatch { it.contains("6 人") }
    }

    @Test
    fun `承認者の重複は、誤りになる`() {
        assertThat(ConfigValidator.validate(workflow(approvers = listOf("a", "a")))).isNotEmpty()
    }

    @Test
    fun `承認者が 5 人までなら、誤りはない`() {
        assertThat(ConfigValidator.validate(workflow(approvers = (1..5).map { "a$it" }))).isEmpty()
    }
}

class SubmitValidatorTest {
    private val item = UUID.randomUUID().toString()

    private fun input(
        construction: String? = "K-1",
        date: String? = "2026-12-24",
        workflow: String? = "wf",
        lines: List<SubmitLineInput>? = listOf(SubmitLineInput(item, BigDecimal("1"))),
    ) = SubmitInput(construction, date, workflow, lines)

    private fun fields(input: SubmitInput) = SubmitValidator.validate(input).second.map { it.field }

    @Test
    fun `正しい入力は、誤りがなく、数量は小数 2 桁にそろう`() {
        val (valid, errors) = SubmitValidator.validate(input(lines = listOf(SubmitLineInput(item, BigDecimal("1.5")))))
        assertThat(errors).isEmpty()
        assertThat(valid!!.lines[0].quantity.toPlainString()).isEqualTo("1.50")
    }

    @Test
    fun `誤りは、項目ごとにまとめて返る`() {
        assertThat(fields(input(construction = "", date = "x", workflow = "", lines = emptyList())))
            .containsExactlyInAnyOrder("constructionNumber", "desiredDeliveryDate", "workflowId", "lines")
    }

    @Test
    fun `数量の境界を判定する`() {
        listOf("0.01", "99999.99", "1.230").forEach { assertThat(SubmitValidator.isValidQuantity(BigDecimal(it))).isTrue() }
        listOf("0", "0.009", "100000", "1.234", "-1").forEach { assertThat(SubmitValidator.isValidQuantity(BigDecimal(it))).isFalse() }
    }

    @Test
    fun `行の物品の識別子が UUID でないときは、その行の誤りになる`() {
        assertThat(fields(input(lines = listOf(SubmitLineInput("x", BigDecimal("1")))))).containsExactly("lines[0].itemId")
    }

    @Test
    fun `数量が無い行は、誤りになる`() {
        assertThat(fields(input(lines = listOf(SubmitLineInput(item, null))))).containsExactly("lines[0].quantity")
    }

    @Test
    fun `工事番号は前後の空白を除いて数える`() {
        assertThat(SubmitValidator.validate(input(construction = " 1234567890 ")).first!!.constructionNumber).isEqualTo("1234567890")
    }
}

class JwtValidatorTest {
    private val auth = AppProperties.Auth(issuer = TestJwt.ISSUER, audience = TestJwt.AUDIENCE, clockSkewSeconds = 60)
    private val decoder = TestJwt.decoder(auth)

    @Test
    fun `有効な資格は通る`() {
        assertThat(decoder.decode(TestJwt.token("e1")).getClaimAsString("oid")).isEqualTo("e1")
    }

    @Test
    fun `時計のずれ 60 秒以内の期限切れは通る`() {
        decoder.decode(TestJwt.token("e1", expiresAt = Instant.now().minusSeconds(30)))
    }

    @Test
    fun `時計のずれを超えた期限切れは拒否される`() {
        org.junit.jupiter.api.Assertions.assertThrows(JwtException::class.java) {
            decoder.decode(TestJwt.token("e1", expiresAt = Instant.now().minusSeconds(120)))
        }
    }

    @Test
    fun `宛先と発行者が違う資格は拒否される`() {
        org.junit.jupiter.api.Assertions
            .assertThrows(JwtException::class.java) { decoder.decode(TestJwt.token("e1", audience = "x")) }
        org.junit.jupiter.api.Assertions
            .assertThrows(JwtException::class.java) { decoder.decode(TestJwt.token("e1", issuer = "x")) }
        assertThat(JwtSupport.validator(auth)).isNotNull
    }

    @Test
    fun `要約値は同じ入力で同じ、違う入力で違う`() {
        assertThat(IdempotencyService.sha256("a")).isEqualTo(IdempotencyService.sha256("a")).isNotEqualTo(IdempotencyService.sha256("b"))
    }
}
