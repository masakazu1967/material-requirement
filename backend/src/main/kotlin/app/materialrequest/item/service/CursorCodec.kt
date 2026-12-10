package app.materialrequest.item.service

import app.materialrequest.item.ItemErrors
import app.materialrequest.item.search.CursorDirection
import app.materialrequest.item.search.CursorPosition
import com.fasterxml.jackson.databind.ObjectMapper
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * 署名つきの cursor（SD3）。署名は、並びの値の組と、問い合わせ（畳んだ語、種類、状態）の両方に結びつく。
 * 別の問い合わせの cursor と、改ざんされた cursor は、400 で拒否する。
 */
class CursorCodec(secret: String, private val mapper: ObjectMapper) {
    private val key = SecretKeySpec(secret.toByteArray(Charsets.UTF_8), ALGORITHM)
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()

    fun encode(
        position: CursorPosition,
        fingerprint: String,
    ): String {
        val payload = mapper.writeValueAsBytes(mapOf("n" to position.nameKey, "i" to position.itemNo, "d" to position.direction.name))
        return encoder.encodeToString(payload) + "." + encoder.encodeToString(sign(payload, fingerprint))
    }

    /** @throws app.materialrequest.domain.ApiException 400 validation（形が違う、署名が合わない、別の問い合わせ）。 */
    fun decode(
        token: String,
        fingerprint: String,
    ): CursorPosition {
        val parts = token.split('.')
        if (parts.size != 2) throw invalid()
        val payload = runCatching { decoder.decode(parts[0]) }.getOrNull() ?: throw invalid()
        val signature = runCatching { decoder.decode(parts[1]) }.getOrNull() ?: throw invalid()
        if (!MessageDigest.isEqual(signature, sign(payload, fingerprint))) throw invalid()
        val node = runCatching { mapper.readTree(payload) }.getOrNull() ?: throw invalid()
        val nameKey = node.get("n")?.takeIf { it.isTextual }?.asText() ?: throw invalid()
        val itemNo = node.get("i")?.takeIf { it.canConvertToLong() }?.asLong() ?: throw invalid()
        val direction = CursorDirection.entries.firstOrNull { it.name == node.get("d")?.asText() } ?: throw invalid()
        return CursorPosition(nameKey, itemNo, direction)
    }

    private fun sign(
        payload: ByteArray,
        fingerprint: String,
    ): ByteArray {
        val mac = Mac.getInstance(ALGORITHM)
        mac.init(key)
        mac.update(payload)
        mac.update(0)
        mac.update(fingerprint.toByteArray(Charsets.UTF_8))
        return mac.doFinal()
    }

    private fun invalid() = ItemErrors.invalidQuery("cursor", "cursor が正しくありません。", "The cursor is invalid.")

    private companion object {
        const val ALGORITHM = "HmacSHA256"
    }
}
