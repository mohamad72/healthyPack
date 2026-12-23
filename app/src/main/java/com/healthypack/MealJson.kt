package com.healthypack

import org.json.JSONArray
import org.json.JSONObject

const val mealPrompt = """پاسخ نهایی را فقط داخل یک بلوک کد با برچسب json و سه بک‌تیک در ابتدا و انتها بده تا با دکمهٔ کپی بردارم. بیرون بلوک هیچ توضیحی ننویس. برای هر غذای مصرف‌شده یک ردیف طبق نمونه بساز. quantity مقدار واقعی خورده‌شده و unit واحد فارسی مانند گرم، میلی‌لیتر یا عدد است. اگر مقدار مشخص نیست ابتدا سؤال بپرس. کالری به کیلوکالری و پروتئین، کربوهیدرات، چربی و فیبر به گرم برای کل مقدار مصرف‌شده باشند، نه برای هر ۱۰۰ گرم. اعداد را بدون واحد بنویس. جمع کل یا مواد تشکیل‌دهندهٔ یک غذای ثبت‌شده را دوباره اضافه نکن. نمونه فقط برای قالب است.
{"items":[{"name":"ساندویچ مرغ با نان سبوس‌دار","quantity":250,"unit":"گرم","calories":420,"protein":24,"carbs":45,"fat":16,"fiber":4}]}"""

data class MealPortion(val food:Food,val quantity:Double){
    val totals=food.portion(quantity)
}

fun Food.customRecord()=name+"|"+values.joinToString(",")+"|"+baseUnit

fun readCustomFood(line:String):Food{
    val parts=line.split('|')
    require(parts.size in 2..3 && parts.first().isNotBlank())
    val unit=parts.getOrElse(2){"گرم"}
    val values=parts[1].split(',').map{it.toDouble()}
    require(unit.isNotBlank() && values.size==5 && values.all{it.isFinite() && it>=0})
    return Food(parts[0],values,unit=unit,baseUnit=unit)
}

fun newFoods(meals:List<MealPortion>,catalog:List<CatalogItem>):List<Food>{
    fun key(name:String)=name.lowercase().replace('ي','ی').replace('ك','ک')
        .filterNot{it.isWhitespace() || it=='‌'}
    val known=catalog.flatMap{it.aliases+it.options.first().name}.map(::key).toMutableSet()
    return meals.map{it.food}.filter{known.add(key(it.name))}
}

fun parseMealText(input:String):List<MealPortion>{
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
        require(!name.isNullOrBlank() && name.length<=200 && '|' !in name)
        val legacy=!row.has("quantity") && !row.has("amount") && !row.has("unit")
        val qty=if(legacy)1.0 else requireNotNull(number(field("quantity","amount").toString()))
        require(qty>=0.01)
        val unit=if(legacy)"وعده" else when(val u=row.getString("unit").trim()){
            "g","گرم"->"گرم"
            "ml","میلی لیتر","میلی‌لیتر"->"میلی‌لیتر"
            "piece","عدد"->"عدد"
            else->u
        }
        require(unit.isNotBlank() && unit!="null" && unit.length<=40 && '|' !in unit)
        fun value(vararg keys:String):Double{
            val n=requireNotNull(number(field(*keys).toString()))
            return n*100/qty
        }
        MealPortion(Food(name,listOf(value("calories","calories_kcal"),value("protein","protein_g"),
            value("carbs","carbohydrates","carbohydrates_g"),value("fat","fat_g"),value("fiber","fiber_g")),
            unit=unit,baseUnit=unit),qty)
    }
}
