package bonus

import java.sql.Connection
import java.sql.DriverManager

class Database(private val url: String, private val user: String, private val password: String) {
    fun connect(): Connection = DriverManager.getConnection(url, user, password)

    fun migrate() {
        connect().use { connection ->
            connection.createStatement().use { statement ->
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS bonus_accounts (
                        user_id VARCHAR(128) PRIMARY KEY,
                        balance BIGINT NOT NULL DEFAULT 0
                    )
                """.trimIndent())
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS bonus_operations (
                        operation_id VARCHAR(128) PRIMARY KEY,
                        kind VARCHAR(16) NOT NULL CHECK (kind IN ('ACCRUE','SPEND','REFUND')),
                        user_id VARCHAR(128) NOT NULL REFERENCES bonus_accounts(user_id),
                        order_id VARCHAR(128) NOT NULL,
                        requested_points BIGINT,
                        delta BIGINT NOT NULL,
                        balance_after BIGINT NOT NULL,
                        created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        UNIQUE (kind, order_id)
                    )
                """.trimIndent())
            }
        }
    }

    companion object {
        fun environment() = Database(
            System.getenv("DB_URL") ?: "jdbc:postgresql://localhost:5432/bonus",
            System.getenv("DB_USER") ?: "bonus", System.getenv("DB_PASSWORD") ?: "bonus_local"
        )
        fun testEnvironment() = Database(
            System.getenv("TEST_DB_URL") ?: "jdbc:postgresql://127.0.0.1:55432/bonus_test",
            System.getenv("TEST_DB_USER") ?: "bonus", System.getenv("TEST_DB_PASSWORD") ?: "bonus_test"
        )
    }
}
