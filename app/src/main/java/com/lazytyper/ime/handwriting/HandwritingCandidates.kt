package com.lazytyper.ime.handwriting

/**
 * Pure post-processing of raw recogniser candidates, kept separate from any ML Kit type so it is
 * unit-testable: trim, drop blanks, de-duplicate (keeping the best-ranked occurrence) and cap the count.
 */
object HandwritingCandidates {
    fun clean(
        raw: List<String>,
        limit: Int,
    ): List<String> =
        raw.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(limit.coerceAtLeast(0))
            .toList()
}
