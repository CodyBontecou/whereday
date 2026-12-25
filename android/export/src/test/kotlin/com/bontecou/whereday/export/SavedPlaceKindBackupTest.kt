package com.bontecou.whereday.export

import com.bontecou.whereday.domain.*
import org.junit.Assert.*
import org.junit.Test

class SavedPlaceKindBackupTest {
    @Test fun kindAndNotesRoundTripThroughBackupRecords() {
        val place=SavedPlace("7f1c1c02-4ae3-4d56-a9a0-0e3d6f1a2b3c","Gym",Coordinate(1.0,2.0),"Street",120.0,SavedPlaceKind.gym,"Leg day")
        val record=WheredayBackupMapping.record(place,1_000)
        assertEquals("gym",record.kindRaw);assertEquals("Leg day",record.notes)
        val restored=WheredayBackupMapping.place(record)!!
        assertEquals(SavedPlaceKind.gym,restored.kind);assertEquals("Leg day",restored.notes)
    }
    @Test fun unknownIosKindIsDroppedButNotesKept() {
        val record=WheredayBackupMapping.record(SavedPlace(name="A",coordinate=Coordinate(1.0,2.0)),0).copy(kindRaw="spa",notes="n")
        val restored=WheredayBackupMapping.place(record)!!
        assertNull(restored.kind);assertEquals("n",restored.notes)
    }
}
