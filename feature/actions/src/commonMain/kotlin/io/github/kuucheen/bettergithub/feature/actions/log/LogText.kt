package io.github.kuucheen.bettergithub.feature.actions.log

import androidx.compose.material3.Text

/** What the runner marks a line as with commands such as `##[error]`. */
enum class LineKind(val prefix: String = "") {
    Text, Group, EndGroup, Error("Error: "), Warning("Warning: "), Notice("Notice: "), Command, Debug
}

/** One line of a log without its marker. [text] can still contain ANSI escape codes. */
class LogLine(val kind: LineKind, val text: String, val timestamp: String?) {
    /** Only the first line of a longer error says that it is one. */
    val prefix: String get() = if (timestamp == null) "" else kind.prefix
}

/**
 * A log as GitHub stores it: every entry starts with a timestamp, and entries can continue on further lines.
 *
 * Logs can have hundreds of thousands of lines. Therefore only the positions of the lines are determined up front,
 * and their text is decoded when they are shown.
 */
class LogText private constructor(
    private val bytes: ByteArray,
    private val starts: IntArray,
    private val kinds: ByteArray,
    private val entries: IntArray,
) {
    val lineCount: Int get() = starts.size

    fun kind(line: Int): LineKind = LineKind.entries[kinds[line].toInt()]

    /** Number of the entry [line] belongs to. Lines that continue an entry have the same number as its first line. */
    fun entry(line: Int): Int = entries[line]

    /** False for lines that continue the entry above. */
    fun startsEntry(line: Int): Boolean = line == 0 || entries[line] != entries[line - 1]

    /** Seconds since 1970, or null for lines without a timestamp. */
    fun epochSecond(line: Int): Long? {
        val start = starts[line]
        return if (timestampLength(bytes, start, end(line)) == 0) null else epochSecond(bytes, start)
    }

    fun line(line: Int): LogLine {
        val start = starts[line]
        val end = end(line)
        val stamp = timestampLength(bytes, start, end)
        val kind = kind(line)
        val content = start + stamp
        val marker = if (stamp == 0) null else markerAt(bytes, content, end)
        return LogLine(
            kind = kind,
            text = bytes.decodeToString(content + (marker?.length ?: 0), end),
            timestamp = if (stamp == 0) null else bytes.decodeToString(start, content - 1),
        )
    }

    /** Length in bytes including the timestamp, which is an upper limit for the number of characters. */
    fun length(line: Int): Int = end(line) - starts[line]

    /** The bytes of some lines, exactly as GitHub sent them. */
    fun bytes(lines: IntRange): ByteArray =
        if (lines.isEmpty()) ByteArray(0) else bytes.copyOfRange(starts[lines.first], end(lines.last))

    private fun end(line: Int): Int {
        var end = if (line + 1 < starts.size) starts[line + 1] else bytes.size
        while (end > starts[line] && (bytes[end - 1] == NEWLINE || bytes[end - 1] == RETURN)) end--
        return end
    }

    private class Marker(val length: Int, val kind: LineKind)

    companion object {
        private const val NEWLINE = '\n'.code.toByte()
        private const val RETURN = '\r'.code.toByte()
        private val BYTE_ORDER_MARK = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        private val MARKERS = listOf(
            "##[group]" to LineKind.Group,
            "##[endgroup]" to LineKind.EndGroup,
            "##[error]" to LineKind.Error,
            "##[warning]" to LineKind.Warning,
            "##[notice]" to LineKind.Notice,
            "##[command]" to LineKind.Command,
            "[command]" to LineKind.Command,
            "##[debug]" to LineKind.Debug,
        ).map { (marker, kind) -> marker.encodeToByteArray() to Marker(marker.length, kind) }

        fun parse(bytes: ByteArray): LogText {
            val first = if (bytes.startsWith(BYTE_ORDER_MARK, 0)) BYTE_ORDER_MARK.size else 0
            val count = countLines(bytes, first)
            val starts = IntArray(count)
            val kinds = ByteArray(count)
            val entries = IntArray(count)
            var start = first
            var entry = -1
            for (line in 0 until count) {
                val next = bytes.indexOf(NEWLINE, start) + 1
                val end = if (next == 0) bytes.size else next
                val stamp = timestampLength(bytes, start, end)
                starts[line] = start
                if (stamp > 0 || line == 0) {
                    entry++
                    kinds[line] = (markerAt(bytes, start + stamp, end)?.kind ?: LineKind.Text).ordinal.toByte()
                } else {
                    kinds[line] = continued(LineKind.entries[kinds[line - 1].toInt()]).ordinal.toByte()
                }
                entries[line] = entry
                start = end
            }
            return LogText(bytes, starts, kinds, entries)
        }

        /** The rest of a long error is still part of the error, but text after a group's title is not a title. */
        private fun continued(kind: LineKind) =
            if (kind == LineKind.Group || kind == LineKind.EndGroup) LineKind.Text else kind

        private fun countLines(bytes: ByteArray, first: Int): Int {
            if (first == bytes.size) return 0
            var count = if (bytes.last() == NEWLINE) 0 else 1
            for (index in first until bytes.size) if (bytes[index] == NEWLINE) count++
            return count
        }

        private fun markerAt(bytes: ByteArray, start: Int, end: Int): Marker? {
            if (start >= end || (bytes[start] != '#'.code.toByte() && bytes[start] != '['.code.toByte())) return null
            return MARKERS.firstOrNull { (marker, _) -> start + marker.size <= end && bytes.startsWith(marker, start) }?.second
        }

        /** Length of `2026-12-23T22:12:34.4831720Z ` including the space, or 0 when the line has no timestamp. */
        private fun timestampLength(bytes: ByteArray, start: Int, end: Int): Int {
            if (end - start < 20) return 0
            val hasShape = TIMESTAMP_SHAPE.withIndex().all { (offset, expected) ->
                val byte = bytes[start + offset].toInt().toChar()
                if (expected == '0') byte in '0'..'9' else byte == expected
            }
            if (!hasShape) return 0
            var index = start + TIMESTAMP_SHAPE.length
            while (index < end && (bytes[index] == '.'.code.toByte() || bytes[index].toInt().toChar() in '0'..'9')) index++
            if (index >= end || bytes[index] != 'Z'.code.toByte()) return 0
            // Empty lines end right after the Z when an editor or a proxy trimmed them.
            return if (index + 1 < end && bytes[index + 1] == ' '.code.toByte()) index + 2 - start else index + 1 - start
        }

        private const val TIMESTAMP_SHAPE = "0000-00-00T00:00:00"

        private fun epochSecond(bytes: ByteArray, start: Int): Long {
            fun number(offset: Int, length: Int): Int {
                var value = 0
                for (index in start + offset until start + offset + length) value = value * 10 + (bytes[index] - '0'.code)
                return value
            }
            val days = daysSince1970(number(0, 4), number(5, 2), number(8, 2))
            return days * 86_400 + number(11, 2) * 3600 + number(14, 2) * 60 + number(17, 2)
        }

        private fun daysSince1970(year: Int, month: Int, day: Int): Long {
            // Counts from March, so that the leap day is the last day of the year.
            val shiftedYear = if (month <= 2) year - 1 else year
            val shiftedMonth = (month + 9) % 12
            val dayOfYear = (153 * shiftedMonth + 2) / 5 + day - 1
            return 365L * shiftedYear + shiftedYear / 4 - shiftedYear / 100 + shiftedYear / 400 + dayOfYear - 719_468
        }

        private fun ByteArray.indexOf(byte: Byte, from: Int): Int {
            for (index in from until size) if (this[index] == byte) return index
            return -1
        }

        private fun ByteArray.startsWith(prefix: ByteArray, at: Int): Boolean {
            if (at + prefix.size > size) return false
            for (index in prefix.indices) if (this[at + index] != prefix[index]) return false
            return true
        }
    }
}
