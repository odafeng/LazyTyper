package com.lazytyper.ime.engine

import kotlin.math.ln

/**
 * Word-level Pinyin -> Hanzi dictionary plus a Dynamic-Programming / Viterbi sentence
 * decoder that runs directly over the raw latin buffer (no pre-segmentation step).
 *
 * Three compact, dependency-free assets back this class (parsed by [fromAssets]):
 *  - `pinyin_syllables.txt`: a space-separated set of every valid toneless Hanyu
 *    Pinyin syllable, used to enumerate syllable boundaries inside the buffer.
 *  - `pinyin_words.txt`: one `pinyinkey\tHanzi\tfreq` entry per line. The key is the
 *    concatenation of the word's toneless syllables (e.g. `jintian` for 今天) and the
 *    frequency comes from a jieba-derived word-frequency list (Traditional output via
 *    OpenCC). Entries are pre-sorted by key then descending frequency.
 *  - `pinyin_words_extra.txt` (optional): supplementary readings/phrases merged on top,
 *    covering rare single-syllable readings (e.g. `shei`->誰) the base list omits.
 *
 * The class is free of Android dependencies so it is unit-testable on the plain JVM.
 *
 * detekt suppressions: TooManyFunctions — a cohesive decoder where many small single-purpose helpers
 * read clearer than a few big ones; LongParameterList — each constructor arg is a distinct optional
 * asset / learning hook, so a wrapper object would only add ceremony at the single call site.
 */
