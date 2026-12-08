package app.materialrequest.config

import io.micrometer.cloudwatch2.CloudWatchConfig
import io.micrometer.cloudwatch2.CloudWatchMeterRegistry
import io.micrometer.core.instrument.Clock
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.SpringApplication
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Component
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.cloudwatch.CloudWatchAsyncClient
import java.time.Duration

/** 移行用のタスク（migrate プロファイル）。Flyway を実行して、終了する。移行の役割の資格で動く（SD11、cicd-pipeline）。 */
@Component
@Profile("migrate")
class MigrateOnlyRunner(private val context: ConfigurableApplicationContext) : ApplicationRunner {
    override fun run(args: ApplicationArguments?) {
        // Flyway は、起動の途中で、すでに実行済み。ここでは、終了の符号を 0 にして閉じる。
        System.exit(SpringApplication.exit(context, { 0 }))
    }
}

/** 数値を CloudWatch へ出す（5 分の窓）。本番とステージングでだけ有効にする（OB4）。 */
@Configuration
@ConditionalOnProperty(name = ["management.cloudwatch.metrics.export.enabled"], havingValue = "true")
class CloudWatchMetricsConfig {
    @Bean
    fun cloudWatchAsyncClient(properties: AppProperties): CloudWatchAsyncClient =
        CloudWatchAsyncClient.builder().region(Region.of(properties.queue.region)).build()

    @Bean
    fun cloudWatchMeterRegistry(client: CloudWatchAsyncClient): CloudWatchMeterRegistry {
        val config =
            object : CloudWatchConfig {
                override fun get(key: String): String? = null

                override fun namespace() = "MaterialRequest"

                override fun step(): Duration = Duration.ofMinutes(5)
            }
        return CloudWatchMeterRegistry(config, Clock.SYSTEM, client)
    }
}
