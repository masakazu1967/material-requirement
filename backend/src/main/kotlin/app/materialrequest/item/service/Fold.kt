package app.materialrequest.item.service

import java.text.Normalizer
import java.util.Locale

/**
 * 照合用の形に畳む関数。サーバーに 1 つだけ置く（BR10.9、NFR 設計 PD2）。
 * nameKey と categoryKey の生成、検索の文字の変換、同名の判定が、すべてこの関数を使う。
 *
 * 畳み方: NFKC（全角と半角の違い、半角カナの合成）、小文字化、カタカナをひらがなへ。
 * 移行 V4 の SQL（`normalize(..., NFKC)`、`lower`、`translate`）と、同じ結果になること。
 */
object Fold {
    private const val KATAKANA_FIRST = 'ァ'
    private const val KATAKANA_LAST = 'ヶ'
    private const val ITERATION_FIRST = 'ヽ'
    private const val ITERATION_LAST = 'ヾ'
    private const val KANA_OFFSET = 0x60

    /** 検索の語は、5 つまで（BR10.9）。 */
    const val MAX_WORDS = 5

    private val whitespace = Regex("\\s+")

    fun fold(text: String): String {
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        val out = StringBuilder(normalized.length)
        for (c in normalized) {
            out.append(
                if (c in KATAKANA_FIRST..KATAKANA_LAST || c in ITERATION_FIRST..ITERATION_LAST) c - KANA_OFFSET else c,
            )
        }
        return out.toString().trim()
    }

    /** 検索の文字を、畳んだ語に分ける。空のときは空の一覧。6 つ目以降は無視する（BR10.9）。 */
    fun words(q: String?): List<String> {
        if (q.isNullOrBlank()) return emptyList()
        return fold(q).split(whitespace).filter { it.isNotEmpty() }.distinct().take(MAX_WORDS)
    }
}
