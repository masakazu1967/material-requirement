package app.materialrequest.adapter

import app.materialrequest.config.AppProperties
import app.materialrequest.config.ConfigValidator
import app.materialrequest.config.InvalidConfigurationException
import app.materialrequest.domain.ApiErrors
import app.materialrequest.domain.WorkflowForSubmission
import app.materialrequest.domain.WorkflowSummary
import app.materialrequest.port.WorkflowPort
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.context.annotation.Profile
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.util.UUID

/** 設定の固定のワークフローを、表に反映する。設定の誤りは、起動の失敗にする（BR2.2、BR2.3）。 */
@Component
@Profile("!migrate")
class FixedWorkflowSynchronizer(
    private val jdbc: JdbcTemplate,
    private val properties: AppProperties,
    private val transactions: TransactionTemplate,
) : ApplicationRunner {
    override fun run(args: ApplicationArguments?) {
        // 同じクラスの中の呼び出しでは @Transactional が効かないため、取引は明示的に開く（削除と追加を 1 つの取引にする）。
        transactions.executeWithoutResult { syncInTransaction(properties.workflow) }
    }

    @Transactional
    fun sync(workflow: AppProperties.Workflow) {
        syncInTransaction(workflow)
    }

    private fun syncInTransaction(workflow: AppProperties.Workflow) {
        val errors = ConfigValidator.validate(properties.copy(workflow = workflow))
        if (errors.isNotEmpty()) throw InvalidConfigurationException(errors.joinToString(" "))
        val id = UUID.fromString(workflow.id)
        jdbc.update("DELETE FROM workflow_approvers WHERE workflow_id = ?", id)
        jdbc.update("DELETE FROM workflows WHERE workflow_id <> ?", id)
        jdbc.update(
            """
            INSERT INTO workflows (workflow_id, name, department_id, accepting_status) VALUES (?, ?, ?, ?)
            ON CONFLICT (workflow_id) DO UPDATE SET name = EXCLUDED.name, department_id = EXCLUDED.department_id,
              accepting_status = EXCLUDED.accepting_status, stop_reason = NULL
            """.trimIndent(),
            id,
            workflow.name,
            workflow.departmentId,
            if (workflow.accepting) "accepting" else "stopped",
        )
        workflow.approverIds.forEachIndexed { index, employeeId ->
            jdbc.update(
                "INSERT INTO workflow_approvers (workflow_approver_id, workflow_id, employee_id, order_no) VALUES (?, ?, ?, ?)",
                UUID.randomUUID(),
                id,
                employeeId,
                index + 1,
            )
        }
    }
}

@Component
class DbWorkflowAdapter(private val jdbc: JdbcTemplate) : WorkflowPort {
    /** U1 では、申請者の部門を問わず、固定のワークフローを返す。部門の絞り込みは U3（BR2.2）。 */
    override fun listAvailableWorkflows(applicantDepartmentId: String): List<WorkflowSummary> =
        jdbc.query("SELECT * FROM workflows ORDER BY name", { rs, _ ->
            WorkflowSummary(
                rs.getString("workflow_id"),
                rs.getString("name"),
                rs.getString("department_id"),
                rs.getString("accepting_status") == "accepting",
                rs.getString("stop_reason"),
            )
        })

    override fun getWorkflowForSubmission(workflowId: String): WorkflowForSubmission {
        val id = runCatching { UUID.fromString(workflowId) }.getOrNull() ?: throw ApiErrors.workflowNotFound()
        val row =
            jdbc
                .query("SELECT workflow_id, name, accepting_status FROM workflows WHERE workflow_id = ?", { rs, _ ->
                    Triple(rs.getString("workflow_id"), rs.getString("name"), rs.getString("accepting_status") == "accepting")
                }, id)
                .firstOrNull() ?: throw ApiErrors.workflowNotFound()
        val approvers =
            jdbc.query(
                "SELECT employee_id FROM workflow_approvers WHERE workflow_id = ? ORDER BY order_no",
                { rs, _ -> rs.getString(1) },
                id,
            )
        return WorkflowForSubmission(row.first, row.second, row.third, approvers)
    }
}

