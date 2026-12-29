package com.healthypack

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

fun number(s:String) = s.trim().map { it.digitToIntOrNull()?.digitToChar() ?: it }
    .joinToString("").replace('٫','.').replace(',','.').toDoubleOrNull()?.takeIf { it in 0.0..99999.0 }

fun week(day:LocalDate) = day.minusDays((day.dayOfWeek.value+1L)%7).let { start ->
    List(7){ start.plusDays(it.toLong()) }
}

data class Food(val name:String, val values:List<Double>, val unit:String="گرم", val size:Double=1.0, val baseUnit:String="گرم"){
    fun portion(amount:Double) = values.map { it*amount/100 }
}
val foods = listOf(
    Food("سینه مرغ پخته",listOf(165.0,31.0,0.0,3.6,0.0)),
    Food("برنج سفید پخته",listOf(130.0,2.7,28.2,0.3,0.4),"پیمانه",158.0),
    Food("تخم مرغ آب‌پز",listOf(155.0,12.6,1.1,10.6,0.0),"عدد",50.0),
    Food("نان تست",listOf(265.0,9.0,49.0,3.2,2.7),"برش",25.0),
    Food("ماست ساده",listOf(61.0,3.5,4.7,3.3,0.0)),
    Food("شیر کم‌چرب",listOf(42.0,3.4,5.0,1.0,0.0),"میلی‌لیتر",1.03),
    Food("موز",listOf(89.0,1.1,22.8,0.3,2.6),"عدد",118.0),
    Food("سیب",listOf(52.0,0.3,13.8,0.2,2.4),"عدد",182.0),
    Food("عدس پخته",listOf(116.0,9.0,20.1,0.4,7.9)),
    Food("جو دوسر",listOf(389.0,16.9,66.3,6.9,10.6)),
    Food("بادام",listOf(579.0,21.2,21.6,49.9,12.5)),
    Food("سیب زمینی آب‌پز",listOf(87.0,1.9,20.1,0.1,1.8))
)
data class Measurement(val day:LocalDate,val kg:Double,val fat:Double?)
private val scaleFormat=DateTimeFormatter.ofPattern("MM-dd-uuuu HH:mm:ss").withResolverStyle(java.time.format.ResolverStyle.STRICT)
fun scaleTime(line:String)=LocalDateTime.parse(line.substringBefore(',').trim().trim('"'),scaleFormat)
fun scale(line:String):Measurement {
    val cells=line.split(',').map{it.trim().trim('"')}
    val date=scaleTime(line)
    val kg=cells[1].removeSuffix("kg").toDouble()
    val fat=when(cells[2].filterNot{it.isWhitespace()}){
        "", "-", "--", "—" -> null
        else -> cells[2].removeSuffix("%").toDouble()
    }
    require(kg in 1.0..700.0 && (fat==null || fat in 0.0..100.0))
    return Measurement(date.toLocalDate(),kg,fat)
}

fun isScaleHeader(line:String):Boolean {
    val columns=line.removePrefix("\uFEFF").split(',').map{cell->
        cell.lowercase().filterNot{it.isWhitespace() || it=='"'}
    }
    return columns.take(3)==listOf("date","weight","bodyfat(%)")
}

val dayStart = java.time.LocalTime.of(3,0)

fun trackingDay(at:LocalDateTime=LocalDateTime.now()):LocalDate =
    if(at.toLocalTime()<dayStart) at.toLocalDate().minusDays(1) else at.toLocalDate()

fun calendarDay(report:LocalDate,clock:String):LocalDate =
    if(java.time.LocalTime.parse(clock)<dayStart) report.plusDays(1) else report
