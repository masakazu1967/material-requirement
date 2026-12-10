package app.materialrequest

import io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME
import io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME
import org.junit.platform.suite.api.ConfigurationParameter
import org.junit.platform.suite.api.ExcludeTags
import org.junit.platform.suite.api.IncludeEngines
import org.junit.platform.suite.api.SelectClasspathResource
import org.junit.platform.suite.api.Suite

/** 振る舞いの例（features の各 feature ファイル）を JUnit Platform で実行する。 */
@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("features")
// U2 の例（タグ @item）は、item.RunItemCucumberTest が実行する（手順の置き場が違うため）。
@ExcludeTags("item")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "app.materialrequest.steps")
@ConfigurationParameter(key = PLUGIN_PROPERTY_NAME, value = "pretty,summary")
class RunCucumberTest