@Suppress("TooManyFunctions", "LongParameterList")
class PinyinDictionary(
    private val syllables: Set<String>,
    private val words: Map<String, List<Entry>>,
    private val lm: LanguageModel = LanguageModel.EMPTY,
    // On-device self-learning bonus for a Hanzi word the user often picks (added on top of the
    // static score, only-boost). Defaults to none so the class stays Android-free + unit-testable.
    private val userBoost: (String) -> Double = { 0.0 },
    // On-device self-learning bonus for emitting a word right after the previous one the way THIS
    // user habitually does (黃->士峯). Same only-boost contract as [userBoost]; defaults to none.
    private val userBigramBoost: (String, String) -> Double = { _, _ -> 0.0 },
    // Exact-key custom shortcuts (latin key -> ordered Hanzi candidates), e.g. hsf -> 黃士峯. When
    // the whole buffer equals a key these lead the candidate bar verbatim, above every decode path.
    private val shortcuts: Map<String, List<String>> = emptyMap(),
    // Frequency-ranked common English vocabulary (most frequent first) backing the English typo
    // corrector — users often dictate the odd English word inside a Pinyin session. Empty = no
    // correction, so the class stays Android-free + unit-testable.
    private val englishWords: List<String> = emptyList(),
) {
    /** One Hanzi reading of a pinyin key together with its corpus frequency. */
    data class Entry(val hanzi: String, val freq: Long)

    /**
     * Word-level n-gram language model built from a Traditional-Chinese corpus (see
     * `tools/bigram/`). [unigrams] are corpus word counts, [bigrams] are prev->next->count,
     * and [tokenTotal] is the total token count, so the decoder can score how strongly a word
     * follows the previous one (PMI) on top of the static dictionary frequency.
     */
    class LanguageModel(
        val unigrams: Map<String, Long>,
        val bigrams: Map<String, Map<String, Long>>,
        tokenTotal: Long,
    ) {
        val lnTotal: Double = if (tokenTotal > 0) ln(tokenTotal.toDouble()) else 0.0

        companion object {
            val EMPTY = LanguageModel(emptyMap(), emptyMap(), 0)
        }
    }

    private val logTotal: Double = ln(words.values.sumOf { list -> list.sumOf { it.freq } }.toDouble())

    /**
     * Contextual bonus for emitting word [curr] right after [prev], added ON TOP of the static
     * dictionary score so it can only PROMOTE a strongly-associated continuation (還->不錯 over
     * 海->不錯), never demote — the clamp to [0, cap] keeps the base ranking intact when there is
     * no/weak corpus evidence. The value is weighted pointwise mutual information:
     * ln( count(prev,curr) * N / (uni(prev) * uni(curr)) ).
     */
    private fun bigramBonus(
        prev: String,
        curr: String,
    ): Double {
        val count = if (prev.isEmpty()) null else lm.bigrams[prev]?.get(curr)
        val up = lm.unigrams[prev]
        val uc = lm.unigrams[curr]
        if (count == null || up == null || uc == null) return 0.0
        val pmi = ln(count.toDouble()) + lm.lnTotal - ln(up.toDouble()) - ln(uc.toDouble())
        return BIGRAM_WEIGHT * pmi.coerceIn(0.0, BIGRAM_PMI_CAP)
    }

    /**
     * 首字母簡拼 (initials) index: for every multi-syllable word the concatenation of its
     * syllables' leading consonant letters (zh/ch/sh collapse to z/c/s) maps to the word
     * entries that share those initials, ranked by descending frequency.
     */
    private val initialsIndex: Map<String, List<Entry>> = buildInitialsIndex()

    /**
     * Multi-syllable words bucketed by (syllableCount, firstSyllableInitial) for the
     * mixed full-pinyin + trailing-initials matcher. Each value pairs the word's syllable
     * list with its best entry; buckets are pre-sorted by descending frequency. zh/ch/sh
     * collapse to z/c/s in the bucket key since the initial is the syllable's first char.
     */
    private val wordsBySyllables: Map<Long, List<Pair<List<String>, Entry>>> =
        buildMap<Long, MutableList<Pair<List<String>, Entry>>> {
            for ((key, entries) in words) {
                val path = decodeSyllablePath(key)
                if (path.size < 2 || path.last() != key.length) continue
                val syllables = ArrayList<String>(path.size)
                var i = 0
                for (end in path) {
                    syllables.add(key.substring(i, end))
                    i = end
                }
                getOrPut(bucketKey(syllables.size, syllables.first()[0])) { mutableListOf() }
                    .add(syllables to entries.first())
            }
            values.forEach { it.sortByDescending { pair -> pair.second.freq } }
        }

    /**
     * Best single Hanzi for each initial letter: the highest-frequency reading among ALL
     * syllables that START WITH that letter (e.g. m -> ma/me/mei/mi/men/ming/... picks the
     * globally most frequent m-char). Single-letter standalone syllables (the rare bare
     * interjections m->呣, n->嗯/唔, ng/hm/hng) are skipped so they never become the
     * representative char for an initial-letter token.
     */
    private val bestKByInitial: Map<Char, List<Entry>> =
        buildMap<Char, MutableList<Entry>> {
            // Skip single-letter standalone syllables so a bare interjection never represents an
            // initial; gather the best reading of every multi-letter syllable per leading letter.
            for (syllable in syllables.filter { it.length >= 2 }) {
                val entry = words[syllable]?.firstOrNull() ?: continue
                getOrPut(syllable[0]) { mutableListOf() }.add(entry)
            }
        }.mapValues { (_, list) ->
            // De-dup repeated Hanzi (same char from different syllables), keep the top-K by freq so
            // a bigram can pick a context-fitting initial char, not only the single most frequent.
            list
                .groupBy { it.hanzi }
                .map { (_, dups) -> dups.maxByOrNull { it.freq }!! }
                .sortedByDescending { it.freq }
                .take(INITIAL_TOPK)
        }

    /** True when [syllable] is a known toneless pinyin reading. */
    fun isSyllable(syllable: String): Boolean = syllables.contains(syllable)

    /**
     * Hanzi candidates for a single syllable (or any whole pinyin key), most frequent
     * first. Used both by callers wanting per-key alternatives and by the decoder.
     */
    fun candidates(key: String): List<String> = words[key].orEmpty().map { it.hanzi }

    /**
     * Splits [buffer] into known syllables by re-running the decoder's DP and reading
     * back the chosen syllable boundaries. Unmatched trailing letters are returned as a
     * final element. Kept for callers/tests that want the segmentation only.
     */
    fun segment(buffer: String): List<String> {
        if (buffer.isEmpty()) return emptyList()
        val path = decodeSyllablePath(buffer)
        val out = mutableListOf<String>()
        var i = 0
        for (end in path) {
            out.add(buffer.substring(i, end))
            i = end
        }
        if (i < buffer.length) out.add(buffer.substring(i))
        return out
    }

    /** Hanzi words known to the language model (the corpus unigram vocabulary). */
    private val hanziVocab: Set<String> = lm.unigrams.keys
    private val maxHanziWordLen: Int = (hanziVocab.maxOfOrNull { it.length } ?: 1).coerceAtMost(HANZI_SEG_MAX)

    /**
     * Segments a block of already-written Hanzi [text] (a dictated sentence or imported chat log)
     * into a list of sentences, each a list of words, for the on-device learner. Runs of CJK chars
     * are split on any non-Hanzi boundary (so word-pairings never bridge punctuation/newlines) and
     * each run is segmented greedily by forward-maximum-matching over [hanziVocab]; unknown chars
     * fall back to single characters. Empty when the corpus vocabulary is absent.
     */
    fun segmentHanziSentences(text: String): List<List<String>> {
        // The longest 2..maxHanziWordLen word in the corpus vocabulary starting at s[i], or null.
        fun longestWordAt(
            s: String,
            i: Int,
        ): String? {
            var len = minOf(maxHanziWordLen, s.length - i)
            while (len >= 2) {
                val cand = s.substring(i, i + len)
                if (cand in hanziVocab) return cand
                len--
            }
            return null
        }

        // Forward maximum-matching of one pure-Hanzi run; unknown positions fall back to one char.
        fun maxMatch(s: String): List<String> {
            val words = ArrayList<String>()
            var i = 0
            while (i < s.length) {
                val matched = longestWordAt(s, i)
                words.add(matched ?: s.substring(i, i + 1))
                i += matched?.length ?: 1
            }
            return words
        }

        val out = ArrayList<List<String>>()
        val run = StringBuilder()
        for (c in text) {
            if (c.code in HAN_FIRST..HAN_LAST) {
                run.append(c)
            } else if (run.isNotEmpty()) {
                out.add(maxMatch(run.toString()))
                run.setLength(0)
            }
        }
        if (run.isNotEmpty()) out.add(maxMatch(run.toString()))
        return out
    }

    /**
     * Sentence-level decode of [buffer]. Returns the best full-sentence string; any
     * trailing letters that cannot extend a valid syllable path are appended verbatim so
     * the user still sees their in-progress input. Returns "" only for an empty buffer.
     *
     * This is the committal path, so it always yields the LITERAL whole-buffer decode (the
     * in-progress fragment "nihaoz"->你好z is preserved) rather than the mixed word-prediction
     * that [decodeCandidates] surfaces as candidate 0; pickers use [decodeCandidates] for that.
     */
    fun decode(buffer: String): String {
        if (buffer.isEmpty()) return ""
        val matchedLen = longestSyllablePathLen(buffer)
        if (matchedLen == 0) return buffer
        return viterbi(buffer.substring(0, matchedLen)).text + buffer.substring(matchedLen)
    }

    /**
     * Whole-buffer candidates for [buffer], best first and de-duplicated:
     *  0. the optimal DP decode of the whole buffer (P1);
     *  - alternative leading-word interpretations (steering);
     *  - 首字母簡拼 (initials) matches when the buffer reads as pure initials (P2);
     *  - prefix-prediction completions while a partial word is still being typed (P3).
     */
    fun decodeCandidates(
        buffer: String,
        limit: Int = MAX_ALTERNATIVES,
        // The previously committed word, used as bigram context for THIS buffer's first word so
        // ranking adapts to what the user typed a moment ago (commit 黃, then "shifeng" -> 士峯).
        prevContext: String = "",
    ): List<String> {
        if (buffer.isEmpty()) return emptyList()

        val matchedLen = longestSyllablePathLen(buffer)
        val tail = buffer.substring(matchedLen)
        val out = LinkedHashSet<String>()
        val initials = if (buffer.length >= 2) initialsIndex[buffer].orEmpty() else emptyList()

        // Exact-key custom shortcuts (hsf -> 黃士峯) win candidate 0, above every decode path.
        shortcuts[buffer]?.forEach(out::add)

        // Laughter shortcut led as candidate 0; the literal still follows below.
        laughter(buffer)?.let(out::add)

        // 鍵位手誤容錯: a long latin tail that cannot extend a syllable path usually means a typo
        // (shihian -> shijian). Offer the full-cover qwerty-neighbour corrections high in the bar,
        // since the precise decode here can only leak raw latin. Short tails are left to the mixed
        // trailing-initial predictor (xiw -> 希望) below, so this never competes with that path.
        typoCorrections(buffer, limit).forEach(out::add)

        // Trailing lone-initial WORD prediction (P1, mid-word): a final m/n was greedily eaten as
        // its OWN bare interjection syllable (m->呣, n->嗯), e.g. "zenm"=[zen,m], so the buffer
        // "fully decodes" yet the user means a word (zenm->怎麼, ganm->幹嘛). When the greedy path's
        // last syllable is that lone initial, reinterpret it as an initial-letter remainder and
        // surface those mixed WORD predictions FIRST, above the literal "怎呣" char-by-char combo.
        val loneHead = loneTrailingInitialHead(buffer, decodeSyllablePath(buffer))
        if (loneHead != null) {
            MixedDecoder(loneHead, buffer.substring(loneHead.length), prevContext).predictInto(out, limit)
        }

        bareInterjection(buffer, out, limit, prevContext)

        // Mixed full-pinyin + trailing-initials WORD prediction (P1): when the buffer ends in
        // an initial-letter remainder (e.g. "xiw"->希望, "jued"->覺得) the user means a word, so
        // the best-ranked mixed prediction LEADS as candidate 0; the literal whole-buffer decode
        // ("西w") is still added below and stays selectable further down the bar.
        if (matchedLen > 0 && tail.isNotEmpty()) {
            MixedDecoder(buffer.substring(0, matchedLen), tail, prevContext).predictInto(out, limit)
        }

        if (matchedLen == 0) composeInitials(buffer, out, limit, prevContext)

        // 首字母簡拼: when the buffer does NOT fully decode as pinyin (a latin tail remains)
        // but matches an initials word, that pure-initials intent leads; a fully-decoded
        // buffer keeps its sentence as candidate 0 and offers initials afterwards.
        if (tail.isNotEmpty()) initials.forEach { out.add(it.hanzi) }

        if (matchedLen > 0) {
            val head = buffer.substring(0, matchedLen)
            val best = viterbi(head, prevContext)
            // The literal whole-buffer decode: candidate 0 for a fully-decoded buffer, and kept
            // available below the mixed prediction otherwise so committing it never surprises the
            // user and an in-progress fragment ("nihaoz"->你好z) is preserved.
            out.add(best.text + tail)
            // 模糊音 (平翹舌 zh/z·ch/c·sh/s, 前後鼻音 in/ing·en/eng·an/ang): surface the readings the
            // user MIGHT have meant under a swapped syllable (zongguo -> 中國, qin -> 請) right after
            // candidate 0, ABOVE the long single-char homophone flood addLeadingAlternatives emits, so
            // they stay reachable; candidate 0 (the literal reading) is never displaced.
            fuzzyToneVariants(buffer, limit).forEach(out::add)
            addLeadingAlternatives(head, tail, out, limit)
        }

        if (tail.isEmpty()) initials.forEach { out.add(it.hanzi) }

        // Prefix prediction: complete a partial trailing word so the user sees likely words.
        addPrefixPredictions(buffer, out, limit)

        // 英文 typo 校正: a Pinyin session often carries the odd English word. Only computed when the
        // buffer leaves a latin tail (didn't fully decode) or is itself a dictionary word, so pure
        // Pinyin input pays nothing. The corrected word LEADS only when the buffer "doesn't look like
        // Pinyin" — i.e. either an exact English word, or the Pinyin paths produced NO clean
        // all-Chinese reading (recieve -> receive, since the 'v' blocks any conversion). When a clean
        // Chinese decode exists (xiw -> 希望) it stays candidate 0 and English is appended far below.
        applyEnglishCorrections(buffer, tail.isNotEmpty(), out, limit)

        if (out.isEmpty()) out.add(buffer)
        return out.toList().take(limit)
    }

    /**
     * A single bare m/n is itself a rare standalone interjection syllable (m->呣, n->嗯), so it
     * "fully decodes" and the literal char would otherwise lead the bar. The user almost always
     * means a word/char beginning with that initial, so surface initial-letter and prefix
     * predictions FIRST; 呣/嗯 still appear, just demoted below them.
     */
    private fun bareInterjection(
        buffer: String,
        out: LinkedHashSet<String>,
        limit: Int,
        prevContext: String,
    ) {
        if (buffer == "m" || buffer == "n") {
            MixedDecoder("", buffer, prevContext).predictInto(out, limit)
            addPrefixPredictions(buffer, out, limit)
        }
    }

    /**
     * Pure-initials phrase composition: when nothing decodes as full pinyin, treat the whole
     * buffer as initial-letter tokens and let the bigram beam compose a phrase across word
     * boundaries — hbzd -> 還不知道 (還不 + 知道), beyond what the single-word initials index holds.
     */
    private fun composeInitials(
        buffer: String,
        out: LinkedHashSet<String>,
        limit: Int,
        prevContext: String,
    ) {
        if (buffer.length >= 2 && buffer.all { it in 'a'..'z' }) {
            MixedDecoder("", buffer, prevContext).predictInto(out, limit)
        }
    }

    /** A run of 'h' is the universal "haha": one 哈 per h (hh->哈哈, hhh->哈哈哈), else null. */
    private fun laughter(buffer: String): String? {
        if (buffer.length < 2 || buffer.any { it != 'h' }) return null
        return "哈".repeat(buffer.length)
    }

    /** A buffer token: a full pinyin syllable, or a single trailing-initial letter. */
    private data class Token(val text: String, val isFull: Boolean)

    /**
     * Mixed full-pinyin + trailing-initials predictor. The buffer is viewed as a token
     * sequence: the full-syllable-coverable [head] becomes one token per syllable and each
     * leftover [tail] char becomes a single initial-letter token. A top-K beam DP over the
     * tokens collapses any contiguous run that matches a known multi-syllable WORD (position
     * by position: a full token equals the syllable; an initial token equals the syllable's
     * first letter) and otherwise emits the best single Hanzi per token. Fully-converted
     * results (no raw latin) are surfaced ranked by score, so "xiw"->希望, "jued"->{決定,覺得},
     * "shuowsm"->{...,說我什麼}. Bundled like [Dp] so its helpers stay off the public surface;
     * up to [MIXED_BEAM] partial paths per position let different readings co-exist.
     */
    private inner class MixedDecoder(head: String, tail: String, private val prevContext: String = "") {
        private val tokens: List<Token> = buildTokens(head, tail).orEmpty()
        private val n = tokens.size
        private val beams = arrayOfNulls<MutableList<MixedPath>>(n + 1)

        /** Partial path: text so far, accumulated log-prob score, and the last WORD emitted
         *  (the bigram context for the next transition; empty string = sentence start). */
        private inner class MixedPath(val text: String, val score: Double, val lastWord: String)

        /** One token per head syllable plus one initial-letter token per tail char, or null. */
        private fun buildTokens(
            head: String,
            tail: String,
        ): List<Token>? {
            val built = ArrayList<Token>()
            val path = decodeSyllablePath(head)
            if (head.isNotEmpty() && (path.isEmpty() || path.last() != head.length)) return null
            var i = 0
            for (end in path) {
                built.add(Token(head.substring(i, end), isFull = true))
                i = end
            }
            for (c in tail) {
                if (c !in 'a'..'z') return null
                built.add(Token(c.toString(), isFull = false))
            }
            return built.takeIf { it.isNotEmpty() }
        }

        /** Decode and append fully-converted mixed predictions to [out], best-ranked first. */
        fun predictInto(
            out: LinkedHashSet<String>,
            limit: Int,
        ) {
            for (text in decode()) {
                if (text.isNotEmpty() && text.none { it in 'a'..'z' }) out.add(text)
                if (out.size >= limit) return
            }
        }

        private fun decode(): List<String> {
            if (n == 0) return emptyList()
            beams[0] = mutableListOf(MixedPath("", 0.0, prevContext))
            for (i in 0 until n) {
                val here = prune(beams[i] ?: continue)
                // Branch over the top-K single Hanzi for this token (not just the most frequent),
                // so the bigram can lift a context-fitting reading the beam keeps alive.
                for ((hanzi, freq) in topKToken(tokens[i])) {
                    extend(here, i, 1, hanzi, ln(freq.toDouble()) - logTotal)
                }
                val maxSpan = minOf(MAX_WORD_SYLLABLES, n - i)
                for (span in 2..maxSpan) {
                    for (entry in wordMatchesAll(i, i + span)) {
                        extend(here, i, span, entry.hanzi, ln(entry.freq.toDouble()) - logTotal + WORD_BONUS)
                    }
                }
            }
            val end = beams[n] ?: return emptyList()
            return end.sortedByDescending { it.score }.map { it.text }.distinct()
        }

        private fun prune(beam: MutableList<MixedPath>): MutableList<MixedPath> {
            if (beam.size > MIXED_BEAM) {
                beam.sortByDescending { it.score }
                beam.subList(MIXED_BEAM, beam.size).clear()
            }
            return beam
        }

        private fun extend(
            here: List<MixedPath>,
            i: Int,
            span: Int,
            hanzi: String,
            delta: Double,
        ) {
            val target = beams[i + span] ?: mutableListOf<MixedPath>().also { beams[i + span] = it }
            // The contextual bigram bonus (PMI of hanzi following the path's last word) is what
            // lets 還-不錯 / 覺得-你 outrank the unigram-greedy combo without per-phrase tuning;
            // the user bonus then floats words this user keeps picking to the top.
            for (path in here) {
                val score =
                    path.score + delta + bigramBonus(path.lastWord, hanzi) + userBoost(hanzi) +
                        userBigramBoost(path.lastWord, hanzi)
                target.add(MixedPath(path.text + hanzi, score, hanzi))
            }
        }

        /** Top-K single Hanzi (+freq) for one token: full key readings, else top chars by initial. */
        private fun topKToken(token: Token): List<Pair<String, Long>> =
            if (token.isFull) {
                words[token.text].orEmpty().take(SINGLE_TOPK).map { it.hanzi to it.freq }
            } else {
                bestKByInitial[token.text[0]].orEmpty().map { it.hanzi to it.freq }
            }

        /**
         * Word entries whose syllables match the tokens over [i,j), ranked by frequency, capped
         * at [MIXED_WORDS_PER_SPAN]. A full token must equal the syllable; an initial token must
         * equal the syllable's first letter.
         */
        private fun wordMatchesAll(
            i: Int,
            j: Int,
        ): List<Entry> {
            val span = j - i
            val bucket = wordsBySyllables[bucketKey(span, tokens[i].text[0])] ?: return emptyList()
            val out = ArrayList<Entry>()
            for ((syllables, entry) in bucket) {
                if (matches(syllables, i, span)) {
                    out.add(entry)
                    if (out.size >= MIXED_WORDS_PER_SPAN) break
                }
            }
            return out
        }

        private fun matches(
            syllables: List<String>,
            i: Int,
            span: Int,
        ): Boolean {
            for (k in 0 until span) {
                val token = tokens[i + k]
                val syl = syllables[k]
                if (if (token.isFull) syl != token.text else syl[0] != token.text[0]) return false
            }
            return true
        }
    }

    private fun addLeadingAlternatives(
        head: String,
        tail: String,
        out: LinkedHashSet<String>,
        limit: Int,
    ) {
        val path = decodeSyllablePath(head)
        // Longest span first: the whole-buffer word readings (jiqi -> 及其/機器/極其...) lead the
        // alternatives, ABOVE single-first-char steering combos (機起/及起...) which aren't real
        // words — otherwise a genuine 2-syllable word like 機器 gets buried tens of slots down.
        val spans = minOf(MAX_WORD_SYLLABLES, path.size) downTo 1
        for (span in spans) {
            if (out.size >= limit) return
            val keyEnd = path[span - 1]
            val entries = words[head.substring(0, keyEnd)].orEmpty()
            if (entries.isEmpty()) continue
            val rest = if (keyEnd < head.length) viterbi(head.substring(keyEnd)).text else ""
            entries.map { it.hanzi + rest + tail }.take(limit).forEach { out.add(it) }
        }
    }

    private fun addPrefixPredictions(
        buffer: String,
        out: LinkedHashSet<String>,
        limit: Int,
    ) {
        if (out.size >= limit) return
        val matchedLen = longestSyllablePathLen(buffer)
        // Predict the trailing partial word: complete the not-yet-finished pinyin fragment.
        val head = if (matchedLen > 0) viterbi(buffer.substring(0, matchedLen)).text else ""
        val fragment = buffer.substring(matchedLen)
        val target = if (fragment.isNotEmpty()) fragment else buffer
        val prefixOf = if (fragment.isNotEmpty()) head else ""
        for (entry in prefixMatches(target, limit)) {
            out.add(prefixOf + entry.hanzi)
            if (out.size >= limit) break
        }
    }

    /** Word entries whose pinyin key starts with [prefix], ranked by frequency. */
    private fun prefixMatches(
        prefix: String,
        limit: Int,
    ): List<Entry> {
        if (prefix.isEmpty()) return emptyList()
        return words.asSequence()
            .filter { (key, _) -> key.length > prefix.length && key.startsWith(prefix) }
            .map { (_, entries) -> entries.first() }
            .sortedByDescending { it.freq }
            .take(limit)
            .toList()
    }

    /** Result of the DP: the decoded text plus its total log-probability score. */
    private data class Decoded(val text: String, val score: Double)

    /**
     * Core DP / Viterbi over the raw latin [head] (assumed fully syllable-coverable up to
     * its length). At each position it tries every valid syllable prefix of length 1..6
     * and, on top, every known multi-syllable WORD key (up to 4 syllables) as a single
     * higher-scoring transition. Falls back to the single best Hanzi per syllable so any
     * all-valid-syllable buffer fully decodes.
     */
    private fun viterbi(
        head: String,
        prevContext: String = "",
    ): Decoded = Dp(head, prevContext).run()

    /**
     * Mutable DP state for one [viterbi] run, bundled so the relaxation helpers need no
     * long array-passing parameter lists.
     */
    private inner class Dp(private val head: String, private val prevContext: String = "") {
        private val n = head.length
        private val score = DoubleArray(n + 1) { Double.NEGATIVE_INFINITY }
        private val text = arrayOfNulls<String>(n + 1)
        private val back = IntArray(n + 1) { -1 }

        fun run(): Decoded {
            score[0] = 0.0
            // Boundary word for the first transition's bigram context (never emitted by reconstruct,
            // which stops above position 0); empty = sentence start, as before.
            text[0] = prevContext
            for (i in 0 until n) {
                if (score[i] == Double.NEGATIVE_INFINITY) continue
                fromPosition(i)
            }
            if (score[n] == Double.NEGATIVE_INFINITY) return Decoded(head, Double.NEGATIVE_INFINITY)
            return Decoded(reconstruct(), score[n])
        }

        /** Try every first syllable starting at [i]; each also seeds multi-syllable words. */
        private fun fromPosition(i: Int) {
            val maxSyl = minOf(n, i + MAX_SYLLABLE_LEN)
            var end = i + 1
            while (end <= maxSyl) {
                if (isSyllable(head.substring(i, end))) {
                    relax(i, end, isWord = false)
                    extendWords(i, end, sylCount = 1)
                }
                end++
            }
        }

        /**
         * From first syllable [start,firstEnd), branch over EVERY way to append further
         * syllables and relax each span the dictionary knows as a multi-syllable word.
         * Branching (not greedy) is essential so bei|jing is tried as well as bei|jin|g.
         */
        private fun extendWords(
            start: Int,
            firstEnd: Int,
            sylCount: Int,
        ) {
            if (sylCount >= MAX_WORD_SYLLABLES || firstEnd >= n) return
            val maxNext = minOf(n, firstEnd + MAX_SYLLABLE_LEN)
            var next = firstEnd + 1
            while (next <= maxNext) {
                if (isSyllable(head.substring(firstEnd, next))) {
                    relax(start, next, isWord = true)
                    extendWords(start, next, sylCount + 1)
                }
                next++
            }
        }

        private fun relax(
            i: Int,
            j: Int,
            isWord: Boolean,
        ) {
            val entries = words[head.substring(i, j)] ?: return
            // Multi-syllable words get a bonus so genuine phrases beat char-by-char paths.
            val bonus = if (isWord) WORD_BONUS else 0.0
            val prev = text[i] ?: ""
            // Consider the top-K readings (not just the most frequent) so the contextual bigram
            // can pick the word that actually follows [prev] — e.g. 一點|時間 over 一點|事件.
            for (entry in entries.take(VITERBI_TOPK)) {
                val s =
                    score[i] + (ln(entry.freq.toDouble()) - logTotal) + bonus +
                        bigramBonus(prev, entry.hanzi) + userBoost(entry.hanzi) +
                        userBigramBoost(prev, entry.hanzi)
                if (s > score[j]) {
                    score[j] = s
                    text[j] = entry.hanzi
                    back[j] = i
                }
            }
        }

        private fun reconstruct(): String {
            val parts = ArrayDeque<String>()
            var i = n
            while (i > 0) {
                parts.addFirst(text[i].orEmpty())
                i = back[i]
            }
            return parts.joinToString("")
        }
    }

    /** Greedy left-to-right walk that returns the syllable boundary offsets of [head]. */
    private fun decodeSyllablePath(head: String): List<Int> {
        // Reconstruct boundaries the DP would pick: longest valid syllable at each step,
        // matching the buffer prefix that is fully coverable.
        val matchedLen = longestSyllablePathLen(head)
        val path = ArrayList<Int>()
        var i = 0
        while (i < matchedLen) {
            var end = minOf(matchedLen, i + MAX_SYLLABLE_LEN)
            var chosen = -1
            while (end > i) {
                // Pick the longest syllable that still leaves the remainder fully tileable.
                if (isSyllable(head.substring(i, end)) &&
                    (end == matchedLen || reachability(head, end, matchedLen)[matchedLen])
                ) {
                    chosen = end
                    break
                }
                end--
            }
            if (chosen < 0) break
            path.add(chosen)
            i = chosen
        }
        return path
    }

    /** Length of the longest buffer prefix that can be fully tiled by valid syllables. */
    private fun longestSyllablePathLen(buffer: String): Int {
        val reach = reachability(buffer, 0, buffer.length)
        return reach.indexOfLast { it }.coerceAtLeast(0)
    }

    /**
     * Marks which offsets in [from,end] are reachable from [from] by tiling valid
     * syllables left to right. Shared by [coverable] and [longestSyllablePathLen].
     */
    private fun reachability(
        text: String,
        from: Int,
        end: Int,
    ): BooleanArray {
        val reach = BooleanArray(end + 1)
        reach[from] = true
        for (i in from until end) {
            if (!reach[i]) continue
            val maxEnd = minOf(end, i + MAX_SYLLABLE_LEN)
            for (j in i + 1..maxEnd) {
                if (isSyllable(text.substring(i, j))) reach[j] = true
            }
        }
        return reach
    }

    private fun buildInitialsIndex(): Map<String, List<Entry>> {
        val index = HashMap<String, MutableList<Entry>>()
        for ((key, entries) in words) {
            val initials = initialsOf(key) ?: continue
            index.getOrPut(initials) { mutableListOf() }.add(entries.first())
        }
        index.values.forEach { it.sortByDescending { e -> e.freq } }
        return index
    }

    /**
     * 首字母簡拼 string for a word [key] (e.g. "zhongguo" -> "zg"), or null when the key is
     * not a genuine multi-syllable word fully tiled by valid syllables. zh/ch/sh collapse
     * to z/c/s because [initialOf] takes the first letter.
     */
    private fun initialsOf(key: String): String? {
        val path = decodeSyllablePath(key)
        if (path.size < 2 || path.last() != key.length) return null
        // The leading letter of each syllable is its 簡拼 initial (zh/ch/sh collapse to z/c/s).
        val sb = StringBuilder(path.size)
        var i = 0
        for (end in path) {
            sb.append(key[i])
            i = end
        }
        return sb.toString().takeIf { it.length >= 2 }
    }

    /**
     * 模糊音 fully-converted alternatives: for a buffer that already fully tiles as pinyin, swap one
     * syllable at a time to its 平翹舌 / 前後鼻音 neighbour (validated against the syllable set) and
     * decode the resulting buffer. Bounded by [FUZZY_VARIANT_CAP] and [FUZZY_MAX_LEN] so it stays
     * cheap on every keystroke; only fully-converted results (no raw latin) are returned.
     */
    private fun fuzzyToneVariants(
        buffer: String,
        limit: Int,
    ): List<String> {
        if (buffer.length !in 2..FUZZY_MAX_LEN) return emptyList()
        val segs = segment(buffer)
        if (segs.isEmpty() || segs.any { !isSyllable(it) }) return emptyList()
        val out = LinkedHashSet<String>()
        val cap = minOf(FUZZY_VARIANT_CAP, limit)
        outer@ for (idx in segs.indices) {
            for (alt in fuzzySyllableAlts(segs[idx]).filter { isSyllable(it) }) {
                val variant = buildString { for (k in segs.indices) append(if (k == idx) alt else segs[k]) }
                val decoded = decode(variant)
                if (decoded.none { it in 'a'..'z' }) out.add(decoded)
                if (out.size >= cap) break@outer
            }
        }
        return out.toList()
    }

    /**
     * Full-cover qwerty-neighbour corrections for a buffer whose precise decode leaves a latin tail
     * of length >= 3 — a likely typo, NOT an in-progress trailing initial (those are >= 2 chars but
     * handled by the mixed predictor, so the >= 3 gate keeps the two apart). Each single-letter
     * neighbour substitution that makes the WHOLE buffer tile as pinyin is a correction; the best
     * few buffers (by decode score) contribute their top homophones (so shihian -> 時間 AND 事件),
     * capped at [TYPO_CAP]. Empty for short/clean buffers so normal input is untouched.
     */
    private fun typoCorrections(
        buffer: String,
        limit: Int,
    ): List<String> {
        if (buffer.length !in 4..FUZZY_MAX_LEN) return emptyList()
        if (buffer.length - longestSyllablePathLen(buffer) < 3) return emptyList()
        val variants = ArrayList<Pair<String, Double>>()
        val seen = HashSet<String>()
        for (pos in buffer.indices) {
            val c = buffer[pos]
            if (c !in 'a'..'z') continue
            for (nb in qwertyNeighbours(c)) {
                val variant = buffer.substring(0, pos) + nb + buffer.substring(pos + 1)
                if (seen.add(variant) && longestSyllablePathLen(variant) == variant.length) {
                    variants.add(variant to viterbi(variant).score)
                }
            }
        }
        val out = LinkedHashSet<String>()
        for ((variant, _) in variants.sortedByDescending { it.second }.take(TYPO_VARIANTS)) {
            // The best full-sentence decode plus the variant's own-key homophones (時間 alongside
            // 事件). Deliberately NOT decodeCandidates — that would re-apply 模糊音 to the correction
            // and bury the genuine homophones under fuzzy noise.
            decode(variant).takeIf { s -> s.none { it in 'a'..'z' } }?.let(out::add)
            candidates(variant).take(TYPO_HOMOPHONES).forEach(out::add)
            if (out.size >= minOf(TYPO_CAP, limit)) break
        }
        return out.toList().take(minOf(TYPO_CAP, limit))
    }

    /**
     * Word -> frequency rank for the English vocabulary (0 = most frequent). The asset is already
     * ordered by descending frequency, so the line index IS the rank — corrections sort by it.
     */
    private val englishRank: Map<String, Int> =
        englishWords.asSequence().withIndex().associate { (i, w) -> w to i }

    /**
     * English typo corrections for the whole [buffer] (Damerau distance-1, Norvig-style): the word
     * itself when correctly spelt leads, followed by every dictionary word one edit away, ranked by
     * frequency and capped. Empty when no English vocabulary is loaded, the buffer is too short, or
     * it holds a non-letter. Single-edit covers the canonical typos — transposition (recieve ->
     * receive), substitution (teh -> the/ten), insertion and deletion — cheaply on every keystroke.
     */
    private fun englishCorrections(
        buffer: String,
        limit: Int,
    ): List<String> {
        if (englishRank.isEmpty() || buffer.length < ENGLISH_MIN_LEN) return emptyList()
        if (buffer.any { it !in 'a'..'z' }) return emptyList()
        val out = LinkedHashSet<String>()
        if (buffer in englishRank) out.add(buffer)
        englishEdits1(buffer).asSequence()
            .filter { it != buffer && it in englishRank }
            .sortedBy { englishRank.getValue(it) }
            .take(ENGLISH_CORRECTION_CAP)
            .forEach(out::add)
        return out.toList().take(minOf(ENGLISH_CORRECTION_CAP, limit))
    }

    /**
     * Folds English typo corrections for [buffer] into the already-built candidate set [out]. Leads
     * the bar (rebuilds [out] with the corrections first) when the buffer doesn't look like Pinyin —
     * an exact dictionary word, or [hasTail] with no clean all-Chinese reading among the existing
     * candidates; otherwise appends them far below so a clean Pinyin decode keeps candidate 0. Only
     * runs when there is a latin tail or the buffer is itself a known word, so pure Pinyin pays nothing.
     */
    private fun applyEnglishCorrections(
        buffer: String,
        hasTail: Boolean,
        out: LinkedHashSet<String>,
        limit: Int,
    ) {
        if (!hasTail && buffer !in englishRank) return
        val english = englishCorrections(buffer, limit)
        if (english.isEmpty()) return
        val exactEnglish = english.first() == buffer
        val hasHanziDecode = out.any { s -> s.isNotEmpty() && s.none { it in 'a'..'z' } }
        if (hasTail && (exactEnglish || !hasHanziDecode)) {
            val reordered = LinkedHashSet<String>(english).apply { addAll(out) }
            out.clear()
            out.addAll(reordered)
        } else {
            english.forEach(out::add)
        }
    }

    /**
     * EN-mode word candidates for a directly-typed latin [buffer]. Candidate 0 is what the UI
     * commits on space, so it carries Gboard-style autocorrect — but only for a genuine typo:
     *
     *  - the buffer is a real word, or a live prefix of one (still mid-typing) → the literal text
     *    leads and stays committable; dictionary completions follow ("hel" -> hello, help…);
     *  - the buffer is a "dead end" — neither a word nor a prefix of any word — and a distance-1
     *    correction exists → that correction leads (so space fixes it: "teh" -> the, "recieve" ->
     *    receive) while the literal is kept right behind it as a one-tap override.
     *
     * Empty when the buffer holds a non-letter or no English vocabulary is loaded. The buffer's
     * leading case is mirrored onto the suggestions, so "Hel" completes to "Hello".
     */
    fun englishCandidates(
        buffer: String,
        limit: Int = ENGLISH_PREDICTION_CAP,
    ): List<String> {
        if (buffer.isEmpty() || englishRank.isEmpty()) return emptyList()
        if (buffer.any { it !in 'a'..'z' && it !in 'A'..'Z' }) return emptyList()
        val lower = buffer.lowercase()
        val capitalize = buffer[0].isUpperCase()

        fun cased(word: String) = if (capitalize) word.replaceFirstChar { it.uppercaseChar() } else word

        val completions =
            englishWords.asSequence()
                .filter { it.length > lower.length && it.startsWith(lower) }
                .take(limit)
                .toList()
        // Autocorrect only a dead-end buffer: not a real word AND not a live prefix of any word, so a
        // word the user is still typing ("hel") is never clobbered — only a stuck typo ("teh") is.
        val isDeadEndTypo = lower !in englishRank && completions.isEmpty()
        val corrections =
            if (isDeadEndTypo) englishCorrections(lower, limit).filter { it != lower } else emptyList()

        val out = LinkedHashSet<String>()
        corrections.firstOrNull()?.let { out.add(cased(it)) } // best correction leads (space applies it)
        out.add(buffer) // the literal typed text is always present as a one-tap override / fallback
        corrections.drop(1).forEach { out.add(cased(it)) }
        completions.forEach { out.add(cased(it)) }
        return out.toList().take(limit)
    }

    /** Every string one Damerau edit (delete/transpose/replace/insert) away from [word]. */
    private fun englishEdits1(word: String): Set<String> {
        val out = HashSet<String>()
        for (i in 0..word.length) {
            for (c in 'a'..'z') out.add(word.substring(0, i) + c + word.substring(i)) // insertions
        }
        for (i in word.indices) {
            out.add(word.substring(0, i) + word.substring(i + 1)) // deletions
            for (c in 'a'..'z') {
                if (c != word[i]) out.add(word.substring(0, i) + c + word.substring(i + 1)) // replacements
            }
            if (i < word.length - 1) {
                out.add(word.substring(0, i) + word[i + 1] + word[i] + word.substring(i + 2)) // transpositions
            }
        }
        return out
    }

    companion object {
        private const val HANZI_SEG_MAX = 4 // longest Hanzi word tried when segmenting written text
        private const val HAN_FIRST = 0x4E00 // CJK Unified Ideographs block, used to spot Hanzi runs
        private const val HAN_LAST = 0x9FFF
        private const val MAX_SYLLABLE_LEN = 6 // longest pinyin syllables: zhuang, chuang...
        private const val MAX_WORD_SYLLABLES = 4 // dictionary caps words at 4 syllables

        /**
         * Generous whole-buffer candidate cap so homophones beyond the top few stay reachable
         * in the horizontally-scrolling candidate bar (P2). A single syllable can have dozens
         * of Hanzi readings; the UI scrolls so a long ranked list is selectable.
         */
        private const val MAX_ALTERNATIVES = 60
        private const val WORD_BONUS = 2.0 // log-prob nudge favouring real multi-syllable words
        private const val MIXED_BEAM = 16 // top-K partial paths kept per position in mixedDecode
        private const val MIXED_WORDS_PER_SPAN = 8 // word matches considered per token span
        private const val SINGLE_TOPK = 5 // Hanzi readings branched per full-syllable token
        private const val VITERBI_TOPK = 5 // word readings the sentence DP weighs per span by context
        private const val INITIAL_TOPK = 6 // candidate chars branched per trailing-initial token
        private const val BIGRAM_WEIGHT = 1.0 // scale of the contextual PMI bonus
        private const val BIGRAM_PMI_CAP = 8.0 // clamp so one collocation can't dominate the score
        private const val FUZZY_VARIANT_CAP = 6 // 模糊音 alternatives appended per buffer
        private const val TYPO_CAP = 6 // qwerty-neighbour corrections surfaced per buffer
        private const val TYPO_VARIANTS = 3 // best correction buffers whose homophones are surfaced
        private const val TYPO_HOMOPHONES = 4 // top homophones taken from each correction buffer
        private const val FUZZY_MAX_LEN = 14 // skip fuzzy/typo work on long buffers to stay snappy
        private const val ENGLISH_MIN_LEN = 2 // shortest buffer the English corrector considers
        private const val ENGLISH_CORRECTION_CAP = 5 // English suggestions surfaced per buffer
        private const val ENGLISH_PREDICTION_CAP = 8 // EN-mode completions/corrections shown per buffer

        /**
         * Builds a dictionary from the raw asset texts. Pure string parsing, no JSON
         * dependency, so it runs unmodified in plain-JVM unit tests. [extraWordsTexts]
         * are merged on top of the base list (overriding a reading's freq with the max).
         *
         * Many parameters by design: each is a distinct optional asset text (syllables, words,
         * extras, two n-gram files, shortcuts) plus the learning hook, with no natural grouping —
         * a wrapper object would only add ceremony at the single call site.
         */
        @Suppress("LongParameterList")
        fun fromAssets(
            syllablesText: String,
            wordsText: String,
            vararg extraWordsTexts: String,
            unigramsText: String = "",
            bigramsText: String = "",
            shortcutsText: String = "",
            englishWordsText: String = "",
            userBoost: (String) -> Double = { 0.0 },
            userBigramBoost: (String, String) -> Double = { _, _ -> 0.0 },
        ): PinyinDictionary {
            val syllables = syllablesText.trim().split(' ').filter { it.isNotEmpty() }.toHashSet()
            val words = HashMap<String, MutableList<Entry>>()
            sequenceOf(wordsText, *extraWordsTexts)
                .flatMap { it.lineSequence() }
                .forEach { line -> mergeLine(words, line) }
            words.values.forEach { it.sortByDescending { e -> e.freq } }
            return PinyinDictionary(
                syllables,
                words,
                parseLanguageModel(unigramsText, bigramsText),
                userBoost,
                userBigramBoost,
                parseShortcuts(shortcutsText),
                parseEnglishWords(englishWordsText),
            )
        }

        /**
         * Parses the English vocabulary asset: one lowercase word per line, ordered by descending
         * frequency (line order = rank). Blank lines and any non-letter tokens are dropped so the
         * corrector only ever proposes clean words.
         */
        private fun parseEnglishWords(text: String): List<String> {
            if (text.isBlank()) return emptyList()
            return text.lineSequence()
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() && it.all { c -> c in 'a'..'z' } }
                .toList()
        }

        /**
         * Parses the custom-shortcut asset(s): one `key\tHanzi` per line (latin key, lowercased).
         * Repeating a key on later lines appends more candidates for it, preserving file order, so
         * a key can offer several phrases. Blank/malformed lines are skipped.
         */
        private fun parseShortcuts(text: String): Map<String, List<String>> {
            if (text.isBlank()) return emptyMap()
            val out = LinkedHashMap<String, MutableList<String>>()
            for (line in text.lineSequence()) {
                val parts = line.split('\t')
                val key = parts.getOrNull(0)?.trim()?.lowercase().orEmpty()
                val hanzi = parts.getOrNull(1)?.trim().orEmpty()
                if (key.isNotEmpty() && hanzi.isNotEmpty()) {
                    val list = out.getOrPut(key) { mutableListOf() }
                    if (hanzi !in list) list.add(hanzi)
                }
            }
            return out
        }

        /**
         * Parses the corpus n-gram assets (`pinyin_unigrams.txt`, `pinyin_bigrams.txt`). Returns
         * [LanguageModel.EMPTY] when either is absent so the decoder degrades to pure dictionary
         * ranking. Unigrams: a leading `#N\t<total>` line then `word\tcount`; bigrams: `prev\tnext\tcount`.
         */
        private fun parseLanguageModel(
            unigramsText: String,
            bigramsText: String,
        ): LanguageModel {
            if (unigramsText.isBlank() || bigramsText.isBlank()) return LanguageModel.EMPTY
            var total = 0L
            val unigrams = HashMap<String, Long>()
            for (line in unigramsText.lineSequence()) {
                if (line.startsWith("#N\t")) {
                    total = line.substring(3).trim().toLongOrNull() ?: 0L
                } else {
                    val parts = line.split('\t')
                    parts.getOrNull(1)?.trim()?.toLongOrNull()?.let { unigrams[parts[0]] = it }
                }
            }
            val bigrams = HashMap<String, HashMap<String, Long>>()
            for (line in bigramsText.lineSequence()) {
                val parts = line.split('\t')
                val count = parts.getOrNull(2)?.trim()?.toLongOrNull()
                if (parts.size >= 3 && count != null) {
                    bigrams.getOrPut(parts[0]) { HashMap() }[parts[1]] = count
                }
            }
            return LanguageModel(unigrams, bigrams, total)
        }

        private fun mergeLine(
            words: HashMap<String, MutableList<Entry>>,
            line: String,
        ) {
            val parts = line.split('\t')
            val freq = parts.getOrNull(2)?.trim()?.toLongOrNull() ?: return
            if (parts.size < 3 || parts[1].isEmpty()) return
            val list = words.getOrPut(parts[0]) { mutableListOf() }
            val idx = list.indexOfFirst { it.hanzi == parts[1] }
            if (idx < 0) {
                list.add(Entry(parts[1], freq))
            } else if (freq > list[idx].freq) {
                list[idx] = Entry(parts[1], freq)
            }
        }
    }
}

