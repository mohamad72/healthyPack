package com.healthypack
import java.time.*
fun main(){
    val d=LocalDate.of(2027,1,1)
    for((clock,expected) in listOf("00:00" to d.minusDays(1),"02:59:59" to d.minusDays(1),"03:00" to d,"23:59" to d)){
        val t=d.atTime(LocalTime.parse(clock))
        check(trackingDay(t)==expected)
        check(calendarDay(expected,clock)==d)
        val e=Entry(0,d,clock,foods.first(),100.0,false)
        check(e.reportDay==expected)
    }
}
