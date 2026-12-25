package com.bontecou.whereday.data

import android.content.ContentValues
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.JsonParser
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Builds a version 13 database from the exported 13.json schema, opens it with the real migrations, and checks nothing was lost. */
@RunWith(AndroidJUnit4::class)
class HistoryMigration13To14Test {
    @Test fun upgradingKeepsOutingsAndPointsAndAddsNullTravelModeColumns()=runBlocking<Unit> {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        val name="migration-13-14.db"
        val file=context.getDatabasePath(name).also {it.parentFile?.mkdirs()}
        listOf("","-wal","-shm","-journal").forEach {File(file.path+it).delete()}
        val schema=instrumentation.context.assets.open("com.bontecou.whereday.data.HistoryDatabase/13.json").bufferedReader().use {JsonParser.parseReader(it).asJsonObject}.getAsJsonObject("database")
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file,null).use {old->
            for(entity in schema.getAsJsonArray("entities").map {it.asJsonObject}) {
                old.execSQL(entity["createSql"].asString.replace("\${TABLE_NAME}",entity["tableName"].asString))
                entity.getAsJsonArray("indices")?.forEach {old.execSQL(it.asJsonObject["createSql"].asString.replace("\${TABLE_NAME}",entity["tableName"].asString))}
            }
            schema.getAsJsonArray("views")?.forEach {val v=it.asJsonObject;old.execSQL(v["createSql"].asString.replace("\${VIEW_NAME}",v["viewName"].asString))}
            schema.getAsJsonArray("setupQueries").forEach {old.execSQL(it.asString)}
            val t0=1_700_000_000_000L
            listOf("a" to "Morning walk","b" to "Evening ride").forEachIndexed {n,(id,title)->
                old.insertOrThrow("sessions",null,ContentValues().apply {put("value_id",id);put("value_startedAt",t0+n*3_600_000L);put("value_endedAt",t0+n*3_600_000L+600_000L);put("value_name",title)})
                (0..2).forEach {i->old.insertOrThrow("points",null,ContentValues().apply {put("sessionId",id);put("value_id","$id-$i");put("value_coordinate","18.4655|-66.1057");put("value_time",t0+n*3_600_000L+i*60_000L);put("value_accuracy",5.0);put("value_outlier",0)})}
            }
            old.version=13
        }
        val db=HistoryDatabase.create(context,name)
        try {
            val sessions=db.history().observeSessions().first().map {it.value}.sortedBy {it.startedAt}
            assertEquals(listOf("Morning walk","Evening ride"),sessions.map {it.name})
            assertTrue(sessions.all {it.travelMode==null && it.travelModeSource==null})
            assertEquals(6L,db.history().totalPointCount())
        } finally {db.close();listOf("","-wal","-shm","-journal").forEach {File(file.path+it).delete()}}
    }
}
