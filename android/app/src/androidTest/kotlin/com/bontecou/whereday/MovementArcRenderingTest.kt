package com.bontecou.whereday

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.bontecou.whereday.data.MapLayerSettings
import com.bontecou.whereday.domain.*
import org.junit.*
import org.junit.Assert.*
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.*
import java.time.Instant
import java.util.concurrent.atomic.AtomicReference

/** The day map draws each movement as an origin-to-destination arc; Full routes brings back the recorded GPS route. */
class MovementArcRenderingTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    private val day=Instant.parse("2026-10-27T00:00:00Z")
    private fun at(hour:Int,minute:Int=0)=day.plusSeconds(hour*3600L+minute*60L)
    private val home=Coordinate(48.850,2.290)
    private val work=Coordinate(48.860,2.320)
    /** The recorded route detours far north of the straight line between the two stays. */
    private val detour=Coordinate(48.885,2.270)
    private val visits=listOf(
        Visit("home",home,at(7),at(9),name="Home"),
        Visit("work",work,at(10),null,name="Work"))
    /** Fixes under ten minutes apart, so the recorded route is one continuous line. */
    private val points=listOf(
        TrackPoint("p0",home,at(8,55),5.0),TrackPoint("p1",Coordinate(48.867,2.280),at(9,3),5.0),TrackPoint("p2",detour,at(9,11),5.0),
        TrackPoint("p3",Coordinate(48.880,2.290),at(9,19),5.0),TrackPoint("p4",Coordinate(48.870,2.300),at(9,27),5.0),
        TrackPoint("p5",Coordinate(48.864,2.310),at(9,35),5.0),TrackPoint("p6",work,at(10,0),5.0))
    @Before fun guard() {check(InstrumentationRegistry.getInstrumentation().targetContext.packageName=="com.bontecou.whereday.mapqa")}
    private fun View.mapView():MapView?=if(this is MapView) this else if(this is ViewGroup) (0 until childCount).firstNotNullOfOrNull {getChildAt(it).mapView()} else null
    private fun map():Pair<MapLibreMap,MapView> {
        val result=AtomicReference<MapLibreMap>()
        val view=compose.runOnIdle {checkNotNull(compose.activity.window.decorView.mapView())}
        compose.runOnIdle {view.getMapAsync {result.set(it)}}
        compose.waitUntil(10000) {compose.runOnIdle {result.get()?.style?.isFullyLoaded==true}}
        compose.awaitNativeMapFrame(view,result.get())
        return result.get() to view
    }
    /** Day-map lines drawn within a few pixels of [coordinate]. */
    private fun lineAt(map:MapLibreMap,coordinate:Coordinate)=compose.runOnIdle {
        val p=map.projection.toScreenLocation(LatLng(coordinate.latitude,coordinate.longitude))
        map.queryRenderedFeatures(android.graphics.RectF(p.x-6,p.y-6,p.x+6,p.y+6),"home-lines").size
    }
    @Test fun aDayWithMovementsDrawsArcsByDefaultAndFullRoutesRestoresTheRecordedRoute() {
        var settings by mutableStateOf(MapLayerSettings(online=false))
        compose.setContent {
            MaterialTheme {
                JournalMap(points,visits,home=MapHomeOptions(JournalMapController(),settings,PaddingValues(),MapHomeMode.Day(at(12),false)),fullBleed=true)
            }
        }
        val (map,view)=map()
        val arc=MovementArc.coordinates(home,work)
        // Default: the arc's midpoint carries a line and the recorded detour does not.
        compose.waitUntil(10000) {compose.runOnIdle {map.queryRenderedFeatures(android.graphics.RectF(0f,0f,view.width.toFloat(),view.height.toFloat()),"home-lines").isNotEmpty()}}
        val p=compose.runOnIdle {map.projection.toScreenLocation(LatLng(arc[12].latitude,arc[12].longitude))}
        assertTrue("arc midpoint at ${p.x},${p.y} in ${view.width}x${view.height}",lineAt(map,arc[12])>0)
        assertEquals(0,lineAt(map,detour))
        assertTrue(compose.runOnIdle {map.queryRenderedFeatures(android.graphics.RectF(0f,0f,view.width.toFloat(),view.height.toFloat()),"home-lines").isNotEmpty()})
        compose.runOnIdle {settings=settings.copy(fullRoutes=true)}
        compose.waitUntil(10000) {lineAt(map,detour)>0}
        assertEquals(0,lineAt(map,arc[12]))
        compose.runOnIdle {settings=settings.copy(fullRoutes=false)}
        compose.waitUntil(10000) {lineAt(map,arc[12])>0 && lineAt(map,detour)==0}
    }
}
