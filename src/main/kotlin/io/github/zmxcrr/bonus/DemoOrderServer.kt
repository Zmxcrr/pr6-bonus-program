package io.github.zmxcrr.bonus

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** Test double for the external provider, deliberately not an online store. */
class DemoOrderServer(port: Int, host: String = "127.0.0.1") : AutoCloseable {
    private val returned = ConcurrentHashMap.newKeySet<String>()
    private val executor = Executors.newFixedThreadPool(4)
    private val server = HttpServer.create(InetSocketAddress(host, port), 0).apply {
        this.executor = this@DemoOrderServer.executor
        createContext("/") { exchange -> handle(exchange) }
        start()
    }

    private fun handle(exchange: HttpExchange) {
        try {
            val path = exchange.requestURI.path
            val orderId = when {
                path.startsWith("/orders/") -> path.removePrefix("/orders/")
                path.startsWith("/demo/refund/") -> path.removePrefix("/demo/refund/")
                else -> ""
            }
            val match = Regex("(purchase|checkout|mixed)-([A-Za-z0-9_-]{1,100})").matchEntire(orderId)
            when {
                path == "/health" && exchange.requestMethod == "GET" -> send(exchange, 200, mapOf("status" to "UP"))
                match == null -> send(exchange, 404, mapOf("error" to "Order not found"))
                path.startsWith("/demo/refund/") && exchange.requestMethod == "POST" -> {
                    returned.add(orderId)
                    send(exchange, 200, mapOf("status" to "REFUNDED"))
                }
                path.startsWith("/orders/") && exchange.requestMethod == "GET" -> {
                    val type = match.groupValues[1]
                    send(exchange, 200, mapOf(
                        "orderId" to orderId, "userId" to "demo-${match.groupValues[2]}",
                        "totalAmount" to "1000.00", "bonusPaid" to if (type == "mixed") "40.00" else "0.00",
                        "status" to when { orderId in returned -> "REFUNDED"; type == "checkout" -> "CREATED"; else -> "PAID" }
                    ))
                }
                else -> send(exchange, 405, mapOf("error" to "Method not allowed"))
            }
        } finally { exchange.close() }
    }

    private fun send(exchange: HttpExchange, status: Int, value: Any) {
        val bytes = json.toJson(value).toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.set("Content-Type", "application/json; charset=utf-8")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    override fun close() { server.stop(0); executor.shutdownNow() }
}
