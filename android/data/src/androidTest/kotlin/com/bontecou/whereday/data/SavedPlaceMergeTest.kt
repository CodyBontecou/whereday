package com.bontecou.whereday.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.platform.app.InstrumentationRegistry
import com.bontecou.whereday.domain.*
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.util.UUID

class SavedPlaceMergeTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val context=instrumentation.targetContext
    private val start=Instant.parse("2026-01-02T10:00:00Z")
    private val now=Instant.parse("2026-02-01T00:00:00Z")
    private fun fixture(block:suspend (HistoryDatabase,SavedPlaceRepository)->Unit)=runBlocking {
        check(context.packageName!="com.bontecou.whereday")
        val name="merge-${UUID.randomUUID()}.db";val db=HistoryDatabase.create(context,name)
        try {block(db,SavedPlaceRepository(db))} finally {db.close();context.deleteDatabase(name)}
    }
    private fun visit(id:String,coordinate:Coordinate,name:String?)=Visit(id,coordinate,start,start.plusSeconds(3600),name=name)

    @Test fun mergeRenamesVisitsAbsorbsDetailsAndRemovesOnlyTheOtherPlace()=fixture {db,repository->
        val kept=SavedPlace("kept","Gym",Coordinate(37.72,-122.42),null,100.0,null,"Bring towel")
        val removed=SavedPlace("removed","Studio",Coordinate(37.721,-122.421),"1 Main St",100.0,SavedPlaceKind.gym,"Side door")
        val other=SavedPlace("other","Home",Coordinate(37.70,-122.40),null,100.0,SavedPlaceKind.home)
        listOf(kept,removed,other).forEach {repository.save(it,null)}
        val untouched=visit("home",other.coordinate,"Home")
        listOf(visit("studio",removed.coordinate," studio "),visit("custom",removed.coordinate,"Yoga"),visit("far",Coordinate(38.5,-120.0),"Studio").copy(placeSource="userEntered"),untouched).forEach {db.history().put(VisitRow(it))}
        val plan=repository.merge(kept,removed,now)
        val names=db.history().rangeVisits(Instant.EPOCH,now).associate {it.value.id to it.value.name}
        assertEquals(mapOf("studio" to "Gym","custom" to "Yoga","far" to "Gym","home" to "Home"),names)
        assertEquals(untouched,db.history().rangeVisits(Instant.EPOCH,now).single {it.value.id=="home"}.value)
        assertEquals(setOf("studio","custom"),plan.movedVisitIds);assertEquals(3,plan.affectedVisitCount)
        assertNull(db.history().place("removed"));assertEquals(other,db.history().place("other")!!.value)
        val merged=db.history().place("kept")!!.value
        assertEquals("Gym",merged.name);assertEquals(SavedPlaceKind.gym,merged.kind);assertEquals("1 Main St",merged.address)
        assertEquals("Bring towel\n\nSide door",merged.notes);assertEquals(plan.mergedRadius,merged.radius,0.0)
        assertTrue(merged.radius>=kept.coordinate.distanceTo(removed.coordinate)+100.0)
    }

    /** iOS: outside the removed place's radius, only a name the user entered follows the merge. */
    @Test fun anotherBranchWithTheSameDetectedNameElsewhereIsNotRenamed()=fixture {db,repository->
        val kept=SavedPlace("kept","Morning cafe",Coordinate(37.72,-122.42));val removed=SavedPlace("removed","Starbucks",Coordinate(37.721,-122.421))
        listOf(kept,removed).forEach {repository.save(it,null)}
        db.history().put(VisitRow(visit("detected",Coordinate(38.5,-120.0),"Starbucks").copy(placeSource="nearbySearch")))
        db.history().put(VisitRow(visit("entered",Coordinate(38.6,-120.0),"Starbucks").copy(placeSource="userEntered")))
        repository.merge(kept,removed,now)
        assertEquals(mapOf("detected" to "Starbucks","entered" to "Morning cafe"),db.history().rangeVisits(Instant.EPOCH,now).associate {it.value.id to it.value.name})
    }

    @Test fun aStalePlaceOnEitherSideChangesNothing()=fixture {db,repository->
        val kept=SavedPlace("kept","Gym",Coordinate(37.72,-122.42));val removed=SavedPlace("removed","Studio",Coordinate(37.721,-122.421))
        listOf(kept,removed).forEach {repository.save(it,null)}
        db.history().put(VisitRow(visit("studio",removed.coordinate,"Studio")))
        for((a,b) in listOf(kept.copy(name="Old") to removed,kept to removed.copy(notes="Old"))) {
            try {repository.merge(a,b,now);fail()} catch(_:SavedPlacesChanged) {}
        }
        assertEquals(listOf(kept,removed).toSet(),db.history().places().map {it.value}.toSet())
        assertEquals("Studio",db.history().rangeVisits(Instant.EPOCH,now).single().value.name)
    }

    /** Builds a database exactly as version 12 created it, then lets Room upgrade and validate it. */
    @Test fun aVersion12DatabaseOpensThroughRoomWithItsPlacesIntact()=runBlocking {
        check(context.packageName!="com.bontecou.whereday")
        val name="upgrade-${UUID.randomUUID()}.db";val file=context.getDatabasePath(name);file.parentFile!!.mkdirs()
        val schema=instrumentation.context.assets.open("com.bontecou.whereday.data.HistoryDatabase/12.json").bufferedReader().use {JsonParser.parseReader(it).asJsonObject["database"].asJsonObject}
        BundledSQLiteDriver().open(file.path).also {connection->
            for(entity in schema["entities"].asJsonArray.map {it.asJsonObject}) {
                val table=entity["tableName"].asString
                connection.execSQL(entity["createSql"].asString.replace("\${TABLE_NAME}",table))
                entity["indices"]?.asJsonArray?.forEach {connection.execSQL(it.asJsonObject["createSql"].asString.replace("\${TABLE_NAME}",table))}
            }
            schema["views"]?.asJsonArray?.forEach {view->val v=view.asJsonObject;connection.execSQL(v["createSql"].asString.replace("\${VIEW_NAME}",v["viewName"].asString))}
            schema["setupQueries"].asJsonArray.forEach {connection.execSQL(it.asString)}
            connection.execSQL("INSERT INTO places (value_id,value_name,value_coordinate,value_address,value_radius) VALUES('old','Old place','1.0|2.0','Street',150.0)")
            connection.execSQL("PRAGMA user_version=12")
        }.close()
        val db=HistoryDatabase.create(context,name)
        try {
            val old=SavedPlace("old","Old place",Coordinate(1.0,2.0),"Street",150.0)
            assertEquals(old,db.history().place("old")!!.value)
            val edited=old.copy(kind=SavedPlaceKind.cafe,notes="Ask for Sam");SavedPlaceRepository(db).save(edited,old)
            assertEquals(edited,db.history().place("old")!!.value)
        } finally {db.close();context.deleteDatabase(name)}
    }
}
