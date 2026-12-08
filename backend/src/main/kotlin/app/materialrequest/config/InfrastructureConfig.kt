package app.materialrequest.config

import app.materialrequest.adapter.SnsEventQueue
import app.materialrequest.adapter.hr.HttpHrDirectoryClient
import app.materialrequest.adapter.hr.ResilientHrDirectory
import app.materialrequest.port.EventQueuePort
import app.materialrequest.port.HrDirectoryPort
import com.zaxxer.hikari.HikariDataSource
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Primary
import org.springframework.jdbc.core.JdbcTemplate
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.sns.SnsClient
import java.time.Clock
import javax.sql.DataSource

@Configuration
class InfrastructureConfig {
    @Bean
    fun clock(): Clock = Clock.systemUTC()

    /** 業務の処理用の溜まり。1 インスタンスあたり 10 本。文は 2 秒で打ち切る（PD3、PD2）。 */
    @Bean
    @Primary
    fun dataSource(properties: DataSourceProperties): DataSource {
        val ds = properties.initializeDataSourceBuilder().type(HikariDataSource::class.java).build()
        ds.maximumPoolSize = 10
        ds.poolName = "app-pool"
        ds.addDataSourceProperty("options", "-c statement_timeout=2000")
        return ds
    }

    /** 送信係用の別の溜まり（2 本）。本番は、送信係の役割の資格を置く（PD3、SD11）。 */
    @Bean("relayDataSource")
    fun relayDataSource(
        properties: DataSourceProperties,
        app: AppProperties,
    ): DataSource {
        val relay = app.relay
        val ds = HikariDataSource()
        ds.jdbcUrl = relay.jdbcUrl.ifBlank { properties.url }
        ds.username = relay.username.ifBlank { properties.username }
        ds.password = relay.password.ifBlank { properties.password }
        ds.maximumPoolSize = relay.poolSize
        ds.poolName = "relay-pool"
        ds.addDataSourceProperty("options", "-c statement_timeout=2000")
        return ds
    }

    /** 送信係の JdbcTemplate を足すと、自動の設定が退くため、業務用を明示する。 */
    @Bean
    @Primary
    fun jdbcTemplate(dataSource: DataSource): JdbcTemplate = JdbcTemplate(dataSource)

    @Bean("relayJdbcTemplate")
    fun relayJdbcTemplate(
        @Qualifier("relayDataSource") dataSource: DataSource,
    ): JdbcTemplate = JdbcTemplate(dataSource)

    @Bean
    fun hrDirectory(
        properties: AppProperties,
        meters: MeterRegistry,
    ): HrDirectoryPort = ResilientHrDirectory(HttpHrDirectoryClient(properties.hr), properties.hr, meters)
}

/** 出来事の渡し先（SNS の FIFO トピック）。トピックの指定が無いときは、起動しない（送信係が動けない）。 */
@Configuration
@ConditionalOnExpression("!'\${app.queue.topic-arn:}'.isEmpty()")
class QueueConfig {
    @Bean
    fun snsClient(properties: AppProperties): SnsClient =
        SnsClient
            .builder()
            .region(Region.of(properties.queue.region))
            .overrideConfiguration(
                ClientOverrideConfiguration.builder().apiCallTimeout(properties.queue.publishTimeout).build(),
            ).build()

    @Bean
    fun eventQueue(
        client: SnsClient,
        properties: AppProperties,
    ): EventQueuePort = SnsEventQueue(client, properties.queue.topicArn)
}