/**
 * 模糊音 syllable neighbours for [syl]: 平翹舌 (zh/ch/sh <-> z/c/s) and 前後鼻音 (ing/in, eng/en,
 * ang/an, plus the ian/iang & uan/uang they imply). n/l is intentionally NOT merged. The returned
 * strings are CANDIDATES only — the caller validates each against the live syllable set. Combines
 * an initial swap with a nasal swap so e.g. "zheng" can reach "zen".
 */
private fun fuzzySyllableAlts(syl: String): List<String> {
    val initialSwapped =
        when {
            syl.startsWith("zh") -> "z" + syl.substring(2)
            syl.startsWith("ch") -> "c" + syl.substring(2)
            syl.startsWith("sh") -> "s" + syl.substring(2)
            syl.startsWith("z") -> "zh" + syl.substring(1)
            syl.startsWith("c") -> "ch" + syl.substring(1)
            syl.startsWith("s") -> "sh" + syl.substring(1)
            else -> null
        }
    val alts = LinkedHashSet<String>()
    initialSwapped?.let(alts::add)
    nasalSwap(syl)?.let(alts::add)
    initialSwapped?.let { nasalSwap(it)?.let(alts::add) }
    return alts.toList()
}

/** One 前後鼻音 swap of [s] (ing<->in, eng<->en, ang<->an), or null when no nasal final applies. */
private fun nasalSwap(s: String): String? =
    when {
        s.endsWith("ing") -> s.dropLast(1)
        s.endsWith("eng") -> s.dropLast(1)
        s.endsWith("ang") -> s.dropLast(1)
        s.endsWith("in") -> s + "g"
        s.endsWith("en") -> s + "g"
        s.endsWith("an") -> s + "g"
        else -> null
    }

