package com.healthypack

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.round

private val nutrients=listOf("calories_kcal","protein_g","carbohydrates_g","fat_g","fiber_g")

private fun nutrition(values:List<Double>)=JSONObject().apply{
    nutrients.forEachIndexed{i,key->put(key,round(values[i]*1000)/1000)}
}

fun Snapshot.analysisJson(automatic:Map<String,Long>):String{
    val grouped=meals.groupBy{it.day.toString()}
    val manual=steps.mapKeys{it.key.removePrefix("steps")}
    val days=JSONArray()
    (grouped.keys+manual.keys+automatic.keys).sorted().forEach{date->
        val day=JSONObject().put("date",date)
        val count=automatic[date]?:manual[date]?.toLong()
        if(count!=null)day.put("steps",count).put("step_source",if(date in automatic)"health_connect" else "manual")
        grouped[date]?.let{entries->
            val items=JSONArray()
            entries.forEach{e->
                items.put(JSONObject().put("name",e.food.name).put("time",e.time)
                    .put("quantity",e.qty).put("unit",e.unit).put("nutrition",nutrition(e.totals)))
            }
            day.put("meals",items).put("nutrition",nutrition(List(5){i->entries.sumOf{it.totals[i]}}))
        }
        days.put(day)
    }
    val fields=listOf("weight_kg","body_fat_pct","muscle_pct","protein_pct","bone_pct","bmi","bmr_kcal",
        "water_pct","lean_mass_kg","amr_kcal","subcutaneous_fat_kg","skeletal_muscle_kg","visceral_fat_index")
    val rows=JSONArray()
    val format=DateTimeFormatter.ofPattern("MM-dd-uuuu HH:mm:ss")
    measurements.forEach{raw->
        val cells=raw.split(',',limit=15).map{it.trim().trim('"')}
        val row=JSONObject().put("measured_at",LocalDateTime.parse(cells.first(),format).toString())
        fields.forEachIndexed{i,key->
            cells.getOrNull(i+1)?.removeSuffix("kg")?.removeSuffix("%")?.removeSuffix("kcal")
                ?.toDoubleOrNull()?.takeIf{it.isFinite()}?.let{row.put(key,it)}
        }
        cells.getOrNull(14)?.let{row.put("body_type",it)}
        rows.put(row)
    }
    return JSONObject().put("format","HealthyPack-analysis-v1")
        .put("current_daily_goals",nutrition(goals).put("steps",goals[5]))
        .put("days",days).put("measurements",rows).toString()
}
