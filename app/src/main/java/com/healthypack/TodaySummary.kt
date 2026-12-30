package com.healthypack

import java.time.LocalDate
import kotlin.math.roundToLong

data class TodaySummary(val calories:Long, val protein:Long, val steps:Long?)

fun todaySummary(day:LocalDate, meals:List<Entry>, goals:List<Double>,
                 live:Long?, saved:Long?, manual:Long?):TodaySummary {
    val entries=meals.filter{it.reportDay==day}
    fun remaining(i:Int):Long {
        val used=entries.sumOf{it.totals[i]}.roundToLong()
        return (goals[i].roundToLong()-used).coerceAtLeast(0L)
    }
    val steps=listOfNotNull(live,saved,manual).firstOrNull{it>=0}
    return TodaySummary(remaining(0),remaining(1),steps)
}
