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
