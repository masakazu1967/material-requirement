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
    val item: ItemSettings = ItemSettings(),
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

    /** U2（物品の管理と検索）の設定。秘密の値（検索のサービスの資格、cursor の署名の鍵）は、環境の値から読む（NFR6.2）。 */
    data class ItemSettings(
        /** 単位の一覧（BR10.4）。空のときは、起動を失敗させる。 */
        val units: List<String> = emptyList(),
        /** cursor の署名の鍵（SD3、SD8）。 */
        val cursorSigningKey: String = "",
        val optionsCacheTtl: Duration = Duration.ofSeconds(60),
        val rateLimit: RateLimit = RateLimit(),
        val search: Search = Search(),
        val indexer: Indexer = Indexer(),
    ) {
        /** 利用者ごとの検索の頻度の制限（NFR5.8、SD7）。トークンバケット。 */
        data class RateLimit(val permitsPerSecond: Double = 10.0, val burst: Int = 20)

        data class Search(
            /** false のときは、データベースの検索だけで動く（開発と、検索のサービスなしの試験）。 */
            val openSearchEnabled: Boolean = false,
            val baseUrl: String = "",
            val username: String = "",
            val password: String = "",
            /** 内部の認証局の証明書（PEM）。空のときは、実行環境の既定の信頼の置き場を使う。 */
            val caCertificatePem: String = "",
            val verifyHostname: Boolean = true,
            val indexAlias: String = "items",
            val replicas: Int = 2,
            val requestTimeout: Duration = Duration.ofSeconds(1),
            val writeTimeout: Duration = Duration.ofSeconds(5),
            val deepChainTimeout: Duration = Duration.ofSeconds(2),
            val breaker: Breaker = Breaker(),
        )

        /** 遮断の仕組み（RL2）。5 秒の窓で、失敗が 5 割を超え、かつ 10 回以上で開き、30 秒後に 3 回で試す。 */
        data class Breaker(
            val windowSeconds: Int = 5,
            val minimumCalls: Int = 10,
            /** 「5 割を超え」のため、50% ちょうどでは開かない値にする。 */
            val failureRatePercent: Float = 50.1f,
            val openDuration: Duration = Duration.ofSeconds(30),
            val halfOpenCalls: Int = 3,
        )

        data class Indexer(
            val enabled: Boolean = true,
            val intervalMs: Long = 1000,
            val batchSize: Int = 100,
            val maxAttempts: Int = 10,
            val baseBackoff: Duration = Duration.ofSeconds(2),
            val maxBackoff: Duration = Duration.ofMinutes(5),
        )
    }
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
