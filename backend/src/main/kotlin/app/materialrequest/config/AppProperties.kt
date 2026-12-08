package app.materialrequest.config

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/**
 * アプリの設定。秘密の値は環境の値（AWS Secrets Manager から注入）で読み、コードには書かない（NFR5.5）。
 */
@ConfigurationProperties(prefix = "app")
data class AppProperties(
    val auth: Auth = Auth(),
    val hr: Hr = Hr(),
    val workflow: Workflow = Workflow(),
    val adminEmployeeIds: List<String> = emptyList(),
    val queue: Queue = Queue(),
    val relay: Relay = Relay(),
) {
    data class Auth(
        val issuer: String = "",
        val audience: String = "",
        val jwkSetUri: String = "",
        /** 従業員の識別子を取り出す資格の項目名。 */
        val employeeIdClaim: String = "oid",
        /** サーバーの内側の窓口（C2）を呼べる資格の役割。 */
        val internalRole: String = "Internal.Read",
        val clockSkewSeconds: Long = 60,
    )

    data class Hr(
        val baseUrl: String = "",
        val timeout: Duration = Duration.ofSeconds(3),
        val overallDeadline: Duration = Duration.ofSeconds(10),
        val cacheTtl: Duration = Duration.ofMinutes(15),
        val cacheMaxSize: Long = 1000,
        val retryBackoffs: List<Duration> = listOf(Duration.ofMillis(200), Duration.ofMillis(400)),
    )

    /** U1 の固定のワークフロー 1 つ。U3 が置き換える（BR2.2）。 */
    data class Workflow(
        val id: String = "",
        val name: String = "",
        val departmentId: String = "ALL",
        val accepting: Boolean = true,
        val approverIds: List<String> = emptyList(),
    )

    data class Queue(
        val topicArn: String = "",
        val region: String = "ap-northeast-1",
        val publishTimeout: Duration = Duration.ofSeconds(3),
    )

    data class Relay(
        val enabled: Boolean = true,
        val batchSize: Int = 10,
        val leaseSeconds: Long = 60,
        val maxBackoffSeconds: Long = 300,
        /** 送信係の接続。空のときは、業務の接続と同じものを別の溜まりで使う（本番は送信係の役割の資格を置く）。 */
        val jdbcUrl: String = "",
        val username: String = "",
        val password: String = "",
        val poolSize: Int = 2,
    )
}

/** 設定の誤りで起動を失敗させる（BR2.2、BR2.3、BR6.5）。 */
object ConfigValidator {
    const val MAX_APPROVERS = 5

    fun validate(properties: AppProperties): List<String> {
        val errors = mutableListOf<String>()
        val workflow = properties.workflow
        if (workflow.id.isBlank() || workflow.name.isBlank()) {
            errors += "app.workflow.id と app.workflow.name は必須です（固定のワークフローがありません）。"
        } else if (runCatching { java.util.UUID.fromString(workflow.id) }.isFailure) {
            errors += "app.workflow.id は UUID でなければなりません。"
        }
        if (workflow.approverIds.isEmpty()) {
            errors += "固定のワークフローの承認者が 0 人です（1 人以上 5 人以下）。"
        }
        if (workflow.approverIds.size > MAX_APPROVERS) {
            errors += "固定のワークフローの承認者が ${workflow.approverIds.size} 人です（5 人以下）。"
        }
        if (workflow.approverIds.toSet().size != workflow.approverIds.size) {
            errors += "固定のワークフローの承認者に重複があります。"
        }
        return errors
    }
}

class InvalidConfigurationException(message: String) : IllegalStateException(message)
