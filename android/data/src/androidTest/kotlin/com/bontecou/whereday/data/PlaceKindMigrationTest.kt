package com.bontecou.whereday.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import org.junit.Assert.*
import org.junit.Test

class PlaceKindMigrationTest {
    private fun SQLiteConnection.row(id:String):Triple<String,String?,String?> = prepare("SELECT value_name,value_kind,value_notes FROM places WHERE value_id='$id'").use {
        assertTrue(it.step());Triple(it.getText(0),if(it.isNull(1)) null else it.getText(1),if(it.isNull(2)) null else it.getText(2))
    }
    @Test fun version12PlacesSurviveWithNullKindAndNotesAndAcceptNewValues() {
        val connection=BundledSQLiteDriver().open(":memory:")
        try {
            // The version-12 places table, from schemas/12.json.
            connection.execSQL("CREATE TABLE IF NOT EXISTS places (value_id TEXT NOT NULL, value_name TEXT NOT NULL, value_coordinate TEXT NOT NULL, value_address TEXT, value_radius REAL NOT NULL, PRIMARY KEY(value_id))")
            connection.execSQL("INSERT INTO places VALUES('old','Old place','1.0|2.0',NULL,150.0)")
            HistoryDatabase.MIGRATION_12_13.migrate(connection)
            assertEquals(Triple("Old place",null,null),connection.row("old"))
            connection.execSQL("INSERT INTO places VALUES('new','New place','1.0|2.0',NULL,150.0,'cafe','Ask for Sam')")
            assertEquals(Triple("New place","cafe","Ask for Sam"),connection.row("new"))
        } finally {connection.close()}
    }
}
