package app.materialrequest.support

import app.materialrequest.adapter.hr.HrDirectoryClient
import app.materialrequest.adapter.hr.ResilientHrDirectory
import app.materialrequest.config.AppProperties
import app.materialrequest.config.JwtSupport
import app.materialrequest.domain.Employee
import app.materialrequest.domain.EmployeeNotFoundException
import app.materialrequest.domain.OutboxEventRecord
import app.materialrequest.domain.UpstreamUnavailableException
import app.materialrequest.port.EventQueuePort
import app.materialrequest.port.HrDirectoryPort
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.RSASSASigner
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.util.TestPropertyValues
import org.springframework.context.ApplicationContextInitializer
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.time.Duration
import java.time.Instant
import java.util.Date
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/** 試験用の架空の従業員（個人情報ではない固定の識別子）。 */
data class Persona(val label: String, val employeeId: String, val name: String, val departmentId: String)

object Personas {
    val applicant = Persona("申請者", "emp-applicant", "申請 太郎", "D-100")
    val approver1 = Persona("承認者1", "emp-approver-1", "承認 一郎", "D-200")
    val approver2 = Persona("承認者2", "emp-approver-2", "承認 二郎", "D-200")
    val admin = Persona("管理者", "emp-admin", "管理 花子", "D-900")
    val ghost = Persona("人事にいない人", "emp-ghost", "", "")

    val all = listOf(applicant, approver1, approver2, admin, ghost)
    val inDirectory = listOf(applicant, approver1, approver2, admin)

    fun byLabel(label: String): Persona = all.firstOrNull { it.label == label } ?: error("未知の登場人物: $label")

    /** 「申請者の識別子」のような言い回しを、識別子に置き換える。 */
    fun resolveText(text: String): String =
        all.fold(text) { acc, p -> acc.replace("${p.label}の識別子", p.employeeId) }
}

/** 試験用の人事の情報の代わり。遅延、失敗を、試験から指定できる。 */
class ControllableHrClient : HrDirectoryClient {
    val employees = Personas.inDirectory.associate { it.employeeId to Employee(it.employeeId, it.name, it.departmentId, "${it.employeeId}@example.invalid", "chat-${it.employeeId}") }

    @Volatile var down = false

    @Volatile var delay: Duration = Duration.ZERO
    val calls = AtomicInteger()

    override fun fetchEmployee(employeeId: String): Employee {
        calls.incrementAndGet()
        if (delay > Duration.ZERO) Thread.sleep(delay.toMillis())
        if (down) throw UpstreamUnavailableException("人事の情報が止まっています（試験）")
        return employees[employeeId] ?: throw EmployeeNotFoundException(employeeId)
    }

    fun reset() {
        down = false
        delay = Duration.ZERO
        calls.set(0)
    }
}

/** 本番と同じ使い回し、再試行、遮断を持つ窓口に、試験用の代わりを差し込んだもの。 */
class TestHr(meters: MeterRegistry) : HrDirectoryPort {
    val client = ControllableHrClient()
    val resilient = ResilientHrDirectory(client, AppProperties.Hr(retryBackoffs = listOf(Duration.ofMillis(1), Duration.ofMillis(1))), meters)

    @Volatile var namesFail = false

    override fun getEmployee(employeeId: String) = resilient.getEmployee(employeeId)

    override fun getEmployeeNames(employeeIds: Collection<String>): Map<String, String> {
        if (namesFail) throw UpstreamUnavailableException("氏名の取得が失敗します（試験）")
        return resilient.getEmployeeNames(employeeIds)
    }

    fun reset() {
        client.reset()
        resilient.resetState()
        namesFail = false
    }
}

/** 記憶の中の FIFO キュー。申請ごとの順序と、eventId の重複排除を再現する。 */
class InMemoryFifoQueue : EventQueuePort {
    val delivered = CopyOnWriteArrayList<OutboxEventRecord>()
    val publishAttempts = java.util.concurrent.ConcurrentHashMap<UUID, AtomicInteger>()

    @Volatile var failing = false

    /** 受け付けたあとで失敗を返す（送信のあと、記録の前に止まった場合の再現）。 */
    @Volatile var failAfterAccepting = false

