package com.healthypack

import android.content.Context
import android.content.pm.PackageManager
import android.health.connect.*
import android.health.connect.datatypes.StepsRecord
import android.os.OutcomeReceiver
import java.time.LocalDate
import java.time.ZoneId

internal const val readSteps="android.permission.health.READ_STEPS"
internal const val backgroundSteps="android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"

internal fun Context.canReadSteps()=checkSelfPermission(readSteps)==PackageManager.PERMISSION_GRANTED

// A successful empty result clears the cached total. A failed read leaves it intact.
internal fun Context.readDaySteps(day:LocalDate, done:(count:Long?,error:String?)->Unit) {
    if(!canReadSteps()){done(null,"اتصال قدم‌شمار");return}
    val manager=getSystemService(HealthConnectManager::class.java)
    if(manager==null){done(null,"سرویس در دسترس نیست");return}
    val zone=ZoneId.systemDefault()
    val range=TimeInstantRangeFilter.Builder()
        .setStartTime(day.atTime(dayStart).atZone(zone).toInstant())
        .setEndTime(day.plusDays(1).atTime(dayStart).atZone(zone).toInstant()).build()
    val type=StepsRecord.STEPS_COUNT_TOTAL
    val request=AggregateRecordsRequest.Builder<Long>(range).addAggregationType(type).build()
    try{
        manager.aggregate(request,mainExecutor,object:OutcomeReceiver<AggregateRecordsResponse<Long>,HealthConnectException>{
            override fun onResult(result:AggregateRecordsResponse<Long>){
                if(canReadSteps())done(result.get(type),null) else done(null,"اتصال قدم‌شمار")
            }
            override fun onError(error:HealthConnectException){done(null,"خطا در خواندن قدم‌ها")}
        })
    }catch(e:RuntimeException){done(null,"خطا در اتصال")}
}
