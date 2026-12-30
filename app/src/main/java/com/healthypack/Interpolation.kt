package com.healthypack

/** Keeps the values last drawn, even when a new page replaces the original views. */
class Interpolation {
    private var shown = doubleArrayOf()
    private var from = doubleArrayOf()
    private var to = doubleArrayOf()

    fun retarget(target: DoubleArray, initial: DoubleArray): Boolean {
        require(initial.size == target.size)
        if (shown.size != target.size) shown = initial.copyOf()
        from = shown.copyOf()
        to = target
        return !from.contentEquals(to)
    }

    /** The caller reads this buffer synchronously and never changes the stored data. */
    fun frame(t: Float): DoubleArray {
        for (i in to.indices) {
            shown[i] = when {
                t <= 0f -> from[i]
                t >= 1f -> to[i]
                else -> from[i] + (to[i] - from[i]) * t
            }
        }
        return shown
    }

    fun clear() {
        shown = doubleArrayOf()
        from = shown
        to = shown
    }
}

/** Lines use their visible range. Bars start at zero. */
fun chartHeights(points: DoubleArray, line: Boolean): DoubleArray {
    if (points.isEmpty()) return doubleArrayOf()
    val low = if (line) points.minOrNull()!! else 0.0
    val high = points.maxOrNull()!!
    return DoubleArray(points.size) { i ->
        if (high == low) 0.5 else (points[i] - low) / (high - low)
    }
}

/** Horizontal offsets relative to the date. The hit area always stays centered. */
class TrendLayout(stride: Float, density: Float, mixed: Boolean) {
    private val lane = if (mixed) minOf(stride, 56f * density) else 0f
    val barOffset = -.21f * lane
    val lineOffset = .17f * lane
    val barWidth = if (mixed) lane * .30f else minOf(stride * .5f, 22f * density)
    private val maxRadius = if (mixed) lane * .16f else Float.MAX_VALUE
    val markerRadius = minOf(3f * density, maxRadius)
    val focusRadius = minOf(5f * density, maxRadius)

    companion object {
        const val RIM_SCALE = 1.32f
    }
}
