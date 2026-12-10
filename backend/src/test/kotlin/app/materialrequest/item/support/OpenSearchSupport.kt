package app.materialrequest.item.support

import app.materialrequest.config.AppProperties
import app.materialrequest.item.search.OpenSearchClient
import com.fasterxml.jackson.databind.ObjectMapper
import org.testcontainers.containers.GenericContainer
import org.testcontainers.utility.DockerImageName
import java.time.Duration

/**
 * 試験用の OpenSearch（Testcontainers）。固定の版、TLS と基本認証つき（本番と同じ設定。安全の機能の既定の構成）。
 * 試験用の使い捨ての資格だけを使う。単一のノード、索引の自動作成なし（本番と同じ。別名のない書き込みで、勝手に索引が出来ない）。
 * 画像の置き場は、環境の値 TEST_OPENSEARCH_IMAGE で指定できる（公開のミラーなど）。
 */
object OpenSearchSupport {
    const val USERNAME = "admin"
    const val PASSWORD = "Test-Only-Passw0rd-9x"
    const val CA_PATH = "/usr/share/opensearch/config/root-ca.pem"
    private const val PORT = 9200
    private const val START_DEADLINE_SECONDS = 300L

    val image: String = System.getenv("TEST_OPENSEARCH_IMAGE") ?: "public.ecr.aws/opensearchproject/opensearch:2.19.1"

    val container: GenericContainer<*> by lazy {
        GenericContainer(DockerImageName.parse(image).asCompatibleSubstituteFor("opensearchproject/opensearch"))
            .withExposedPorts(PORT)
            .withEnv("discovery.type", "single-node")
            .withEnv("OPENSEARCH_INITIAL_ADMIN_PASSWORD", PASSWORD)
            .withEnv("OPENSEARCH_JAVA_OPTS", "-Xms512m -Xmx512m")
            .withEnv("action.auto_create_index", "false")
            .withEnv("bootstrap.memory_lock", "false")
            .also { it.start() }
    }

    val host: String get() = container.host

    val port: Int get() = container.getMappedPort(PORT)

    /** 起動した OpenSearch が、内部の認証局の証明書を作り、健康の確認に応えるまで待ち、認証局の証明書（PEM）を返す。 */
    val caPem: String by lazy {
        container
        val deadline = System.nanoTime() + Duration.ofSeconds(START_DEADLINE_SECONDS).toNanos()
        var lastError: Throwable? = null
        var pem: String? = null
        while (System.nanoTime() < deadline && pem == null) {
            try {
                val candidate = container.copyFileFromContainer(CA_PATH) { it.readAllBytes().toString(Charsets.UTF_8) }
                val response = clientFor(host, port, candidate).call("GET", "/_cluster/health?wait_for_status=yellow&timeout=5s", null, Duration.ofSeconds(10))
                if (response.ok) pem = candidate
            } catch (e: Exception) {
                lastError = e
            }
            if (pem == null) Thread.sleep(2000)
        }
        pem ?: error("OpenSearch が起動しませんでした: $lastError")
    }

    private val mapper = ObjectMapper()

    fun settings(
        host: String = this.host,
        port: Int = this.port,
        requestTimeout: Duration = Duration.ofSeconds(1),
    ) = AppProperties.ItemSettings.Search(
        openSearchEnabled = true,
        baseUrl = "https://$host:$port",
        username = USERNAME,
        password = PASSWORD,
        caCertificatePem = caPem,
        // 試験の証明書は、接続先の名前（localhost や 172.17.0.1）と合わない。認証局での署名の検証は、行う。
        verifyHostname = false,
        indexAlias = "items",
        replicas = 0,
        requestTimeout = requestTimeout,
    )

    fun client(settings: AppProperties.ItemSettings.Search = settings()) = OpenSearchClient(settings, mapper)

    private fun clientFor(
        host: String,
        port: Int,
        pem: String,
    ) = OpenSearchClient(
        AppProperties.ItemSettings.Search(
            openSearchEnabled = true,
            baseUrl = "https://$host:$port",
            username = USERNAME,
            password = PASSWORD,
            caCertificatePem = pem,
            verifyHostname = false,
        ),
        mapper,
    )
}
