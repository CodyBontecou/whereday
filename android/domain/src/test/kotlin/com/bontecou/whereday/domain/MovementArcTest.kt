package com.bontecou.whereday.domain

import org.junit.Assert.*
import org.junit.Test

class MovementArcTest {
    @Test fun arcStartsAndEndsAtTheMovementEndpoints() {
        val a=Coordinate(37.0,-122.0);val b=Coordinate(37.5,-121.5)
        val arc=MovementArc.coordinates(a,b)
        assertEquals(25,arc.size);assertEquals(a,arc.first());assertEquals(b,arc.last())
        // It bows away from the straight line rather than following it.
        assertNotEquals(Coordinate((a.latitude+b.latitude)/2,(a.longitude+b.longitude)/2),arc[12])
    }
    @Test fun identicalEndpointsNeverProduceNaN() {
        val a=Coordinate(37.0,-122.0)
        val arc=MovementArc.coordinates(a,a)
        assertEquals(25,arc.size);assertTrue(arc.all {!it.latitude.isNaN() && !it.longitude.isNaN()})
    }
}
