package app.materialrequest.web

import app.materialrequest.domain.ApiErrors
import app.materialrequest.domain.ApiException
import app.materialrequest.domain.EmployeeNotFoundException
import app.materialrequest.domain.FieldError
import app.materialrequest.domain.UpstreamUnavailableException
import app.materialrequest.port.HrDirectoryPort
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.stereotype.Component
import org.springframework.web.ErrorResponse
import org.springframework.web.ErrorResponseException
import org.springframework.web.HttpRequestMethodNotSupportedException
import org.springframework.web.bind.MissingRequestHeaderException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.servlet.resource.NoResourceFoundException

private const val TYPE_PREFIX = "urn:material-request:problem:"
val PROBLEM_JSON: MediaType = MediaType.parseMediaType("application/problem+json")

/** problem+json の本体を組み立てて書く。契約 C1 の Problem に従う。 */
@Component
class ProblemWriter(private val mapper: ObjectMapper) {
    fun body(
        error: ApiException,
        changedByName: String? = null,
    ): Map<String, Any> {
        val body =
            linkedMapOf<String, Any>(
                "type" to TYPE_PREFIX + error.type,
                "title" to error.titleEn,
                "status" to error.status,
                "detail" to error.titleEn,
                "messages" to mapOf("ja" to error.titleJa, "en" to error.titleEn),
            )
        if (error.errors.isNotEmpty()) {
            body["errors"] = error.errors.map { mapOf("field" to it.field, "messages" to mapOf("ja" to it.ja, "en" to it.en)) }
        }
        error.extras.forEach { (key, value) -> body[key] = value }
        error.conflict?.let { c ->
            val conflict = linkedMapOf<String, Any>("currentStatus" to c.currentStatus)
            changedByName?.let { conflict["changedByName"] = it }
            body["conflict"] = conflict
        }
        return body
    }

    fun write(
        response: HttpServletResponse,
        error: ApiException,
    ) {
        response.status = error.status
        response.contentType = PROBLEM_JSON.toString()
        response.characterEncoding = "UTF-8"
        error.retryAfterSeconds?.let { response.setHeader("Retry-After", it.toString()) }
        response.writer.write(mapper.writeValueAsString(body(error)))
    }
}

@RestControllerAdvice
class ProblemExceptionHandler(
    private val problems: ProblemWriter,
    private val hr: HrDirectoryPort,
) {
    private val log = LoggerFactory.getLogger(ProblemExceptionHandler::class.java)

    private fun respond(
        error: ApiException,
        changedByName: String? = null,
    ): ResponseEntity<Map<String, Any>> {
        val builder = ResponseEntity.status(error.status).contentType(PROBLEM_JSON)
        error.retryAfterSeconds?.let { builder.header("Retry-After", it.toString()) }
        return builder.body(problems.body(error, changedByName))
    }

    @ExceptionHandler(ApiException::class)
    fun api(e: ApiException): ResponseEntity<Map<String, Any>> {
        // 409 のとき、変えた人の氏名を人事の情報から読む。読めないときは、氏名を省く。[BR4.4]
        val name =
            e.conflict?.changedById?.let { id ->
                runCatching { hr.getEmployeeNames(listOf(id))[id] }.getOrNull()
            }
        return respond(e, name)
    }

    @ExceptionHandler(EmployeeNotFoundException::class)
    fun notAnEmployee() = respond(ApiErrors.notAnEmployee())

    @ExceptionHandler(UpstreamUnavailableException::class)
    fun upstream(e: UpstreamUnavailableException): ResponseEntity<Map<String, Any>> {
        log.warn("upstream unavailable: {}", e.message)
        return respond(ApiErrors.upstreamUnavailable())
    }

    @ExceptionHandler(MissingRequestHeaderException::class)
    fun missingHeader(e: MissingRequestHeaderException) =
        respond(
            ApiErrors.validation(
                listOf(FieldError(e.headerName, "${e.headerName} の見出しが必要です。", "The ${e.headerName} header is required.")),
            ),
        )

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun unreadable() =
        respond(
            ApiErrors.validation(listOf(FieldError("body", "本文を JSON として読めません。", "The request body is not valid JSON."))),
        )

    @ExceptionHandler(MethodArgumentTypeMismatchException::class, NoResourceFoundException::class)
    fun notFound() = respond(ApiErrors.notFound())

    /** Spring が投げる、そのほかの 4xx（許されないメソッドなど）。 */
    @ExceptionHandler(ErrorResponseException::class, HttpRequestMethodNotSupportedException::class)
    fun framework(e: Exception): ResponseEntity<Map<String, Any>> {
        val status = (e as? ErrorResponse)?.statusCode?.value() ?: HttpStatus.BAD_REQUEST.value()
        return respond(ApiException(status, "bad-request", "要求を処理できません。", "The request cannot be processed."))
    }

    @ExceptionHandler(Exception::class)
    fun unexpected(e: Exception): ResponseEntity<Map<String, Any>> {
        log.error("unexpected error", e)
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).contentType(PROBLEM_JSON).body(
            linkedMapOf(
                "type" to TYPE_PREFIX + "internal-error",
                "title" to "Internal error",
                "status" to 500,
                "messages" to mapOf("ja" to "処理に失敗しました。もう一度お試しください。", "en" to "Something went wrong. Please try again."),
            ),
        )
    }
}
