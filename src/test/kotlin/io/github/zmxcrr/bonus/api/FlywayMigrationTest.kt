package io.github.zmxcrr.bonus.api

import io.github.zmxcrr.bonus.Database
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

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
}
