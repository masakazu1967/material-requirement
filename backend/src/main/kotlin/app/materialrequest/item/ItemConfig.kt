package app.materialrequest.item

import app.materialrequest.config.AppProperties
import app.materialrequest.config.InvalidConfigurationException
import app.materialrequest.item.adapter.ItemPortAdapter
import app.materialrequest.item.persistence.IndexPendingRepository
import app.materialrequest.item.persistence.ItemRepository
import app.materialrequest.item.reindex.ItemIndexer
import app.materialrequest.item.reindex.ItemReindexer
import app.materialrequest.item.reindex.ItemSearchMonitor
import app.materialrequest.item.search.BulkWriter
import app.materialrequest.item.search.DbItemSearch
import app.materialrequest.item.search.IndexAdmin
import app.materialrequest.item.search.ItemSearchPort
import app.materialrequest.item.search.OpenSearchClient
import app.materialrequest.item.search.OpenSearchItemSearch
import app.materialrequest.item.search.ResilientItemSearch
import app.materialrequest.item.search.SearchBreaker
import app.materialrequest.item.service.CursorCodec
import app.materialrequest.item.service.ItemSearchService
import app.materialrequest.item.service.ItemService
import app.materialrequest.item.service.RateLimiter
import app.materialrequest.port.ItemPort
import com.fasterxml.jackson.databind.ObjectMapper
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.beans.factory.InitializingBean
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.SmartLifecycle
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Primary
import org.springframework.context.annotation.Profile
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DataSourceTransactionManager
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock
import java.time.Duration
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import javax.sql.DataSource

/** U2 の設定の検査（BR10.4、SD8、NFR6.2）。誤りがあるときは、起動を失敗させる。 */
object ItemConfigValidator {
    private const val MAX_UNIT_LENGTH = 10
    private const val MIN_SIGNING_KEY_LENGTH = 16

    fun validate(item: AppProperties.ItemSettings): List<String> {
        val errors = mutableListOf<String>()
        if (item.units.isEmpty()) errors += "app.item.units（単位の一覧）が空です。1 つ以上の単位を設定してください。"
        if (item.units.any { it.isBlank() || it.trim().length > MAX_UNIT_LENGTH }) errors += "app.item.units に、空の単位、または 10 文字を超える単位があります。"
        if (item.units.toSet().size != item.units.size) errors += "app.item.units に、重複した単位があります。"
        if (item.cursorSigningKey.length < MIN_SIGNING_KEY_LENGTH) {
            errors += "app.item.cursor-signing-key（cursor の署名の鍵）が、未設定、または短すぎます（16 文字以上。秘密の保管庫から、環境の値で渡す）。"
        }
        val search = item.search
        if (search.openSearchEnabled && (search.baseUrl.isBlank() || search.username.isBlank() || search.password.isBlank())) {
            errors += "検索のサービスを使う設定（open-search-enabled）のときは、接続先、利用者名、パスワードが必要です（環境の値で渡す）。"
        }
        return errors
    }
}

@Component
@Profile("!migrate")
class ItemConfigCheck(private val properties: AppProperties) : InitializingBean {
    override fun afterPropertiesSet() {
        val errors = ItemConfigValidator.validate(properties.item)
        if (errors.isNotEmpty()) throw InvalidConfigurationException(errors.joinToString(" "))
    }
}

@Configuration
class ItemConfig {
    @Bean
    fun itemMetrics(registry: MeterRegistry) = ItemMetrics(registry)

    @Bean
    fun indexPendingRepository(jdbc: JdbcTemplate) = IndexPendingRepository(jdbc)

    @Bean
    fun itemService(
        items: ItemRepository,
        pending: IndexPendingRepository,
        tx: TransactionTemplate,
        properties: AppProperties,
        clock: Clock,
    ) = ItemService(items, pending, tx, properties.item, clock)

    @Bean
    fun cursorCodec(
        properties: AppProperties,
        mapper: ObjectMapper,
    ) = CursorCodec(properties.item.cursorSigningKey.ifEmpty { UNSET_KEY_PLACEHOLDER }, mapper)

