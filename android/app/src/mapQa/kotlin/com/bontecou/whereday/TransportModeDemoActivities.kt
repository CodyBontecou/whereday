package com.bontecou.whereday

import android.content.ContentValues
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.bontecou.whereday.data.*
import com.bontecou.whereday.domain.*
import com.bontecou.whereday.export.ExportFormat
import com.bontecou.whereday.platform.AppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Duration
import java.time.Instant

/** QA-only (mapQa) fixtures for the transport mode argent e2e tests; they only run in the disposable QA package. */
private fun ComponentActivity.requireQaPackage() = check(packageName.endsWith(".mapqa")) {"Demo data is for the disposable QA package only"}

/** One text node per line, so e2e checks match single lines. */
private fun ComponentActivity.showText(text:String) {
    val column=android.widget.LinearLayout(this).apply {orientation=android.widget.LinearLayout.VERTICAL;setPadding(24,200,24,24)}
    text.lines().filter {it.isNotBlank()}.forEach {line->column.addView(TextView(this).apply {this.text=line.trim();textSize=11f;typeface=Typeface.MONOSPACE})}
    setContentView(ScrollView(this).apply {addView(column)})
}

/** Empties this package's journal, marks onboarding done (default transport mode Automatic) and opens the app with one finished outing, "Demo outing", today. */
class TransportModeDemoActivity:ComponentActivity() {
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        requireQaPackage()
        val graph=AppGraph.from(this)
        lifecycleScope.launch {
            graph.journalClear.clear().join()
            withContext(Dispatchers.IO) {
                val start=Instant.now().minus(Duration.ofMinutes(40))
                graph.history.dao.put(SessionRow(RecordingSession("demo-outing",start,start.plus(Duration.ofMinutes(10)),"Demo outing")))
                (0..5).forEach {i->graph.history.dao.put(PointRow(TrackPoint("demo-outing-$i",Coordinate(37.7600+i*0.0002,-122.4148),start.plusSeconds(i*60L),8.0),"demo-outing"))}
            }
            graph.preferences.update {it.copy(onboarded=true,accessGateCleared=true,networkGeocoding=false,inferredEnabled=false,defaultTravelMode=AUTOMATIC_TRAVEL_MODE)}
            startActivity(Intent(this@TransportModeDemoActivity,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            finish()
        }
    }
}

/** Marks onboarding done and opens the app on Settings' journal; the default transport mode is reset to Automatic. */
class TransportModeSettingsDemoActivity:ComponentActivity() {
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        requireQaPackage()
        val graph=AppGraph.from(this)
        lifecycleScope.launch {
            graph.journalClear.clear().join()
            graph.preferences.update {it.copy(onboarded=true,accessGateCleared=true,networkGeocoding=false,inferredEnabled=false,defaultTravelMode=AUTOMATIC_TRAVEL_MODE)}
            startActivity(Intent(this@TransportModeSettingsDemoActivity,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            finish()
        }
    }
}

/**
 * Starts an outing the way the recording service does (with the Settings default transport mode), records a short drive-speed route,
 * stops, and shows the outing's exported JSON. Empties the journal first; the Settings default stays as the tester chose it.
 */
class TransportModeExportActivity:ComponentActivity() {
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        requireQaPackage()
        showText("Exporting…")
        val graph=AppGraph.from(this)
        lifecycleScope.launch {
            val settings=graph.preferences.settings.first()
            graph.journalClear.clear().join()
            graph.preferences.update {it.copy(defaultTravelMode=settings.defaultTravelMode)}
            val sessionId=graph.history.start(0,null,settings.defaultTravelModeChoice).sessionId!!
            val started=graph.history.dao.session(sessionId)!!.value.startedAt
            delay(12_000)
            // Six fixes two seconds apart, about 9.4 m/s: a drive when no mode is stored.
            withContext(Dispatchers.IO) {(0..5).forEach {i->graph.history.dao.put(PointRow(TrackPoint("export-$i",Coordinate(18.4655+i*0.00017,-66.1057),started.plusSeconds(1+i*2L),5.0),sessionId))}}
            graph.history.stop()
            val prepared=graph.exports.prepareOuting(sessionId,ExportFormat.json)
            val text=prepared.files.single().file.readText()
            graph.exports.discard(prepared)
            showText("default=${settings.defaultTravelMode}\n$text")
        }
    }
}

/** Exports the seeded "Demo outing" (TransportModeDemoActivity) as JSON, CSV and Markdown, without touching the journal, and shows each file. */
class TransportModeOutingExportActivity:ComponentActivity() {
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        requireQaPackage()
        showText("Exporting…")
        val graph=AppGraph.from(this)
        lifecycleScope.launch {
            val report=StringBuilder()
            for(format in listOf(ExportFormat.json,ExportFormat.csv,ExportFormat.markdown)) {
                val prepared=graph.exports.prepareOuting("demo-outing",format)
                report.append("format ${format.name}\n").append(prepared.files.single().file.readText()).append('\n')
                graph.exports.discard(prepared)
            }
            showText(report.toString())
        }
    }
}

/** Builds a version 12 database with two outings and their points, opens it with the real Room migrations and shows what survived. */
class TransportModeMigrationActivity:ComponentActivity() {
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        requireQaPackage()
        showText("Migrating…")
        lifecycleScope.launch {
            val report=withContext(Dispatchers.IO) {
                val name="migration-check.db"
                val file=getDatabasePath(name).also {it.parentFile?.mkdirs()}
                listOf("","-wal","-shm","-journal").forEach {File(file.path+it).delete()}
                android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file,null).use {old->
                    HistoryDatabaseV12.statements.forEach {old.execSQL(it)}
                    old.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
                    old.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '${HistoryDatabaseV12.IDENTITY_HASH}')")
                    val t0=1_700_000_000_000L
                    listOf("old-a" to "Morning walk","old-b" to "Evening ride").forEachIndexed {n,(id,title)->
                        old.insertOrThrow("sessions",null,ContentValues().apply {put("value_id",id);put("value_startedAt",t0+n*3_600_000L);put("value_endedAt",t0+n*3_600_000L+600_000L);put("value_name",title)})
                        (0..2).forEach {i->old.insertOrThrow("points",null,ContentValues().apply {put("sessionId",id);put("value_id","$id-$i");put("value_coordinate","18.4655|-66.1057");put("value_time",t0+n*3_600_000L+i*60_000L);put("value_accuracy",5.0);put("value_outlier",0)})}
                    }
                    old.version=12
                }
                val db=HistoryDatabase.create(this@TransportModeMigrationActivity,name)
                try {
                    val sessions=db.history().observeSessions().first().map {it.value}.sortedBy {it.startedAt}
                    val files=com.bontecou.whereday.platform.ExportFiles(this@TransportModeMigrationActivity,db) {}
                    val prepared=files.prepareOuting("old-a",ExportFormat.json)
                    val exported=prepared.files.single().file.readText()
                    files.discard(prepared)
                    "v12 -> v14 migration\nsessions=${sessions.size} points=${db.history().totalPointCount()}\n"+
                        sessions.joinToString("\n") {"session ${it.id} name=${it.name} travelMode=${it.travelMode} source=${it.travelModeSource}"}+"\nexport of old-a\n"+exported
                } finally {db.close()}
            }
            showText(report)
        }
    }
}
