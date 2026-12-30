package com.bontecou.whereday.platform

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.bontecou.whereday.domain.Coordinate
import com.bontecou.whereday.domain.StationaryPolicy
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Exit events from the resting geofence, delivered to the running recording service. */
object StationaryGeofenceEvents {
    private val mutable=MutableSharedFlow<Unit>(extraBufferCapacity=1)
    val exits:SharedFlow<Unit> get()=mutable.asSharedFlow()
    internal fun exited() {mutable.tryEmit(Unit)}
}

/** The 100 m exit geofence that wakes a resting recording. Registered only when background location is granted. */
class StationaryGeofence(private val context:Context) {
    private val client by lazy {LocationServices.getGeofencingClient(context)}
    private val pending by lazy {
        PendingIntent.getBroadcast(context,REQUEST,Intent(context,StationaryGeofenceReceiver::class.java).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or if(Build.VERSION.SDK_INT>=31) PendingIntent.FLAG_MUTABLE else 0)
    }
    private val permitted get()=ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_BACKGROUND_LOCATION)==PackageManager.PERMISSION_GRANTED

    /** Best effort: without the grant the low-power request alone wakes the recording. */
    fun register(center:Coordinate) {
        if(!permitted) return
        runCatching {
            val fence=Geofence.Builder().setRequestId(IDENTIFIER).setCircularRegion(center.latitude,center.longitude,StationaryPolicy.GEOFENCE_RADIUS_METERS)
                .setExpirationDuration(Geofence.NEVER_EXPIRE).setTransitionTypes(Geofence.GEOFENCE_TRANSITION_EXIT).build()
            client.addGeofences(GeofencingRequest.Builder().addGeofence(fence).build(),pending)
        }
    }
    fun remove() {runCatching {client.removeGeofences(pending)}}

    companion object {
        const val IDENTIFIER="whereday.stationary"
        private const val REQUEST=4107
    }
}

class StationaryGeofenceReceiver:BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        val event=GeofencingEvent.fromIntent(intent) ?: return
        if(!event.hasError() && event.geofenceTransition==Geofence.GEOFENCE_TRANSITION_EXIT) StationaryGeofenceEvents.exited()
    }
}