/** Horizontally/vertically adjacent QWERTY letters used to rescue single-key typos. */
private fun qwertyNeighbours(c: Char): String = QWERTY_NEIGHBOURS[c].orEmpty()

private val QWERTY_NEIGHBOURS: Map<Char, String> =
    mapOf(
        'q' to "wa", 'w' to "qes", 'e' to "wrd", 'r' to "etf", 't' to "ryg",
        'y' to "tuh", 'u' to "yij", 'i' to "uok", 'o' to "ipl", 'p' to "ol",
        'a' to "qsz", 's' to "adwx", 'd' to "sfec", 'f' to "dgrv", 'g' to "fhtb",
        'h' to "gjyn", 'j' to "hkum", 'k' to "jli", 'l' to "kop",
        'z' to "ax", 'x' to "zcs", 'c' to "xvd", 'v' to "cbf", 'b' to "vng",
        'n' to "bmh", 'm' to "nj",
    )

/** Packs (syllableCount, firstInitial) into a stable bucket key for the mixed-prediction index. */
private fun bucketKey(
    count: Int,
    firstInitial: Char,
): Long = count.toLong() * 256L + firstInitial.code

/**
 * The head (buffer minus its last char) when the greedy syllable [path] tiles all of [buffer] and
 * its LAST syllable is a lone m/n — the rare bare interjection the path ate on its own (e.g.
 * "zenm"=[zen,m]). Otherwise null. m and n are the only single-consonant standalone pinyin
 * syllables, so a trailing one mid-word is really the initial of a word.
 */
private fun loneTrailingInitialHead(
    buffer: String,
    path: List<Int>,
): String? {
    if (path.size < 2 || path.last() != buffer.length) return null
    val lastStart = path[path.size - 2]
    if (buffer.length - lastStart != 1) return null
    val last = buffer.last()
    return if (last == 'm' || last == 'n') buffer.substring(0, lastStart) else null
}
