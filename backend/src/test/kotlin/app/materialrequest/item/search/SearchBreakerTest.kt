package app.materialrequest.item.search

import app.materialrequest.config.AppProperties
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Duration

/** 遮断の仕組みの試験（RL2）。5 秒の窓で、失敗が 5 割を超え、かつ 10 回以上で開く。 */
class SearchBreakerTest {
    private val settings = AppProperties.ItemSettings.Breaker(openDuration = Duration.ofMillis(100))
    private val cause = SearchTimeoutException("test")

    private fun call(
        breaker: SearchBreaker,
        ok: Boolean,
    ) {
        assertThat(breaker.tryAcquire()).isTrue()
        if (ok) breaker.success(Duration.ofMillis(1)) else breaker.failure(Duration.ofMillis(1), cause)
    }

    @Test
    fun `呼びが 10 回に満たないうちは、失敗が続いても開かない`() {
        val breaker = SearchBreaker("t1", settings)
        repeat(9) { call(breaker, ok = false) }
        assertThat(breaker.isOpen).isFalse()
    }

    @Test
    fun `10 回以上で、失敗が 5 割を超えると開き、呼ばせない`() {
        val breaker = SearchBreaker("t2", settings)
        repeat(3) { call(breaker, ok = true) }
        repeat(7) { call(breaker, ok = false) }
        assertThat(breaker.isOpen).isTrue()
        assertThat(breaker.tryAcquire()).isFalse()
    }

    @Test
    fun `ちょうど 5 割の失敗では開かない`() {
        val breaker = SearchBreaker("t3", settings)
        repeat(5) { call(breaker, ok = true) }
        repeat(5) { call(breaker, ok = false) }
        assertThat(breaker.isOpen).isFalse()
    }

    @Test
    fun `開いたあと、待ちの時間がたつと、3 回の試しで成功すれば閉じる`() {
        val breaker = SearchBreaker("t4", settings)
        repeat(10) { call(breaker, ok = false) }
        assertThat(breaker.isOpen).isTrue()
        Thread.sleep(150)
        repeat(3) { call(breaker, ok = true) }
        assertThat(breaker.stateCode()).isEqualTo(0)
    }

    @Test
    fun `どちらにも数えない呼びは、失敗の割合を動かさない`() {
        val breaker = SearchBreaker("t5", settings)
        repeat(20) {
            assertThat(breaker.tryAcquire()).isTrue()
            breaker.neutral()
        }
        assertThat(breaker.isOpen).isFalse()
    }
}
