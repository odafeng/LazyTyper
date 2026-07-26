package com.lazytyper.ime.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinyinEngineTest {
    private fun newEngine(onCommit: (String, String, Int) -> Unit = { _, _, _ -> }): PinyinEngine =
        PinyinEngine(
            PinyinDictionary.fromAssets(
                loadAsset("pinyin_syllables.txt"),
                loadAsset("pinyin_words.txt"),
                loadAsset("pinyin_words_extra.txt"),
            ),
            onWordCommitted = onCommit,
        )

    private fun type(
        engine: PinyinEngine,
        text: String,
    ) = text.forEach { engine.pushKey(it) }

    @Test
    fun `top candidate is the full-sentence conversion of the whole buffer`() {
        val engine = newEngine()
        type(engine, "nihao")
        assertEquals("nihao", engine.composing)
        assertEquals("你好", engine.candidates.first())
    }

    @Test
    fun `decodes a long multi-word pinyin sentence`() {
        val engine = newEngine()
        type(engine, "jintiantianqihenhao")
        assertEquals("今天天氣很好", engine.candidates.first())
    }

    @Test
    fun `P1 decodes a tricky whole-buffer sentence with no raw-latin leakage`() {
        val engine = newEngine()
        type(engine, "zhesheikandedao")
        val top = engine.candidates.first()
        assertEquals("這誰看得到", top)
        assertFalse("raw latin leaked: $top", top.any { it in 'a'..'z' })
    }

    @Test
    fun `P1 converts the regression example set`() {
        assertEquals("你好", decodeTop("nihao"))
        assertEquals("中國", decodeTop("zhongguo"))
        assertEquals("今天天氣很好", decodeTop("jintiantianqihenhao"))
        assertEquals("我們是中國人", decodeTop("womenshizhongguoren"))
        assertEquals("喜歡", decodeTop("xihuan"))
        assertEquals("北京", decodeTop("beijing"))
    }

    @Test
    fun `P2 pure-initials abbreviated pinyin resolves to the word`() {
        assertTrue(candidatesOf("zg").contains("中國"))
        assertTrue(candidatesOf("bj").contains("北京"))
        assertTrue(candidatesOf("nh").contains("你好"))
        assertTrue(candidatesOf("wm").contains("我們"))
        assertTrue(candidatesOf("zgr").contains("中國人"))
    }

    @Test
    fun `P1 mixed full-pinyin plus trailing initials predicts the word`() {
        assertTrue(candidatesOf("xiw").take(2).contains("希望"))
        assertTrue(candidatesOf("jued").contains("覺得"))
        assertTrue(candidatesOf("shuowsm").contains("說我什麼"))
    }

    @Test
    fun `P2 a single syllable surfaces many reachable homophones`() {
        val shi = candidatesOf("shi")
        assertTrue("only ${shi.size} candidates for shi", shi.size >= 12)
        assertTrue(shi.contains("實"))
        assertTrue(shi.contains("師") || shi.contains("式"))
    }

    @Test
    fun `P3 ei offers 欸`() {
        assertTrue(candidatesOf("ei").contains("欸"))
    }

    @Test
    fun `lv,nv reach 綠,女 while the literal stays reachable`() {
        val engine = newEngine()
        type(engine, "lv")
        assertEquals("lv", engine.composing) // composing is faithful to what was typed
        assertTrue("lv should reach 綠", engine.candidates.contains("綠"))
        assertTrue("literal lv stays selectable", engine.candidates.contains("lv"))
        assertTrue("nv should reach 女", candidatesOf("nv").contains("女"))
        assertTrue("literal nv stays selectable", candidatesOf("nv").contains("nv"))
    }

    @Test
    fun `v stays a literal letter outside the ü context`() {
        val lone = newEngine()
        type(lone, "v")
        assertEquals("v", lone.composing)
        assertTrue("lone v commits as v", lone.candidates.contains("v"))
        val tv = newEngine()
        type(tv, "tv")
        assertEquals("tv", tv.composing) // v after 't' is literal (e.g. TV)
        assertTrue("tv stays selectable", tv.candidates.contains("tv"))
    }

    @Test
    fun `pushSeparator inserts a hard syllable boundary into the pre-edit`() {
        val engine = newEngine()
        type(engine, "xi")
        engine.pushSeparator()
        type(engine, "an")
        assertEquals("xi'an", engine.composing)
    }

    @Test
    fun `separator is ignored on an empty buffer and never doubles`() {
        val engine = newEngine()
        engine.pushSeparator()
        assertEquals("", engine.composing) // no leading separator
        type(engine, "xi")
        engine.pushSeparator()
        engine.pushSeparator()
        assertEquals("xi'", engine.composing) // single boundary, not xi''
    }

    @Test
    fun `separator locks earlier syllables so every candidate keeps that prefix`() {
        val engine = newEngine()
        type(engine, "xi")
        engine.pushSeparator()
        type(engine, "an")
        val cands = engine.candidates
        assertTrue("expected candidates for xi'an", cands.isNotEmpty())
        // The "xi" segment is locked to its single best decode, so all candidates share that leading char.
        assertEquals(1, cands.map { it.first() }.distinct().size)
    }

    @Test
    fun `selecting a separated candidate commits the prefixed string and clears the buffer`() {
        val engine = newEngine()
        type(engine, "xi")
        engine.pushSeparator()
        type(engine, "an")
        val committed = engine.selectCandidate(0)
        // locked "xi" (1 hanzi) + best of "an" (1 hanzi) = 2 chars, no raw latin.
        assertEquals(2, committed.length)
        assertFalse("raw latin leaked: $committed", committed.any { it in 'a'..'z' })
        assertEquals("", engine.composing)
    }

    private fun decodeTop(text: String): String {
        val engine = newEngine()
        type(engine, text)
        return engine.candidates.first()
    }

    private fun candidatesOf(text: String): List<String> {
        val engine = newEngine()
        type(engine, text)
        return engine.candidates
    }

    @Test
    fun `composes words from single characters when no phrase exists`() {
        val engine = newEngine()
        type(engine, "woaini")
        assertEquals("我愛你", engine.candidates.first())
    }

    @Test
    fun `selecting candidate zero commits the whole sentence and clears the buffer`() {
        val engine = newEngine()
        type(engine, "nihao")
        val committed = engine.selectCandidate(0)
        assertEquals("你好", committed)
        assertEquals("", engine.composing)
        assertTrue(engine.candidates.isEmpty())
    }

    @Test
    fun `backspace edits the latin buffer`() {
        val engine = newEngine()
        type(engine, "hao")
        engine.backspace()
        assertEquals("ha", engine.composing)
    }

    @Test
    fun `reset clears all state`() {
        val engine = newEngine()
        type(engine, "zhongguo")
        engine.reset()
        assertEquals("", engine.composing)
        assertTrue(engine.candidates.isEmpty())
    }

    @Test
    fun `selecting out-of-range index commits nothing and keeps the buffer`() {
        val engine = newEngine()
        type(engine, "guo")
        assertEquals("", engine.selectCandidate(999))
        assertEquals("guo", engine.composing)
    }

    @Test
    fun `commit reports a rank weight that grows with how deep the pick was`() {
        val events = mutableListOf<Triple<String, String, Int>>()
        val engine = newEngine { prev, word, w -> events.add(Triple(prev, word, w)) }
        // Accepting candidate 0 is the weakest signal.
        type(engine, "nihao")
        engine.selectCandidate(0)
        assertEquals(Triple("", "你好", 1), events.last())
        // Scrolling down to index 3 means the engine mis-ranked it -> stronger learning weight.
        type(engine, "shi")
        engine.selectCandidate(3)
        assertEquals(4, events.last().third)
    }

    @Test
    fun `the previous commit is threaded back as bigram context`() {
        val events = mutableListOf<Triple<String, String, Int>>()
        val engine = newEngine { prev, word, w -> events.add(Triple(prev, word, w)) }
        type(engine, "nihao")
        engine.selectCandidate(0)
        type(engine, "nihao")
        engine.selectCandidate(0)
        // Second commit sees the first committed word as its context.
        assertEquals("你好", events.last().first)
    }

    @Test
    fun `learnText segments written text into the bulk learner`() {
        val dict =
            PinyinDictionary.fromAssets(
                loadAsset("pinyin_syllables.txt"),
                loadAsset("pinyin_words.txt"),
                loadAsset("pinyin_words_extra.txt"),
                unigramsText = loadAsset("pinyin_unigrams.txt"),
                bigramsText = loadAsset("pinyin_bigrams.txt"),
            )
        val captured = mutableListOf<List<List<String>>>()
        val engine = PinyinEngine(dict, onBulkLearn = { captured.add(it) })
        engine.learnText("我今天很開心")
        val words = captured.flatten().flatten()
        assertTrue("expected 今天 learned from $words", words.contains("今天"))
    }

    @Test
    fun `reset drops the carried context`() {
        val events = mutableListOf<Triple<String, String, Int>>()
        val engine = newEngine { prev, word, w -> events.add(Triple(prev, word, w)) }
        type(engine, "nihao")
        engine.selectCandidate(0)
        engine.reset()
        type(engine, "nihao")
        engine.selectCandidate(0)
        assertEquals("", events.last().first)
    }

    private fun loadAsset(name: String): String =
        requireNotNull(javaClass.classLoader?.getResourceAsStream(name)) {
            "$name test fixture missing"
        }.bufferedReader().use { it.readText() }
}
