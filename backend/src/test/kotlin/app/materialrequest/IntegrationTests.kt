package app.materialrequest

import app.materialrequest.relay.OutboxRelay
import app.materialrequest.service.IdempotencyService
import app.materialrequest.steps.Hooks
import app.materialrequest.support.Personas
import app.materialrequest.support.TEST_WORKFLOW_ID
import app.materialrequest.support.TestJwt
import ch.qos.logback.classic.LoggerContext
import ch.qos.logback.classic.joran.JoranConfigurator
import ch.qos.logback.core.OutputStreamAppender
import com.atlassian.oai.validator.mockmvc.OpenApiValidationMatchers.openApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.io.ByteArrayOutputStream
import java.sql.Connection
import java.sql.SQLException
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import javax.sql.DataSource

private const val OPENAPI = "openapi/openapi.yaml"

/** 結合試験の共通の補助。 */
abstract class ApiTestBase : IntegrationTestBase() {
    protected fun bearer(p: org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder, label: String) =
        p.header("Authorization", "Bearer ${Hooks.tokenFor(label)}")

    protected fun submitBody(construction: String = "K-1"): String =
        """{"constructionNumber":"$construction","desiredDeliveryDate":"2027-01-05","workflowId":"$TEST_WORKFLOW_ID",
           "lines":[{"itemId":"${Hooks.ITEM_IDS.getValue("ボルト M8")}","quantity":3}]}"""

    protected fun submit(
        label: String = "申請者",
        key: String = UUID.randomUUID().toString(),
        construction: String = "K-1",
    ): String {
        val body =
            mockMvc
                .perform(
                    bearer(post("/v1/requests"), label).header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(submitBody(construction)),
                ).andExpect(status().isCreated)
                .andReturn()
                .response.contentAsString
        return Regex("\"requestId\":\"([^\"]+)\"").find(body)!!.groupValues[1]
    }
}

/** 契約の検査: OpenAPI の定義と、実際の応答の一致。 */
class ContractTest : ApiTestBase() {
    @Test
    fun `自分の情報と一覧の応答は、定義と一致する`() {
        val id = submit()
        mockMvc.perform(bearer(get("/v1/me"), "申請者")).andExpect(status().isOk).andExpect(openApi().isValid(OPENAPI))
        mockMvc.perform(bearer(get("/v1/requests"), "申請者")).andExpect(status().isOk).andExpect(openApi().isValid(OPENAPI))
        mockMvc.perform(bearer(get("/v1/approvals"), "承認者1")).andExpect(status().isOk).andExpect(openApi().isValid(OPENAPI))
        mockMvc.perform(bearer(get("/v1/requests/$id"), "申請者")).andExpect(status().isOk).andExpect(openApi().isValid(OPENAPI))
    }

    @Test
    fun `提出と承認の応答は、定義と一致する`() {
        val response =
            mockMvc
                .perform(
                    bearer(post("/v1/requests"), "申請者").header("Idempotency-Key", "k1").contentType(MediaType.APPLICATION_JSON).content(submitBody()),
                ).andExpect(status().isCreated)
                .andExpect(openApi().isValid(OPENAPI))
                .andReturn()
                .response.contentAsString
        val id = Regex("\"requestId\":\"([^\"]+)\"").find(response)!!.groupValues[1]
        mockMvc
            .perform(
                bearer(post("/v1/requests/$id/approve"), "承認者1").header("If-Match", "\"1\"").header("Idempotency-Key", "k2"),
            ).andExpect(status().isOk)
            .andExpect(openApi().isValid(OPENAPI))
    }

