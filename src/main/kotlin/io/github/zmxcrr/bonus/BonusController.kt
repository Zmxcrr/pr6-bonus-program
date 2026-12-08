package io.github.zmxcrr.bonus

import jakarta.servlet.http.HttpServletRequest
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RestController

@RestController
class BonusController(private val service: BonusService) {
    @GetMapping("/health")
    fun health(): Map<String, String> {
        service.balance("health_probe")
        return mapOf("status" to "UP")
    }

    @GetMapping("/users/{userId}/balance")
    fun balance(@PathVariable userId: String) = mapOf("userId" to userId, "balance" to service.balance(userId))

    @PostMapping("/operations/accruals", consumes = ["application/json"])
    fun accrue(request: HttpServletRequest) = execute("ACCRUE", request)

    @PostMapping("/operations/spends", consumes = ["application/json"])
    fun spend(request: HttpServletRequest) = execute("SPEND", request)

    @PostMapping("/operations/refunds", consumes = ["application/json"])
    fun refund(request: HttpServletRequest) = execute("REFUND", request)

    private fun execute(kind: String, request: HttpServletRequest): OperationResult {
        val bytes = request.inputStream.readNBytes(16385)
        if (bytes.size > 16384) throw DomainError("BODY_TOO_LARGE", "Request exceeds 16 KiB", 413)
        // Keep the original strict wire contract: no numeric/string/bool coercion of points.
        val payload = try {
            val body = parseObject(bytes.toString(Charsets.UTF_8))
            val fields = setOf("operationId", "userId", "orderId") + if (kind == "SPEND") setOf("points") else emptySet()
            require(body.keySet() == fields)
            val points = if (kind == "SPEND") {
                val value = body.get("points")
                require(value.isJsonPrimitive && value.asJsonPrimitive.isNumber &&
                    value.toString().matches(Regex("-?(0|[1-9][0-9]{0,11})")))
                value.asLong
            } else null
            Request(body.requiredString("operationId"), body.requiredString("userId"), body.requiredString("orderId"), points)
        } catch (_: RuntimeException) {
            throw DomainError("INVALID_REQUEST", "Invalid JSON, fields or field types", 400)
        }
        return service.execute(kind, payload.operationId, payload.userId, payload.orderId, payload.points)
    }

    private data class Request(val operationId: String, val userId: String, val orderId: String, val points: Long?)
}
