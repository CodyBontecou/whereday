package com.bontecou.whereday

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.bontecou.whereday.data.PhotoAssetRow
import com.bontecou.whereday.data.PhotoRow
import com.bontecou.whereday.domain.Coordinate
import com.bontecou.whereday.domain.HistoryRange
import com.bontecou.whereday.platform.AppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant

/** QA-only (mapQa): seeds synthetic geotagged photo rows (seven photos at three far-apart places, the last place's three
 *  fixes a few metres apart), builds the real photo place archive over them and shows what it indexed. Photo library access
 *  and the Photos validation gate are not involved, so no real photo is read. Replaces this disposable package's journal. */
class DemoPhotoArchiveActivity:ComponentActivity() {
    override fun onCreate(state:android.os.Bundle?) {
        super.onCreate(state)
        check(packageName.endsWith(".mapqa")) {"Demo data is for the disposable QA package only"}
        val graph=AppGraph.from(this)
        setContent {
            var result by remember {mutableStateOf("Building photo places…")}
            LaunchedEffect(Unit) {
                result=try {
                    graph.journalClear.clear().join()
                    withContext(Dispatchers.IO) {seed(graph)}
                    val directory=graph.photoPlaces.prepare(HistoryRange(Instant.parse("2026-01-01T00:00:00Z"),Instant.parse("2026-12-31T00:00:00Z")))
                    try {
                        val counts=directory.counts()
                        val places=directory.places(0,50)
                        val first=places.first().let {directory.photos(it.id,0,50).size}
                        "photos=${counts.photos} places=${counts.places} sizes=${places.map {it.photoCount}.sorted().joinToString(",")} listed=$first"
                    } finally {directory.close()}
                } catch(error:Exception) {"failed: ${error::class.java.simpleName}"}
            }
            Surface(Modifier.fillMaxSize().semantics {testTagsAsResourceId=true}) {
                Text(result,Modifier.safeDrawingPadding().padding(24.dp).testTag("qa-photo-archive-result"))
            }
        }
    }

    private suspend fun seed(graph:AppGraph) {
        val base=Instant.parse("2026-06-01T12:00:00Z")
        val photos=listOf(
            Coordinate(37.7955,-122.3937),Coordinate(37.7955,-122.3937), // San Francisco
            Coordinate(40.7484,-73.9857),Coordinate(40.7484,-73.9857), // New York
            Coordinate(51.5007,-0.1246),Coordinate(51.50074,-0.12462),Coordinate(51.50066,-0.12458)) // London, within a few metres
        graph.database.writeTransaction {
            photos.forEachIndexed {index,coordinate->
                val uri="content://synthetic/qa-photo-archive/$index"
                val takenAt=base.plusSeconds(index*600L)
                graph.database.history().put(PhotoAssetRow(uri,takenAt,coordinate,true,true,Instant.EPOCH,null))
                graph.database.history().put(PhotoRow(uri,takenAt,coordinate,"photo_gps",Instant.EPOCH))
            }
        }
    }
}
