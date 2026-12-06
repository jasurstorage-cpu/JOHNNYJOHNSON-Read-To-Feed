package com.example.ui.review

/**
 * Returns [candidateWord] when persisting Agent 2's canonical base form will not duplicate
 * another vocabulary entry already saved for the same reading; otherwise keeps [originalWord].
 *
 * Updates [occupiedWords] in place so batch updates cannot collapse two distinct entries
 * onto the same canonical word.
 */
internal fun resolveNonDuplicateWord(
    originalWord: String,
    candidateWord: String,
    occupiedWords: MutableSet<String>
): String {
    val cleanOriginal = originalWord.trim()
    val cleanCandidate = candidateWord.trim()
    if (cleanCandidate.isEmpty() || cleanCandidate == cleanOriginal) {
        return cleanOriginal
    }
    if (occupiedWords.contains(cleanCandidate)) {
        return cleanOriginal
    }
    occupiedWords.remove(cleanOriginal)
    occupiedWords.add(cleanCandidate)
    return cleanCandidate
}