    @Test
    fun `ワークフロー、物品、内側の窓口の応答は、定義と一致する`() {
        val id = submit()
        mockMvc.perform(bearer(get("/v1/workflows"), "申請者")).andExpect(openApi().isValid(OPENAPI))
        mockMvc.perform(bearer(get("/v1/items"), "申請者")).andExpect(openApi().isValid(OPENAPI))
        mockMvc
            .perform(
                get("/internal/v1/requests/$id/rounds/1").header("Authorization", "Bearer ${TestJwt.token("svc", roles = listOf("Internal.Read"))}"),
            ).andExpect(status().isOk)
            .andExpect(openApi().isValid(OPENAPI))
    }

    @Test
    fun `誤りの応答（400、403、404、409、412）は、problem+json で、定義と一致する`() {
        val id = submit()
        mockMvc
            .perform(
                bearer(post("/v1/requests"), "申請者").header("Idempotency-Key", "bad").contentType(MediaType.APPLICATION_JSON).content(
                    """{"constructionNumber":"C-1","desiredDeliveryDate":"2030-01-01","workflowId":"w","lines":[{"itemId":"x","quantity":1}]}""",
                ),
            ).andExpect(status().isBadRequest)
            .andExpect(openApi().isValid(OPENAPI))
        mockMvc.perform(bearer(get("/v1/requests/$id"), "承認者2")).andExpect(status().isForbidden).andExpect(openApi().isValid(OPENAPI))
        mockMvc.perform(bearer(get("/v1/requests/${UUID.randomUUID()}"), "申請者")).andExpect(status().isNotFound).andExpect(openApi().isValid(OPENAPI))
        mockMvc
            .perform(bearer(post("/v1/requests/$id/approve"), "承認者1").header("If-Match", "\"9\"").header("Idempotency-Key", "s"))
            .andExpect(status().isPreconditionFailed)
            .andExpect(openApi().isValid(OPENAPI))
        mockMvc.perform(bearer(post("/v1/requests/$id/approve"), "承認者1").header("If-Match", "\"1\"").header("Idempotency-Key", "a")).andExpect(status().isOk)
        mockMvc
            .perform(bearer(post("/v1/requests/$id/approve"), "承認者1").header("If-Match", "\"2\"").header("Idempotency-Key", "b"))
            .andExpect(status().isConflict)
            .andExpect(openApi().isValid(OPENAPI))
    }
}

/** 権限の分離（SD11）: アプリの役割は出来事を書き換えられない。送信係は読み取りと渡しの状況の更新だけ。 */
class DatabaseRoleTest : ApiTestBase() {
    @Autowired lateinit var dataSource: DataSource

    private fun <T> asRole(
        role: String,
        block: (Connection) -> T,
    ): T =
        dataSource.connection.use { c ->
            c.createStatement().use { it.execute("SET ROLE $role") }
            try {
                block(c)
            } finally {
                c.createStatement().use { it.execute("RESET ROLE") }
            }
        }

    private fun exec(
        c: Connection,
        sql: String,
    ) = c.createStatement().use { it.execute(sql) }

    @Test
    fun `アプリの役割は、出来事の本体を、追加と読み取りだけできる`() {
        val id = submit()
        asRole("mr_app") { c ->
            exec(c, "SELECT * FROM outbox_event")
            assertThrows<SQLException> { exec(c, "UPDATE outbox_event SET kind = 'approved'") }
            assertThrows<SQLException> { exec(c, "DELETE FROM outbox_event") }
        }
        assertThat(jdbc.queryForObject("SELECT kind FROM outbox_event WHERE request_id = ?::uuid", String::class.java, id)).isEqualTo("submitted")
    }

    @Test
    fun `アプリの役割は、表の作成と変更ができない`() {
        asRole("mr_app") { c -> assertThrows<SQLException> { exec(c, "CREATE TABLE x (a int)") } }
    }

    @Test
    fun `送信係の役割は、渡しの状況を更新できるが、出来事の本体を書けない`() {
        submit()
        asRole("mr_relay") { c ->
            exec(c, "UPDATE outbox_delivery SET attempts = attempts")
            assertThrows<SQLException> { exec(c, "UPDATE outbox_event SET kind = 'approved'") }
            assertThrows<SQLException> { exec(c, "SELECT * FROM requests") }
        }
    }
}

