#!/usr/bin/env python3
"""Build a word-bigram + unigram language model for LazyTyper's pinyin decoder.

Pipeline:
  1. Read a plain-text Traditional-Chinese corpus (one sentence per line),
     normalising to Traditional Taiwan with OpenCC (s2twp) to match the dict.
  2. Segment every CJK run into WORDS using LazyTyper's own dictionary vocabulary
     (max-probability DP over `pinyin_words.txt` hanzi+freq) so the bigram word
     units line up exactly with what the decoder can emit.
  3. Count word unigrams and adjacent word bigrams.
  4. Emit two compact assets the engine loads at startup:
       - pinyin_unigrams.txt : `word\tcount`  (+ a leading `#N\t<tokenTotal>` line)
       - pinyin_bigrams.txt  : `prev\tnext\tcount`  (pruned, sorted)

The engine turns these into a clamped PMI bonus added on top of the existing
dict-frequency score, so a bigram can only PROMOTE an associated continuation.

Usage:
  python3 build_bigrams.py CORPUS.txt OUT_DIR \
      --words ../../app/src/main/assets/pinyin_words.txt \
      --extra ../../app/src/main/assets/pinyin_words_extra.txt
"""
import argparse
import math
import re
import sys
from collections import defaultdict

import opencc

HAN = re.compile(r"[一-鿿]+")
MAX_WORD_LEN = 4  # dict caps words at 4 syllables / chars
MIN_BIGRAM_COUNT = 4
MIN_UNIGRAM_COUNT = 3
MAX_BIGRAMS = 500_000


def load_vocab(paths):
    """word(hanzi) -> max frequency, from the decoder's own dictionary files."""
    vocab = {}
    for path in paths:
        with open(path, encoding="utf-8") as fh:
            for line in fh:
                parts = line.rstrip("\n").split("\t")
                if len(parts) < 3:
                    continue
                word = parts[1]
                try:
                    freq = int(parts[2])
                except ValueError:
                    continue
                if word and freq > 0 and (word not in vocab or freq > vocab[word]):
                    vocab[word] = freq
    return vocab


def segment(run, logprob, unknown_score):
    """Max-probability DP segmentation of a Han run into vocab words.

    `logprob[w]` is ln(freq(w)/TOTAL) — NORMALISED, so every token carries a
    per-token cost (-ln TOTAL). Without that normalisation the DP fragments
    everything into high-frequency single chars (還|不|錯) instead of real
    words (還|不錯). Out-of-vocab single chars become a `None` sentinel that
    breaks the bigram chain (so we never join across noise).
    """
    n = len(run)
    best = [-1e18] * (n + 1)
    back = [-1] * (n + 1)
    best[0] = 0.0
    for i in range(1, n + 1):
        lo = max(0, i - MAX_WORD_LEN)
        for j in range(lo, i):
            piece = run[j:i]
            score = logprob.get(piece)
            if score is None:
                if i - j == 1:
                    score = unknown_score
                else:
                    continue
            cand = best[j] + score
            if cand > best[i]:
                best[i] = cand
                back[i] = j
    out = []
    i = n
    while i > 0:
        j = back[i]
        piece = run[j:i]
        out.append(piece if piece in logprob else None)
        i = j
    out.reverse()
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("corpus")
    ap.add_argument("out_dir")
    ap.add_argument("--words", required=True)
    ap.add_argument("--extra", default=None)
    args = ap.parse_args()

    vocab_paths = [args.words] + ([args.extra] if args.extra else [])
    print(f"loading vocab from {vocab_paths} ...", flush=True)
    vocab = load_vocab(vocab_paths)
    log_total = math.log(sum(vocab.values()))
    # Normalised log-probabilities: ln(freq) - ln(TOTAL). The -ln(TOTAL) per token
    # is what makes the DP prefer real multi-char words over char fragments.
    logprob = {w: math.log(f) - log_total for w, f in vocab.items()}
    unknown_score = -log_total - 2.0  # an out-of-vocab char costs a bit more than freq-1
    print(f"vocab words: {len(vocab):,}", flush=True)

    cc = opencc.OpenCC("s2twp")
    uni = defaultdict(int)
    bi = defaultdict(int)
    total_tokens = 0
    lines = 0

    with open(args.corpus, encoding="utf-8", errors="ignore") as fh:
        for line in fh:
            lines += 1
            if lines % 200_000 == 0:
                print(
                    f"  {lines:,} lines | uni {len(uni):,} | bi {len(bi):,}",
                    flush=True,
                )
            line = cc.convert(line)
            for run in HAN.findall(line):
                tokens = segment(run, logprob, unknown_score)
                prev = None
                for tok in tokens:
                    if tok is None:
                        prev = None
                        continue
                    uni[tok] += 1
                    total_tokens += 1
                    if prev is not None:
                        bi[(prev, tok)] += 1
                    prev = tok

    print(
        f"done: {lines:,} lines, {total_tokens:,} tokens, "
        f"{len(uni):,} uni, {len(bi):,} bi (pre-prune)",
        flush=True,
    )

    # Prune + write unigrams.
    uni_out = f"{args.out_dir}/pinyin_unigrams.txt"
    kept_uni = {w: c for w, c in uni.items() if c >= MIN_UNIGRAM_COUNT}
    with open(uni_out, "w", encoding="utf-8") as fh:
        fh.write(f"#N\t{total_tokens}\n")
        for w, c in sorted(kept_uni.items(), key=lambda kv: -kv[1]):
            fh.write(f"{w}\t{c}\n")
    print(f"wrote {uni_out}: {len(kept_uni):,} words", flush=True)

    # Prune + cap + write bigrams (only where both ends survived unigram pruning).
    pairs = [
        (p, x, c)
        for (p, x), c in bi.items()
        if c >= MIN_BIGRAM_COUNT and p in kept_uni and x in kept_uni
    ]
    pairs.sort(key=lambda t: -t[2])
    pairs = pairs[:MAX_BIGRAMS]
    pairs.sort(key=lambda t: (t[0], -t[2]))
    bi_out = f"{args.out_dir}/pinyin_bigrams.txt"
    with open(bi_out, "w", encoding="utf-8") as fh:
        for p, x, c in pairs:
            fh.write(f"{p}\t{x}\t{c}\n")
    print(f"wrote {bi_out}: {len(pairs):,} pairs", flush=True)


if __name__ == "__main__":
    sys.exit(main())
