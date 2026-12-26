package com.bontecou.whereday

import android.app.LocaleManager
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.bontecou.whereday.export.*
import com.bontecou.whereday.platform.AppGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.*
import org.junit.Assert.*

/** Archive's saved recipes: seeding, applying, saving and deleting through the real screen and settings store. */
@SdkSuppress(minSdkVersion=33)
class ArchiveRecipesFlowTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    private val target get()=InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var graph:AppGraph
    private lateinit var original:ExportSelection
    private var originalRecipes:Pair<Boolean,String?>?=null
    private var oldLocales:LocaleList?=null
    private val visible=mutableStateOf(true)

    @Before fun setup():Unit=runBlocking {
        check(target.packageName=="com.bontecou.whereday.mapqa")
        oldLocales=target.getSystemService(LocaleManager::class.java).applicationLocales
        // Not en-US: the helper waits for a recreation, which switching to the emulator's own locale never causes.
        applyQaAppLocales(compose,LocaleList.forLanguageTags("en-GB"))
        graph=AppGraph.from(target)
        original=withTimeout(5000) {graph.exportSettings.state.first {it.ready && !it.saving}}.selection
        originalRecipes=graph.preferences.settings.first().let {it.exportRecipesSeeded to it.exportRecipes}
        store(false,null);select(ExportSelection())
    }
    @After fun cleanup():Unit=runBlocking {
        try {
            originalRecipes?.let {(seeded,saved)->store(seeded,saved)}
            if(::original.isInitialized) select(original)
        } finally {oldLocales?.let {applyQaAppLocales(compose,it)}}
    }
    private suspend fun store(seeded:Boolean,saved:String?) {
        graph.preferences.update {it.copy(exportRecipesSeeded=seeded,exportRecipes=saved)}
        withTimeout(5000) {graph.exportSettings.recipes.first {it==if(seeded) ExportRecipeCodec.decode(saved) else null}}
    }
    private suspend fun select(value:ExportSelection) {
        graph.exportSettings.update(value)
        withTimeout(5000) {graph.exportSettings.state.first {it.ready && !it.saving && it.failure==null && it.selection==value}}
    }
    private fun show() {
        compose.setContent {MaterialTheme {Surface(Modifier.systemBarsPadding()) {if(visible.value) ExportScreen(graph)}}}
        awaitRecipes {it!=null}
    }
    private fun awaitRecipes(predicate:(List<ExportRecipe>?)->Boolean) {
        compose.waitUntil(5000) {predicate(graph.exportSettings.recipes.value) && graph.exportSettings.state.value.let {it.ready && !it.saving && it.failure==null}}
        compose.waitForIdle()
    }
    private fun chip(name:String)=compose.onNode(hasText(name) and hasTestTag("archive-recipe-chip"))
    private fun names()=graph.exportSettings.recipes.value.orEmpty().map {it.name}

    @Test fun examplesSeedOnceLoadTheirChoicesAndStayDeleted() {
        show()
        assertEquals(listOf("Daily note","Weekly GPX"),names())
        compose.onNodeWithTag("archive-recipe-save").assertExists()
        chip("Weekly GPX").assertIsNotSelected().performClick()
        compose.waitUntil(5000) {graph.exportSettings.state.value.let {!it.saving && it.selection.datePreset==ExportDatePreset.last7Days}}
        val applied=graph.exportSettings.state.value.selection
        assertEquals(ExportFormat.gpx,applied.format);assertEquals(DataKind.points,applied.options.kind);assertFalse(applied.splitDays)
        chip("Weekly GPX").assertIsSelected();chip("Daily note").assertIsNotSelected()
        compose.onNodeWithTag("archive-recipe-save").assertDoesNotExist()
        compose.onNodeWithTag("archive-recipe-range").assertTextEquals("Last 7 days")
        chip("Daily note").performClick()
        compose.waitUntil(5000) {graph.exportSettings.state.value.let {!it.saving && it.selection.splitDays}}
        assertEquals("Whereday/Daily Track - {date}",graph.exportSettings.state.value.selection.filename)
        // Long-press menu for one, the TalkBack action for the other.
        chip("Daily note").performTouchInput {longClick()}
        compose.onNodeWithTag("archive-recipe-delete").performClick()
        awaitRecipes {it?.size==1}
        val delete=chip("Weekly GPX").fetchSemanticsNode().config[SemanticsActions.CustomActions].single()
        assertEquals("Delete recipe",delete.label)
        compose.runOnIdle {delete.action()};awaitRecipes {it?.isEmpty()==true}
        // Deleting keeps the current choices, and a second visit doesn't bring the examples back.
        assertTrue(graph.exportSettings.state.value.selection.splitDays)
        compose.runOnIdle {visible.value=false};compose.waitForIdle();compose.runOnIdle {visible.value=true};compose.waitForIdle()
        compose.onNodeWithTag("archive-recipe-chip").assertDoesNotExist();assertTrue(names().isEmpty())
    }
    @Test fun savingNeedsANameKeepsTheSetupAndLoadsItBack() {
        val chosen=ExportSelection(ExportFormat.markdown,setOf(ExportFormat.csv),ExportOptions(kind=DataKind.visits,visitNotes=false),"Trips/{date}",datePreset=ExportDatePreset.thisMonth).resolved()
        runBlocking {select(chosen)};show()
        compose.onNodeWithTag("archive-recipe-save").performScrollTo().performClick()
        val field=compose.onNodeWithTag("archive-recipe-name")
        field.assert(hasText("CSV",substring=true)).assert(hasText("Markdown",substring=true)).assert(hasText(", This month",substring=true))
        field.performTextReplacement("   ");compose.onNodeWithTag("archive-recipe-name-save").assertIsNotEnabled()
        field.performTextReplacement("  My trips  ");compose.onNodeWithTag("archive-recipe-name-save").performClick()
        awaitRecipes {it?.size==3}
        assertEquals(listOf("Daily note","Weekly GPX","My trips"),names())
        assertEquals(chosen,graph.exportSettings.recipes.value!!.last().selection.resolved())
        chip("My trips").assertIsSelected();compose.onNodeWithTag("archive-recipe-save").assertDoesNotExist()
        runBlocking {select(ExportSelection())};compose.waitForIdle()
        chip("My trips").assertIsNotSelected().performScrollTo().performClick()
        compose.waitUntil(5000) {graph.exportSettings.state.value.let {!it.saving && it.selection==chosen}}
        chip("My trips").assertIsSelected()
    }
    @Test fun aFullListExplainsWhyNothingCanBeSaved():Unit=runBlocking {
        store(true,ExportRecipeCodec.encode((1..ExportRecipe.MAX_COUNT).map {ExportRecipe("$it","Recipe $it",ExportSelection(ExportFormat.kml,filename="$it"))}))
        show()
        compose.onNodeWithTag("archive-recipe-save").performScrollTo().performClick()
        compose.onNodeWithTag("archive-recipes-full").assertTextEquals("You can keep up to 50 recipes. Delete one to save another.")
        compose.onNodeWithTag("archive-recipe-name-save").assertIsNotEnabled()
        assertFalse(graph.exportSettings.saveRecipe("One more",ExportSelection()));assertEquals(ExportRecipe.MAX_COUNT,names().size)
    }
    @Test fun choosingOtherDatesEndsARollingRangeAndOtherFiltersKeepIt() {
        runBlocking {select(ExportSelection(datePreset=ExportDatePreset.thisMonth).resolved())};show()
        fun action(tag:String) {compose.onNodeWithTag(tag).performScrollTo().performClick()}
        action("export-advanced");compose.onNodeWithTag("export-date-range").assertTextEquals("This month")
        action("export-visit-notes")
        compose.waitUntil(5000) {graph.exportSettings.state.value.let {!it.saving && !it.selection.options.visitNotes}}
        assertEquals(ExportDatePreset.thisMonth,graph.exportSettings.state.value.selection.datePreset)
        action("export-reset-dates")
        compose.waitUntil(5000) {graph.exportSettings.state.value.let {!it.saving && it.selection.datePreset==null}}
        assertEquals(ExportOptions.allDatesStart,graph.exportSettings.state.value.selection.options.from)
        compose.onNodeWithTag("archive-recipe-range").assertDoesNotExist()
    }
}
