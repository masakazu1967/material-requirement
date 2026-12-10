package app.materialrequest.item

import io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME
import io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME
import org.junit.platform.suite.api.ConfigurationParameter
import org.junit.platform.suite.api.IncludeEngines
import org.junit.platform.suite.api.IncludeTags
import org.junit.platform.suite.api.SelectClasspathResource
import org.junit.platform.suite.api.Suite

/**
 * U2（物品の管理と検索）の振る舞いの例（features/item）を実行する（BDD）。
 * 手順は、U1 の共通の手順（steps）と、U2 の手順（item.steps）を使う。タグ @item の例だけを選ぶ。
 */
@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("features/item")
@IncludeTags("item")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "app.materialrequest.steps,app.materialrequest.item.steps")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty,summary")
class RunItemCucumberTest
