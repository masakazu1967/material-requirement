package app.materialrequest.item.search

import app.materialrequest.config.AppProperties
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpTimeoutException
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.time.Duration
import java.util.Base64
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLParameters
import javax.net.ssl.TrustManagerFactory

/** 検索のサービスの応答（状態の符号と本文）。 */
data class OpenSearchResponse(val status: Int, val body: String) {
    val ok: Boolean get() = status in HTTP_OK_RANGE

    private companion object {
        val HTTP_OK_RANGE = 200..299
    }
}

/**
 * 自前の OpenSearch への薄い HTTP の窓口（TLS と基本認証。SD2、SD8）。
 * 接続の失敗と時間切れは、SearchUnavailableException（遮断の対象）にする。
 * 公式の Java クライアントは使わず、必要な数本の REST（_search、_bulk、索引と別名）だけを呼ぶ。
 */
class OpenSearchClient(
    private val settings: AppProperties.ItemSettings.Search,
    val mapper: ObjectMapper,
) {
    private val authorization = "Basic " + Base64.getEncoder().encodeToString("${settings.username}:${settings.password}".toByteArray(StandardCharsets.UTF_8))
    private val base = settings.baseUrl.trimEnd('/')

    private val http: HttpClient =
        HttpClient
            .newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(settings.requestTimeout)
            .sslContext(sslContext(settings.caCertificatePem))
            .sslParameters(
                SSLParameters().apply { endpointIdentificationAlgorithm = if (settings.verifyHostname) "HTTPS" else "" },
            ).build()

    /**
     * 1 回の呼び出し。timeout は、この呼び出しだけの時間切れ。
     * @throws SearchTimeoutException 時間切れ
     * @throws SearchUnavailableException 接続の失敗
     */
    fun call(
        method: String,
        path: String,
        body: String? = null,
        timeout: Duration = settings.requestTimeout,
        contentType: String = "application/json",
    ): OpenSearchResponse {
        val publisher = if (body == null) HttpRequest.BodyPublishers.noBody() else HttpRequest.BodyPublishers.ofString(body)
        val request =
            HttpRequest
                .newBuilder(URI.create(base + path))
                .timeout(timeout)
                .header("Authorization", authorization)
                .header("Content-Type", contentType)
                .header("Accept", "application/json")
                .method(method, publisher)
                .build()
        return try {
            val response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
            OpenSearchResponse(response.statusCode(), response.body().orEmpty())
        } catch (e: HttpTimeoutException) {
            throw SearchTimeoutException("検索のサービスの呼び出しが時間切れです: $method $path", e)
        } catch (e: IOException) {
            // 接続の失敗、TLS の失敗、切断。接続の時間切れ（HttpConnectTimeoutException）は、HttpTimeoutException の仲間。
            throw SearchUnavailableException("検索のサービスに接続できません: $method $path (${e.javaClass.simpleName})", e)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw SearchUnavailableException("検索のサービスの呼び出しが中断されました", e)
        }
    }

    /** 2xx 以外は、使えない状態として扱う。本文（理由）は、検索の文字を含みうるため、例外に入れない。 */
    fun callOk(
        method: String,
        path: String,
        body: String? = null,
        timeout: Duration = settings.requestTimeout,
        contentType: String = "application/json",
    ): JsonNode {
        val response = call(method, path, body, timeout, contentType)
        if (!response.ok) throw SearchUnavailableException("検索のサービスが ${response.status} を返しました: $method $path")
        return mapper.readTree(response.body)
    }

    private companion object {
        fun sslContext(caPem: String): SSLContext {
            val context = SSLContext.getInstance("TLS")
            if (caPem.isBlank()) {
                context.init(null, null, null)
                return context
            }
            val factory = CertificateFactory.getInstance("X.509")
            val store = KeyStore.getInstance(KeyStore.getDefaultType())
            store.load(null, null)
            factory.generateCertificates(ByteArrayInputStream(caPem.toByteArray(StandardCharsets.UTF_8))).forEachIndexed { index, cert ->
                store.setCertificateEntry("item-search-ca-$index", cert)
            }
            val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            trust.init(store)
            context.init(null, trust.trustManagers, null)
            return context
        }
    }
}