    override fun publish(event: OutboxEventRecord) {
        publishAttempts.computeIfAbsent(event.eventId) { AtomicInteger() }.incrementAndGet()
        if (failing) throw IllegalStateException("キューへの送信が失敗します（試験）")
        if (delivered.none { it.eventId == event.eventId }) delivered += event
        if (failAfterAccepting) throw IllegalStateException("送信のあと、記録の前に止まりました（試験）")
    }

    fun reset() {
        delivered.clear()
        publishAttempts.clear()
        failing = false
        failAfterAccepting = false
    }

    fun forRequest(requestId: UUID) = delivered.filter { it.requestId == requestId }
}

object TestJwt {
    const val ISSUER = "https://login.test.invalid/tenant/v2.0"
    const val AUDIENCE = "api://material-request-test"

    private fun newKeyPair(): KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

    val keyPair: KeyPair = newKeyPair()
    private val otherKeyPair: KeyPair = newKeyPair()

    fun token(
        employeeId: String?,
        roles: List<String> = emptyList(),
        expiresAt: Instant = Instant.now().plusSeconds(600),
        issuer: String = ISSUER,
        audience: String = AUDIENCE,
        signWithOtherKey: Boolean = false,
    ): String {
        val claims =
            JWTClaimsSet
                .Builder()
                .issuer(issuer)
                .audience(audience)
                .subject("sub-${employeeId ?: "none"}")
                .issueTime(Date.from(minOf(Instant.now().minusSeconds(30), expiresAt.minusSeconds(10))))
                .expirationTime(Date.from(expiresAt))
                .apply {
                    employeeId?.let { claim("oid", it) }
                    if (roles.isNotEmpty()) claim("roles", roles)
                }.build()
        val jwt = SignedJWT(JWSHeader.Builder(JWSAlgorithm.RS256).keyID("test-key").build(), claims)
        jwt.sign(RSASSASigner((if (signWithOtherKey) otherKeyPair else keyPair).private as RSAPrivateKey))
        return jwt.serialize()
    }

    fun decoder(auth: AppProperties.Auth): JwtDecoder =
        NimbusJwtDecoder.withPublicKey(keyPair.public as RSAPublicKey).build().apply { setJwtValidator(JwtSupport.validator(auth)) }
}

/** 試験ごとの PostgreSQL（Testcontainers）。Flyway の移行を実際に当てる。 */
object PostgresSupport {
    val container: PostgreSQLContainer<*> by lazy {
        val image = System.getenv("TEST_POSTGRES_IMAGE") ?: "postgres:16-alpine"
        PostgreSQLContainer(DockerImageName.parse(image).asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("materialrequest")
            .withUsername("owner")
            .withPassword("owner-test-only")
            .also { it.start() }
    }
}

const val TEST_WORKFLOW_ID = "11111111-1111-4111-8111-111111111111"
const val TEST_WORKFLOW_NAME = "標準の承認"

class TestContextInitializer : ApplicationContextInitializer<ConfigurableApplicationContext> {
    override fun initialize(context: ConfigurableApplicationContext) {
        val pg = PostgresSupport.container
        TestPropertyValues
            .of(
                "spring.datasource.url=${pg.jdbcUrl}",
                "spring.datasource.username=${pg.username}",
                "spring.datasource.password=${pg.password}",
                "spring.flyway.enabled=true",
                "app.auth.issuer=${TestJwt.ISSUER}",
                "app.auth.audience=${TestJwt.AUDIENCE}",
                "app.workflow.id=$TEST_WORKFLOW_ID",
                "app.workflow.name=$TEST_WORKFLOW_NAME",
                "app.workflow.approver-ids=${Personas.approver1.employeeId}",
                "app.admin-employee-ids=${Personas.admin.employeeId}",
                "app.relay.enabled=false",
                // U2: 試験用の使い捨ての鍵（秘密ではない）。検索のサービスは使わず、データベースの検索で動く。
                "app.item.cursor-signing-key=test-only-cursor-signing-key-0123456789",
            ).applyTo(context)
    }
}

@TestConfiguration
class TestBeans {
    @Bean
    @Primary
    fun testHr(meters: MeterRegistry): TestHr = TestHr(meters)

    @Bean
    @Primary
    fun testQueue(): InMemoryFifoQueue = InMemoryFifoQueue()

    @Bean
    fun testJwtDecoder(properties: AppProperties): JwtDecoder = TestJwt.decoder(properties.auth)
}