    @Bean
    fun rateLimiter(properties: AppProperties) = RateLimiter(properties.item.rateLimit)

    @Bean
    fun dbItemSearch(jdbc: JdbcTemplate) = DbItemSearch(jdbc)

    /** 検索の窓口。検索のサービスを使う設定のときは、遮断と切り替えつき。使わないときは、データベースだけ。 */
    @Bean
    @Primary
    fun itemSearchPort(
        db: DbItemSearch,
        openSearch: ObjectProvider<OpenSearchItemSearch>,
        @Qualifier("searchReadBreaker") breaker: ObjectProvider<SearchBreaker>,
        metrics: ItemMetrics,
    ): ItemSearchPort = ResilientItemSearch(openSearch.ifAvailable, db, breaker.ifAvailable, metrics)

    @Bean
    fun itemSearchService(
        port: ItemSearchPort,
        cursors: CursorCodec,
    ) = ItemSearchService(port, cursors)

    @Bean
    fun itemPort(
        search: ItemSearchService,
        items: ItemRepository,
    ): ItemPort = ItemPortAdapter(search, items)

    private companion object {
        /** 設定の検査（ItemConfigCheck）が、起動を止める。この値は、検査が働かない移行用のタスクで、Bean を作るためだけ。 */
        const val UNSET_KEY_PLACEHOLDER = "migrate-profile-placeholder-not-used"
    }
}

/** 検索のサービスを使う設定のときだけ有効になる部品（接続、遮断、反映、作り直し、健康の確認）。 */
@Configuration
@ConditionalOnProperty(name = ["app.item.search.open-search-enabled"], havingValue = "true")
class OpenSearchConfig {
    @Bean
    fun openSearchClient(
        properties: AppProperties,
        mapper: ObjectMapper,
    ) = OpenSearchClient(properties.item.search, mapper)

    @Bean
    fun openSearchItemSearch(
        client: OpenSearchClient,
        properties: AppProperties,
    ) = OpenSearchItemSearch(client, properties.item.search)

    @Bean("searchReadBreaker")
    fun searchReadBreaker(
        properties: AppProperties,
        metrics: ItemMetrics,
    ): SearchBreaker = SearchBreaker("search-read", properties.item.search.breaker).also { b -> metrics.breakerState("search") { b.stateCode() } }

    /** 書き込み用の遮断は、読みとは別に数える（RL3）。 */
    @Bean("searchWriteBreaker")
    fun searchWriteBreaker(
        properties: AppProperties,
        metrics: ItemMetrics,
    ): SearchBreaker = SearchBreaker("search-write", properties.item.search.breaker).also { b -> metrics.breakerState("index") { b.stateCode() } }

    @Bean
    fun bulkWriter(
        client: OpenSearchClient,
        properties: AppProperties,
    ) = BulkWriter(client, properties.item.search)

    @Bean
    fun indexAdmin(
        client: OpenSearchClient,
        properties: AppProperties,
    ) = IndexAdmin(client, properties.item.search.indexAlias)

    /** 反映の処理は、送信係の役割の接続で動く（SD11）。u1 の送信係とは別の実行の枠で動く（SC4）。 */
    @Bean
    fun itemIndexer(
        @Qualifier("relayJdbcTemplate") relayJdbc: JdbcTemplate,
        @Qualifier("relayDataSource") relayDataSource: DataSource,
        writer: BulkWriter,
        @Qualifier("searchWriteBreaker") breaker: SearchBreaker,
        properties: AppProperties,
        metrics: ItemMetrics,
        clock: Clock,
    ): ItemIndexer {
        val pending = IndexPendingRepository(relayJdbc)
        metrics.pendingCount("pending") { runCatching { pending.stats().pending }.getOrDefault(-1) }
        metrics.pendingCount("failed") { runCatching { pending.stats().failed }.getOrDefault(-1) }
        return ItemIndexer(
            pending,
            ItemRepository(relayJdbc),
            writer,
            breaker,
            TransactionTemplate(DataSourceTransactionManager(relayDataSource)),
            properties.item,
            metrics,
            clock,
        )
    }

