package com.healthypack

import org.json.JSONArray
import org.json.JSONObject

const val mealPrompt = """برای غذایی که توضیح می‌دهم فقط JSON معتبر طبق نمونه برگردان. هر غذا یک ردیف باشد. مقادیر مربوط به کل مقدار خورده‌شده باشد. انرژی به کیلوکالری و پروتئین، کربوهیدرات، چربی و فیبر به گرم باشند. جمع کل را به ردیف‌ها اضافه نکن. اگر مقدار غذا مشخص نیست ابتدا سؤال بپرس. اعداد نمونه صرفاً برای نمایش قالب هستند.
{"items":[{"name":"ساندویچ مرغ با نان سبوس‌دار","calories":420,"protein":24,"carbs":45,"fat":16,"fiber":4}]}"""

fun parseMealText(input:String):List<Food>{
    val text=input.trim().removePrefix("\uFEFF").trim()
    require(text.length in 2..100000)
    val raw=if(text.startsWith("```") || text.startsWith("~~~")){
        require(text.endsWith(text.take(3)))
        text.substringAfter('\n').dropLast(3).trim()
    }else text
    val token=org.json.JSONTokener(raw)
    val root=token.nextValue()
    require(token.nextClean()=='\u0000')
    val rows=when(root){
        is JSONArray->root
        is JSONObject->if(root.has("items"))root.getJSONArray("items") else JSONArray().put(root)
        else->error("invalid meal")
    }
    require(rows.length() in 1..100)
    return List(rows.length()){i->
        val row=rows.getJSONObject(i)
        fun field(vararg keys:String)=keys.firstOrNull{row.has(it)}?.let{row.get(it)}
        val name=(field("name","name_fa") as? String)?.trim()
        require(!name.isNullOrBlank() && name.length<=200)
        fun value(vararg keys:String):Double{
            val n=requireNotNull(number(field(*keys).toString()))
            return n*100
        }
        // One unit is the entire described portion. Food stores values per 100 units.
        Food(name,listOf(value("calories","calories_kcal"),value("protein","protein_g"),
            value("carbs","carbohydrates","carbohydrates_g"),value("fat","fat_g"),value("fiber","fiber_g")),
            unit="وعده",baseUnit="وعده")
    }
}