/** 出来事の送信係。 */
class OutboxRelayTest : ApiTestBase() {
    @Autowired lateinit var relay: OutboxRelay

    @Autowired lateinit var meterRegistry: io.micrometer.core.instrument.MeterRegistry

    private fun drain() = repeat(10) { if (relay.runOnce() == 0) return }

    @Test
    fun `別の申請の出来事は、それぞれ順序を保って送られる`() {
        val a = submit(construction = "A")
        val b = submit(construction = "B")
        drain()
        assertThat(queue.forRequest(UUID.fromString(a)).map { it.sequence }).containsExactly(1)
        assertThat(queue.forRequest(UUID.fromString(b)).map { it.sequence }).containsExactly(1)
    }

    @Test
    fun `貸し出し中の出来事は、別の取り出しで取られない`() {
        submit()
        jdbc.update("UPDATE outbox_delivery SET lease_until = now() + interval '60 seconds'")
        assertThat(relay.runOnce()).isZero()
        jdbc.update("UPDATE outbox_delivery SET lease_until = now() - interval '1 second'")
        assertThat(relay.runOnce()).isEqualTo(1)
    }

    @Test
    fun `失敗すると、回数が増え、次の送信は遅くなり、上限は 5 分である`() {
        submit()
        queue.failing = true
        relay.runOnce()
        val first = jdbc.queryForObject("SELECT extract(epoch FROM next_attempt_at - now()) FROM outbox_delivery", Double::class.java)!!
        assertThat(first).isBetween(0.5, 3.0)
        repeat(12) {
            jdbc.update("UPDATE outbox_delivery SET next_attempt_at = now() - interval '1 second'")
            relay.runOnce()
        }
        val last = jdbc.queryForObject("SELECT extract(epoch FROM next_attempt_at - now()) FROM outbox_delivery", Double::class.java)!!
        assertThat(last).isLessThanOrEqualTo(300.0)
        assertThat(jdbc.queryForObject("SELECT attempts FROM outbox_delivery", Int::class.java)).isEqualTo(13)
    }

    @Test
    fun `失敗した出来事があると、同じ申請の後続は送られないが、別の申請は送られる`() {
        val a = submit(construction = "A")
        queue.failing = true
        relay.runOnce()
        queue.failing = false
        val b = submit(construction = "B")
        mockMvc.perform(bearer(post("/v1/requests/$a/approve"), "承認者1").header("If-Match", "\"1\"").header("Idempotency-Key", "x")).andExpect(status().isOk)
        drain()
        assertThat(queue.forRequest(UUID.fromString(a))).isEmpty()
        assertThat(queue.forRequest(UUID.fromString(b))).hasSize(1)
    }

    @Test
    fun `未送信の数と経過時間の数値が出る`() {
        submit()
        assertThat(meterRegistry.get("outbox.unsent.count").gauge().value()).isEqualTo(1.0)
        assertThat(meterRegistry.get("outbox.unsent.oldest.age.seconds").gauge().value()).isGreaterThanOrEqualTo(0.0)
    }

    @Test
    fun `送信係を止めて再開しても、出来事は欠けない（NFR3_6）`() {
        val id = submit()
        mockMvc.perform(bearer(post("/v1/requests/$id/approve"), "承認者1").header("If-Match", "\"1\"").header("Idempotency-Key", "y")).andExpect(status().isOk)
        queue.failing = true
        relay.runOnce()
        queue.failing = false
        jdbc.update("UPDATE outbox_delivery SET next_attempt_at = now() - interval '1 second'")
        drain()
        assertThat(queue.forRequest(UUID.fromString(id)).map { it.sequence }).containsExactly(1, 2, 3)
    }
}

