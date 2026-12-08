package app.materialrequest

import app.materialrequest.config.AppProperties
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableScheduling

@SpringBootApplication
@EnableConfigurationProperties(AppProperties::class)
@EnableScheduling
class Application

@Suppress("SpreadOperator") // runApplication の可変長の引数は、起動のとき 1 回だけ
fun main(args: Array<String>) {
    runApplication<Application>(*args)
}
