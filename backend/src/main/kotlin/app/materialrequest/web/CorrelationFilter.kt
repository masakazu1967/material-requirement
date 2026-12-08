package app.materialrequest.web

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import net.logstash.logback.argument.StructuredArguments.kv
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.util.UUID

/**
 * 呼び出しの識別子（correlationId）。画面が X-Request-Id で送った UUID を使い、ないときは作る。
 * ログの項目に入れ、応答の見出しに返す。1 呼び出しにつき 1 行のログ（操作の種類、結果）を出す（OB1、OB2）。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class CorrelationFilter : OncePerRequestFilter() {
    private val log = LoggerFactory.getLogger("app.materialrequest.access")

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val incoming = request.getHeader(HEADER)
        val correlationId = incoming?.let { runCatching { UUID.fromString(it) }.getOrNull() }?.toString() ?: UUID.randomUUID().toString()
        MDC.put("correlationId", correlationId)
        response.setHeader(HEADER, correlationId)
        try {
            chain.doFilter(request, response)
        } finally {
            if (!request.requestURI.startsWith("/actuator")) {
                log.info(
                    "request completed",
                    kv("operation", "${request.method} ${normalize(request.requestURI)}"),
                    kv("result", response.status),
                )
            }
            MDC.clear()
        }
    }

    private fun normalize(path: String) = path.replace(UUID_PATTERN, "{id}")

    companion object {
        const val HEADER = "X-Request-Id"
        private val UUID_PATTERN = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    }
}
