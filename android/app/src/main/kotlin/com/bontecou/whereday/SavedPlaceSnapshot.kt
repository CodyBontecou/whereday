package com.bontecou.whereday

import androidx.compose.runtime.saveable.listSaver
import com.bontecou.whereday.domain.Coordinate
import com.bontecou.whereday.domain.SavedPlace
import com.bontecou.whereday.domain.SavedPlaceKind

/** Preserve the exact reviewed row, including null versus empty address, for conflict checks. */
internal object SavedPlaceSnapshot {
    fun saved(place:SavedPlace):List<Any> = listOf(2,place.id,place.name,place.coordinate.latitude,place.coordinate.longitude,place.address!=null,place.address.orEmpty(),place.radius,place.kind?.wire.orEmpty(),place.notes!=null,place.notes.orEmpty())
    fun restored(values:List<Any>):SavedPlace? = runCatching {
        require(values.size==11 && values[0]==2)
        SavedPlace(values[1] as String,values[2] as String,Coordinate(values[3] as Double,values[4] as Double),if(values[5] as Boolean) values[6] as String else null,values[7] as Double,SavedPlaceKind.fromWire(values[8] as String),if(values[9] as Boolean) values[10] as String else null)
    }.getOrNull()
    val Saver=listSaver<SavedPlace?,Any>(save={it?.let(::saved).orEmpty()},restore=::restored)
}
