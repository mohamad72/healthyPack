package com.healthypack
import java.time.LocalDate
fun main(){
    java.io.File(".").listFiles()!!.firstOrNull{it.name=="Scale report until 1405-07-06.csv"}?.let{file->check(file.readLines().drop(1).map(::scale).size==105)}
    check(number("۱۲٫۵")==12.5)
    check(number("٣.٥")==3.5)
    check(number("-1")==null)
    check(week(LocalDate.parse("2026-12-23")).first().toString()=="2026-12-19")
    check(foods.first().portion(200.0)[1]==62.0)
    check(scale("\"09-28-2026 08:19:59\",\"81.3kg\",\"17.7%\"").day.toString()=="2026-09-28")
}
