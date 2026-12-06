package io.github.zmxcrr.bonus.system

import io.github.zmxcrr.bonus.parseObject
import org.junit.Assert.*
import org.junit.Test
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.util.UUID
import java.util.concurrent.TimeUnit

class LifecycleTest {
    private val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build()
    private fun freePort() = ServerSocket(0).use { it.localPort }
    private fun request(url: String, method: String = "GET", body: String = "") = client.send(
        HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(3))
            .header("Content-Type", "application/json")
            .method(method, HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString())

    @Test fun `real processes preserve lifecycle and idempotency across application restart`() {
        val suffix = UUID.randomUUID().toString()
        val user = "demo-$suffix"
        val purchase = "purchase-$suffix"
        val checkout = "checkout-$suffix"
        val stubPort = freePort(); val appPort = freePort()
        val stubUrl = "http://127.0.0.1:$stubPort"
        val appUrl = "http://127.0.0.1:$appPort"
        val logDirectory = Files.createDirectories(Path.of("build", "process-logs"))
        val stubLog = Files.createTempFile(logDirectory, "bonus-order-stub-", ".log")
        val appLog = Files.createTempFile(logDirectory, "bonus-app-", ".log")
        var stub: Process? = null; var app: Process? = null
        try {
            stub = start(stubPort, stubUrl, true, stubLog)
            ready(stub, "$stubUrl/health", stubLog)
            app = start(appPort, stubUrl, false, appLog)
            ready(app, "$appUrl/health", appLog)
            val creditBody = """{"operationId":"earn-$suffix","userId":"$user","orderId":"$purchase"}"""
            val credited = request("$appUrl/operations/accruals", "POST", creditBody)
            assertEquals(200, credited.statusCode())
            assertEquals(50L, parseObject(credited.body())["balance"].asLong)
            val spendBody = """{"operationId":"spend-$suffix","userId":"$user","orderId":"$checkout","points":40}"""
            val spent = request("$appUrl/operations/spends", "POST", spendBody)
            assertEquals(200, spent.statusCode())
            assertEquals(10L, parseObject(spent.body())["balance"].asLong)
            assertEquals(200, request("$stubUrl/demo/refund/$purchase", "POST", "{}").statusCode())
            val refundBody = """{"operationId":"refund-$suffix","userId":"$user","orderId":"$purchase"}"""
            val refunded = request("$appUrl/operations/refunds", "POST", refundBody)
            assertEquals(200, refunded.statusCode())
            assertEquals(-40L, parseObject(refunded.body())["balance"].asLong)
            stop(app); app = null
            app = start(appPort, stubUrl, false, appLog)
            ready(app, "$appUrl/health", appLog)
            assertEquals(-40L, parseObject(request("$appUrl/users/$user/balance").body())["balance"].asLong)
            assertEquals(refunded.body(), request("$appUrl/operations/refunds", "POST", refundBody).body())
            assertEquals(credited.body(), request("$appUrl/operations/accruals", "POST", creditBody).body())
            assertEquals(spent.body(), request("$appUrl/operations/spends", "POST", spendBody).body())
            assertEquals(-40L, parseObject(request("$appUrl/users/$user/balance").body())["balance"].asLong)
        } finally {
            stop(app); stop(stub)
            // Keep process logs in ignored build/ for diagnosing failures on every OS.
        }
    }

    private fun start(port: Int, ordersUrl: String, stub: Boolean, log: Path): Process {
        val java = Path.of(System.getProperty("java.home"), "bin", if (System.getProperty("os.name").startsWith("Windows")) "java.exe" else "java").toString()
        val command = mutableListOf(java, "-cp", System.getProperty("app.classpath"), "io.github.zmxcrr.bonus.MainKt")
        if (stub) command += "stub"
        return ProcessBuilder(command).apply {
            redirectErrorStream(true); redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()))
            environment().putAll(mapOf(
                "PORT" to "$port", "BIND_HOST" to "127.0.0.1", "ORDER_SERVICE_URL" to ordersUrl,
                "DB_URL" to (System.getenv("TEST_DB_URL") ?: "jdbc:postgresql://127.0.0.1:55432/bonus_test"),
                "DB_USER" to (System.getenv("TEST_DB_USER") ?: "bonus"),
                "DB_PASSWORD" to (System.getenv("TEST_DB_PASSWORD") ?: "bonus_test")
            ))
        }.start()
    }

    private fun ready(process: Process, url: String, log: Path) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20)
        while (process.isAlive && System.nanoTime() < deadline) {
            try { if (request(url).statusCode() == 200) return } catch (_: Exception) { }
            Thread.sleep(100)
        }
        fail("Process failed to start: ${Files.readString(log)}")
    }

    private fun stop(process: Process?) {
        if (process == null) return
        process.destroy()
        if (!process.waitFor(5, TimeUnit.SECONDS)) {
            process.destroyForcibly(); process.waitFor(5, TimeUnit.SECONDS)
        }
    }
}
