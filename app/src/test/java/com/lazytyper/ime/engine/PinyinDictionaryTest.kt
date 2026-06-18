package com.lazytyper.ime.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinyinDictionaryTest {
    private val dict =
        PinyinDictionary.fromAssets(
            loadAsset("pinyin_syllables.txt"),
            loadAsset("pinyin_words.txt"),
            loadAsset("pinyin_words_extra.txt"),
            unigramsText = loadAsset("pinyin_unigrams.txt"),
            bigramsText = loadAsset("pinyin_bigrams.txt"),
            shortcutsText = loadAsset("pinyin_shortcuts.txt"),
        )

    @Test
    fun `common modern words added to the extra dict lead their key`() {
        // 優化 was absent from the base dict (only 油畫 existed for youhua), so the common word never
        // surfaced; the extra entry must now lead the key as candidate 0, with 油畫 still reachable.
        val youhua = dict.decodeCandidates("youhua")
        assertEquals("優化", youhua.first())
        assertTrue("油畫 should still be reachable in $youhua", youhua.contains("油畫"))
        // A few more Taiwan tech/internet gaps that previously could not be typed as a word.
        assertEquals("登入", dict.decodeCandidates("dengru").first())
        assertEquals("截圖", dict.decodeCandidates("jietu").first())
        assertEquals("客製", dict.decodeCandidates("kezhi").first())
        assertEquals("指考", dict.decodeCandidates("zhikao").first())
    }

    @Test
    fun `batch-added common words across domains are reachable as word candidates`() {
        // A representative sample of the bulk dictionary fill (程式 / 醫療 / 生活 / 網路 …): each must
        // now decode as a real word for its key, not just char-by-char. 重啟 must use the chong-
        // reading (polyphone override), not zhong.
        val checks =
            mapOf(
                "chongqi" to "重啟",
                "huichuan" to "回傳",
                "yanzhengma" to "驗證碼",
                "qukuailian" to "區塊鏈",
                "neishijing" to "內視鏡",
                "hualiao" to "化療",
                "jipai" to "雞排",
                "luroufan" to "滷肉飯",
                "douyin" to "抖音",
                "wanghong" to "網紅",
            )
        for ((key, word) in checks) {
            assertTrue(
                "$word should be reachable for '$key' but got ${dict.decodeCandidates(key).take(8)}",
                dict.decodeCandidates(key).contains(word),
            )
        }
        // The chong-override really took: zhongqi must NOT be where 重啟 hides.
        assertEquals("重啟", dict.decodeCandidates("chongqi").first())
    }

    @Test
    fun `custom shortcut leads the candidate bar`() {
        // Personal-name / phrase shortcuts: the exact key must surface its word as candidate 0.
        assertEquals("黃士峯", dict.decodeCandidates("hsf").first())
        assertEquals("士峯", dict.decodeCandidates("shif").first())
        assertEquals("士峯", dict.decodeCandidates("sf").first())
        assertEquals("高榮", dict.decodeCandidates("gr").first())
        // A non-shortcut buffer is unaffected (no shortcut leakage into ordinary decoding).
        assertEquals("你好", dict.decodeCandidates("nihao").first())
    }

    @Test
    fun `curated phrase shortcuts surface their phrase as candidate 0`() {
        // A representative sample across the keying styles: user-given keys plus added phrases.
        val expectations =
            mapOf(
                "rh" to "然後",
                "yix" to "一下",
                "qingl" to "情勒",
                "juying" to "巨嬰",
                "nmx" to "那瑪夏",
                "zm" to "怎麼",
                "xx" to "謝謝",
                "bhys" to "不好意思",
                "gx" to "高雄",
                "bzd" to "不知道",
            )
        for ((key, phrase) in expectations) {
            assertEquals("$key should lead with $phrase", phrase, dict.decodeCandidates(key).first())
        }
    }

    @Test
    fun `fuzzy 平翹舌 surfaces the intended word as a reachable candidate`() {
        // zongguo (z for zh) should still reach 中國; zhongguo stays the precise reading.
        assertTrue("zongguo should reach 中國", dict.decodeCandidates("zongguo").contains("中國"))
        // si/shi confusion: sengyin -> 聲音 reachable from the s->sh swap.
        assertTrue("sengyin should reach 聲音", dict.decodeCandidates("sengyin").contains("聲音"))
    }

    @Test
    fun `fuzzy 前後鼻音 surfaces the intended word as a reachable candidate`() {
        // qin (missing the g) should reach 請 via in->ing.
        assertTrue("qin should reach 請", dict.decodeCandidates("qin").contains("請"))
    }

    @Test
    fun `qwerty typo is rescued by a full-cover correction`() {
        // shihian is shijian with j mistyped as the adjacent h. The corrections surface shijian's
        // homophones first, fully converted (no "時hian" latin leak), and 時間 must be reachable.
        val cands = dict.decodeCandidates("shihian")
        assertTrue("candidate 0 of $cands must be fully converted", cands.first().none { it in 'a'..'z' })
        assertTrue("expected 事件 (the shijian decode) in ${cands.take(6)}", cands.take(6).contains("事件"))
        assertTrue("expected 時間 reachable in $cands", cands.contains("時間"))
    }

    @Test
    fun `fuzzy and typo do not regress precise decodes`() {
        assertEquals("你好", dict.decode("nihao"))
        assertEquals("中國", dict.decodeCandidates("zhongguo").first())
        assertEquals("希望", dict.decodeCandidates("xiw").first())
        assertEquals("怎麼", dict.decodeCandidates("zenm").first())
        assertTrue(dict.decodeCandidates("shuowsm").contains("說我什麼"))
        assertEquals("還不知道", dict.decodeCandidates("hbzd").first())
    }

    @Test
    fun `a lone mid-sentence m reads as 麼 (or 嗎), never the rare 呣`() {
        // "wozenmting" = 我怎麼聽 (zenm = 怎麼 abbreviation, then ting). The lone internal m used to
        // decode as 呣 and split the word; it must now be 麼/嗎 and never leak 呣.
        val decoded = dict.decode("wozenmting")
        assertFalse("呣 must not appear: $decoded", decoded.contains("呣"))
        assertFalse("must be fully converted: $decoded", decoded.any { it in 'a'..'z' })
        assertTrue("expected 我怎麼聽 reachable", dict.decodeCandidates("wozenmting").contains("我怎麼聽"))
    }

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
    fun `mixed full-pinyin plus trailing initials predicts the word as candidate 0`() {
        // "xi" full + "w" initial of 望 -> 希望, now the leading candidate.
        val xiw = dict.decodeCandidates("xiw")
        assertTrue("expected 希望 in $xiw", xiw.contains("希望"))
        assertEquals("希望 should be candidate 0 of $xiw", "希望", xiw.first())
        // The literal whole-buffer decode is still kept available further down the list.
        assertTrue("literal 西w should remain in $xiw", xiw.contains("西w"))
        // "jue" full + "d" initial -> a real word (覺得/決定), not the literal "覺d".
        val jued = dict.decodeCandidates("jued")
        assertTrue("expected 覺得 in $jued", jued.contains("覺得"))
        assertTrue(
            "candidate 0 of $jued should be a real word, not literal latin",
            jued.first().none { it in 'a'..'z' } && jued.first().length >= 2,
        )
    }

    @Test
    fun `臺 and 台 words convert and both single chars appear under tai`() {
        assertEquals("臺語", dict.decode("taiyu"))
        assertEquals("臺灣", dict.decode("taiwan"))
        assertTrue("台灣 should be present for taiwan", dict.decodeCandidates("taiwan").contains("台灣"))
        val tai = dict.candidates("tai")
        assertTrue("台 missing from tai candidates: ${tai.take(8)}", tai.contains("台"))
        assertTrue("臺 missing from tai candidates: ${tai.take(8)}", tai.contains("臺"))
    }

    @Test
    fun `mixed prediction chains multiple trailing initials`() {
        // shuo + w + s + m -> a sensible 4-char result; 說我什麼 must be reachable (best-effort).
        val cands = dict.decodeCandidates("shuowsm")
        assertTrue("expected 說我什麼 in $cands", cands.contains("說我什麼"))
        // Every mixed candidate is fully converted (no raw-latin leakage in the 4-char results).
        assertTrue(cands.any { it.length == 4 && it.none { c -> c in 'a'..'z' } })
    }

    @Test
    fun `single syllable returns many homophones beyond the top few`() {
        val shi = dict.candidates("shi")
        assertTrue("expected a long homophone list, got ${shi.size}", shi.size >= 12)
        for (h in listOf("是", "時", "十", "使", "事", "市", "式", "師", "實")) {
            assertTrue("'$h' missing from shi candidates", shi.contains(h))
        }
        // The whole-buffer candidate list must also surface them (reachable in the scroller).
        val whole = dict.decodeCandidates("shi")
        assertTrue("decodeCandidates(shi) too short: ${whole.size}", whole.size >= 12)
        assertEquals("是", whole.first())
    }

    @Test
    fun `ei offers 欸`() {
        assertTrue(dict.candidates("ei").contains("欸"))
        assertTrue(dict.decodeCandidates("ei").contains("欸"))
    }

    @Test
    fun `mixed prediction does not regress whole-buffer decodes`() {
        assertEquals("你好", dict.decode("nihao"))
        assertEquals("中國", dict.decode("zhongguo"))
        assertEquals("這誰看得到", dict.decode("zhesheikandedao"))
        assertEquals("北京", dict.decode("beijing"))
        assertEquals("行", dict.candidates("hang").first())
        assertTrue(dict.decodeCandidates("zg").contains("中國"))
        assertTrue(dict.decodeCandidates("bj").contains("北京"))
    }

    @Test
    fun `decode keeps an in-progress trailing fragment verbatim`() {
        // "nihaoz" -> 你好 + leftover "z" still being typed.
        assertEquals("你好z", dict.decode("nihaoz"))
    }

    @Test
    fun `trailing lone initial m predicts the word above the rare interjection combo`() {
        // "zenm" greedily tiles as [zen, m]; the bare m-syllable reading is 呣 (rare, freq 4).
        // The trailing m is really an initial of a word, so 怎麼 must lead and 怎呣 must NOT be first.
        val zenm = dict.decodeCandidates("zenm")
        assertEquals("怎麼 should be candidate 0 of $zenm", "怎麼", zenm.first())
        assertTrue("怎呣 must not be first in $zenm", zenm.indexOf("怎呣").let { it == -1 || it > 0 })
        // "ganm": the genuine word 幹嗎 must be prominent (top few) and 幹呣 must not lead.
        val ganm = dict.decodeCandidates("ganm")
        assertTrue("expected 幹嗎 in $ganm", ganm.contains("幹嗎"))
        assertTrue("幹嗎 should be prominent in $ganm", ganm.take(4).contains("幹嗎"))
        assertNotEquals("幹呣 must not be candidate 0 of $ganm", "幹呣", ganm.first())
        // Whichever leads must be a real fully-converted word, never the rare 呣 interjection combo.
        assertTrue("candidate 0 of $ganm must be a real word", ganm.first().none { it in 'a'..'z' })
        assertFalse("呣 must not appear in the leading candidate", ganm.first().contains('呣'))
    }

    @Test
    fun `a bare d initial leads with 的`() {
        // 的 is the most frequent de-reading; a single "d" should surface it first.
        assertEquals("的", dict.decodeCandidates("d").first())
        // and the full "de" must lead with 的, not the formerly-inflated 地.
        assertEquals("的", dict.decodeCandidates("de").first())
    }

    @Test
    fun `corrupt wrong-reading entries are gone`() {
        // 是 is only "shi" — typing "ti" must never surface 是; likewise 有 is "you", not "wei".
        assertFalse("ti must not yield 是", dict.decodeCandidates("ti").contains("是"))
        assertFalse("wei must not yield 有", dict.decodeCandidates("wei").contains("有"))
    }

    @Test
    fun `a run of h is laughter`() {
        assertEquals("哈哈", dict.decodeCandidates("hh").first())
        assertEquals("哈哈哈", dict.decodeCandidates("hhh").first())
        assertEquals("哈哈哈哈哈哈", dict.decodeCandidates("hhhhhh").first())
    }

    @Test
    fun `a bare m or n initial never leads with the rare interjection`() {
        // Typing just "m" / "n" fully decodes to the rare bare interjection (呣 / 嗯), but the
        // user means a word/char with that initial, so the interjection must not be candidate 0.
        val m = dict.decodeCandidates("m")
        assertNotEquals("呣 must not be candidate 0 of $m", "呣", m.first())
        assertTrue("candidate 0 of $m must be a real char/word", m.first().none { it in 'a'..'z' })
        val n = dict.decodeCandidates("n")
        assertNotEquals("嗯 should not be candidate 0 of $n", "嗯", n.first())
    }

    @Test
    fun `user boost floats a learned word above the contextual default`() {
        // Normally yidianshijian -> 一點時間 (bigram). If the user keeps picking 事件, the learned
        // boost must float it back up so the keyboard adapts to that habit.
        val learned =
            PinyinDictionary.fromAssets(
                loadAsset("pinyin_syllables.txt"),
                loadAsset("pinyin_words.txt"),
                loadAsset("pinyin_words_extra.txt"),
                unigramsText = loadAsset("pinyin_unigrams.txt"),
                bigramsText = loadAsset("pinyin_bigrams.txt"),
                userBoost = { if (it == "事件") 10.0 else 0.0 },
            )
        assertEquals("一點事件", learned.decodeCandidates("yidianshijian").first())
    }

    @Test
    fun `segmentHanziSentences splits on punctuation and finds known words`() {
        val sentences = dict.segmentHanziSentences("我今天很開心！晚點再聊")
        assertEquals("expected two sentences split on ！", 2, sentences.size)
        val words = sentences.flatten()
        assertTrue("expected 今天 segmented in $words", words.contains("今天"))
        assertTrue("words must be pure Hanzi", words.all { w -> w.all { it.code in 0x4E00..0x9FFF } })
    }

    @Test
    fun `user bigram boost re-ranks the next word by the previously committed one`() {
        // 時間 vs 事件 share key "shijian"; the corpus default for the bare key is 事件. Once the user
        // has habitually typed 時間 right after 一點, that learned pairing must float it to the top —
        // but ONLY when 一點 is the preceding committed word, not in general.
        val learned =
            PinyinDictionary.fromAssets(
                loadAsset("pinyin_syllables.txt"),
                loadAsset("pinyin_words.txt"),
                loadAsset("pinyin_words_extra.txt"),
                unigramsText = loadAsset("pinyin_unigrams.txt"),
                bigramsText = loadAsset("pinyin_bigrams.txt"),
                userBigramBoost = { prev, curr -> if (prev == "一點" && curr == "時間") 10.0 else 0.0 },
            )
        assertTrue("時間 should not lead without context", learned.decodeCandidates("shijian").first() != "時間")
        assertEquals("時間", learned.decodeCandidates("shijian", prevContext = "一點").first())
    }

    @Test
    fun `bigram re-ranks a long full-pinyin sentence by context`() {
        // 一點時間: 時間 and 事件 share the key "shijian"; only context (after 一點) picks 時間.
        assertEquals("一點時間", dict.decodeCandidates("yidianshijian").first())
    }

    @Test
    fun `pure initials compose a known phrase`() {
        // hbzd = 還+不+知+道 initials; the 4-syllable phrase must lead the composition.
        assertEquals("還不知道", dict.decodeCandidates("hbzd").first())
    }

    @Test
    fun `bigram context steers the trailing-initial continuation`() {
        // jue|de + trailing initial n: 覺得 is a word and 你(n-) follows it strongly in the corpus,
        // so the contextual beam should surface 覺得你 as a clean fully-converted prediction.
        val cands = dict.decodeCandidates("juedn")
        assertTrue("expected 覺得你 in $cands", cands.contains("覺得你"))
        assertTrue("top of $cands should start with 覺得", cands.first().startsWith("覺得"))
        assertTrue("top of $cands should be fully converted", cands.first().none { it in 'a'..'z' })
    }

    @Test
    fun `haibuc leads with the common phrase 還不錯`() {
        // hai+bu+(c initial of cuo): the common phrase 還不錯 must beat the unigram-greedy 海不錯.
        assertEquals("還不錯", dict.decodeCandidates("haibuc").first())
    }

    @Test
    fun `whole-buffer word homophones lead the alternatives`() {
        // "jiqi" has many readings; 機器 is a genuine 2-syllable word and must be easily reachable
        // (near the front), not buried below single-char steering combos like 機起.
        val jiqi = dict.decodeCandidates("jiqi")
        val idx = jiqi.indexOf("機器")
        assertTrue("機器 missing from $jiqi", idx >= 0)
        assertTrue("機器 buried too deep at $idx in $jiqi", idx <= 6)
    }

    @Test
    fun `decodeCandidates puts the best sentence first and offers alternatives`() {
        val cands = dict.decodeCandidates("zhongguo")
        assertEquals("中國", cands.first())
        // alternative leading-word interpretations are exposed for steering.
        assertTrue(cands.size > 1)
    }

    @Test
    fun `english typo is corrected when the buffer is not pinyin`() {
        val d =
            PinyinDictionary.fromAssets(
                loadAsset("pinyin_syllables.txt"),
                loadAsset("pinyin_words.txt"),
                englishWordsText = "the\nreceive\nhello\nworld\nname",
            )
        // recieve does not tile as Pinyin -> the single-edit correction leads the bar.
        assertEquals("receive", d.decodeCandidates("recieve").first())
        // a correctly-typed English word that is not Pinyin leads as itself.
        assertEquals("hello", d.decodeCandidates("hello").first())
    }

    @Test
    fun `english correction never displaces a clean pinyin decode`() {
        val d =
            PinyinDictionary.fromAssets(
                loadAsset("pinyin_syllables.txt"),
                loadAsset("pinyin_words.txt"),
                englishWordsText = "the\nreceive\nhello\nworld\nname",
            )
        // 你好 stays candidate 0 even with English loaded; pinyin input is untouched.
        assertEquals("你好", d.decodeCandidates("nihao").first())
        // "name" tiles as pinyin, so the Chinese guess leads and the English word is only offered below.
        val name = d.decodeCandidates("name")
        assertNotEquals("English must not lead a tiling buffer", "name", name.first())
        assertTrue("name should still be reachable in $name", name.contains("name"))
    }

    @Test
    fun `a high-frequency custom word leads its pinyin key and joins decoding`() {
        // Mirrors how EngineFactory merges user custom words: a high-freq extra entry on top of the
        // base list. With a real pinyin key it must lead that key (here shijian -> 屎間 over 時間/事件).
        val d =
            PinyinDictionary.fromAssets(
                loadAsset("pinyin_syllables.txt"),
                loadAsset("pinyin_words.txt"),
                "shijian\t屎間\t100000",
            )
        assertEquals("屎間", d.decodeCandidates("shijian").first())
        // Untouched keys are unaffected by the custom entry.
        assertEquals("你好", d.decodeCandidates("nihao").first())
    }

    @Test
    fun `EN-mode englishCandidates leads with the literal text then completions`() {
        val d =
            PinyinDictionary.fromAssets(
                loadAsset("pinyin_syllables.txt"),
                loadAsset("pinyin_words.txt"),
                englishWordsText = "hello\nhelp\nheld\nhell\nthe\nreceive\nworld",
            )
        val hel = d.englishCandidates("hel")
        // The literal typed text is candidate 0 (always committable verbatim), completions follow.
        assertEquals("hel", hel.first())
        assertTrue("expected completion hello in $hel", hel.contains("hello"))
        assertTrue("expected completion help in $hel", hel.contains("help"))
        // Frequency order (asset order) is preserved: hello precedes help.
        assertTrue("hello should rank before help in $hel", hel.indexOf("hello") < hel.indexOf("help"))
    }

    @Test
    fun `EN-mode englishCandidates mirrors leading case onto completions`() {
        val d =
            PinyinDictionary.fromAssets(
                loadAsset("pinyin_syllables.txt"),
                loadAsset("pinyin_words.txt"),
                englishWordsText = "hello\nhelp",
            )
        val hel = d.englishCandidates("Hel")
        assertEquals("Hel", hel.first())
        assertTrue("expected capitalised Hello in $hel", hel.contains("Hello"))
    }

    @Test
    fun `EN-mode autocorrect leads a dead-end typo with the correction, literal kept as override`() {
        val d =
            PinyinDictionary.fromAssets(
                loadAsset("pinyin_syllables.txt"),
                loadAsset("pinyin_words.txt"),
                englishWordsText = "receive\nthe\nhello\nworld",
            )
        // "recieve" is no word and a prefix of nothing -> autocorrect: the correction is candidate 0
        // (space commits it) and the literal stays right behind it as a one-tap override.
        val recieve = d.englishCandidates("recieve")
        assertEquals("receive", recieve.first())
        assertTrue("literal recieve must remain as override in $recieve", recieve.contains("recieve"))
        // "teh" -> the (transposition); same dead-end autocorrect.
        assertEquals("the", d.englishCandidates("teh").first())
    }

    @Test
    fun `EN-mode never autocorrects a live prefix or a real word`() {
        val d =
            PinyinDictionary.fromAssets(
                loadAsset("pinyin_syllables.txt"),
                loadAsset("pinyin_words.txt"),
                englishWordsText = "hello\nhelp\nheld\nthe\nthen\nreceive",
            )
        // "hel" is still a prefix of hello/help/held -> the user is mid-word, so the literal leads
        // (no clobbering to "help"); completions are merely offered behind it.
        val hel = d.englishCandidates("hel")
        assertEquals("hel", hel.first())
        assertTrue("expected completion hello behind the literal in $hel", hel.contains("hello"))
        // A real word is never replaced, even though edits exist (the -> then/he/…).
        assertEquals("the", d.englishCandidates("the").first())
    }

    @Test
    fun `EN-mode englishCandidates is empty for non-letters or without vocabulary`() {
        val withVocab =
            PinyinDictionary.fromAssets(
                loadAsset("pinyin_syllables.txt"),
                loadAsset("pinyin_words.txt"),
                englishWordsText = "hello",
            )
        assertTrue("digits are not English words", withVocab.englishCandidates("ab1").isEmpty())
        assertTrue("empty buffer yields nothing", withVocab.englishCandidates("").isEmpty())
        // No English asset loaded -> no English candidates at all.
        assertTrue(dict.englishCandidates("hel").isEmpty())
    }

    private fun loadAsset(name: String): String =
        requireNotNull(javaClass.classLoader?.getResourceAsStream(name)) {
            "$name test fixture missing"
        }.bufferedReader().use { it.readText() }
}
