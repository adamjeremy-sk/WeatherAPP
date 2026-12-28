// Finds the place of the number of each high and low in the days chart: with its point, and never beyond the mark of a record.
package com.weatherapp.libre.charts.screen

/** The number of a high or low, or of a bar, and what lies behind it. With [coversMark] it has the place of the mark of its day. */
class DayNumber(val day: Int, val text: PlacedText, val isOnBand: Boolean, val isToday: Boolean, val coversMark: Boolean, val isHigh: Boolean)

/** The two lines and the marks of the records in pixels from the top, NaN where nothing is known; [size] is that of the letters. */
class DayNumbers(
    private val area: PlotArea,
    private val highs: FloatArray,
    private val lows: FloatArray,
    private val warmest: FloatArray,
    private val coldest: FloatArray,
    private val size: Float
) {
    /** The number of a day's high or low, [width] wide. */
    class Wanted(val day: Int, val isHigh: Boolean, val width: Float)

    class Place(val x: Float, val y: Float, val coversMark: Boolean = false)

    private class Box(val left: Float, val right: Float, val top: Float, val foot: Float)

    private val curves = listOf(highs, lows).map { it to ChartLine.slopes(it) }

    /**
     * Each outside of its point, where it does not meet the mark. Else between the two points of the day, or beside its own,
     * if nothing is drawn there and no other number has its place there. Where all that is full, as with large letters, it is
     * outside all the same and takes the place of the mark, which is not drawn: a number beyond the mark would be taken for
     * that of the record.
     */
    fun place(wanted: List<Wanted>): List<Place> {
        val places = wanted.map { outsideOf(it) ?: Place(middle(it.day), beyond(it).first().coerceIn(area.top + size * FIGURES, area.bottom), coversMark = true) }.toMutableList()
        for (i in wanted.indices) {
            if (!places[i].coversMark) continue
            val others = wanted.indices.filter { it != i }.map { box(places[it], wanted[it].width) }
            elsewhere(wanted[i], others)?.let { places[i] = it }
        }
        return places
    }

    private fun middle(day: Int) = (day + 0.5f) * area.hourWidth
    private fun pointOf(number: Wanted) = (if (number.isHigh) highs else lows)[number.day]
    private fun over(point: Float) = listOf(point - size * 0.75f, point - size * 0.58f)
    private fun under(point: Float) = listOf(point + size * 1.5f, point + size * 1.32f)
    private fun beyond(number: Wanted) = pointOf(number).let { if (number.isHigh) over(it) else under(it) }

    private fun outsideOf(number: Wanted): Place? {
        val mark = (if (number.isHigh) warmest else coldest)[number.day]
        return beyond(number).firstOrNull { isBeforeTheMark(mark, it, number.isHigh) }?.let { Place(middle(number.day), it) }
    }

    /** Seen from the point the number comes first, then some air, then the mark. */
    private fun isBeforeTheMark(mark: Float, y: Float, isHigh: Boolean) =
        mark.isNaN() || if (isHigh) mark < y - size * (FIGURES + AIR) else mark > y + size * AIR

    private fun elsewhere(number: Wanted, others: List<Box>): Place? {
        val x = middle(number.day)
        val point = pointOf(number)
        val inside = (if (number.isHigh) under(point) else over(point)).filter { y ->
            if (number.isHigh) !(y > lows[number.day]) else !(y - size * FIGURES < highs[number.day])
        }
        val aside = size * BESIDE_A_POINT + number.width / 2
        val beside = point + size * FIGURES / 2
        return (inside.map { Place(x, it) } + Place(x + aside, beside) + Place(x - aside, beside)).firstOrNull { isFree(box(it, number.width), others) }
    }

    private fun box(place: Place, width: Float) = Box(place.x - width / 2, place.x + width / 2, place.y - size * FIGURES, place.y)

    /** Nothing is drawn in the [box]: no line, no point, no mark and no other number; and it is inside the drawing. */
    private fun isFree(box: Box, others: List<Box>): Boolean {
        val air = size * AIR / 2
        if (box.left < 0 || box.right > area.width || box.top < area.top || box.foot > area.bottom) return false
        if (others.any { it.left < box.right + air && it.right > box.left - air && it.top < box.foot + air && it.foot > box.top - air }) return false
        for (day in highs.indices) {
            val middle = middle(day)
            if (middle < box.left - size || middle > box.right + size) continue
            for (y in listOf(highs[day], lows[day])) {
                val sideways = maxOf(box.left - middle, middle - box.right, 0f)
                if (sideways < size * POINT && y > box.top - size * POINT && y < box.foot + size * POINT) return false
            }
            val halfMark = size
            if (middle + halfMark > box.left && middle - halfMark < box.right) {
                for (mark in listOf(warmest[day], coldest[day])) if (mark > box.top - air && mark < box.foot + air) return false
            }
        }
        return curves.none { (heights, slopes) ->
            (0..SAMPLES).any { i ->
                val position = (box.left + (box.right - box.left) * i / SAMPLES) / area.hourWidth - 0.5f
                ChartLine.heightAt(heights, slopes, position).let { it > box.top - air && it < box.foot + air }
            }
        }
    }

    private companion object {
        /** In heights of the letters: how high figures are, the air between them and a mark, the point with its edge, and the middle of a number from its point. */
        const val FIGURES = 0.74f
        const val AIR = 0.28f
        const val POINT = 0.42f
        const val BESIDE_A_POINT = 0.6f
        const val SAMPLES = 8
    }
}
