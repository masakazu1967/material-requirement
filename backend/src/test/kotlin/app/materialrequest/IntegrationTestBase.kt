package app.materialrequest

import app.materialrequest.adapter.FixedWorkflowSynchronizer
import app.materialrequest.steps.Hooks
import app.materialrequest.support.InMemoryFifoQueue
import app.materialrequest.support.TestBeans
import app.materialrequest.support.TestContextInitializer
import app.materialrequest.support.TestHr
import org.junit.jupiter.api.BeforeEach
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.ContextConfiguration
import org.springframework.test.web.servlet.MockMvc

/** データベース（Testcontainers）と、外部の代わりを使う結合試験の土台。試験ごとに表を空にする。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = [TestContextInitializer::class])
@Import(TestBeans::class)
abstract class IntegrationTestBase {
    @Autowired protected lateinit var mockMvc: MockMvc

    @Autowired protected lateinit var jdbc: JdbcTemplate

    @Autowired protected lateinit var hr: TestHr

    @Autowired protected lateinit var queue: InMemoryFifoQueue

    @Autowired protected lateinit var synchronizer: FixedWorkflowSynchronizer

    @BeforeEach
    fun resetState() {
        jdbc.execute("TRUNCATE outbox_delivery, outbox_event, approval_decisions, request_lines, idempotency_records, requests CASCADE")
        hr.reset()
        queue.reset()
        synchronizer.sync(Hooks.defaultWorkflow())
    }
}
