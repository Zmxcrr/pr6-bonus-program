package io.github.zmxcrr.bonus

import java.util.concurrent.CountDownLatch
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.context.annotation.Bean
import org.springframework.beans.factory.annotation.Value
import org.springframework.transaction.PlatformTransactionManager
import javax.sql.DataSource

@SpringBootApplication
class BonusApplication {
    @Bean
    fun database(dataSource: DataSource, transactionManager: PlatformTransactionManager) = Database(dataSource, transactionManager)

    @Bean
    fun orders(@Value("\${order-service.url}") url: String): OrderClient = HttpOrderClient(url)
}

fun main(args: Array<String>) {
    if (args.firstOrNull() == "stub") {
        val port = System.getenv("PORT")?.toInt() ?: 8081
        val server = DemoOrderServer(port, System.getenv("BIND_HOST") ?: "0.0.0.0")
        Runtime.getRuntime().addShutdownHook(Thread { server.close() })
        println("Demo Order Service listening on port $port")
        CountDownLatch(1).await()
        return
    }
    runApplication<BonusApplication>(*args)
}
