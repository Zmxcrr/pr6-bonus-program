package io.github.zmxcrr.bonus

data class Order(val orderId: String, val userId: String, val totalCents: Long,
                 val bonusCents: Long, val status: String)
fun interface OrderClient { fun get(orderId: String): Order }
data class OperationResult(val operationId: String, val kind: String, val userId: String,
                           val orderId: String, val delta: Long, val balance: Long)

fun validateId(value: String) {
    if (!value.matches(Regex("[A-Za-z0-9_-]{1,128}")))
        throw DomainError("INVALID_ID", "Identifiers must contain 1-128 letters, digits, underscores or hyphens", 400)
}
