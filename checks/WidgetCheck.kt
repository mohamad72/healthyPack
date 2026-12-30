package com.healthypack

import java.time.LocalDate

fun main(){
    val day=LocalDate.of(2026,12,30)
    val goals=listOf(2200.0,165.0)
    val food=Food("تست",listOf(174.3,32.2,0.0,0.0,0.0),"عدد",50.0)
    fun meal(date:LocalDate,time:String,qty:Double=2.0)=Entry(1,date,time,food,qty,true)
    val meals=listOf(
        meal(day,"02:59"),meal(day,"03:00"),meal(day.plusDays(1),"02:59"),
        meal(day.plusDays(1),"03:00")
    )
    check(todaySummary(day,emptyList(),goals,null,null,null)==TodaySummary(2200,165,null))
    // Count only the two entries in the reporting day. Round the sum, not each meal.
    check(todaySummary(day,meals,goals,1001,890,300)==TodaySummary(1851,101,1001))
    check(todaySummary(day,meals,goals,0,890,300).steps==0L)
    check(todaySummary(day,meals,goals,null,890,300).steps==890L)
    check(todaySummary(day,meals,goals,null,-1,300).steps==300L)
    check(todaySummary(day,meals,goals,null,-1,-1).steps==null)
    check(todaySummary(day,meals,listOf(350.0,60.0),null,null,null)==TodaySummary(1,0,null))
    check(todaySummary(day,listOf(meal(day,"14:00",30.0)),goals,null,null,null)==TodaySummary(0,0,null))
}
