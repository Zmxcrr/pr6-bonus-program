package io.github.zmxcrr.bonus.api

import io.github.zmxcrr.bonus.*
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class RefundTest {
    private fun id() = UUID.randomUUID().toString()

    @Test fun `refund reverses original credit once even when points have been spent`() {
        val user = id()
        val purchase = id()
        val later = id()
        val orders = mutableMapOf(
            purchase to Order(purchase, user, 100000, 0, "PAID"),
            later to Order(later, user, 100000, 0, "CREATED")
        )
        val db = Database.testEnvironment().also { it.migrate() }
        val service = BonusService(db, OrderClient { orders.getValue(it) })
        service.execute("ACCRUE", id(), user, purchase)
        service.execute("SPEND", id(), user, later, 40)
        orders[purchase] = Order(purchase, user, 200000, 0, "REFUNDED")
        val operation = id()
        val refund = service.execute("REFUND", operation, user, purchase)
        assertEquals(-50L, refund.delta)
        assertEquals(-40L, refund.balance)
        assertEquals(refund, service.execute("REFUND", operation, user, purchase))
        assertEquals("ORDER_ALREADY_PROCESSED", assertThrows(DomainError::class.java) {
            service.execute("REFUND", id(), user, purchase)
        }.code)
        assertEquals("INSUFFICIENT_BALANCE", assertThrows(DomainError::class.java) {
            service.execute("SPEND", id(), user, id().also { orders[it] = Order(it, user, 100000, 0, "CREATED") }, 1)
        }.code)
        assertEquals(-40L, service.balance(user))
        val next = id()
        orders[next] = Order(next, user, 100000, 0, "PAID")
        assertEquals(10L, service.execute("ACCRUE", id(), user, next).balance)
    }

    @Test fun `refund requires returned order owned by user and an existing accrual`() {
        val user = id()
        val orderId = id()
        var order = Order(orderId, user, 100000, 0, "PAID")
        val service = BonusService(Database.testEnvironment().also { it.migrate() }, OrderClient { order })
        assertEquals("INVALID_ORDER_STATUS", assertThrows(DomainError::class.java) {
            service.execute("REFUND", id(), user, orderId)
        }.code)
        order = order.copy(status = "REFUNDED")
        assertEquals("NO_ACCRUAL", assertThrows(DomainError::class.java) {
            service.execute("REFUND", id(), user, orderId)
        }.code)
        assertEquals("WRONG_USER", assertThrows(DomainError::class.java) {
            service.execute("REFUND", id(), "other", orderId)
        }.code)
        assertEquals(0L, service.balance(user))
    }
}
