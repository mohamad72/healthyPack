package com.healthypack

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import java.io.InputStream

internal fun Intent.isNewScaleShare() =
    action==Intent.ACTION_SEND && flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY==0

internal fun Intent.sharedScaleUri():Uri? = runCatching {
    val file=getParcelableExtra(Intent.EXTRA_STREAM,Uri::class.java)
        ?:clipData?.takeIf{it.itemCount==1}?.getItemAt(0)?.uri
        ?:data
    file?.takeIf{it.scheme==ContentResolver.SCHEME_CONTENT && !it.authority.isNullOrBlank()}
}.getOrNull()

internal class SharedScaleTooLarge:Exception()

internal fun readSharedScale(input:InputStream):InputStream {
    val limit=8_000_000
    val bytes=input.readNBytes(limit+1)
    if(bytes.size>limit)throw SharedScaleTooLarge()
    return bytes.inputStream()
}