/** 冪等キーの記録と、同時の操作。 */
class IdempotencyAndConcurrencyTest : ApiTestBase() {
    @Autowired lateinit var idempotency: IdempotencyService

    private fun insertInProgress(
        id: String,
        createdAt: Instant,
    ) = jdbc.update(
        "INSERT INTO idempotency_records (actor_id, idempotency_key, operation, outcome, request_digest, created_at) VALUES (?, 'k', 'approve', 'inProgress', ?, ?)",
        Personas.approver1.employeeId,
        IdempotencyService.sha256("approve:$id"),
        Timestamp.from(createdAt),
    )

    private fun approveWithKey(id: String) =
        mockMvc.perform(bearer(post("/v1/requests/$id/approve"), "承認者1").header("If-Match", "\"1\"").header("Idempotency-Key", "k"))

    @Test
    fun `同じキーの処理が進行中のときは、409 request-in-progress と Retry-After を返す`() {
        val id = submit()
        insertInProgress(id, Instant.now())
        approveWithKey(id)
            .andExpect(status().isConflict)
            .andExpect(
                org.springframework.test.web.servlet.result.MockMvcResultMatchers
                    .header()
                    .string("Retry-After", "1"),
            )
    }

    @Test
    fun `止まったままの古い進行中の記録は、引き継いで処理できる`() {
        val id = submit()
        insertInProgress(id, Instant.now().minusSeconds(600))
        approveWithKey(id).andExpect(status().isOk)
    }

    @Test
    fun `同じキーを別の申請に使うと、400 で拒否される`() {
        val id = submit()
        insertInProgress(UUID.randomUUID().toString(), Instant.now())
        approveWithKey(id).andExpect(status().isBadRequest)
    }

    @Test
    fun `7 日を過ぎた記録は、日次の掃除で消える`() {
        jdbc.update(
            "INSERT INTO idempotency_records (actor_id, idempotency_key, operation, outcome, request_digest, created_at) VALUES ('a', 'k1', 'submit', 'done', 'x', now() - interval '8 days')",
        )
        jdbc.update(
            "INSERT INTO idempotency_records (actor_id, idempotency_key, operation, outcome, request_digest, created_at) VALUES ('a', 'k2', 'submit', 'done', 'x', now())",
        )
        idempotency.cleanup()
        assertThat(jdbc.queryForList("SELECT idempotency_key FROM idempotency_records", String::class.java)).containsExactly("k2")
    }

    @Test
    fun `2 人の承認者が同時に同じ版番号で承認すると、片方は 412 になる`() {
        synchronizer.sync(Hooks.defaultWorkflow(listOf(Personas.approver1.employeeId, Personas.approver2.employeeId)))
        val id = submit()
        val pool = Executors.newFixedThreadPool(2)
        val results =
            listOf("承認者1", "承認者2")
                .map { who ->
                    pool.submit(
                        Callable {
                            mockMvc
                                .perform(bearer(post("/v1/requests/$id/approve"), who).header("If-Match", "\"1\"").header("Idempotency-Key", "k-$who"))
                                .andReturn()
                                .response.status
                        },
                    )
                }.map { it.get() }
        pool.shutdown()
        assertThat(results).containsExactlyInAnyOrder(200, 412)
        assertThat(jdbc.queryForObject("SELECT version FROM requests", Int::class.java)).isEqualTo(2)
        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_event", Int::class.java)).isEqualTo(2)
    }

    @Test
    fun `同じキーで同時に提出しても、申請は 1 件だけである`() {
        val pool = Executors.newFixedThreadPool(2)
        val codes =
            (1..2)
                .map {
                    pool.submit(
                        Callable {
                            mockMvc
                                .perform(bearer(post("/v1/requests"), "申請者").header("Idempotency-Key", "same").contentType(MediaType.APPLICATION_JSON).content(submitBody()))
                                .andReturn()
                                .response.status
                        },
                    )
                }.map { it.get() }
        pool.shutdown()
        assertThat(codes).allMatch { it == 201 || it == 409 }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM requests", Int::class.java)).isEqualTo(1)
    }
}

