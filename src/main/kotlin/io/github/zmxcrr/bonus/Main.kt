package io.github.zmxcrr.bonus

import java.util.concurrent.CountDownLatch

fun main(args: Array<String>) {
    val stub = args.firstOrNull() == "stub"
    val port = System.getenv("PORT")?.toInt() ?: if (stub) 8081 else 8080
    val host = System.getenv("BIND_HOST") ?: "0.0.0.0"
    val server: AutoCloseable = if (stub) {
        DemoOrderServer(port, host)
    } else {
        val database = Database.environment().also { it.migrate() }
        val orders = HttpOrderClient(System.getenv("ORDER_SERVICE_URL") ?: "http://localhost:8081")
        BonusHttpServer(BonusService(database, orders), port, host)
    }
    Runtime.getRuntime().addShutdownHook(Thread { server.close() })
    println("${if (stub) "Demo Order Service" else "Bonus API"} listening on $host:$port")
    CountDownLatch(1).await()
}
