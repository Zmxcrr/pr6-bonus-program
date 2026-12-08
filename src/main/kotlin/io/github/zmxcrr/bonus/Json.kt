package io.github.zmxcrr.bonus

import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.Strictness

val json = GsonBuilder().setStrictness(Strictness.STRICT).create()

fun parseObject(body: String): JsonObject {
    val value = json.fromJson(body, JsonElement::class.java)
    require(value != null && value.isJsonObject) { "Expected a JSON object" }
    return value.asJsonObject
}

fun JsonObject.requiredString(name: String): String {
    val value = get(name)
    require(value != null && value.isJsonPrimitive && value.asJsonPrimitive.isString) { "Missing string: $name" }
    return value.asString
}
