package io.github.kuucheen.bettergithub.core.code

/** The parts of two versions of a line that differ. */
internal class WordChanges(val old: List<IntRange>, val new: List<IntRange>)

/** Lines with less in common than this were not edited but replaced, so that highlighting parts of them wouldn't help. */
private const val MIN_SIMILARITY = 0.4f
private const val MAX_COMPARISONS = 40_000
private const val MAX_LENGTH = 2_000

/** Compares two versions of a line word by word. Returns null if they are too different, or too long. */
internal fun wordChanges(old: String, new: String): WordChanges? {
    if (old == new || old.length > MAX_LENGTH || new.length > MAX_LENGTH) return null
    val oldWords = wordsOf(old)
    val newWords = wordsOf(new)
    val prefix = commonPrefix(old, oldWords, new, newWords)
    val suffix = commonSuffix(old, oldWords, new, newWords, prefix)
    val oldMiddle = oldWords.subList(prefix, oldWords.size - suffix)
    val newMiddle = newWords.subList(prefix, newWords.size - suffix)
    val oldKept = BooleanArray(oldWords.size) { it < prefix || it >= oldWords.size - suffix }
    val newKept = BooleanArray(newWords.size) { it < prefix || it >= newWords.size - suffix }
    if (oldMiddle.size * newMiddle.size <= MAX_COMPARISONS) {
        matchWords(oldMiddle.map(old::substring), newMiddle.map(new::substring)) { oldIndex, newIndex ->
            oldKept[prefix + oldIndex] = true
            newKept[prefix + newIndex] = true
        }
    }
    val common = oldWords.indices.sumOf { if (oldKept[it]) old.visibleLength(oldWords[it]) else 0 }
    val longest = maxOf(old.visibleLength(old.indices), new.visibleLength(new.indices))
    if (common < longest * MIN_SIMILARITY) return null
    return WordChanges(changedRanges(old, oldWords, oldKept), changedRanges(new, newWords, newKept))
}

private fun String.visibleLength(range: IntRange) = range.count { !this[it].isWhitespace() }

/** Names and numbers, and every other character on its own. */
private fun wordsOf(line: String): List<IntRange> = buildList {
    var index = 0
    while (index < line.length) {
        val start = index++
        if (line[start].isWordCharacter()) while (index < line.length && line[index].isWordCharacter()) index++
        add(start until index)
    }
}

private fun Char.isWordCharacter() = isLetterOrDigit() || this == '_'

private fun isSame(old: String, oldWord: IntRange, new: String, newWord: IntRange): Boolean {
    val length = oldWord.last - oldWord.first + 1
    return length == newWord.last - newWord.first + 1 && old.regionMatches(oldWord.first, new, newWord.first, length)
}

private fun commonPrefix(old: String, oldWords: List<IntRange>, new: String, newWords: List<IntRange>): Int {
    var count = 0
    while (count < oldWords.size && count < newWords.size && isSame(old, oldWords[count], new, newWords[count])) count++
    return count
}

private fun commonSuffix(old: String, oldWords: List<IntRange>, new: String, newWords: List<IntRange>, prefix: Int): Int {
    val limit = minOf(oldWords.size, newWords.size) - prefix
    var count = 0
    while (count < limit && isSame(old, oldWords[oldWords.lastIndex - count], new, newWords[newWords.lastIndex - count])) count++
    return count
}

/** Finds the longest common subsequence. */
private inline fun matchWords(old: List<String>, new: List<String>, onMatch: (Int, Int) -> Unit) {
    val width = new.size + 1
    val lengths = IntArray((old.size + 1) * width)
    for (row in old.indices.reversed()) {
        for (column in new.indices.reversed()) {
            lengths[row * width + column] = if (old[row] == new[column]) {
                lengths[(row + 1) * width + column + 1] + 1
            } else {
                maxOf(lengths[(row + 1) * width + column], lengths[row * width + column + 1])
            }
        }
    }
    var row = 0
    var column = 0
    while (row < old.size && column < new.size) {
        when {
            old[row] == new[column] -> onMatch(row++, column++)
            lengths[(row + 1) * width + column] >= lengths[row * width + column + 1] -> row++
            else -> column++
        }
    }
}

/** Joins changed words that only have a blank between them, so that the result isn't a patchwork. */
private fun changedRanges(line: String, words: List<IntRange>, kept: BooleanArray): List<IntRange> {
    val ranges = ArrayList<IntRange>()
    words.forEachIndexed { index, word ->
        if (kept[index]) return@forEachIndexed
        val last = ranges.lastOrNull()
        if (last != null && line.substring(last.last + 1, word.first).isBlank()) {
            ranges[ranges.lastIndex] = last.first..word.last
        } else {
            ranges += word
        }
    }
    return ranges
}
