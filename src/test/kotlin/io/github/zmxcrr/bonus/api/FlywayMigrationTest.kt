package io.github.zmxcrr.bonus.api

import io.github.zmxcrr.bonus.Database
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID
import org.flywaydb.core.Flyway

class FlywayMigrationTest {
    @Test fun `schema is created by versioned SQL migrations and recorded once`() {
        val schema = "migration_" + UUID.randomUUID().toString().replace("-", "")
        val base = Database.testEnvironment()
        base.connect().use { it.createStatement().use { sql -> sql.execute("CREATE SCHEMA $schema") } }
        try {
            val url = System.getenv("TEST_DB_URL") ?: "jdbc:postgresql://127.0.0.1:55432/bonus_test"
            val db = Database(url + (if ('?' in url) "&" else "?") + "currentSchema=$schema",
                System.getenv("TEST_DB_USER") ?: "bonus", System.getenv("TEST_DB_PASSWORD") ?: "bonus_test")
            db.migrate()
            db.migrate()
            db.connect().use { connection ->
                connection.createStatement().use { sql ->
                    sql.executeQuery("SELECT count(*) FROM flyway_schema_history WHERE success AND type = 'SQL'").use {
                        it.next(); assertEquals(2, it.getInt(1))
                    }
                }
            }
        } finally {
            base.connect().use { it.createStatement().use { sql -> sql.execute("DROP SCHEMA $schema CASCADE") } }
        }
    }

    @Test fun `upgrade from version one preserves account data`() = withSchema { db ->
        Flyway.configure().dataSource(db.dataSource).target("1").load().migrate()
        db.connect().use { it.createStatement().use { sql ->
            sql.executeUpdate("INSERT INTO bonus_accounts(user_id,balance) VALUES ('existing-user',120)")
        } }
        db.migrate()
        db.connect().use { it.createStatement().use { sql ->
            sql.executeQuery("SELECT balance FROM bonus_accounts WHERE user_id='existing-user'").use {
                it.next(); assertEquals(120L, it.getLong(1))
            }
            sql.executeQuery("SELECT count(*) FROM bonus_operations").use {
                it.next(); assertEquals(0, it.getInt(1))
            }
        } }
    }

    @Test fun `explicit adoption of legacy database preserves balances and operation ledger`() = withSchema { db ->
        val fixture = requireNotNull(javaClass.getResource("/fixtures/legacy_schema.sql")).readText()
        db.connect().use { it.createStatement().use { sql ->
            sql.execute(fixture)
            sql.executeUpdate("INSERT INTO bonus_accounts(user_id,balance) VALUES ('legacy-user',50)")
            sql.executeUpdate("""INSERT INTO bonus_operations(operation_id,kind,user_id,order_id,delta,balance_after)
                VALUES ('legacy-op','ACCRUE','legacy-user','legacy-order',50,50)""")
        } }
        Flyway.configure().dataSource(db.dataSource).baselineVersion("0").baselineOnMigrate(true).load().migrate()
        db.migrate()
        db.connect().use { it.createStatement().use { sql ->
            sql.executeQuery("SELECT balance FROM bonus_accounts WHERE user_id='legacy-user'").use {
                it.next(); assertEquals(50L, it.getLong(1))
            }
            sql.executeQuery("SELECT delta,balance_after FROM bonus_operations WHERE operation_id='legacy-op'").use {
                it.next(); assertEquals(50L, it.getLong(1)); assertEquals(50L, it.getLong(2))
            }
            sql.executeQuery("SELECT count(*) FROM flyway_schema_history WHERE success AND type='SQL'").use {
                it.next(); assertEquals(2, it.getInt(1))
            }
        } }
    }

    private fun withSchema(block: (Database) -> Unit) {
        val schema = "migration_" + UUID.randomUUID().toString().replace("-", "")
        val base = Database.testEnvironment()
        base.connect().use { it.createStatement().use { sql -> sql.execute("CREATE SCHEMA $schema") } }
        val url = System.getenv("TEST_DB_URL") ?: "jdbc:postgresql://127.0.0.1:55432/bonus_test"
        try {
            block(Database(url + (if ('?' in url) "&" else "?") + "currentSchema=$schema",
                System.getenv("TEST_DB_USER") ?: "bonus", System.getenv("TEST_DB_PASSWORD") ?: "bonus_test"))
        } finally {
            base.connect().use { it.createStatement().use { sql -> sql.execute("DROP SCHEMA $schema CASCADE") } }
        }
    }
}
