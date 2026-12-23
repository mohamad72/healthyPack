package com.healthypack

fun main(){
    val one="""{"name":"ساندویچ","calories":420,"protein":24,"carbs":45,"fat":16,"fiber":4}"""
    val food=parseMealText(one).single()
    check(parseMealText(java.io.File("HealthyPack-meal-example.json").readText()).single().values==food.values)
    check(food.portion(1.0)==listOf(420.0,24.0,45.0,16.0,4.0))
    check(parseMealText("~~~json\n[$one,$one]\n~~~").size==2)
    check(parseMealText("""{"items":[$one]}""").single()==food)
    check(parseMealText(one.replace("420","\"۴۲۰٫۵\"")).single().portion(1.0)[0]==420.5)
    listOf("[]","{}",one.replace("420","-1"),one.replace("fiber","other"),"[$one,{}]").forEach{
        check(runCatching{parseMealText(it)}.isFailure)
    }
}
