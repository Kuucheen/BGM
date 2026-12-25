package io.github.kuucheen.bettergithub.feature.insights.charts

import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** The range of a value axis, widened so that its lines fall on round numbers. */
internal data class ChartScale(val min: Long, val max: Long, val step: Long) {
    val lines: List<Long> get() = (min..max step step).toList()

    /** Where [value] lies between the bottom (0) and the top (1) of the chart. */
    fun fractionOf(value: Long): Float = ((value - min).toDouble() / (max - min)).toFloat()

    companion object {
        /** [intervals] is roughly how many parts the lines divide the scale into. */
        fun of(values: Iterable<Long>, containsZero: Boolean = true, intervals: Int = 4): ChartScale {
            val zero = listOfNotNull(0L.takeIf { containsZero || values.none() })
            val low = (values + zero).min()
            val high = (values + zero).max()
            val step = roundStep((high - low).toDouble() / intervals)
            val min = low.floorDiv(step) * step
            val max = -(-high).floorDiv(step) * step
            return ChartScale(min, if (max == min) min + step else max, step)
        }

        /** The next larger number that starts with 1, 2 or 5. */
        private fun roundStep(step: Double): Long {
            if (step <= 1) return 1
            val magnitude = 10.0.pow(floor(log10(step)))
            return (listOf(1, 2, 5, 10).first { it * magnitude >= step } * magnitude).toLong()
        }
    }
}

/** Places [count] positions between [start] and [end]: in slots of equal width for bars, from edge to edge for lines. */
internal class ChartAxis(val start: Float, val end: Float, val count: Int, private val inSlots: Boolean) {
    val slotWidth: Float = when {
        inSlots -> (end - start) / count.coerceAtLeast(1)
        count > 1 -> (end - start) / (count - 1)
        else -> 0f
    }

    fun centerOf(index: Int): Float = if (inSlots) start + slotWidth * (index + 0.5f) else start + slotWidth * index

    /** The position closest to [x], also when the finger left the chart. */
    fun indexAt(x: Float): Int {
        if (slotWidth == 0f) return 0
        val position = (x - start) / slotWidth
        return (if (inSlots) floor(position).toInt() else position.roundToInt()).coerceIn(0, (count - 1).coerceAtLeast(0))
    }
}
