package io.github.zmxcrr.bonus

class DomainError(val code: String, message: String, val status: Int = 422) : RuntimeException(message)

object Rules {
    // The contract caps orders at 9,999,999,999.99; multiplication below cannot overflow.
    const val MAX_CENTS = 999_999_999_999L

    fun earned(totalCents: Long, bonusCents: Long): Long {
        if (totalCents !in 0..MAX_CENTS || bonusCents !in 0..totalCents)
            throw DomainError("INVALID_MONEY", "Invalid order amounts")
        return (totalCents - bonusCents) / 2000
    }

    fun validateSpend(totalCents: Long, points: Long, balance: Long) {
        earned(totalCents, 0)
        if (points <= 0 || points > MAX_CENTS)
            throw DomainError("INVALID_POINTS", "Points must be a positive integer within supported range")
        if (points > totalCents * 30 / 10000)
            throw DomainError("ORDER_LIMIT", "Points exceed 30% of the order total")
        if (points > balance)
            throw DomainError("INSUFFICIENT_BALANCE", "Insufficient bonus balance")
    }
}
