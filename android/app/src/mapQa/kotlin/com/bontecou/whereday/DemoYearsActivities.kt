package com.bontecou.whereday

import androidx.lifecycle.lifecycleScope
import com.bontecou.whereday.data.*
import com.bontecou.whereday.domain.*
import com.bontecou.whereday.platform.AppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant

/** QA-only (mapQa): replaces this disposable package's journal with five years of synthetic history, 9,125 visits and
 *  109,500 points like iOS's `--debug-import-file=device-years`, then opens the app. Relaunch it to time a real start. */
abstract class DemoYearsActivity(private val source:VisitSource,private val names:List<String?>):androidx.activity.ComponentActivity() {
    override fun onCreate(state:android.os.Bundle?) {
        super.onCreate(state)
        check(packageName.endsWith(".mapqa")) {"Demo data is for the disposable QA package only"}
        val graph=AppGraph.from(this)
        lifecycleScope.launch {
            // A clear asked for while the last receipt is still being checked is ignored, so wait for that first.
            graph.journalClear.state.first {!it.busy}
            graph.journalClear.clear().join()
            withContext(Dispatchers.IO) {seed(graph)}
            graph.preferences.update {it.copy(onboarded=true,accessGateCleared=true,networkGeocoding=false,inferredEnabled=false)}
            startActivity(android.content.Intent(this@DemoYearsActivity,MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK))
            finish()
        }
    }

    private suspend fun seed(graph:AppGraph) {
        val dao=graph.history.dao
        val start=Instant.now().minus(Duration.ofDays(DAYS+1L))
        for(day in 0 until DAYS) {
            val morning=start.plus(Duration.ofDays(day.toLong()))
            // Five one-hour stops a day, three hours and over a kilometre apart, so none of them are duplicates.
            dao.restoreVisits((0 until 5).map {stop->
                val arrived=morning.plus(Duration.ofHours(stop*3L))
                VisitRow(Visit("years-visit-$day-$stop",at(stop),arrived,arrived.plus(Duration.ofHours(1)),name=names[stop],source=source))
            })
            dao.restorePoints((0 until 60).map {n->PointRow(TrackPoint("years-point-$day-$n",at(n/12),morning.plus(Duration.ofMinutes(n*15L)),10.0),null)})
        }
    }
    private fun at(stop:Int)=Coordinate(37.70+stop*0.02,-122.45+stop*0.01)
    private companion object {const val DAYS=1825}
}
/** Five years brought in from a file, with place names: launch must skip these when merging duplicate stops. */
class DemoYearsImportedActivity:DemoYearsActivity(VisitSource.imported,listOf("Home","Cafe","Office","Gym","Market"))
/** Five years the phone recorded itself (or restored from a backup), never named: every stop is a merge candidate, and
 *  All draws each one as a place of its own. */
class DemoYearsRecordedActivity:DemoYearsActivity(VisitSource.automatic,List(5) {null})
