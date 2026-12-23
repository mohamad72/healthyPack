package com.healthypack

fun main(){
    val one=java.io.File("HealthyPack-meal-example.json").readText()
    val meal=parseMealText(one).single()
    check(meal.quantity==250.0 && meal.food.baseUnit=="گرم")
    check(meal.totals==listOf(420.0,24.0,45.0,16.0,4.0))
    check(meal.food.portion(125.0)[0]==210.0)
    check(parseMealText("```json\n$one\n```").single()==meal)
    val piece=parseMealText(one.replace("250","\"۱٫۵\"").replace("گرم","عدد")).single()
    check(piece.food.portion(1.0)[0]==280.0)
    check(readCustomFood(piece.food.customRecord())==piece.food)
    check(readCustomFood("نان|1,2,3,4,5").unit=="گرم")
    check(parseMealText(mealPrompt.substringAfter('\n')).single()==meal)
    val known=listOf(CatalogItem(listOf(meal.food.name),listOf(foods.first())))
    check(newFoods(listOf(meal),known).isEmpty())
    check(newFoods(listOf(piece,piece),emptyList()).size==1)
    listOf("[]","{}",one.replace("250","0"),one.replace("420","-1"),one.replace("fiber","other"),one.replace("unit","other")).forEach{
        check(runCatching{parseMealText(it)}.isFailure)
    }
}
