package com.healthypack

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.util.Log
import android.widget.RemoteViews
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

internal fun SharedPreferences.dailyGoals()=listOf(2200,165,240,70,30,8000).mapIndexed{i,v->
    getFloat("g$i",v.toFloat()).toDouble()
}

class TodayWidget: AppWidgetProvider() {
    override fun onUpdate(context:Context, manager:AppWidgetManager, ids:IntArray) {
        updateFromSystem(context)
    }

    override fun onReceive(context:Context, intent:Intent) {
        when(intent.action){
            NEW_DAY, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> updateFromSystem(context)
            else -> super.onReceive(context,intent)
        }
    }

    private fun updateFromSystem(context:Context) {
        if(!installed(context))return
        val pending=goAsync()
        val app=context.applicationContext
        worker.execute {
            try {
                val day=trackingDay()
                // A non-wakeup alarm also resets the widget at the diary's 03:00 boundary.
                val next=day.plusDays(1).atTime(dayStart).atZone(ZoneId.systemDefault()).toInstant()
                app.getSystemService(AlarmManager::class.java)?.set(AlarmManager.RTC,next.toEpochMilli(),rollover(app))
                if(app.canReadSteps() && app.checkSelfPermission(backgroundSteps)==PackageManager.PERMISSION_GRANTED){
                    val result=CompletableFuture<Long?>()
                    app.readDaySteps(day){n,error->
                        if(error==null)result.complete(n) else result.cancel(false)
                    }
                    // Bound the broadcast's lifetime if Health Connect is slow or unavailable.
                    runCatching{result.get(3,TimeUnit.SECONDS)}.onSuccess{cacheSteps(app,day,it)}
                }
                publish(app)
            } finally { pending.finish() }
        }
    }

    override fun onDisabled(context:Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(rollover(context))
        val app=context.applicationContext
        worker.execute{cacheSteps(app,trackingDay(),null)}
    }

    companion object {
        const val ADD_FOOD="com.healthypack.ADD_FOOD"
        const val SHOW_TODAY="com.healthypack.SHOW_TODAY"
        private const val NEW_DAY="com.healthypack.WIDGET_NEW_DAY"
        private val worker=Executors.newSingleThreadExecutor()

        private fun rollover(context:Context)=PendingIntent.getBroadcast(context,0,
            Intent(context,TodayWidget::class.java).setAction(NEW_DAY),PendingIntent.FLAG_IMMUTABLE)

        private fun provider(context:Context)=ComponentName(context,TodayWidget::class.java)
        fun installed(context:Context)=AppWidgetManager.getInstance(context).getAppWidgetIds(provider(context)).isNotEmpty()

        private fun cacheSteps(context:Context, day:LocalDate, count:Long?) {
            val edit=context.getSharedPreferences("settings",0).edit()
            if(count==null)edit.remove("widgetStepDay").remove("widgetStepCount")
            else edit.putString("widgetStepDay",day.toString()).putLong("widgetStepCount",count)
            edit.apply()
        }

        fun stepsRead(context:Context, day:LocalDate, count:Long?) {
            val app=context.applicationContext
            if(!installed(app))return
            worker.execute {
                cacheSteps(app,day,count)
                publish(app)
            }
        }

        fun refresh(context:Context) {
            val app=context.applicationContext
            if(installed(app))worker.execute{publish(app)}
        }

        private fun open(context:Context, action:String):PendingIntent {
            val intent=Intent(context,MainActivity::class.java).setAction(action)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            return PendingIntent.getActivity(context,0,intent,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        private fun publish(context:Context) {
            val day=trackingDay()
            val settings=context.getSharedPreferences("settings",0)
            val cached=if(context.canReadSteps() && settings.getString("widgetStepDay",null)==day.toString())
                settings.getLong("widgetStepCount",-1) else null
            val summary=runCatching{
                val meals=Diary(context).use{it.reportEntries(listOf(day))}
                todaySummary(day,meals,settings.dailyGoals(),cached,
                    settings.getLong("healthSteps$day",-1),settings.getInt("steps$day",-1).toLong())
            }.onFailure{Log.w("TodayWidget","Could not read the diary",it)}.getOrNull()
            val numbers=NumberFormat.getIntegerInstance(Locale.forLanguageTag("fa-IR"))
            val empty=context.getString(R.string.widget_empty)
            val views=RemoteViews(context.packageName,R.layout.today_widget).apply{
                setTextViewText(R.id.widget_calories,summary?.let{numbers.format(it.calories)}?:empty)
                setTextViewText(R.id.widget_protein,summary?.let{context.getString(R.string.widget_grams,numbers.format(it.protein))}?:empty)
                setTextViewText(R.id.widget_steps,summary?.steps?.let{numbers.format(it)}?:empty)
                setOnClickPendingIntent(android.R.id.background,open(context,SHOW_TODAY))
                setOnClickPendingIntent(R.id.widget_add,open(context,ADD_FOOD))
            }
            AppWidgetManager.getInstance(context).updateAppWidget(provider(context),views)
        }
    }
}
