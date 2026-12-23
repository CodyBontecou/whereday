package com.bontecou.whereday

import androidx.lifecycle.lifecycleScope
import com.bontecou.whereday.data.*
import com.bontecou.whereday.domain.*
import com.bontecou.whereday.platform.AppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

/** QA-only (mapQa): replaces this disposable package's journal with one synthetic outing today, marks onboarding done and
 *  opens the app. The outing id is `demo-outing-<kind>`. Subclasses fix the kind, units and font scale (argent e2e tests
 *  cannot pass extras): `moving` is a 20-minute walk north with a steady climb, `stationary` is ten minutes at one spot
 *  with no altitude, `long` is 3,000 fixes one second apart (above the 2,500-point display sample). */
open class DemoOutingMetricsActivity:androidx.activity.ComponentActivity() {
    protected open val kind:String get()="moving"
    protected open val metric:Boolean get()=true
    protected open val fontScale:Float get()=1f
    override fun onCreate(state:android.os.Bundle?) {
        super.onCreate(state)
        check(packageName.endsWith(".mapqa")) {"Demo data is for the disposable QA package only"}
        getSharedPreferences("qa-display",MODE_PRIVATE).edit().putFloat("font_scale",if(fontScale==1f) 0f else fontScale).commit()
        val graph=AppGraph.from(this)
        lifecycleScope.launch {
            graph.journalClear.clear().join()
            withContext(Dispatchers.IO) {seed(graph)}
            graph.preferences.update {it.copy(onboarded=true,accessGateCleared=true,networkGeocoding=false,inferredEnabled=false,metric=metric,map=MapLayerSettings(online=false))}
            startActivity(android.content.Intent(this@DemoOutingMetricsActivity,MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK))
            finish()
        }
    }
    private suspend fun seed(graph:AppGraph) {
        val dao=graph.history.dao
        val id="demo-outing-$kind"
        // Points of an earlier demo outing must not leak into this one's time window.
        listOf("moving","stationary","long").forEach {dao.deleteSessionPoints("demo-outing-$it")}
        val count=when(kind) {"stationary"->11;"long"->3000;else->41}
        val step=when(kind) {"stationary"->60L;"long"->1L;else->30L}
        val latStep=if(kind=="long") 0.00001 else 0.0006
        val start=Instant.now().minusSeconds(step*count+60)
        dao.put(SessionRow(RecordingSession(id,start,start.plusSeconds(step*(count-1)),name=when(kind) {"stationary"->"Stationary check";"long"->"Long walk";else->"Hill walk"})))
        dao.putPoints((0 until count).map {i->
            PointRow(TrackPoint("$id-$i",Coordinate(if(kind=="stationary") 37.76 else 37.76+i*latStep,-122.42),start.plusSeconds(step*i),5.0,altitude=if(kind=="stationary") null else 20.0+i*0.02*(if(kind=="long") 1.0 else 75.0)),id)
        })
    }
}
/** QA-only: the moving outing in miles and feet at a 1.5x font scale. */
class DemoOutingMetricsImperialLargeActivity:DemoOutingMetricsActivity() {
    override val metric:Boolean get()=false
    override val fontScale:Float get()=1.5f
}
/** QA-only: the stationary outing (no altitude, no movement). */
class DemoOutingStationaryActivity:DemoOutingMetricsActivity() {override val kind:String get()="stationary"}
/** QA-only: the 3,000-fix outing. */
class DemoOutingLongActivity:DemoOutingMetricsActivity() {override val kind:String get()="long"}
