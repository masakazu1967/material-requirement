package app.materialrequest.port

import app.materialrequest.domain.Employee
import app.materialrequest.domain.ItemInfo
import app.materialrequest.domain.ItemNameAndUnit
import app.materialrequest.domain.OutboxEventRecord
import app.materialrequest.domain.WorkflowForSubmission
import app.materialrequest.domain.WorkflowSummary
import java.util.UUID

/** 契約 C4・C5: 人事の情報（読むだけ）。 */
interface HrDirectoryPort {
    /** @throws app.materialrequest.domain.EmployeeNotFoundException 従業員がいない。 */
    fun getEmployee(employeeId: String): Employee

    /** 氏名を、識別子ごとに返す（人事にいない人は含めない）。 */
    fun getEmployeeNames(employeeIds: Collection<String>): Map<String, String>
}

/** 契約 C4: 承認ワークフローの窓口。 */
interface WorkflowPort {
    fun listAvailableWorkflows(applicantDepartmentId: String): List<WorkflowSummary>

    /** @throws app.materialrequest.domain.ApiException workflow-not-found（404） */
    fun getWorkflowForSubmission(workflowId: String): WorkflowForSubmission
}

/** 契約 C4: 物品の窓口。 */
interface ItemPort {
    fun searchItems(q: String?, category: String?, page: Int): List<ItemInfo>

    /** 見つかった物品だけを返す。見つからない識別子は、結果に含まれない。 */
    fun getItemNames(itemIds: Collection<UUID>): Map<UUID, ItemNameAndUnit>
}

/** 出来事を渡すキュー（SNS の FIFO）。テストでは、記憶の中のキュー。 */
interface EventQueuePort {
    /** 順序のグループは申請の識別子、重複排除は eventId。失敗したときは例外を投げる。 */
    fun publish(event: OutboxEventRecord)
}
