package app.materialrequest.item.steps

import app.materialrequest.item.support.ItemTestData
import app.materialrequest.steps.World
import com.fasterxml.jackson.databind.JsonNode
import io.cucumber.java.After
import io.cucumber.java.Before
import io.cucumber.spring.ScenarioScope
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import java.util.UUID

/** 登録した物品の 1 件（試験の状態）。 */
data class Registered(val itemId: UUID, val itemNo: Long, val name: String)

/** U2 の例の、1 つのシナリオの状態。U1 の World（応答、資格）の上に置く。 */
@Component
@ScenarioScope
class ItemWorld(private val world: World) {
    val registered = mutableListOf<Registered>()
    var lastRegisterBody: String? = null
    var lastQuery: Map<String, String> = emptyMap()
    var lastSearch: JsonNode? = null

    val last: Registered get() = registered.last()

    fun placeholder(text: String): String =
        when (text) {
            "(空)" -> ""
            "(空白のみ)" -> "   "
            "(200文字)" -> "あ".repeat(200)
            "(201文字)" -> "あ".repeat(201)
            "(51文字)" -> "あ".repeat(51)
            "(101文字)" -> "あ".repeat(101)
            else -> text
        }

    fun registerBody(
        name: String,
        category: String,
        unit: String,
        confirm: Boolean = false,
    ): String {
        val node = world.mapper.createObjectNode()
        node.put("name", placeholder(name))
        node.put("category", placeholder(category))
        node.put("unit", placeholder(unit))
        if (confirm) node.put("confirmDuplicate", true)
        return world.mapper.writeValueAsString(node)
    }

    // 既定の引数に、private の項目（world）を使うと、Spring の代理（スコープつき）が、項目を持たないため失敗する。上書きなしの形は、別の関数にする。
    fun register(body: String): MvcResult = register(body, world.token)

    fun register(
        body: String,
        asToken: String?,
    ): MvcResult {
        lastRegisterBody = body
        val builder = post("/v1/items").contentType(MediaType.APPLICATION_JSON).content(body)
        val saved = world.token
        world.token = asToken
        try {
            val result = world.perform(builder)
            if (result.response.status == 201) {
                val json = world.json()
                registered += Registered(UUID.fromString(json.get("itemId").asText()), json.get("itemNo").asLong(), json.get("name").asText())
            }
            return result
        } finally {
            world.token = saved
        }
    }

    fun update(
        itemId: String,
        version: String?,
        body: String,
    ): MvcResult {
        val builder = put("/v1/items/$itemId").contentType(MediaType.APPLICATION_JSON).content(body)
        version?.let { builder.header("If-Match", "\"$it\"") }
        return world.perform(builder)
    }

    fun getItem(itemId: String): MvcResult = world.perform(get("/v1/items/$itemId"))
}

/** U2 の例の前後の処理。物品の表を空にし、終わったら、U1 の固定の物品を戻す。 */
class ItemHooks(
    @Autowired private val jdbc: JdbcTemplate,
) {
    @Before("@item", order = 20_000)
    fun clear() {
        ItemTestData.clear(jdbc)
    }

    @After("@item", order = 0)
    fun restoreFixedItems() {
        ItemTestData.reseedFixed(jdbc)
    }
}
