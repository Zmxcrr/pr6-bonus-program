package io.github.zmxcrr.bonus.api

import io.github.zmxcrr.bonus.*
import org.junit.Assert.*
import org.junit.Test
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.UUID

class HttpApiTest {
    private val client = HttpClient.newHttpClient()
    private fun id() = UUID.randomUUID().toString()
    private fun request(url: String, method: String = "GET", body: String = "", type: String = "application/json") =
        client.send(HttpRequest.newBuilder(URI(url)).header("Content-Type", type)
            .method(method, HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString())

    @Test fun `HTTP exposes full lifecycle and original replay response`() {
        val user = id()
        val purchase = id()
        val checkout = id()
        var returned = false
        val service = BonusService(Database.testEnvironment().also { it.migrate() }, OrderClient {
            when (it) {
                purchase -> Order(it, user, 100000, 0, if (returned) "REFUNDED" else "PAID")
                else -> Order(it, user, 100000, 0, "CREATED")
            }
        })
        SpringHttpTestServer(service, 0).use { server ->
            val url = "http://127.0.0.1:${server.port}"
            val earnBody = """{"operationId":"${id()}","userId":"$user","orderId":"$purchase"}"""
            val credit = request("$url/operations/accruals", "POST", earnBody)
            assertEquals(200, credit.statusCode())
            assertEquals(50L, parseObject(credit.body())["balance"].asLong)
            val spend = request("$url/operations/spends", "POST",
                """{"operationId":"${id()}","userId":"$user","orderId":"$checkout","points":40}""")
            assertEquals(10L, parseObject(spend.body())["balance"].asLong)
            assertEquals(credit.body(), request("$url/operations/accruals", "POST", earnBody).body())
            assertEquals(10L, parseObject(request("$url/users/$user/balance").body())["balance"].asLong)
            returned = true
            val refund = request("$url/operations/refunds", "POST",
                """{"operationId":"${id()}","userId":"$user","orderId":"$purchase"}""")
            assertEquals(-40L, parseObject(refund.body())["balance"].asLong)
        }
    }

    @Test fun `HTTP validates routes methods json fields and integer points`() {
        val service = BonusService(Database.testEnvironment().also { it.migrate() }, OrderClient { error("must not be called") })
        SpringHttpTestServer(service, 0).use { server ->
            val url = "http://127.0.0.1:${server.port}"
            assertEquals(404, request("$url/unknown").statusCode())
            assertEquals(405, request("$url/operations/spends").statusCode())
            assertEquals(415, request("$url/operations/spends", "POST", "{}", "text/plain").statusCode())
            val prefix = "\"operationId\":\"op\",\"userId\":\"u\",\"orderId\":\"o\""
            for (body in listOf("bad", "[]", "{}", "{$prefix,\"points\":1.5}", "{$prefix,\"points\":true}",
                "{$prefix,\"points\":\"5\"}", "{$prefix,\"points\":1e2}", "{$prefix,\"points\":1,\"extra\":1}")) {
                val response = request("$url/operations/spends", "POST", body)
                assertEquals(body, 400, response.statusCode())
                assertEquals("INVALID_REQUEST", parseObject(response.body())["error"].asJsonObject["code"].asString)
            }
            assertEquals(413, request("$url/operations/spends", "POST", "x".repeat(17000)).statusCode())
        }
    }

    @Test fun `Order Service failure does not mutate balance and operation can be retried`() {
        HttpFixture().use { orders ->
            val user = id(); val order = id(); val operation = id()
            orders.status = 500
            SpringHttpTestServer(BonusService(Database.testEnvironment().also { it.migrate() }, HttpOrderClient(orders.url)), 0).use { server ->
                val url = "http://127.0.0.1:${server.port}"
                val body = """{"operationId":"$operation","userId":"$user","orderId":"$order"}"""
                assertEquals(502, request("$url/operations/accruals", "POST", body).statusCode())
                assertEquals(0L, parseObject(request("$url/users/$user/balance").body())["balance"].asLong)
                orders.status = 200
                orders.body = """{"orderId":"$order","userId":"$user","totalAmount":"1000.00","bonusPaid":"0.00","status":"PAID"}"""
                assertEquals(200, request("$url/operations/accruals", "POST", body).statusCode())
                assertEquals(50L, parseObject(request("$url/users/$user/balance").body())["balance"].asLong)
            }
        }
    }
}
