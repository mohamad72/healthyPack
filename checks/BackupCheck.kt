package com.healthypack
import java.time.LocalDate
import java.io.File
fun main(args:Array<String>){
    val original=Snapshot(listOf(Entry(0,LocalDate.of(2026,12,23),"12:30",foods[2],1.5,true)),
        File(args[0]).readLines().drop(1),listOf(2200.0,165.0,240.0,70.0,30.0,8000.0),
        mapOf("steps2026-12-23" to 1234),setOf("غذا|100,2,4,7,0"),File(args[1]).readText())
    val start=LocalDate.of(2026,12,26)
    val first=parsePlan(workoutExample,start)
    val next=first.copy(start=start.plusWeeks(1),name="برنامه دوم")
    val squat=first.on(start).first()
    val book=Workouts(listOf(first,next),listOf(
        Lift(start,squat.id,10,42.5),Lift(start,first.on(start).last().id,8,20.0),
        Lift(next.start,squat.id,12,47.5)))
    val full=original.copy(workouts=book)
    val backup=org.json.JSONObject(full.encode())
    val logs=backup.getJSONObject("workouts").getJSONArray("logs")
    check(logs.getJSONObject(0).getString("exerciseName")==squat.name)
    check(logs.getJSONObject(0).getInt("plannedSets")==squat.sets)
    check(logs.getJSONObject(2).getString("planName")==next.name)
    check(Snapshot.decode(backup.toString())==full)
    backup.put("workouts",book.json())
    check(Snapshot.decode(backup.toString())==full)
    backup.remove("workouts")
    check(Snapshot.decode(backup.toString())==original)
    val history=original.copy(healthSteps=(0L..730L).associate{LocalDate.of(2026,12,23).minusDays(it).toString() to it})
    check(Snapshot.decode(history.encode())==history)
    check(org.json.JSONObject(history.analysisJson(emptyMap())).getJSONArray("days").length()==731)
    val json=org.json.JSONObject(original.encode()).apply{remove("healthSteps")}.toString()
    check(Snapshot.decode(json)==original)
    check(runCatching{Snapshot.decode(json.take(json.length/2))}.isFailure)
    check(runCatching{Snapshot.decode(original.copy(goals=emptyList()).encode())}.isFailure)
    val report=org.json.JSONObject(original.analysisJson(mapOf("2026-12-23" to 3456L)))
    check(!report.has("custom") && !report.has("catalog") && !report.has("healthyPack"))
    check(report.getJSONArray("measurements").length()==original.measurements.size)
    val day=report.getJSONArray("days").getJSONObject(0)
    check(day.getLong("steps")==3456L)
    check(day.getJSONObject("nutrition").getDouble("calories_kcal")==116.25)
    check(day.getJSONArray("meals").getJSONObject(0).getString("unit")=="عدد")
    check(runCatching{Snapshot.decode(report.toString())}.isFailure)
    check(original.copy(custom=emptySet(),catalog="").analysisJson(emptyMap())==original.analysisJson(emptyMap()))
    println("PASS")
}
