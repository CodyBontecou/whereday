package com.bontecou.whereday.platform

import android.content.Context
import com.bontecou.whereday.domain.HistoryRange
import com.bontecou.whereday.domain.PhotoFix
import kotlinx.coroutines.CancellationException

/**
 * Geotagged photos taken in a window, for "Suggested from photos". Reads MediaStore through the existing library and
 * metadata readers: original EXIF locations need ACCESS_MEDIA_LOCATION, and photos that cannot be read are skipped.
 */
class AndroidPhotoVisitFixes internal constructor(
    private val references:suspend (HistoryRange,suspend (String)->Unit)->Unit,
    private val metadata:suspend (String)->com.bontecou.whereday.domain.PhotoAssetMetadata
) {
    constructor(context:Context):this(AndroidPhotoLibrary(context).let {library->{range,consume->library.references(range,consume)}},AndroidPhotoSource(context)::metadata)
    suspend fun fixes(range:HistoryRange):List<PhotoFix> {
        val result=ArrayList<PhotoFix>()
        references(range) {reference->
            val asset=try {metadata(reference)} catch(e:CancellationException) {throw e} catch(_:Exception) {null}
            val time=asset?.takenAt;val gps=asset?.gps
            if(time!=null && gps!=null && range.contains(time)) result+=PhotoFix(time,gps)
        }
        return result
    }
}
