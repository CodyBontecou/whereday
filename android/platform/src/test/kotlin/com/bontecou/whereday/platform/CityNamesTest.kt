package com.bontecou.whereday.platform

import com.bontecou.whereday.domain.Coordinate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class CityNamesTest {
    private class MemoryStore:CityStore {
        val cities=HashMap<String,String>();val misses=HashMap<String,Long>()
        override fun city(cell:String)=cities[cell]
        override fun missedAt(cell:String)=misses[cell]
        override fun saveCity(cell:String,city:String) {cities[cell]=city}
        override fun saveMiss(cell:String,at:Long) {misses[cell]=at}
        override fun clear() {cities.clear();misses.clear()}
    }
    private val store=MemoryStore()
    private val asked=ArrayList<Coordinate>()
    private var now=1_000_000_000L
    private var allowed=true
    private fun names(answer:suspend (Coordinate)->String?)=CityNames(store,{allowed},{asked+=it;answer(it)},intervalMillis=0,clockMillis={now})
    private val north=Coordinate(40.001,-74.001);private val sameCell=Coordinate(40.002,-74.002);private val south=Coordinate(10.0,-74.0)

    @Test fun oneLookupCoversACellAndIsRemembered()=runBlocking {
        val names=names {if(it.latitude>20) "North" else "South"}
        names.resolve(listOf(north,sameCell,south))
        assertEquals(listOf(north,south),asked)
        assertEquals("North",names.city(sameCell));assertEquals("South",names.city(south));assertEquals(2,names.revision.value)
        names.resolve(listOf(north,south));assertEquals(2,asked.size)
    }
    @Test fun nothingIsLookedUpWhenNetworkGeocodingIsOff()=runBlocking {
        allowed=false;val names=names {"North"}
        names.resolve(listOf(north));assertTrue(asked.isEmpty());assertNull(names.city(north))
    }
    @Test fun turningGeocodingOffStopsTheRemainingLookups()=runBlocking {
        val names=names {allowed=false;"North"}
        names.resolve(listOf(north,south));assertEquals(listOf(north),asked)
    }
    @Test fun aCellWithoutACityIsRetriedAfterADay()=runBlocking {
        val names=names {" "}
        names.resolve(listOf(north));now+=86_399_999;names.resolve(listOf(north));assertEquals(1,asked.size)
        now+=1;names.resolve(listOf(north));assertEquals(2,asked.size)
    }
    @Test fun offlineStopsWithoutRecordingAMiss()=runBlocking {
        val names=names {throw IOException("offline")}
        names.resolve(listOf(north,south));assertEquals(1,asked.size);assertTrue(store.misses.isEmpty())
    }
    @Test fun clearingDuringALookupKeepsTheCacheEmpty()=runBlocking {
        val answer=CompletableDeferred<String>();val names=names {answer.await()}
        val job=launch {names.resolve(listOf(north,south))}
        while(asked.isEmpty()) yield()
        names.clear();answer.complete("North");job.join()
        assertTrue(store.cities.isEmpty());assertEquals(1,asked.size)
    }
}
