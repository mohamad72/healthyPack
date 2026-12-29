package com.healthypack

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

data class Snapshot(
    val meals:List<Entry>, val measurements:List<String>, val goals:List<Double>,
    val steps:Map<String,Int>, val custom:Set<String>, val catalog:String, val healthSteps:Map<String,Long> = emptyMap(),
    val workouts:Workouts = Workouts()
){
    private fun workoutBackup():JSONObject {
        val book=workouts.json()
        val logs=book.getJSONArray("logs")
        workouts.logs.forEachIndexed { index,lift ->
            val plan=requireNotNull(workouts.active(lift.day))
            val move=plan.on(lift.day).single{it.id==lift.id}
            logs.getJSONObject(index).put("planName",plan.name).put("planStart",plan.start.toString())
                .put("exerciseName",move.name).put("plannedSets",move.sets)
        }
        return book
    }

    fun encode():String {
        val records=JSONArray()
        meals.forEach { e ->
            records.put(JSONObject().put("day",e.day.toString()).put("time",e.time)
                .put("name",e.food.name).put("values",JSONArray(e.food.values))
                .put("unit",e.food.unit).put("size",e.food.size).put("base",e.food.baseUnit)
                .put("quantity",e.qty).put("serving",e.serving))
        }
        return JSONObject().put("healthyPack",1).put("meals",records)
            .put("measurements",JSONArray(measurements)).put("goals",JSONArray(goals))
            .put("healthSteps",JSONObject(healthSteps)).put("steps",JSONObject(steps)).put("custom",JSONArray(custom))
            .put("workouts",workoutBackup()).put("catalog",catalog).toString()
    }
    companion object {
        fun decode(text:String):Snapshot{
            val root=JSONObject(text)
            require(root.getInt("healthyPack")==1)
            fun JSONArray.values(n:Int):List<Double>{
                require(length()==n)
                return List(n){getDouble(it).also{v->require(v.isFinite() && v>=0)}}
            }
            fun strings(key:String)=root.getJSONArray(key).let{a->List(a.length()){a.getString(it)}}
            val meals=root.getJSONArray("meals").let{a->List(a.length()){i->
                val o=a.getJSONObject(i)
                val f=Food(o.getString("name"),o.getJSONArray("values").values(5),o.getString("unit"),o.getDouble("size"),o.getString("base"))
                val qty=o.getDouble("quantity")
                require(f.name.isNotBlank() && f.size>0 && qty>0 && qty.isFinite())
                Entry(0,LocalDate.parse(o.getString("day")),LocalTime.parse(o.getString("time")).toString(),f,qty,o.getBoolean("serving"))
            }}
            val raw=strings("measurements")
            raw.forEach{scale(it)}
            val goals=root.getJSONArray("goals").values(6)
            require(goals.all{it in 0.1..99999.0})
            val counts=root.getJSONObject("steps")
            val steps=counts.keys().asSequence().associate{key->
                require(key.startsWith("steps"));LocalDate.parse(key.removePrefix("steps"))
                key to counts.getInt(key).also{require(it>=0)}
            }
            val custom=strings("custom").toSet()
            custom.forEach{readCustomFood(it)}
            val catalog=root.getString("catalog")
            if(catalog.isNotEmpty())parseCatalog(catalog)
            val history=root.optJSONObject("healthSteps")?:JSONObject()
            val automatic=history.keys().asSequence().associate{key->
                LocalDate.parse(key)
                key to history.getLong(key).also{require(it>=0)}
            }
            return Snapshot(meals,raw,goals,steps,custom,catalog,automatic,
                if(root.has("workouts"))Workouts.read(root.getJSONObject("workouts")) else Workouts())
        }
    }
}
