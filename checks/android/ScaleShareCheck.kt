package com.healthypack

import android.content.ClipData
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

// Compile with ScaleShare.kt and android.jar. At runtime put layoutlib.jar before android.jar.
private fun shareFilters():List<IntentFilter>{
    val manifest=DocumentBuilderFactory.newInstance().newDocumentBuilder().parse("app/src/main/AndroidManifest.xml")
    val activities=manifest.getElementsByTagName("activity")
    val main=(0 until activities.length).map{activities.item(it) as Element}.single{
        it.getAttribute("android:name")==".MainActivity" && it.getAttribute("android:exported")=="true"
    }
    val nodes=main.getElementsByTagName("intent-filter")
    return List(nodes.length){i->
        val children=nodes.item(i).childNodes
        IntentFilter().apply{
            for(j in 0 until children.length){
                val node=children.item(j) as? Element?:continue
                when(node.tagName){
                    "action" -> addAction(node.getAttribute("android:name"))
                    "category" -> addCategory(node.getAttribute("android:name"))
                    "data" -> {
                        if(node.hasAttribute("android:mimeType"))addDataType(node.getAttribute("android:mimeType"))
                        if(node.hasAttribute("android:scheme"))addDataScheme(node.getAttribute("android:scheme"))
                    }
                }
            }
        }
    }
}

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
    val multi=Intent(Intent.ACTION_SEND_MULTIPLE).setType("text/csv")
    val one=Intent(multi).putParcelableArrayListExtra(Intent.EXTRA_STREAM,arrayListOf(file))
    check(one.isNewScaleShare()){"Ignored a single CSV delivered via SEND_MULTIPLE"}
    check(one.sharedScaleUri()==file){"Missing the CSV in the stream list"}
    check(Intent(send).putParcelableArrayListExtra(Intent.EXTRA_STREAM,arrayListOf(file)).sharedScaleUri()==file)
    check(Intent(multi).putExtra(Intent.EXTRA_STREAM,file).sharedScaleUri()==file)
    check(!Intent(one).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY).isNewScaleShare())
    check(Intent(multi).apply{clipData=clip}.sharedScaleUri()==file)
    val two=Intent(multi).putParcelableArrayListExtra(Intent.EXTRA_STREAM,arrayListOf(file,Uri.parse("content://files/b.csv")))
    check(two.apply{clipData=clip}.sharedScaleUri()==null){"A batch must not silently import just one file"}
    for(path in listOf("file:///report.csv","https://example.org/report.csv","content:///report.csv")){
        check(Intent(send).putExtra(Intent.EXTRA_STREAM,Uri.parse(path)).sharedScaleUri()==null)
    }

    val csv="date,weight,body fat (%)\n01-01-2026 10:05:00,75kg,22%"
    check(readSharedScale(csv.byteInputStream()).bufferedReader().use{it.readText()}==csv)
    check(runCatching{readSharedScale(ByteArray(8_000_001).inputStream())}.exceptionOrNull() is SharedScaleTooLarge)

    val filters=shareFilters()
    for(action in listOf(Intent.ACTION_SEND,Intent.ACTION_SEND_MULTIPLE)){
        fun listed(type:String?,data:Uri?=null)=filters.any{
            it.match(action,type,data?.scheme,data,setOf(Intent.CATEGORY_DEFAULT),"ScaleShareCheck")>=0
        }
        for(type in listOf("text/csv","application/csv","application/octet-stream","text/csv;charset=UTF-8",
                "application/excel","application/x-comma-separated-values","application/vnd.ms-excel","file/*","*/*",null)){
            check(listed(type)){"HealthyPack absent from share sheet for $action and $type"}
        }
        check(listed(null,file)){"Missing content URI with no type for $action"}
        check(!listed("image/jpeg") && !listed("video/mp4") && !listed("application/pdf") && !listed("application/json"))
    }
}
