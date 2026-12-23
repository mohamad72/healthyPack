package com.healthypack
import java.io.File
fun main(args:Array<String>){
    check(isScaleHeader("\"date\",\"Weight\",\"Body fat (%)\""))
    check(isScaleHeader("\uFEFF\"date\",\"Weight\",\"Body Fat(%)\""))
    check(!isScaleHeader("date,Weight,Muscle (%)"))
    val stamps=mutableSetOf<String>()
    args.forEach{path->
        val lines=File(path).readLines().filter{it.isNotBlank()}
        check(isScaleHeader(lines.first()))
        lines.drop(1).forEach{scale(it);stamps.add(it.substringBefore(','))}
        println(lines.size-1)
    }
    println("Distinct timestamps: "+stamps.size)
}
