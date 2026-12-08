package io.github.zmxcrr.bonus

import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpTimeoutException
import java.time.Duration

class HttpOrderClient(private val baseUrl: String, private val timeout: Duration = Duration.ofSeconds(3)) : OrderClient {
    private val client = HttpClient.newBuilder().connectTimeout(timeout).build()

    init { require(URI(baseUrl).scheme in setOf("http", "https")) { "Order Service URL must use HTTP(S)" } }

    override fun get(orderId: String): Order {
        validateId(orderId)
        val request = HttpRequest.newBuilder(URI(baseUrl.trimEnd('/') + "/orders/" + orderId))
            .timeout(timeout).header("Accept", "application/json").GET().build()
        val response = try {
            client.send(request, HttpResponse.BodyHandlers.ofString())
        } catch (_: HttpTimeoutException) {
            throw DomainError("ORDER_SERVICE_TIMEOUT", "Order Service request timed out", 504)
        } catch (_: IOException) {
            throw DomainError("ORDER_SERVICE_UNAVAILABLE", "Order Service is unavailable", 502)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            throw DomainError("ORDER_SERVICE_UNAVAILABLE", "Order Service request interrupted", 502)
        }
        if (response.statusCode() == 404) throw DomainError("ORDER_NOT_FOUND", "Order not found", 404)
        if (response.statusCode() != 200) throw DomainError("ORDER_SERVICE_UNAVAILABLE", "Order Service returned an error", 502)
        return try {
            require(response.body().length <= 16384)
            val payload = parseObject(response.body())
            val receivedId = payload.requiredString("orderId")
            val userId = payload.requiredString("userId")
            validateId(receivedId); validateId(userId)
            require(receivedId == orderId)
            val total = money(payload.requiredString("totalAmount"))
            val paid = money(payload.requiredString("bonusPaid"))
            Rules.earned(total, paid)
            val status = payload.requiredString("status")
            require(status in setOf("CREATED", "PAID", "REFUNDED", "CANCELLED"))
            Order(receivedId, userId, total, paid, status)
        } catch (_: RuntimeException) {
            throw DomainError("ORDER_CONTRACT", "Invalid Order Service response", 502)
        }
    }

    private fun money(value: String): Long {
        require(value.matches(Regex("(0|[1-9][0-9]{0,9})\\.[0-9]{2}")))
        return value.replace(".", "").toLong()
    }
}
