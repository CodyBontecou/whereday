package com.bontecou.whereday.export

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class ExportRecipeTest {
    private val zone=ZoneId.of("America/New_York")
    private val now=Instant.parse("2026-03-11T15:00:00Z")
    private val custom=ExportSelection(ExportFormat.kml,setOf(ExportFormat.csv,ExportFormat.geojson),
        ExportOptions(kind=DataKind.visits,from=Instant.parse("2026-01-01T00:00:00Z"),until=Instant.parse("2026-02-01T00:00:00Z"),zone=zone,startTime=LocalTime.of(22,35),endTime=LocalTime.of(6,15),
            completedOnly=true,minimumVisitMinutes=15,maximumAccuracy=25.0,visitNotes=false),"{year}/🗺️ \"{date}\"",true,true)
    private fun edited(recipe:ExportRecipe,change:(JsonObject)->Unit):String=JsonParser.parseString(ExportRecipeCodec.encode(listOf(recipe))).asJsonObject.apply {change(getAsJsonArray("recipes")[0].asJsonObject)}.toString()

    @Test fun recipesSurviveARoundTripInOrder() {
        val recipes=ExportRecipe.examples("Daily note","Weekly GPX")+ExportRecipe("custom","Zürich → 日本語",custom)
        assertEquals(recipes,ExportRecipeCodec.decode(ExportRecipeCodec.encode(recipes)))
        assertEquals(emptyList<ExportRecipe>(),ExportRecipeCodec.decode(ExportRecipeCodec.encode(emptyList())))
    }
    @Test fun examplesMatchIos() {
        val (daily,weekly)=ExportRecipe.examples("Daily note","Weekly GPX")
        assertEquals(ExportFormat.markdown,daily.selection.format);assertEquals(DataKind.all,daily.selection.options.kind)
        assertEquals(ExportDatePreset.thisMonth,daily.selection.datePreset);assertTrue(daily.selection.splitDays);assertEquals("Whereday/Daily Track - {date}",daily.selection.filename)
        assertEquals(ExportFormat.gpx,weekly.selection.format);assertEquals(DataKind.points,weekly.selection.options.kind)
        assertEquals(ExportDatePreset.last7Days,weekly.selection.datePreset);assertFalse(weekly.selection.splitDays);assertEquals("Whereday - {day} {date} - {type}",weekly.selection.filename)
        assertNotEquals(daily.id,weekly.id)
    }
    @Test fun exampleFilesAreNamedAsOnIos() {
        val (daily,weekly)=ExportRecipe.examples("Daily note","Weekly GPX").map {it.selection}
        fun path(s:ExportSelection)=FilenamePlanner.path(s.filename,s.format,LocalDate.parse("2026-03-11"),type=s.options.kind.name,now=now,zone=zone)
        assertEquals("Whereday/Daily Track - 2026-03-11.md",path(daily));assertEquals("Whereday - Wednesday 2026-03-11 - points.gpx",path(weekly))
    }
    @Test fun unknownFieldsAreIgnoredAndMissingOnesTakeDefaults() {
        val recipe=ExportRecipe("a","Trip",custom)
        assertEquals(listOf(recipe),ExportRecipeCodec.decode(edited(recipe) {it.addProperty("destination","files");it.getAsJsonObject("selection").addProperty("future",true)}))
        val sparse=ExportRecipeCodec.decode(edited(recipe) {val s=it.getAsJsonObject("selection");listOf("version","filename","splitDays","outings","visitNotes","additionalFormats","minimumVisitMinutes").forEach(s::remove)}).single().selection
        assertEquals(custom.copy(additionalFormats=emptySet(),filename=FilenamePlanner.defaultPattern,splitDays=false,outings=false,options=custom.options.copy(visitNotes=true,minimumVisitMinutes=0)),sparse)
    }
    @Test fun aRecipeWithoutAReadableRangeOrSubjectIsLeftOutAndTheOthersStay() {
        val good=ExportRecipe("good","Good",ExportSelection())
        val changes=listOf<(JsonObject)->Unit>({it.getAsJsonObject("selection").remove("from")},{it.getAsJsonObject("selection").remove("kind")},{it.getAsJsonObject("selection").addProperty("format","docx")},
            {it.getAsJsonObject("selection").addProperty("datePreset","nextYear")},{it.addProperty("name"," ")},{it.remove("id")},{it.remove("selection")})
        changes.forEach {change->
            val json=JsonParser.parseString(ExportRecipeCodec.encode(listOf(ExportRecipe("bad","Bad",custom),good))).asJsonObject
            change(json.getAsJsonArray("recipes")[0].asJsonObject)
            assertEquals(listOf(good),ExportRecipeCodec.decode(json.toString()))
        }
        listOf(null,"","{","[]","{\"recipes\":3}").forEach {assertTrue(ExportRecipeCodec.decode(it).isEmpty())}
    }
    @Test fun theListIsCappedAndIdsStayUnique() {
        val many=(0..ExportRecipe.MAX_COUNT).map {ExportRecipe("$it","Recipe $it",ExportSelection())}
        assertEquals(many.take(ExportRecipe.MAX_COUNT),ExportRecipeCodec.decode(ExportRecipeCodec.encode(many)))
        assertEquals(many.take(1),ExportRecipeCodec.decode(ExportRecipeCodec.encode(listOf(many[0],many[0]))))
    }
    @Test fun rollingRangesFollowTheCalendarAcrossDaylightSaving() {
        val week=ExportSelection(datePreset=ExportDatePreset.last7Days).resolved(now,zone).options
        assertEquals(Instant.parse("2026-03-04T05:00:00Z"),week.from);assertEquals(Instant.parse("2026-03-12T03:59:59.999999999Z"),week.until);assertEquals(zone,week.zone)
        val month=ExportSelection(datePreset=ExportDatePreset.thisMonth)
        assertEquals(Instant.parse("2026-03-01T05:00:00Z"),month.resolved(now,zone).options.from)
        // Resolved again in April, the same saved recipe covers April.
        assertEquals(Instant.parse("2026-04-01T04:00:00Z"),month.resolved(now,zone).resolved(Instant.parse("2026-04-02T12:00:00Z"),zone).options.from)
        assertSame(custom,custom.resolved(now,zone))
    }
    @Test fun aRecipeMatchesOnlyTheSameExport() {
        val saved=ExportSelection(ExportFormat.gpx,setOf(ExportFormat.csv),datePreset=ExportDatePreset.last7Days).resolved(now,zone)
        val later=now.plus(Duration.ofDays(3))
        assertTrue(saved.sameExport(saved.resolved(later,zone),later,zone))
        assertTrue(saved.sameExport(saved.copy(format=ExportFormat.csv,additionalFormats=setOf(ExportFormat.gpx)),now,zone))
        listOf(saved.copy(additionalFormats=emptySet()),saved.copy(filename="{date}"),saved.copy(splitDays=true),saved.copy(outings=true),saved.copy(datePreset=null),
            saved.copy(datePreset=ExportDatePreset.thisMonth),saved.copy(options=saved.options.copy(excludeOutliers=true))).forEach {assertFalse(saved.sameExport(it,now,zone))}
    }
    @Test fun theCurrentSelectionKeepsItsRollingRangeAndRejectsAnUnknownOne() {
        val selection=ExportSelection(datePreset=ExportDatePreset.thisMonth).resolved(now,zone)
        val saved=ExportSelectionCodec.encode(selection)
        assertEquals(selection,ExportSelectionCodec.decode(saved))
        assertFalse(ExportSelectionCodec.encode(ExportSelection()).contains("datePreset"))
        assertThrows(IllegalArgumentException::class.java) {ExportSelectionCodec.decode(saved.replace("thisMonth","nextYear"))}
    }
}
