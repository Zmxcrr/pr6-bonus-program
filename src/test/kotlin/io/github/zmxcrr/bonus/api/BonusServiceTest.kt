package io.github.zmxcrr.bonus.api

import io.github.zmxcrr.bonus.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.CyclicBarrier

class BonusServiceTest {
    private val orders = mutableMapOf<String, Order>()
    private val user = "u_" + UUID.randomUUID().toString().replace("-", "")
    private lateinit var service: BonusService
    private fun op() = UUID.randomUUID().toString()
    private fun order(id: String = op(), total: Long = 100000, paid: Long = 0,
                      status: String = "PAID", owner: String = user): String {
        orders[id] = Order(id, owner, total, paid, status)
        return id
    }

    @Before fun setup() {
        val database = Database.testEnvironment()
        database.migrate()
        service = BonusService(database, OrderClient { orders[it] ?: throw DomainError("ORDER_NOT_FOUND", "Missing order", 404) })
    }

    @Test fun `new user balance is zero and credit persists in database`() {
        assertEquals(0L, service.balance(user))
        val id = order(total = 100000, paid = 30000)
        val result = service.execute("ACCRUE", op(), user, id)
        assertEquals(35L, result.delta)
        assertEquals(35L, service.balance(user))
        assertEquals(35L, BonusService(Database.testEnvironment(), OrderClient { error("unused") }).balance(user))
    }

    @Test fun `exact retry returns original result without consulting orders`() {
        val id = order()
        val operation = op()
        val result = service.execute("ACCRUE", operation, user, id)
        orders.clear()
        assertEquals(result, service.execute("ACCRUE", operation, user, id))
        assertEquals(50L, service.balance(user))
        assertCode("OPERATION_CONFLICT") { service.execute("SPEND", operation, user, id, 1) }
    }

    @Test fun `same order cannot earn twice with different operation ids`() {
        val id = order()
        service.execute("ACCRUE", op(), user, id)
        assertCode("ORDER_ALREADY_PROCESSED") { service.execute("ACCRUE", op(), user, id) }
        assertEquals(50L, service.balance(user))
    }

    @Test fun `spend checks cap balance positive amount and leaves failures atomic`() {
        service.execute("ACCRUE", op(), user, order(total = 1000000))
        val id = order(total = 100000, status = "CREATED")
        val operation = op()
        assertCode("ORDER_LIMIT") { service.execute("SPEND", operation, user, id, 301) }
        assertCode("INVALID_POINTS") { service.execute("SPEND", operation, user, id, 0) }
        assertCode("INVALID_POINTS") { service.execute("SPEND", operation, user, id, -5) }
        assertEquals(500L, service.balance(user))
        val result = service.execute("SPEND", operation, user, id, 300)
        assertEquals(-300L, result.delta)
        assertEquals(200L, result.balance)
        assertEquals(result, service.execute("SPEND", operation, user, id, 300))
        assertCode("OPERATION_CONFLICT") { service.execute("SPEND", operation, user, id, 200) }
        assertCode("ORDER_ALREADY_PROCESSED") { service.execute("SPEND", op(), user, id, 1) }
        assertCode("INSUFFICIENT_BALANCE") { service.execute("SPEND", op(), user, order(status = "CREATED"), 201) }
        assertEquals(200L, service.balance(user))
    }

    @Test fun `wrong owner and unpaid order cannot earn`() {
        assertCode("WRONG_USER") { service.execute("ACCRUE", op(), user, order(owner = "other")) }
        for (status in listOf("CREATED", "CANCELLED", "REFUNDED"))
            assertCode("INVALID_ORDER_STATUS") { service.execute("ACCRUE", op(), user, order(status = status)) }
        assertCode("INVALID_ORDER_STATUS") { service.execute("SPEND", op(), user, order(), 1) }
        assertEquals(0L, service.balance(user))
    }

    @Test fun `concurrent retries change balance only once`() {
        val id = order()
        val operation = op()
        val results = parallel(6) { service.execute("ACCRUE", operation, user, id) }
        assertEquals(1, results.distinct().size)
        assertEquals(50L, service.balance(user))
    }

    @Test fun `competing debits cannot overspend`() {
        service.execute("ACCRUE", op(), user, order())
        val ids = List(2) { order(status = "CREATED") }
        val results = parallel(2) { i ->
            try { service.execute("SPEND", op(), user, ids[i], 40); "ok" }
            catch (e: DomainError) { e.code }
        }
        assertEquals(listOf("INSUFFICIENT_BALANCE", "ok"), results.sorted())
        assertEquals(10L, service.balance(user))
    }

    private fun assertCode(code: String, block: () -> Unit) {
        assertEquals(code, assertThrows(DomainError::class.java, block).code)
    }

    private fun <T> parallel(n: Int, block: (Int) -> T): List<T> {
        val pool = Executors.newFixedThreadPool(n)
        val gate = CyclicBarrier(n)
        return try {
            pool.invokeAll((0 until n).map { i -> Callable { gate.await(); block(i) } }).map { it.get() }
        } finally { pool.shutdownNow() }
    }
}
