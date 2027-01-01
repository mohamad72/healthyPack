package com.healthypack

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import java.io.InputStream

internal fun Intent.isNewScaleShare() =
    (action==Intent.ACTION_SEND || action==Intent.ACTION_SEND_MULTIPLE) &&
        flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY==0

internal fun Intent.sharedScaleUri():Uri? = runCatching {
    // One exported report can arrive as a one-item list. Never pick a file from a batch.
    val clip=clipData
    if(clip!=null && clip.itemCount>1)return null
    // Some exporters mix up the two actions. Try the expected payload shape first.
    fun single()=runCatching { getParcelableExtra(Intent.EXTRA_STREAM,Uri::class.java) }.getOrNull()
    fun listItem()=runCatching {
        getParcelableArrayListExtra(Intent.EXTRA_STREAM,Uri::class.java)
    }.getOrNull()?.single()
    val stream=if(action==Intent.ACTION_SEND_MULTIPLE)listItem()?:single() else single()?:listItem()
    val file=stream?:clip?.getItemAt(0)?.uri?:data
    file?.takeIf{it.scheme==ContentResolver.SCHEME_CONTENT && !it.authority.isNullOrBlank()}
}.getOrNull()

internal class SharedScaleTooLarge:Exception()

internal fun readSharedScale(input:InputStream):InputStream {
    val limit=8_000_000
    val bytes=input.readNBytes(limit+1)
    if(bytes.size>limit)throw SharedScaleTooLarge()
    return bytes.inputStream()
}
