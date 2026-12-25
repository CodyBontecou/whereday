package com.bontecou.whereday

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bontecou.whereday.domain.Coordinate
import com.bontecou.whereday.domain.Visit
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import com.bontecou.whereday.domain.*

@RunWith(AndroidJUnit4::class)
class VisitOpenInMapsTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    @Test fun uriEncodesNameAndParentheses() {
        assertEquals("geo:1.5,-2.5?q=1.5,-2.5(Caf%C3%A9%20%28Main%29%20%26%20Co)",VisitMapOpener.uri(1.5,-2.5,"Café (Main) & Co").toString())
        assertEquals("geo:1.5,-2.5?q=1.5,-2.5",VisitMapOpener.uri(1.5,-2.5,"  ").toString())
    }
    @Test fun visitEditorArrowFiresGeoViewIntent() {
        val graph=com.bontecou.whereday.platform.AppGraph.from(InstrumentationRegistry.getInstrumentation().targetContext)
        val visit=Visit("maps-visit",Coordinate(37.5,-122.25),java.time.Instant.parse("2026-01-01T10:00:00Z"),java.time.Instant.parse("2026-01-01T11:00:00Z"),"Blue Bottle")
        val sent=mutableListOf<Intent>()
        compose.setContent {MaterialTheme {VisitEditor(graph,visit,{},{_,_,_,_->},null,launchMaps={sent+=it;true})}}
        compose.onNodeWithContentDescription("Open visit in Maps").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(1,sent.size)
            assertEquals(Intent.ACTION_VIEW,sent[0].action)
            assertEquals("geo:37.5,-122.25?q=37.5,-122.25(Blue%20Bottle)",sent[0].data.toString())
        }
    }
    @Test fun noMapsAppShowsFallbackWithoutCrashing() {
        val graph=com.bontecou.whereday.platform.AppGraph.from(InstrumentationRegistry.getInstrumentation().targetContext)
        val visit=Visit("maps-visit-2",Coordinate(37.5,-122.25),java.time.Instant.parse("2026-01-01T10:00:00Z"),java.time.Instant.parse("2026-01-01T11:00:00Z"),"Blue Bottle")
        var attempts=0
        // Same path as VisitMapOpener.launch hitting ActivityNotFoundException: the opener reports false.
        compose.setContent {MaterialTheme {VisitEditor(graph,visit,{},{_,_,_,_->},null,launchMaps={attempts++;false})}}
        compose.onNodeWithContentDescription("Open visit in Maps").performClick()
        compose.runOnIdle {assertEquals(1,attempts)}
        compose.onNodeWithContentDescription("Open visit in Maps").assertIsDisplayed()
    }
    @Test fun openerReturnsFalseWhenNoActivityHandlesIntent() {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        assertFalse(VisitMapOpener.launch(ctx,Intent(Intent.ACTION_VIEW,android.net.Uri.parse("whereday-no-handler://x"))))
    }
}
