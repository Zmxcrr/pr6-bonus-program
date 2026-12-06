package io.github.zmxcrr.bonus.api

import io.github.zmxcrr.bonus.*
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.boot.web.context.WebServerApplicationContext
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import

/** Existing HTTP assertions now exercise a real Spring MVC / embedded Tomcat context. */
class SpringHttpTestServer(service: BonusService, port: Int) : AutoCloseable {
    private val context = SpringApplicationBuilder(HttpTestConfiguration::class.java)
        .properties(mapOf("server.port" to port, "server.address" to "127.0.0.1",
            "spring.main.banner-mode" to "off", "logging.level.root" to "WARN"))
        .initializers({ context -> context.beanFactory.registerSingleton("bonusService", service) })
        .run("--server.port=$port", "--server.address=127.0.0.1", "--spring.main.banner-mode=off", "--logging.level.root=WARN")
    val port get() = (context as WebServerApplicationContext).webServer.port
    override fun close() = context.close()
}

@Configuration(proxyBeanMethods = false)
@EnableAutoConfiguration(exclude = [DataSourceAutoConfiguration::class, FlywayAutoConfiguration::class])
@Import(BonusController::class, ApiExceptionHandler::class)
class HttpTestConfiguration
