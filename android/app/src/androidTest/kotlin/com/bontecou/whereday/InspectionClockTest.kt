package com.bontecou.whereday

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class InspectionClockTest {
    private fun check(real:String) {
        val r=Instant.parse(real);val now=sameDayInspectionNow(r)
        assertFalse("$real: future",now.isAfter(r))
        val day=now.atZone(ZoneOffset.UTC).toLocalDate()
        assertEquals("$real: start",day,now.minusSeconds(3600).atZone(ZoneOffset.UTC).toLocalDate())
        assertEquals("$real: end",day,now.minusSeconds(1800).atZone(ZoneOffset.UTC).toLocalDate())
    }
    @Test fun justAfterMidnightKeepsTheVisitInOneDay() {for(t in listOf("00:00:00","00:10:00","00:29:59","01:59:59")) check("2026-12-30T${t}Z")}
    @Test fun middayAndLaterKeepTheRealTime() {
        for(t in listOf("02:00:00","12:00:00","23:59:59")) {val r=Instant.parse("2026-12-30T${t}Z");assertEquals(r,sameDayInspectionNow(r));check("2026-12-30T${t}Z")}
    }
}