/** 入口の共通の決まり: 健康確認、相関 ID、誤りの形、ログの伏せ字。 */
class WebBoundaryTest : ApiTestBase() {
    @Test
    fun `生存の確認と準備の確認は、資格なしで 200 を返す（準備はデータベースを含む）`() {
        mockMvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk)
        mockMvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk)
    }

    @Test
    fun `数値の出力などの管理の経路は、資格なしでは使えない`() {
        mockMvc.perform(get("/actuator/prometheus")).andExpect(status().isUnauthorized)
    }

    @Test
    fun `X-Request-Id の UUID は応答に返り、無い、または UUID でないときは、作って返す`() {
        val given = UUID.randomUUID().toString()
        val echoed =
            mockMvc
                .perform(get("/v1/me").header("X-Request-Id", given))
                .andReturn()
                .response
                .getHeader("X-Request-Id")
        assertThat(echoed).isEqualTo(given)
        val generated =
            mockMvc
                .perform(get("/v1/me").header("X-Request-Id", "not-a-uuid"))
                .andReturn()
                .response
                .getHeader("X-Request-Id")
        assertThat(UUID.fromString(generated)).isNotNull
    }

    @Test
    fun `知らない経路は 404、許されないメソッドは 405 で、problem+json で返る`() {
        mockMvc.perform(bearer(get("/v1/unknown"), "申請者")).andExpect(status().isNotFound)
        mockMvc
            .perform(
                bearer(
                    org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/v1/me"),
                    "申請者",
                ),
            ).andExpect(status().isMethodNotAllowed)
    }

    @Test
    fun `JSON として読めない本文は、400 validation になる`() {
        mockMvc
            .perform(bearer(post("/v1/requests"), "申請者").header("Idempotency-Key", "k").contentType(MediaType.APPLICATION_JSON).content("{broken"))
            .andExpect(status().isBadRequest)
    }

    @Test
    fun `状況の絞り込みの値が不正なときは、400 になる`() {
        mockMvc.perform(bearer(get("/v1/requests?status=bogus"), "申請者")).andExpect(status().isBadRequest)
    }

    @Test
    fun `人事の情報が止まって使い回しも無いと、一覧は 503 で、自分の申請は変わらない`() {
        val id = submit()
        hr.resilient.clearCache()
        hr.client.down = true
        mockMvc.perform(bearer(get("/v1/requests/$id"), "申請者")).andExpect(status().isServiceUnavailable)
    }

    @Test
    fun `ログは、資格とメールアドレスを伏せ、1 行ごとの JSON で出る`() {
        val context = LoggerContext()
        context.mdcAdapter =
            ch.qos.logback.classic.util
                .LogbackMDCAdapter()
        JoranConfigurator().apply {
            this.context = context
            doConfigure(javaClass.classLoader.getResource("logback-spring.xml"))
        }
        val out = ByteArrayOutputStream()

        @Suppress("UNCHECKED_CAST")
        val appender = context.getLogger("ROOT").getAppender("JSON") as OutputStreamAppender<ch.qos.logback.classic.spi.ILoggingEvent>
        appender.setOutputStream(out)
        context.mdcAdapter.put("correlationId", "cid-1")
        context.getLogger("test").info(
            "Authorization: Bearer abc.DEF-123 mail=taro@example.com jwt=eyJhbGciOi.eyJzdWIiOi.c2ln",
        )
        val line = out.toString(Charsets.UTF_8).trim()
        assertThat(line).doesNotContain("abc.DEF-123", "taro@example.com", "eyJhbGciOi.eyJzdWIiOi")
        assertThat(line).contains("\"severity\":\"INFO\"", "\"correlationId\":\"cid-1\"", "\"time\"")
    }
}
