package com.bontecou.whereday

import android.content.Intent
import androidx.lifecycle.lifecycleScope
import com.bontecou.whereday.data.PointRow
import com.bontecou.whereday.data.VisitRow
import com.bontecou.whereday.domain.*
import com.bontecou.whereday.platform.AppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** QA-only (mapQa): replaces this disposable package's journal with a synthetic last month for the Month recap: nights at Home,
 *  workdays at an office, three unnamed stops, a place with a very long name, all in San Francisco, and two days in Vancouver (network lookups off). */
class DemoMonthRecapActivity:androidx.activity.ComponentActivity() {
    override fun onCreate(state:android.os.Bundle?) {
        super.onCreate(state)
        check(packageName.endsWith(".mapqa")) {"Demo data is for the disposable QA package only"}
        val graph=AppGraph.from(this)
        lifecycleScope.launch {
            // While the startup check runs, clear() only returns that check, and an earlier run's city names would stay.
            graph.journalClear.awaitReady()
            graph.journalClear.clear().join()
            withContext(Dispatchers.IO) {seed(graph)}
            graph.preferences.update {it.copy(onboarded=true,accessGateCleared=true,networkGeocoding=false,inferredEnabled=false,metric=true)}
            startActivity(Intent(this@DemoMonthRecapActivity,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            finish()
        }
    }
    private suspend fun seed(graph:AppGraph) {
        val zone=ZoneId.systemDefault();val month=YearMonth.now(zone).minusMonths(1)
        val home=Coordinate(37.7449,-122.4156);val office=Coordinate(37.7599,-122.4148);val garden=Coordinate(37.7596,-122.4269)
        fun at(day:LocalDate,hour:Int)=day.atTime(hour,0).atZone(zone).toInstant()
        var serial=0
        suspend fun stay(name:String?,coordinate:Coordinate,day:LocalDate,from:Int,until:Int,nights:Long=0,country:String="US") =
            graph.history.dao.put(VisitRow(Visit("demo-recap-${serial++}",coordinate,at(day,from),at(day.plusDays(nights),until),name=name,
                source=VisitSource.automatic,confirmation=Confirmation.confirmed,countryCode=country,timeZone=zone.id)))
        for(n in 1..20) {
            val day=month.atDay(n)
            stay("Home",home,day,19,8,nights=1)
            if(n%3!=0) stay("Mission Office",office,day,9,17)
            else stay("The Neighborhood Community Garden and Reading Room on Dolores Street",garden,day,10,16)
            (0..6).forEach {graph.history.dao.put(PointRow(TrackPoint("demo-recap-point-$n-$it",Coordinate(37.7449+it*0.0025*(1+n%4),-122.4156),at(day,8).plusSeconds(it*300L),10.0),null))}
        }
        for(n in 21..23) stay(null,Coordinate(37.74+(n-20)*0.01,-122.45),month.atDay(n),12,13)
        for(n in 25..26) stay("Hotel",Coordinate(49.2827,-123.1207),month.atDay(n),15,22,country="CA")
    }
}
