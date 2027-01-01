package com.healthypack

import android.content.ClipData
import android.content.Intent
import android.net.Uri

// Compile with ScaleShare.kt and android.jar, then run with Android Studio's layoutlib.jar.
fun main(){
    val file=Uri.parse("content://example.files/report.csv")
    val send=Intent(Intent.ACTION_SEND).setType("text/csv")
    check(send.isNewScaleShare())
    check(!Intent(Intent.ACTION_MAIN).isNewScaleShare())
    check(!Intent(send).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY).isNewScaleShare())

    check(Intent(send).putExtra(Intent.EXTRA_STREAM,file).sharedScaleUri()==file)
    check(Intent(send).setDataAndType(file,"application/csv").sharedScaleUri()==file)
    val clip=ClipData.newRawUri("scale",file)
    check(Intent(send).apply{clipData=clip}.sharedScaleUri()==file)
    check(Intent(send).putExtra(Intent.EXTRA_TEXT,"some text").sharedScaleUri()==null)
    for(path in listOf("file:///report.csv","https://example.org/report.csv","content:///report.csv")){
        check(Intent(send).putExtra(Intent.EXTRA_STREAM,Uri.parse(path)).sharedScaleUri()==null)
    }

    val csv="date,weight,body fat (%)\n01-01-2026 10:05:00,75kg,22%"
    check(readSharedScale(csv.byteInputStream()).bufferedReader().use{it.readText()}==csv)
    check(runCatching{readSharedScale(ByteArray(8_000_001).inputStream())}.exceptionOrNull() is SharedScaleTooLarge)
}
