package com.lazytyper.ime.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinyinDictionaryTest {
    private val dict =
        PinyinDictionary.fromAssets(
            loadAsset("pinyin_syllables.txt"),
            loadAsset("pinyin_words.txt"),
            loadAsset("pinyin_words_extra.txt"),
        )

    @Test
    fun `known syllables resolve, unknown ones do not`() {
        assertTrue(dict.isSyllable("ni"))
        assertTrue(dict.isSyllable("hao"))
        assertTrue(dict.isSyllable("zhong"))
        assertTrue(dict.isSyllable("guo"))
        assertFalse(dict.isSyllable("zzz"))
        assertFalse(dict.isSyllable("zh"))
    }

    @Test
    fun `candidate lookup returns frequency-ranked Hanzi`() {
        assertEquals("你", dict.candidates("ni").first())
        assertEquals("好", dict.candidates("hao").first())
        assertEquals("中", dict.candidates("zhong").first())
        assertTrue(dict.candidates("guo").contains("國"))
    }

    @Test
    fun `greedy longest-match segments multi-syllable buffers`() {
        assertEquals(listOf("ni", "hao"), dict.segment("nihao"))
        assertEquals(listOf("zhong", "guo"), dict.segment("zhongguo"))
        assertEquals(listOf("jin", "tian"), dict.segment("jintian"))
        // "xian" is a real syllable and wins over "xi" + "an".
        assertEquals(listOf("xian"), dict.segment("xian"))
    }

    @Test
    fun `unmatched leftover stays as a trailing segment`() {
        val segs = dict.segment("nix")
        assertEquals("ni", segs[0])
        assertEquals("x", segs[1])
    }

    @Test
    fun `decode converts whole pinyin sentences to Traditional Hanzi`() {
        assertEquals("你好", dict.decode("nihao"))
        assertEquals("中國", dict.decode("zhongguo"))
        assertEquals("我愛你", dict.decode("woaini"))
        assertEquals("今天天氣很好", dict.decode("jintiantianqihenhao"))
    }

    @Test
    fun `DP decode handles syllables that lack a base word entry without leaking latin`() {
        // "shei" is a valid syllable supplied only via the extra asset; the whole buffer
        // must still decode (regression: greedy + Viterbi dumped raw latin here).
        assertEquals("這誰看得到", dict.decode("zhesheikandedao"))
        assertEquals("我們是中國人", dict.decode("womenshizhongguoren"))
        assertEquals("北京", dict.decode("beijing"))
        assertEquals("喜歡", dict.decode("xihuan"))
    }

    @Test
    fun `initials abbreviated pinyin yields the intended word`() {
        assertTrue(dict.decodeCandidates("zg").contains("中國"))
        assertTrue(dict.decodeCandidates("bj").contains("北京"))
        assertTrue(dict.decodeCandidates("zgr").contains("中國人"))
    }

    @Test
    fun `polyphone secondary readings yield the expected Hanzi as a prominent candidate`() {
        // Each Hanzi must be typeable under ALL of its valid toneless readings, not just one.
        // Pair = (reading, expected Hanzi); the Hanzi should appear among the top single-char
        // candidates for that reading (it was previously absent under the secondary reading).
        val expectations =
            mapOf(
                "hang" to "行",
                "chong" to "重",
                "chang" to "長",
                "hai" to "還",
                "dou" to "都",
                "le" to "樂",
                "jiao" to "覺",
                "dei" to "得",
                "de" to "地",
                "zhe" to "著",
                "yue" to "樂",
                "jue" to "覺",
            )
        for ((reading, hanzi) in expectations) {
            val candidates = dict.candidates(reading)
            assertTrue(
                "candidates for '$reading' should contain '$hanzi' but were ${candidates.take(8)}",
                candidates.contains(hanzi),
            )
            assertTrue(
                "'$hanzi' should be a prominent candidate for '$reading' but ranked " +
                    "${candidates.indexOf(hanzi)} in ${candidates.take(8)}",
                candidates.take(6).contains(hanzi),
            )
        }
    }

    @Test
    fun `polyphone coverage does not regress existing conversions`() {
        assertEquals("你好", dict.decode("nihao"))
        assertEquals("中國", dict.decode("zhongguo"))
        assertEquals("這誰看得到", dict.decode("zhesheikandedao"))
        assertEquals("北京", dict.decode("beijing"))
        assertTrue(dict.decodeCandidates("zg").contains("中國"))
        assertTrue(dict.decodeCandidates("bj").contains("北京"))
    }

    @Test
    fun `decode keeps an in-progress trailing fragment verbatim`() {
        // "nihaoz" -> 你好 + leftover "z" still being typed.
        assertEquals("你好z", dict.decode("nihaoz"))
    }

    @Test
    fun `decodeCandidates puts the best sentence first and offers alternatives`() {
        val cands = dict.decodeCandidates("zhongguo")
        assertEquals("中國", cands.first())
        // alternative leading-word interpretations are exposed for steering.
        assertTrue(cands.size > 1)
    }

    private fun loadAsset(name: String): String =
        requireNotNull(javaClass.classLoader?.getResourceAsStream(name)) {
            "$name test fixture missing"
        }.bufferedReader().use { it.readText() }
}
