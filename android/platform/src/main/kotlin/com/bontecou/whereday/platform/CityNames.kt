package com.bontecou.whereday.platform

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import com.bontecou.whereday.domain.Coordinate
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.util.Locale
import kotlin.math.round

/** What [CityNames] remembers between launches: a cell's city, or when it last had none. */
interface CityStore {
    fun city(cell:String):String?
    fun missedAt(cell:String):Long?
    fun saveCity(cell:String,city:String)
    fun saveMiss(cell:String,at:Long)
    fun clear()
}

/** The iOS LocalityResolver, ported: cities for the month recap's count, looked up once per ~1 km cell and kept on the device.
 *  Lookups need the network geocoding setting, are at least [intervalMillis] apart and run only while a caller waits in
 *  [resolve]. A cell without a city is retried after a day. */
class CityNames(private val store:CityStore,private val allowed:suspend ()->Boolean,private val lookup:suspend (Coordinate)->String?,
    private val intervalMillis:Long=1500,private val clockMillis:()->Long=System::currentTimeMillis) {
    private val mutable=MutableStateFlow(0)
    /** Changes whenever a city is added, so a count can be recomputed. */
    val revision=mutable.asStateFlow()
    private val lock=Any()
    private var generation=0

    /** The remembered city, if it has been looked up; never uses the network. */
    fun city(coordinate:Coordinate):String?=store.city(cell(coordinate))

    /** Looks up the cells that have no city yet, in order. Offline, it stops quietly; the next call retries. */
    suspend fun resolve(coordinates:List<Coordinate>) {
        val started=synchronized(lock) {generation}
        // A journal clear during a lookup must not get its result written back.
        fun save(write:()->Unit)=synchronized(lock) {if(generation==started) write()}
        val retryBefore=clockMillis()-86_400_000
        val due=coordinates.distinctBy(::cell).filter {store.city(cell(it))==null && (store.missedAt(cell(it)) ?: Long.MIN_VALUE)<=retryBefore}
        for((index,coordinate) in due.withIndex()) {
            if(index>0) delay(intervalMillis)
            if(!allowed() || synchronized(lock) {generation!=started}) return
            val city=try {lookup(coordinate)?.trim()?.takeIf {it.isNotEmpty()}}
                catch(_:IOException) {return}
            save {
                if(city==null) store.saveMiss(cell(coordinate),clockMillis())
                else {store.saveCity(cell(coordinate),city);mutable.value++}
            }
        }
    }

    fun clear() {synchronized(lock) {generation++;store.clear();mutable.value++}}

    companion object {
        internal fun cell(coordinate:Coordinate)="${round(coordinate.latitude*100).toLong()},${round(coordinate.longitude*100).toLong()}"
        fun system(context:Context,allowed:suspend ()->Boolean)=CityNames(PreferencesCityStore(context),allowed,SystemCityLookup(context)::city)
    }
}

private class PreferencesCityStore(context:Context):CityStore {
    private val preferences by lazy {context.applicationContext.getSharedPreferences("city_names",Context.MODE_PRIVATE)}
    override fun city(cell:String)=preferences.getString("city:$cell",null)
    override fun missedAt(cell:String)=preferences.getLong("miss:$cell",Long.MIN_VALUE).takeIf {it!=Long.MIN_VALUE}
    override fun saveCity(cell:String,city:String) {preferences.edit().putString("city:$cell",city).remove("miss:$cell").apply()}
    override fun saveMiss(cell:String,at:Long) {preferences.edit().putLong("miss:$cell",at).apply()}
    override fun clear() {preferences.edit().clear().commit()}
}

/** One language for every lookup: names are only counted, and a mix of languages would count one city twice. */
private class SystemCityLookup(context:Context) {
    private val geocoder=Geocoder(context.applicationContext,Locale.ENGLISH)
    suspend fun city(coordinate:Coordinate):String? {
        if(!Geocoder.isPresent()) throw IOException("No geocoder is available")
        val address=(withTimeoutOrNull(15_000) {addresses(coordinate)} ?: throw IOException("The geocoder timed out")).firstOrNull() ?: return null
        return listOf(address.locality,address.subAdminArea,address.adminArea).firstOrNull {!it.isNullOrBlank()}
    }
    private suspend fun addresses(coordinate:Coordinate):List<Address> = if(Build.VERSION.SDK_INT>=33) {
        GeocoderRequests.shared.callback {complete,fail->
            geocoder.getFromLocation(coordinate.latitude,coordinate.longitude,1,object:Geocoder.GeocodeListener {
                override fun onGeocode(addresses:MutableList<Address>) {complete(addresses)}
                override fun onError(errorMessage:String?) {fail()}
            })
        }
    } else GeocoderRequests.shared.blocking {
        @Suppress("DEPRECATION")
        geocoder.getFromLocation(coordinate.latitude,coordinate.longitude,1).orEmpty()
    }
}
