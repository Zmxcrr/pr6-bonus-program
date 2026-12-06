package io.github.zmxcrr.bonus

import java.sql.Connection
import java.sql.ResultSet
import java.sql.SQLException

class BonusService(private val database: Database, private val orders: OrderClient) {
    fun balance(userId: String): Long {
        validateId(userId)
        return database.connect().use { connection -> currentBalance(connection, userId) }
    }

    fun execute(kind: String, operationId: String, userId: String, orderId: String,
                points: Long? = null): OperationResult {
        listOf(operationId, userId, orderId).forEach(::validateId)
        if (kind !in setOf("ACCRUE", "SPEND", "REFUND")) throw DomainError("INVALID_OPERATION", "Unsupported operation", 400)
        if (kind != "SPEND" && points != null) throw DomainError("INVALID_REQUEST", "Points are only accepted for SPEND", 400)
        database.connect().use { connection ->
            connection.autoCommit = false
            try {
                // Serializes the same operationId across users and application instances.
                connection.prepareStatement("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))").use {
                    it.setString(1, operationId); it.execute()
                }
                val previous = findOperation(connection, operationId)
                if (previous != null) {
                    if (previous.first.kind != kind || previous.first.userId != userId ||
                        previous.first.orderId != orderId || previous.second != points)
                        throw DomainError("OPERATION_CONFLICT", "operationId belongs to a different request", 409)
                    connection.commit()
                    return previous.first
                }

                connection.prepareStatement("INSERT INTO bonus_accounts(user_id) VALUES (?) ON CONFLICT DO NOTHING").use {
                    it.setString(1, userId); it.executeUpdate()
                }
                val balance = currentBalance(connection, userId, lock = true)
                val order = orders.get(orderId)
                if (order.orderId != orderId) throw DomainError("ORDER_CONTRACT", "Mismatched order id", 502)
                if (order.userId != userId) throw DomainError("WRONG_USER", "Order belongs to another user", 403)
                Rules.earned(order.totalCents, order.bonusCents)
                val expectedStatus = when (kind) { "ACCRUE" -> "PAID"; "SPEND" -> "CREATED"; else -> "REFUNDED" }
                if (order.status != expectedStatus)
                    throw DomainError("INVALID_ORDER_STATUS", "Order must have status $expectedStatus", 409)
                connection.prepareStatement("SELECT 1 FROM bonus_operations WHERE kind = ? AND order_id = ?").use {
                    it.setString(1, kind); it.setString(2, orderId)
                    it.executeQuery().use { rs ->
                        if (rs.next()) throw DomainError("ORDER_ALREADY_PROCESSED", "Order operation already processed", 409)
                    }
                }
                val delta = when (kind) {
                    "ACCRUE" -> Rules.earned(order.totalCents, order.bonusCents)
                    "SPEND" -> {
                        Rules.validateSpend(order.totalCents, points ?: 0, balance)
                        -points!!
                    }
                    else -> connection.prepareStatement(
                        "SELECT delta FROM bonus_operations WHERE kind = 'ACCRUE' AND order_id = ? AND user_id = ?"
                    ).use {
                        it.setString(1, orderId); it.setString(2, userId)
                        it.executeQuery().use { rs ->
                            if (!rs.next()) throw DomainError("NO_ACCRUAL", "Order has no recorded accrual", 409)
                            -rs.getLong(1)
                        }
                    }
                }
                val result = OperationResult(operationId, kind, userId, orderId, delta, Math.addExact(balance, delta))
                connection.prepareStatement("UPDATE bonus_accounts SET balance = ? WHERE user_id = ?").use {
                    it.setLong(1, result.balance); it.setString(2, userId); it.executeUpdate()
                }
                connection.prepareStatement("""
                    INSERT INTO bonus_operations(operation_id,kind,user_id,order_id,requested_points,delta,balance_after)
                    VALUES (?,?,?,?,?,?,?)
                """.trimIndent()).use {
                    it.setString(1, operationId); it.setString(2, kind); it.setString(3, userId); it.setString(4, orderId)
                    if (points == null) it.setNull(5, java.sql.Types.BIGINT) else it.setLong(5, points)
                    it.setLong(6, delta); it.setLong(7, result.balance); it.executeUpdate()
                }
                connection.commit()
                return result
            } catch (error: Exception) {
                connection.rollback()
                if (error is SQLException && error.sqlState == "23505")
                    throw DomainError("ORDER_ALREADY_PROCESSED", "Order operation already processed", 409)
                throw error
            }
        }
    }

    private fun currentBalance(connection: Connection, userId: String, lock: Boolean = false): Long =
        connection.prepareStatement("SELECT balance FROM bonus_accounts WHERE user_id = ?" + if (lock) " FOR UPDATE" else "").use {
            it.setString(1, userId)
            it.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else 0L }
        }

    private fun findOperation(connection: Connection, id: String): Pair<OperationResult, Long?>? =
        connection.prepareStatement("SELECT * FROM bonus_operations WHERE operation_id = ?").use {
            it.setString(1, id)
            it.executeQuery().use { rs ->
                if (!rs.next()) null else result(rs) to (rs.getObject("requested_points") as? Number)?.toLong()
            }
        }

    private fun result(rs: ResultSet) = OperationResult(
        rs.getString("operation_id"), rs.getString("kind"), rs.getString("user_id"),
        rs.getString("order_id"), rs.getLong("delta"), rs.getLong("balance_after")
    )
}
