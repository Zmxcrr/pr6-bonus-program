package io.github.zmxcrr.bonus

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.Executors

class HttpFixture : AutoCloseable {
    @Volatile var body = ""
    @Volatile var status = 200
    @Volatile var delayMillis = 0L
    @Volatile var requestPath = ""
    @Volatile var requestMethod = ""
    @Volatile var accept = ""
    private val executor = Executors.newCachedThreadPool()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        this.executor = this@HttpFixture.executor
        createContext("/") { exchange ->
            try {
                requestPath = exchange.requestURI.path
                requestMethod = exchange.requestMethod
                accept = exchange.requestHeaders.getFirst("Accept") ?: ""
                if (delayMillis > 0) Thread.sleep(delayMillis)
                val bytes = body.toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.set("Content-Type", "application/json")
                exchange.sendResponseHeaders(status, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            } catch (_: java.io.IOException) { /* client timed out */ }
            finally { exchange.close() }
        }
        start()
    }
    val url get() = "http://127.0.0.1:${server.address.port}"
    override fun close() { server.stop(0); executor.shutdownNow() }
}
