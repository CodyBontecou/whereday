package com.bontecou.whereday

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Android counterpart of iOS VisitMapOpener: sends a visit's coordinate and name to whichever maps app handles geo: links. */
internal object VisitMapOpener {
    /** Set only by the mapQa DemoNoMapsActivity so e2e tests can exercise the no-maps-app path on any emulator image. */
    @Volatile var simulateNoMapsApp=false
    fun uri(latitude:Double,longitude:Double,name:String):Uri {
        val point="$latitude,$longitude"
        val label=name.trim()
        // Uri.encode leaves parentheses alone, but they delimit the label in a geo: query.
        val encoded=Uri.encode(label).replace("(","%28").replace(")","%29")
        return Uri.parse("geo:$point?q=$point"+if(label.isEmpty()) "" else "($encoded)")
    }
    fun intent(latitude:Double,longitude:Double,name:String)=Intent(Intent.ACTION_VIEW,uri(latitude,longitude,name))
    /** False when no installed app can show the location. */
    fun launch(context:Context,intent:Intent):Boolean=if(simulateNoMapsApp) false else try {
        context.startActivity(if(context is android.app.Activity) intent else intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));true
    } catch(_:ActivityNotFoundException) {false}
}
