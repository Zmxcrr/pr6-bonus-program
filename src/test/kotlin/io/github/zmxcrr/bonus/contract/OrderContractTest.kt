package io.github.zmxcrr.bonus.contract

import io.github.zmxcrr.bonus.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Duration

class OrderContractTest {
    private val valid = """{"orderId":"o1","userId":"u1","totalAmount":"1000.00","bonusPaid":"300.00","status":"PAID"}"""

    @Test fun `consumer sends GET by order id and accepts documented response`() {
        HttpFixture().use { stub ->
            stub.body = valid.dropLast(1) + ",\"futureField\":true}"
            val result = HttpOrderClient(stub.url).get("o1")
            assertEquals(Order("o1", "u1", 100000, 30000, "PAID"), result)
            assertEquals("/orders/o1", stub.requestPath)
            assertEquals("GET", stub.requestMethod)
            assertEquals("application/json", stub.accept)
        }
    }

    @Test fun `consumer rejects missing malformed and semantically invalid fields`() {
        val invalid = listOf(
            "{}", "[]", "null", "not json",
            valid.replace("\"o1\"", "\"other\""),
            valid.replace("\"u1\"", "null"),
            valid.replace("\"u1\"", "12"),
            valid.replace("\"1000.00\"", "1000.00"),
            valid.replace("\"1000.00\"", "\"-1.00\""),
            valid.replace("\"1000.00\"", "\"1.001\""),
            valid.replace("\"1000.00\"", "\"1e3\""),
            valid.replace("\"1000.00\"", "\"10000000000.00\""),
            valid.replace("\"300.00\"", "\"1000.01\""),
            valid.replace("\"PAID\"", "\"UNKNOWN\""),
            valid.replace("\"PAID\"", "true")
        )
        HttpFixture().use { stub ->
            val client = HttpOrderClient(stub.url)
            for (body in invalid) {
                stub.body = body
                val error = assertThrows("Body: $body", DomainError::class.java) { client.get("o1") }
                assertEquals("ORDER_CONTRACT", error.code)
                assertEquals(502, error.status)
            }
        }
    }

    @Test fun `consumer handles not found server error and timeout explicitly`() {
        HttpFixture().use { stub ->
            val client = HttpOrderClient(stub.url, Duration.ofMillis(100))
            stub.status = 404
            assertEquals("ORDER_NOT_FOUND", assertThrows(DomainError::class.java) { client.get("o1") }.code)
            stub.status = 500
            assertEquals("ORDER_SERVICE_UNAVAILABLE", assertThrows(DomainError::class.java) { client.get("o1") }.code)
            stub.status = 200
            stub.delayMillis = 500
            assertEquals("ORDER_SERVICE_TIMEOUT", assertThrows(DomainError::class.java) { client.get("o1") }.code)
        }
    }
}
