package app.materialrequest.steps

import app.materialrequest.adapter.FixedWorkflowSynchronizer
import app.materialrequest.config.AppProperties
import app.materialrequest.support.InMemoryFifoQueue
import app.materialrequest.support.Personas
import app.materialrequest.support.TEST_WORKFLOW_ID
import app.materialrequest.support.TEST_WORKFLOW_NAME
import app.materialrequest.support.TestBeans
import app.materialrequest.support.TestContextInitializer
import app.materialrequest.support.TestHr
import app.materialrequest.support.TestJwt
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import io.cucumber.java.After
import io.cucumber.java.Before
import io.cucumber.spring.CucumberContextConfiguration
import io.cucumber.spring.ScenarioScope
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.ContextConfiguration
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import java.math.BigDecimal
import java.util.UUID

@CucumberContextConfiguration
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = [TestContextInitializer::class])
@Import(TestBeans::class)
class CucumberSpringConfiguration

/** 提出の下書き（画面 2 で入力した内容に当たる）。 */
class Draft {
    var constructionNumber: String? = "K-100"
    var desiredDeliveryDate: String? = "2026-12-24"
    var workflowId: String? = TEST_WORKFLOW_ID
    val lines = mutableListOf<Pair<String, String>>()
}

/** 1 つのシナリオの状態。 */
@Component
@ScenarioScope
class World(
    private val mockMvc: MockMvc,
    val mapper: ObjectMapper,
) {
    var token: String? = null
    var draft = Draft()
    var result: MvcResult? = null
    val results = mutableListOf<MvcResult>()
    var submittedRequestId: String? = null

    fun json(): JsonNode = mapper.readTree(result!!.response.contentAsString)

    fun status(): Int = result!!.response.status

    fun perform(builder: MockHttpServletRequestBuilder): MvcResult {
        token?.let { builder.header("Authorization", "Bearer $it") }
        return mockMvc.perform(builder).andReturn().also {
            result = it
            results += it
        }
    }

    fun fetch(
        url: String,
        asToken: String? = token,
    ): MvcResult {
        val builder = get(url)
        asToken?.let { builder.header("Authorization", "Bearer $it") }
        return mockMvc.perform(builder).andReturn().also {
            result = it
            results += it
        }
    }

    fun submitBody(draft: Draft = this.draft): String {
        val node: ObjectNode = mapper.createObjectNode()
        draft.constructionNumber?.let { node.put("constructionNumber", it) }
        draft.desiredDeliveryDate?.let { node.put("desiredDeliveryDate", it) }
        draft.workflowId?.let { node.put("workflowId", it) }
        val lines = node.putArray("lines")
        draft.lines.forEach { (itemId, quantity) ->
            lines.addObject().apply {
                put("itemId", itemId)
                put("quantity", BigDecimal(quantity))
            }
        }
        return mapper.writeValueAsString(node)
    }

    fun submit(
        asToken: String?,
        key: String?,
        body: String = submitBody(),
    ): MvcResult {
        val builder = post("/v1/requests").contentType(MediaType.APPLICATION_JSON).content(body)
        key?.let { builder.header("Idempotency-Key", it) }
        asToken?.let { builder.header("Authorization", "Bearer $it") }
        return mockMvc.perform(builder).andReturn().also {
            result = it
            results += it
        }
    }

    fun approve(
        asToken: String?,
        requestId: String,
        version: String?,
        key: String?,
    ): MvcResult {
        val builder = post("/v1/requests/$requestId/approve")
        version?.let { builder.header("If-Match", "\"$it\"") }
        key?.let { builder.header("Idempotency-Key", it) }
        asToken?.let { builder.header("Authorization", "Bearer $it") }
        return mockMvc.perform(builder).andReturn().also {
            result = it
            results += it
        }
    }
}

/** シナリオごとの初期化。表を空にし、固定のワークフローと、代わりの状態を戻す。 */
class Hooks(
    @Autowired private val jdbc: JdbcTemplate,
    @Autowired private val hr: TestHr,
    @Autowired private val queue: InMemoryFifoQueue,
    @Autowired private val synchronizer: FixedWorkflowSynchronizer,
) {
    @Before
    fun reset() {
        jdbc.execute("DROP TRIGGER IF EXISTS fail_outbox ON outbox_event")
        jdbc.execute("DROP FUNCTION IF EXISTS fail_outbox()")
        jdbc.execute("TRUNCATE outbox_delivery, outbox_event, approval_decisions, request_lines, idempotency_records, requests CASCADE")
        hr.reset()
        queue.reset()
        synchronizer.sync(defaultWorkflow())
    }

    @After
    fun cleanup() {
        jdbc.execute("DROP TRIGGER IF EXISTS fail_outbox ON outbox_event")
        jdbc.execute("DROP FUNCTION IF EXISTS fail_outbox()")
    }

    companion object {
        fun defaultWorkflow(approvers: List<String> = listOf(Personas.approver1.employeeId), accepting: Boolean = true) =
            AppProperties.Workflow(TEST_WORKFLOW_ID, TEST_WORKFLOW_NAME, "ALL", accepting, approvers)

        val ITEM_IDS =
            mapOf(
                "ボルト M8" to "00000000-0000-4000-8000-000000000001",
                "ナット M8" to "00000000-0000-4000-8000-000000000002",
                "電線 VVF 2.0" to "00000000-0000-4000-8000-000000000003",
                "保護メガネ" to "00000000-0000-4000-8000-000000000004",
            )

        fun newId(): String = UUID.randomUUID().toString()

        fun tokenFor(label: String): String = TestJwt.token(Personas.byLabel(label).employeeId)
    }
}
