package com.healthypack
import java.time.LocalDate
import java.io.File
fun main(args:Array<String>){
    val original=Snapshot(listOf(Entry(0,LocalDate.of(2026,12,23),"12:30",foods[2],1.5,true)),
        File(args[0]).readLines().drop(1),listOf(2200.0,165.0,240.0,70.0,30.0,8000.0),
        mapOf("steps2026-12-23" to 1234),setOf("غذا|100,2,4,7,0"),File(args[1]).readText())
    val json=original.encode()
    check(Snapshot.decode(json)==original)
    check(runCatching{Snapshot.decode(json.take(json.length/2))}.isFailure)
    check(runCatching{Snapshot.decode(original.copy(goals=emptyList()).encode())}.isFailure)
    println("PASS")
}
