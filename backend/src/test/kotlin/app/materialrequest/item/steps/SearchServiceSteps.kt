package app.materialrequest.item.steps

import app.materialrequest.config.AppProperties
import app.materialrequest.item.ItemMetrics
import app.materialrequest.item.persistence.IndexPendingRepository
import app.materialrequest.item.persistence.ItemRepository
import app.materialrequest.item.reindex.ItemIndexer
import app.materialrequest.item.reindex.ItemReindexer
import app.materialrequest.item.reindex.RebuildResult
import app.materialrequest.item.search.BulkWriter
import app.materialrequest.item.search.DbItemSearch
import app.materialrequest.item.search.IndexAdmin
import app.materialrequest.item.search.ItemSearchPort
import app.materialrequest.item.search.OpenSearchClient
import app.materialrequest.item.search.OpenSearchItemSearch
import app.materialrequest.item.search.ResilientItemSearch
import app.materialrequest.item.search.SearchBreaker
import app.materialrequest.item.search.SearchPage
import app.materialrequest.item.search.SearchSpec
import app.materialrequest.item.service.CursorCodec
import app.materialrequest.item.service.Fold
import app.materialrequest.item.service.ItemSearchService
import app.materialrequest.item.support.OpenSearchSupport
import app.materialrequest.item.support.TcpProxy
import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.cucumber.spring.ScenarioScope
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.assertj.core.api.Assertions.assertThat
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock
import java.util.UUID

/** 検索のサービスの部品（本物の OpenSearch、中継、反映の処理、切り替え）を、1 つのシナリオのために組み立てたもの。 */
@Component
@ScenarioScope
class SearchStack(
    private val jdbc: JdbcTemplate,
    private val itemRepository: ItemRepository,
    private val tx: TransactionTemplate,
) {
    val proxy = TcpProxy(OpenSearchSupport.host, OpenSearchSupport.port)
    private val directClient: OpenSearchClient = OpenSearchSupport.client()
    val admin = IndexAdmin(directClient, "items")
    private val settings = AppProperties.ItemSettings(search = OpenSearchSupport.settings("127.0.0.1", proxy.port), cursorSigningKey = "unused")
    val client = OpenSearchClient(settings.search, directClient.mapper)
    val registry = SimpleMeterRegistry()
    private val metrics = ItemMetrics(registry)
    val pending = IndexPendingRepository(jdbc)
    private val writeBreaker = SearchBreaker("test-write", settings.search.breaker)
    val indexer = ItemIndexer(pending, itemRepository, BulkWriter(client, settings.search), writeBreaker, tx, settings, metrics, Clock.systemUTC())
    val reindexer = ItemReindexer(itemRepository, pending, BulkWriter(client, settings.search), admin, settings, metrics, Clock.systemUTC())
    val openSearchSearch = OpenSearchItemSearch(client, settings.search)
    val answeredBy = mutableListOf<String>()
    private val resilient =
        ResilientItemSearch(
            Recording(openSearchSearch, answeredBy),
            Recording(DbItemSearch(jdbc), answeredBy),
            SearchBreaker("test-read", settings.search.breaker),
            metrics,
        )
    val search = ItemSearchService(resilient, CursorCodec("test-only-cursor-signing-key-0123456789", directClient.mapper))

    /** 検索のサービス自身を、中継を通さずに探す（切り替えを通らない）。 */
    fun direct(q: String): SearchPage = OpenSearchItemSearch(directClient, settings.search).search(SearchSpec(Fold.words(q), null, null, 1))

    fun freshIndex() {
        wipeIndices()
        val name = "items-test-${UUID.randomUUID().toString().take(8)}"
        admin.createForLoad(name, 0)
        admin.finishLoad(name, 0)
        admin.swapAlias(emptyList(), name)
    }

    fun wipeIndices() {
        directClient.callOk("GET", "/_cat/indices/items*?format=json").forEach { admin.delete(it.path("index").asText()) }
    }

    fun stop() {
        proxy.mode = TcpProxy.Mode.DROP
        proxy.cutAll()
    }

    fun resume() {
        proxy.mode = TcpProxy.Mode.PASS
    }

    fun refresh() = admin.refresh("items")

    class Recording(private val inner: ItemSearchPort, private val log: MutableList<String>) : ItemSearchPort {
        override val backend: String get() = inner.backend

        override fun search(spec: SearchSpec): SearchPage = inner.search(spec).also { log += inner.backend }
    }
}

/** 検索のサービス（本物の OpenSearch）に関する手順。 */
class SearchServiceSteps(
    @Autowired private val stack: SearchStack,
    @Autowired private val item: ItemWorld,
    @Autowired private val jdbc: JdbcTemplate,
) {
    private var rebuild: RebuildResult? = null
    private var lastPage: app.materialrequest.item.service.ItemSearchResult? = null

    @After("@search-service")
    fun closeProxy() {
        stack.proxy.close()
    }

    @Given("検索のサービスの索引が、空で用意されている")
    fun freshIndex() = stack.freshIndex()

    @Given("検索のサービスの索引を、空にする")
    fun wipe() = stack.wipeIndices()

    @Given("検索のサービスが止まっている")
    fun down() = stack.stop()

    @When("検索のサービスが戻る")
    fun up() = stack.resume()

    @When("反映の処理を {int} 回動かす")
    fun runIndexer(times: Int) {
        repeat(times) { stack.indexer.runOnce() }
        stack.refresh()
    }

    @Given("同じ物品の反映待ちの記録を、もう 1 件足す")
    fun duplicatePending() {
        val version = jdbc.queryForObject("SELECT version FROM items WHERE item_id = ?", Int::class.java, item.last.itemId)!!
        stack.pending.add(item.last.itemId, version)
    }

    @Then("検索のサービスで {string} を探すと {int} 件である")
    fun directCount(
        q: String,
        expected: Int,
    ) {
        assertThat(stack.direct(q).hits).hasSize(expected)
    }

    @Then("検索のサービスで {string} を探すと {int} 件で、先頭は {string} である")
    fun directFirst(
        q: String,
        expected: Int,
        first: String,
    ) {
        val page = stack.direct(q)
        assertThat(page.totalCount).isEqualTo(expected.toLong())
        assertThat(page.hits.first().name).isEqualTo(first)
    }

    @When("検索の窓口で {string} を探す")
    fun searchThroughPort(q: String) {
        stack.answeredBy.clear()
        lastPage = stack.search.search(q, null, "active", null, null)
    }

    @Then("^検索はデータベースの方式で返り、物品名は順に (.+) である$")
    fun answeredByDatabase(quotedNames: String) {
        assertThat(stack.answeredBy).containsExactly("database")
        val expected = Regex("\"([^\"]*)\"").findAll(quotedNames).map { it.groupValues[1] }.toList()
        assertThat(lastPage!!.items.map { it.name }).containsExactlyElementsOf(expected)
    }

    @Then("切り替えの回数は 1 回以上である")
    fun fallbackCounted() {
        val count = stack.registry.find("item_search_fallback_total").counters().sumOf { it.count() }
        assertThat(count).isGreaterThanOrEqualTo(1.0)
    }

    @When("全件の作り直しを行う")
    fun rebuild() {
        rebuild = stack.reindexer.rebuild()
    }

    @Then("作り直しは検証に成功し、索引の文書数は {int} 件である")
    fun rebuildVerified(expected: Int) {
        val result = rebuild!!
        assertThat(result.verified).describedAs(result.toString()).isTrue()
        assertThat(result.indexCount).isEqualTo(expected.toLong())
    }
}
