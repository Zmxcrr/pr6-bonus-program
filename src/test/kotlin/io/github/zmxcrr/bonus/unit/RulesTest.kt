package io.github.zmxcrr.bonus.unit

import io.github.zmxcrr.bonus.DomainError
import io.github.zmxcrr.bonus.Rules
import org.junit.Assert.*
import org.junit.Test

class RulesTest {
    @Test fun `accrue five percent only on cash rounding down`() {
        for ((total, paid, expected) in listOf(
            Triple(100000L, 0L, 50L), Triple(100000L, 30000L, 35L),
            Triple(1999L, 0L, 0L), Triple(2000L, 0L, 1L), Triple(0L, 0L, 0L)
        )) assertEquals(expected, Rules.earned(total, paid))
    }

    @Test fun `invalid order amounts fail`() {
        for ((total, paid) in listOf(-1L to 0L, 100L to -1L, 100L to 101L))
            assertThrows(DomainError::class.java) { Rules.earned(total, paid) }
    }

    @Test fun `spend accepts exact thirty percent and exact balance`() {
        Rules.validateSpend(100000L, 300L, 300L)
        Rules.validateSpend(10001L, 30L, 100L)
    }

    @Test fun `spend rejects values over floor cap and insufficient balance`() {
        for ((total, points, balance, code) in listOf(
            Case(100000, 301, 1000, "ORDER_LIMIT"),
            Case(10001, 31, 1000, "ORDER_LIMIT"),
            Case(100000, 10, 9, "INSUFFICIENT_BALANCE"),
            Case(100000, 1, -10, "INSUFFICIENT_BALANCE"),
            Case(100000, 0, 100, "INVALID_POINTS"),
            Case(100000, -1, 100, "INVALID_POINTS")
        )) {
            val error = assertThrows(DomainError::class.java) { Rules.validateSpend(total, points, balance) }
            assertEquals(code, error.code)
        }
    }

    private data class Case(val total: Long, val points: Long, val balance: Long, val code: String)
}
