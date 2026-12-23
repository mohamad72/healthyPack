package com.healthypack

import org.json.JSONObject

data class CatalogItem(val aliases:List<String>, val options:List<Food>)

fun parseCatalog(text:String):List<CatalogItem>{
    val root=JSONObject(text.removePrefix("\uFEFF"))
    require(root.getString("schema_version")=="1.0.0")
    val rows=root.getJSONArray("foods")
    require(rows.length() in 1..10000 && rows.length()==root.getInt("food_count"))
    val ids=mutableSetOf<String>()
    val fields=listOf("calories_kcal","protein_g","carbohydrates_g","fat_g","fiber_g")
    return List(rows.length()){i->
        val row=rows.getJSONObject(i)
        val name=row.getString("name_fa").trim()
        require(name.isNotEmpty() && ids.add(row.getString("id")))
        fun option(obj:JSONObject):Food {
            val nutrients=obj.getJSONObject("nutrition_per_unit")
            val unit=obj.getString("unit_fa").trim()
            require(unit.isNotEmpty())
            val values=fields.map{ key ->
                val value=nutrients.getDouble(key)
                require(value in 0.0..100000.0)
                value*100
            }
            return Food(name,values,unit,baseUnit=unit)
        }
        val alt=row.getJSONArray("alternative_units")
        val aliases=row.getJSONArray("aliases_fa")
        CatalogItem(List(aliases.length()){aliases.getString(it)},
            listOf(option(row))+List(alt.length()){option(alt.getJSONObject(it))})
    }
}
