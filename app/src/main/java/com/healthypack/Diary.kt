package com.healthypack

import android.content.*
import android.database.sqlite.*
import java.time.LocalDate

data class Entry(val id:Long,val day:LocalDate,val time:String,val food:Food,val qty:Double,val serving:Boolean){
    val reportDay=trackingDay(day.atTime(java.time.LocalTime.parse(time)))
    val totals=food.portion(qty * if(serving) food.size else 1.0)
    val unit=if(serving) food.unit else food.baseUnit
}
class Diary(context:Context):SQLiteOpenHelper(context,"diary.db",null,2){
    override fun onCreate(db:SQLiteDatabase){
        db.execSQL("CREATE TABLE meals(id INTEGER PRIMARY KEY,day TEXT,clock TEXT,name TEXT,nutrients TEXT,unit TEXT,size REAL,qty REAL,serving INTEGER,baseUnit TEXT)")
        db.execSQL("CREATE INDEX calendar ON meals(day,clock)")
        db.execSQL("CREATE TABLE measurements(stamp TEXT PRIMARY KEY,day TEXT,raw TEXT)")
    }
    override fun onUpgrade(db:SQLiteDatabase,old:Int,new:Int){
        if(old<2) db.execSQL("ALTER TABLE meals ADD COLUMN baseUnit TEXT DEFAULT 'گرم'")
    }
    fun saveAll(items:Collection<Entry>){
        val sql=writableDatabase
        sql.beginTransaction()
        try{
            items.forEach(::save)
            sql.setTransactionSuccessful()
        }finally{sql.endTransaction()}
    }
    fun save(e:Entry){
        writableDatabase.insertWithOnConflict("meals",null,ContentValues().apply{
            if(e.id>0) put("id",e.id)
            put("baseUnit",e.food.baseUnit); put("day",e.day.toString()); put("clock",e.time); put("name",e.food.name)
            put("nutrients",e.food.values.joinToString(",")); put("unit",e.food.unit)
            put("size",e.food.size); put("qty",e.qty); put("serving",e.serving)
        },SQLiteDatabase.CONFLICT_REPLACE).also { check(it != -1L) }
    }
    fun reportEntries(days:List<LocalDate>):List<Entry>{
        val first=days.first()
        val last=days.last()
        return entries(listOf(first,last.plusDays(1))).filter{it.reportDay in first..last}
    }
    fun entries(days:List<LocalDate>)=readableDatabase.rawQuery("SELECT * FROM meals WHERE day BETWEEN ? AND ? ORDER BY day,clock,id",
        arrayOf(days.first().toString(),days.last().toString())).use { c ->
        buildList { while(c.moveToNext()) add(Entry(c.getLong(0),LocalDate.parse(c.getString(1)),c.getString(2),
            Food(c.getString(3),c.getString(4).split(',').map(String::toDouble),c.getString(5),c.getDouble(6),c.getString(9)),c.getDouble(7),c.getInt(8)==1)) }
    }
    fun scaleRows(start:LocalDate,end:LocalDate)=readableDatabase.rawQuery("SELECT day,raw FROM measurements WHERE day BETWEEN ? AND ? ORDER BY day,stamp",arrayOf(start.toString(),end.plusDays(1).toString())).use { c ->
        buildMap {
            while(c.moveToNext()){
                val raw=c.getString(1)
                val d=trackingDay(scaleTime(raw))
                if(d in start..end)put(d,raw)
            }
        }
    }
    fun latest(day:LocalDate)=readableDatabase.rawQuery("SELECT raw FROM measurements WHERE day<=? ORDER BY day DESC,stamp DESC",arrayOf(day.plusDays(1).toString()))
        .use{c->
            while(c.moveToNext()){
                val raw=c.getString(0)
                if(trackingDay(scaleTime(raw))<=day)return@use scale(raw)
            }
            null
        }
    fun importScale(lines:Sequence<String>):Int {
        val db=writableDatabase
        db.beginTransaction()
        try{
            var count=0
            lines.filter{it.isNotBlank()}.forEachIndexed { i,line ->
                if(i==0) require(isScaleHeader(line))
                else {
                    val m=scale(line)
                    db.execSQL("INSERT OR REPLACE INTO measurements VALUES(?,?,?)",arrayOf(line.substringBefore(','),m.day.toString(),line))
                    count++
                }
            }
            require(count>0)
            db.setTransactionSuccessful()
            return count
        }finally{db.endTransaction()}
    }
}
