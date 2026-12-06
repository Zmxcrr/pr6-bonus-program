package io.github.zmxcrr.bonus

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.sql.SQLException
import java.util.concurrent.Executors

class BonusHttpServer(private val service: BonusService, port: Int, host: String = "127.0.0.1") : AutoCloseable {
    private val executor = Executors.newFixedThreadPool(16)
    private val server = HttpServer.create(InetSocketAddress(host, port), 0).apply {
        this.executor = this@BonusHttpServer.executor
        createContext("/") { exchange -> handle(exchange) }
        start()
    }
    val port: Int get() = server.address.port

    private fun handle(exchange: HttpExchange) {
        try {
            val path = exchange.requestURI.path
            val method = exchange.requestMethod
            val balanceMatch = Regex("/users/([^/]+)/balance").matchEntire(path)
            val kind = mapOf("/operations/accruals" to "ACCRUE", "/operations/spends" to "SPEND", "/operations/refunds" to "REFUND")[path]
            when {
                path == "/health" -> {
                    requireMethod(method, "GET")
                    service.balance("health_probe")
                    send(exchange, 200, mapOf("status" to "UP"))
                }
                balanceMatch != null -> {
                    requireMethod(method, "GET")
                    val user = balanceMatch.groupValues[1]
                    send(exchange, 200, mapOf("userId" to user, "balance" to service.balance(user)))
                }
                kind != null -> {
                    requireMethod(method, "POST")
                    if (exchange.requestHeaders.getFirst("Content-Type")?.substringBefore(';')?.trim()?.lowercase() != "application/json")
                        throw DomainError("UNSUPPORTED_MEDIA_TYPE", "Content-Type must be application/json", 415)
                    val bytes = exchange.requestBody.readNBytes(16385)
                    if (bytes.size > 16384) throw DomainError("BODY_TOO_LARGE", "Request exceeds 16 KiB", 413)
                    val request = try {
                        val body = parseObject(bytes.toString(Charsets.UTF_8))
                        val fields = setOf("operationId", "userId", "orderId") + if (kind == "SPEND") setOf("points") else emptySet()
                        require(body.keySet() == fields)
                        val operation = body.requiredString("operationId")
                        val user = body.requiredString("userId")
                        val order = body.requiredString("orderId")
                        val points = if (kind == "SPEND") {
                            val value = body.get("points")
                            require(value.isJsonPrimitive && value.asJsonPrimitive.isNumber &&
                                value.toString().matches(Regex("-?(0|[1-9][0-9]{0,11})")))
                            value.asLong
                        } else null
                        Request(operation, user, order, points)
                    } catch (_: RuntimeException) {
                        throw DomainError("INVALID_REQUEST", "Invalid JSON, fields or field types", 400)
                    }
                    send(exchange, 200, service.execute(kind, request.operationId, request.userId, request.orderId, request.points))
                }
                else -> throw DomainError("NOT_FOUND", "Unknown endpoint", 404)
            }
        } catch (error: DomainError) {
            send(exchange, error.status, mapOf("error" to mapOf("code" to error.code, "message" to error.message)))
        } catch (_: SQLException) {
            send(exchange, 503, mapOf("error" to mapOf("code" to "DATABASE_UNAVAILABLE", "message" to "Database unavailable")))
        } catch (error: Exception) {
            System.err.println("Unhandled request error: ${error.javaClass.simpleName}")
            send(exchange, 500, mapOf("error" to mapOf("code" to "INTERNAL_ERROR", "message" to "Internal server error")))
        } finally { exchange.close() }
    }

    private fun requireMethod(actual: String, expected: String) {
        if (actual != expected) throw DomainError("METHOD_NOT_ALLOWED", "Expected $expected", 405)
    }

    private fun send(exchange: HttpExchange, status: Int, value: Any) {
        val bytes = json.toJson(value).toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.set("Content-Type", "application/json; charset=utf-8")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    override fun close() { server.stop(0); executor.shutdownNow() }
    private data class Request(val operationId: String, val userId: String, val orderId: String, val points: Long?)
}