    @Bean
    fun itemReindexer(
        @Qualifier("relayJdbcTemplate") relayJdbc: JdbcTemplate,
        writer: BulkWriter,
        admin: IndexAdmin,
        properties: AppProperties,
        metrics: ItemMetrics,
        clock: Clock,
    ) = ItemReindexer(ItemRepository(relayJdbc), IndexPendingRepository(relayJdbc), writer, admin, properties.item, metrics, clock)

    @Bean
    fun itemSearchMonitor(
        client: OpenSearchClient,
        admin: IndexAdmin,
        @Qualifier("relayJdbcTemplate") relayJdbc: JdbcTemplate,
        properties: AppProperties,
        clock: Clock,
        metrics: ItemMetrics,
    ) = ItemSearchMonitor(
        client,
        admin,
        ItemRepository(relayJdbc),
        properties.item.search.indexAlias,
        properties.item.search.caCertificatePem,
        clock,
        metrics,
    )

    @Bean
    @Profile("!migrate")
    fun itemBackgroundJobs(
        indexer: ItemIndexer,
        monitor: ItemSearchMonitor,
        properties: AppProperties,
    ) = ItemBackgroundJobs(indexer, monitor, properties.item.indexer, ZoneId.of("Asia/Tokyo"))
}

/**
 * 反映の処理と、健康の確認を、動かす。u1 の送信係とは別の実行の枠（固定の大きさ）で動かし、
 * 検索のサービスが遅れても、出来事の送信を止めない（SC4）。
 */
class ItemBackgroundJobs(
    private val indexer: ItemIndexer,
    private val monitor: ItemSearchMonitor,
    private val settings: AppProperties.ItemSettings.Indexer,
    private val zone: ZoneId,
) : SmartLifecycle {
    private val log = org.slf4j.LoggerFactory.getLogger(ItemBackgroundJobs::class.java)

    private var executor: ScheduledExecutorService? = null

    override fun start() {
        val pool =
            Executors.newScheduledThreadPool(POOL_SIZE) { runnable ->
                Thread(runnable, "item-search-jobs").apply { isDaemon = true }
            }
        executor = pool
        if (settings.enabled) {
            pool.scheduleWithFixedDelay(guarded("index") { indexer.runOnce() }, INITIAL_DELAY_MS, settings.intervalMs, TimeUnit.MILLISECONDS)
        }
        pool.scheduleWithFixedDelay(guarded("health") { monitor.checkHealth() }, INITIAL_DELAY_MS, HEALTH_PERIOD_SECONDS, TimeUnit.SECONDS)
        pool.scheduleWithFixedDelay(guarded("counts") { monitor.checkCounts() }, delayUntilNightSeconds(), DAY_SECONDS, TimeUnit.SECONDS)
    }

    override fun stop() {
        executor?.shutdownNow()
        executor = null
    }

    override fun isRunning(): Boolean = executor != null

    @Suppress("TooGenericExceptionCaught")
    private fun guarded(
        name: String,
        job: () -> Unit,
    ) = Runnable {
        try {
            job()
        } catch (e: Throwable) {
            log.error("item background job failed. job={} type={}", name, e.javaClass.simpleName)
        }
    }

    /** 件数の差の確認は、業務時間帯の外（午前 3 時）に行う（OB5）。 */
    private fun delayUntilNightSeconds(): Long {
        val now = ZonedDateTime.now(zone)
        var next = now.with(LocalTime.of(NIGHT_HOUR, 0))
        if (!next.isAfter(now)) next = next.plusDays(1)
        return Duration.between(now, next).seconds
    }

    private companion object {
        const val POOL_SIZE = 2
        const val INITIAL_DELAY_MS = 1000L
        const val HEALTH_PERIOD_SECONDS = 60L
        const val DAY_SECONDS = 24 * 60 * 60L
        const val NIGHT_HOUR = 3
    }
}
