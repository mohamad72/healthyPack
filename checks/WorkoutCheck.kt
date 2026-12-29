package com.healthypack

import java.time.LocalDate
import org.json.JSONObject

fun main(){
    val sat=LocalDate.of(2026,12,26)
    val plan=parsePlan(workoutExample,sat)
    val squat=plan.on(sat).first()
    val empty=Workouts().withPlan(plan)
    check(empty.active(sat.minusDays(1))==null)
    check(plan.on(sat.plusDays(1)).isEmpty())
    check(plan.on(sat.plusWeeks(1))==plan.on(sat))
    val updated=plan.edit(0,squat.id,"اسکوات دمبل",5)
    check(updated.on(sat).first().sets==5)
    check(updated.on(sat.plusDays(4)).single()==squat.copy(name="اسکوات دمبل",sets=4))
    val first=Lift(sat,squat.id,10,7.5)
    val later=Lift(sat.plusWeeks(1),squat.id,12,8.0)
    val book=empty.record(later).record(first.copy(reps=9)).record(first).withPlan(updated)
    check(book.logs.size==2)
    check(book.history(squat.id,sat.plusDays(4))==listOf(first))
    check(book.history(squat.id,later.day).last()==later)
    check(book.withPlan(plan.copy(start=sat.plusWeeks(2))).active(sat)==updated)
    check(runCatching{book.withPlan(parsePlan(workoutExample.replace("اسکوات","حرکت جدید"),sat))}.isFailure)
    check(runCatching{parsePlan(workoutExample.replace("\"sets\":3","\"sets\":1.5"),sat)}.isFailure)
    check(runCatching{parsePlan("{}",sat)}.isFailure)
    check(runCatching{first.copy(reps=0)}.isFailure)
    check(runCatching{first.copy(kg=-1.0)}.isFailure)
    val backup=Snapshot(emptyList(),emptyList(),List(6){1.0},emptyMap(),emptySet(),"",workouts=book)
    check(Snapshot.decode(backup.encode())==backup)
    check(Snapshot.decode(JSONObject(backup.encode()).apply{remove("workouts")}.toString()).workouts==Workouts())
    check(JSONObject(backup.analysisJson(emptyMap())).getJSONArray("days").length()==2)
    println("PASS WorkoutCheck")
}
