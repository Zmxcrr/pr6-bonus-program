package io.github.zmxcrr.bonus

import org.springframework.dao.DataAccessException
import org.springframework.http.ResponseEntity
import org.springframework.web.HttpMediaTypeNotSupportedException
import org.springframework.web.HttpRequestMethodNotSupportedException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.servlet.resource.NoResourceFoundException
import java.sql.SQLException

@RestControllerAdvice
class ApiExceptionHandler {
    @ExceptionHandler(DomainError::class)
    fun domain(error: DomainError) = response(error.status, error.code, error.message ?: error.code)

    @ExceptionHandler(SQLException::class, DataAccessException::class)
    fun database(error: Exception) = response(503, "DATABASE_UNAVAILABLE", "Database unavailable")

    @ExceptionHandler(HttpRequestMethodNotSupportedException::class)
    fun method(error: Exception) = response(405, "METHOD_NOT_ALLOWED", "Method not allowed")

    @ExceptionHandler(HttpMediaTypeNotSupportedException::class)
    fun media(error: Exception) = response(415, "UNSUPPORTED_MEDIA_TYPE", "Content-Type must be application/json")

    @ExceptionHandler(NoResourceFoundException::class)
    fun missing(error: Exception) = response(404, "NOT_FOUND", "Unknown endpoint")

    @ExceptionHandler(Exception::class)
    fun unexpected(error: Exception) = response(500, "INTERNAL_ERROR", "Internal server error")

    private fun response(status: Int, code: String, message: String) =
        ResponseEntity.status(status).body(mapOf("error" to mapOf("code" to code, "message" to message)))
}
