package com.bontecou.whereday.domain

/** A gentle curve from where a movement began to where it ended; the map's default look for a movement (iOS MovementArc). */
object MovementArc {
    const val POINT_COUNT=25

    fun coordinates(origin:Coordinate,destination:Coordinate):List<Coordinate> {
        val dLat=destination.latitude-origin.latitude
        val dLon=destination.longitude-origin.longitude
        // Control point offset sideways by a fifth of the span; identical endpoints give a zero offset, never NaN.
        val controlLat=(origin.latitude+destination.latitude)/2+dLon*0.2
        val controlLon=(origin.longitude+destination.longitude)/2-dLat*0.2
        return List(POINT_COUNT) {i->
            when(i) {
                0->origin
                POINT_COUNT-1->destination
                else->{
                    val t=i.toDouble()/(POINT_COUNT-1)
                    val a=(1-t)*(1-t);val b=2*(1-t)*t;val c=t*t
                    Coordinate(a*origin.latitude+b*controlLat+c*destination.latitude,a*origin.longitude+b*controlLon+c*destination.longitude)
                }
            }
        }
    }
}
