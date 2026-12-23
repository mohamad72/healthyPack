package com.healthypack
fun main(args:Array<String>){
    val text=java.io.File(args.single()).readText()
    val items=parseCatalog(text)
    check(items.size==329 && items.sumOf{it.options.size}==495)
    val apple=items.first().options
    check(apple.first().portion(2.0)==listOf(190.0,1.0,50.2,0.6,8.8))
    check(kotlin.math.abs(apple.last().portion(182.0)[0]-95)<0.001)
    check(runCatching{parseCatalog(text.take(100))}.isFailure)
}
