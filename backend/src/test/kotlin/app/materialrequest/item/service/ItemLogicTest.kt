package app.materialrequest.item.service

import app.materialrequest.config.AppProperties
import app.materialrequest.domain.ApiException
import app.materialrequest.item.search.CursorDirection
import app.materialrequest.item.search.CursorPosition
import com.fasterxml.jackson.databind.ObjectMapper
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.util.concurrent.atomic.AtomicLong

/** 畳む関数、cursor、頻度の制限の、業務の層の試験（データベースも検索のサービスも使わない）。 */
class FoldTest {
    @Test
    fun `ひらがなとカタカナ、全角と半角、大文字と小文字を畳む`() {
        assertThat(Fold.fold("ボルト")).isEqualTo("ぼると")
        assertThat(Fold.fold("ＢＯＬＴ　ＣＡＰ")).isEqualTo("bolt cap")
        assertThat(Fold.fold("ﾎﾞｰﾄﾞ")).isEqualTo(Fold.fold("ボード"))
    }

    @Test
    fun `前後の空白は取り除く`() {
        assertThat(Fold.fold("  ナット  ")).isEqualTo("なっと")
    }

    @Test
    fun `記号はそのまま残す`() {
        assertThat(Fold.fold("100%安全_A")).isEqualTo("100%安全_a")
    }

    @Test
    fun `語は空白で分け、重なりを除き、5 つまでにする`() {
        assertThat(Fold.words("a b a c d e f g")).containsExactly("a", "b", "c", "d", "e")
        assertThat(Fold.words("   ")).isEmpty()
        assertThat(Fold.words(null)).isEmpty()
    }

    @Test
    fun `語の順は結果に関係せず、畳んだ語になる`() {
        assertThat(Fold.words("M8 ボルト")).containsExactly("m8", "ぼると")
    }
}

class CursorCodecTest {
    private val codec = CursorCodec("test-only-cursor-signing-key-0123456789", ObjectMapper())
    private val position = CursorPosition("ぼると m8", 42L, CursorDirection.AFTER)

    @Test
    fun `符号化した cursor は、同じ問い合わせで戻せる`() {
        val token = codec.encode(position, "q=ぼると")
        assertThat(codec.decode(token, "q=ぼると")).isEqualTo(position)
    }

    @Test
    fun `別の問い合わせの cursor は拒否する`() {
        val token = codec.encode(position, "q=ぼると")
        assertThatThrownBy { codec.decode(token, "q=なっと") }.isInstanceOf(ApiException::class.java)
    }

    @Test
    fun `一部を書き換えた cursor は拒否する`() {
        val token = codec.encode(position, "q=ぼると")
        val tampered = token.replaceRange(2, 3, if (token[2] == 'A') "B" else "A")
        assertThatThrownBy { codec.decode(tampered, "q=ぼると") }.isInstanceOf(ApiException::class.java)
    }

    @Test
    fun `形の違う文字列は拒否する`() {
        assertThatThrownBy { codec.decode("not-a-cursor", "q") }.isInstanceOf(ApiException::class.java)
        assertThatThrownBy { codec.decode("a.b.c", "q") }.isInstanceOf(ApiException::class.java)
        assertThatThrownBy { codec.decode("%%%.%%%", "q") }.isInstanceOf(ApiException::class.java)
    }

    @Test
    fun `別の鍵で署名した cursor は拒否する`() {
        val other = CursorCodec("another-signing-key-for-test-9876543210", ObjectMapper())
        val token = other.encode(position, "q")
        assertThatThrownBy { codec.decode(token, "q") }.isInstanceOf(ApiException::class.java)
    }
}

class RateLimiterTest {
    private val now = AtomicLong(0)
    private val limiter = RateLimiter(AppProperties.ItemSettings.RateLimit(permitsPerSecond = 10.0, burst = 3)) { now.get() }

    @Test
    fun `瞬間の上限までは通り、超えると待つ秒数を返す`() {
        repeat(3) { assertThat(limiter.tryAcquire("u1")).isNull() }
        assertThat(limiter.tryAcquire("u1")).isGreaterThanOrEqualTo(1)
    }

    @Test
    fun `時間がたつと、補充される`() {
        repeat(3) { limiter.tryAcquire("u1") }
        assertThat(limiter.tryAcquire("u1")).isNotNull()
        now.addAndGet(200_000_000L) // 0.2 秒 = 2 トークン
        assertThat(limiter.tryAcquire("u1")).isNull()
        assertThat(limiter.tryAcquire("u1")).isNull()
        assertThat(limiter.tryAcquire("u1")).isNotNull()
    }

    @Test
    fun `利用者ごとに別に数える`() {
        repeat(3) { limiter.tryAcquire("u1") }
        assertThat(limiter.tryAcquire("u1")).isNotNull()
        assertThat(limiter.tryAcquire("u2")).isNull()
    }

    @Test
    fun `補充は瞬間の上限を超えない`() {
        now.addAndGet(60_000_000_000L)
        repeat(3) { assertThat(limiter.tryAcquire("u1")).isNull() }
        assertThat(limiter.tryAcquire("u1")).isNotNull()
    }
}
