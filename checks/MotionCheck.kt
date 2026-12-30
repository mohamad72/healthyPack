package com.healthypack

fun main() {
    val values = Interpolation()
    val start = doubleArrayOf(0.0, 0.0, 2000.0)
    val meal = doubleArrayOf(1200.0, 42.5, 2000.0)
    check(values.retarget(meal, start))
    check(values.frame(0f).contentEquals(start))
    check(values.frame(.5f).contentEquals(doubleArrayOf(600.0, 21.25, 2000.0)))

    // Adding food mid-animation must continue from what was visible.
    val extra = doubleArrayOf(2400.0, 84.0, 2000.0)
    check(values.retarget(extra, start))
    check(values.frame(0f)[0] == 600.0)
    check(values.frame(.5f)[0] == 1500.0)
    check(values.frame(1f).contentEquals(extra))
    check(!values.retarget(extra, start))

    // Deletion, including crossing the goal and ending on an empty day.
    check(values.retarget(start, start))
    for (step in 0..100) {
        val v = values.frame(step / 100f)
        check(v[2] == 2000.0 && v[0] in 0.0..2400.0)
        check((v[2] - v[0] < 0) == (step < 17))
    }
    check(values.frame(1f).contentEquals(start))

    // Switching units discards the old chart. Disabled motion draws the final frame directly.
    values.clear()
    check(values.retarget(meal, start))
    check(values.frame(1f).contentEquals(meal))
    check(values.retarget(doubleArrayOf(10.0), doubleArrayOf(5.0)))
    check(values.frame(0f)[0] == 5.0)

    // A weight that overtakes the old maximum should cross smoothly.
    val lower = chartHeights(doubleArrayOf(50.0, 40.0), true)
    val higher = chartHeights(doubleArrayOf(50.0, 60.0), true)
    values.clear()
    check(values.retarget(higher, lower))
    check(values.frame(.5f).contentEquals(doubleArrayOf(.5, .5)))
    check(values.frame(1f).contentEquals(doubleArrayOf(0.0, 1.0)))
    check(chartHeights(doubleArrayOf(42.5), true).single() == .5)
    check(chartHeights(doubleArrayOf(6.0, 12.0), false).contentEquals(doubleArrayOf(.5, 1.0)))
    check(chartHeights(doubleArrayOf(), true).isEmpty())

    // A peak on the same day as a workout must clear the column, including the white rim.
    for (density in listOf(1f, 2.75f, 4f)) {
        for (width in listOf(18f, 24f, 32f, 48f, 90f)) {
            val stride = width * density
            val solo = TrendLayout(stride, density, false)
            check(solo.lineOffset == 0f && solo.barOffset == 0f)
            val mixed = TrendLayout(stride, density, true)
            val radius = mixed.focusRadius * TrendLayout.RIM_SCALE
            check(mixed.barOffset - mixed.barWidth/2 > -stride/2)
            check(mixed.lineOffset + radius < stride/2)
            check(mixed.barOffset + mixed.barWidth/2 < mixed.lineOffset - radius)
        }
    }
}
