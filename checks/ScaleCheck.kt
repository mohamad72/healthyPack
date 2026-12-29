package com.healthypack
import java.io.File
fun main(args:Array<String>){
    check(isScaleHeader("\"date\",\"Weight\",\"Body fat (%)\""))
    check(isScaleHeader("\uFEFF\"date\",\"Weight\",\"Body Fat(%)\""))
    check(!isScaleHeader("date,Weight,Muscle (%)"))
    val partial="\"07-01-2026 08:21:06\",\"64.7kg\",\"- -\""
    check(scale(partial).let{it.kg==64.7 && it.fat==null})
    check(scale(partial.replace("- -","0%")).fat==0.0)
    for(bad in listOf("incorrect","101%","-5%")){
        check(runCatching{scale(partial.replace("- -",bad))}.isFailure)
    }
    val stamps=mutableSetOf<String>()
    args.forEach{path->
        val lines=File(path).readLines().filter{it.isNotBlank()}
        check(isScaleHeader(lines.first()))
        lines.drop(1).forEach{scale(it);stamps.add(it.substringBefore(','))}
        println(lines.size-1)
    }
    println("Distinct timestamps: "+stamps.size)
}
