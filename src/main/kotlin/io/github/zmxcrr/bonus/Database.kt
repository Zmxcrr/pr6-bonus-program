package io.github.zmxcrr.bonus

import java.sql.Connection
import org.flywaydb.core.Flyway
import org.springframework.jdbc.datasource.DataSourceTransactionManager
import org.springframework.jdbc.datasource.DataSourceUtils
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import javax.sql.DataSource
import java.sql.SQLException
import org.springframework.jdbc.UncategorizedSQLException

class Database(val dataSource: DataSource,
               private val transactionManager: PlatformTransactionManager = DataSourceTransactionManager(dataSource)) {
    constructor(url: String, user: String, password: String) : this(DriverManagerDataSource(url, user, password))

    fun connect(): Connection = dataSource.connection

    fun migrate() {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate()
    }

    fun <T : Any> transaction(block: (Connection) -> T): T =
        requireNotNull(TransactionTemplate(transactionManager).execute {
            val connection = DataSourceUtils.getConnection(dataSource)
            try { block(connection) }
            catch (error: SQLException) { throw UncategorizedSQLException("bonus transaction", null, error) }
            finally { DataSourceUtils.releaseConnection(connection, dataSource) }
        })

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
