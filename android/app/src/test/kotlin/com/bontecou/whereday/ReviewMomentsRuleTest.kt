package com.bontecou.whereday

import com.bontecou.whereday.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

class ReviewMomentsRuleTest {
    private val detected=Visit("detected",Coordinate(18.0,-66.0),Instant.parse("2026-11-04T10:00:00Z"),name="Cafe")
    private fun save(visit:Visit?,tapped:Boolean=true,edited:Boolean=false)=ReviewMoments.visitSave(visit,tapped,edited)
    @Test fun onlyAnUnchangedExplicitConfirmationOfADetectedVisitCounts() {
        assertEquals(ReviewSuccess.visitConfirmed,save(detected))
        assertNull("edited",save(detected,edited=true))
        assertNull("plain save",save(detected,tapped=false))
        assertNull("new visit",save(null))
        assertNull("manual",save(detected.copy(source=VisitSource.manual)))
        for(reviewed in listOf(Confirmation.confirmed,Confirmation.corrected)) assertNull(reviewed.name,save(detected.copy(confirmation=reviewed)))
    }
    @Test fun aRecapCountsFromThreeRecordedDaysOfTheMonthOnScreen() {
        val month=YearMonth.of(2026,11)
        val recap=MonthRecap.of(month,ZoneId.of("UTC"),emptyList(),emptyList(),setOf(1,2,3),emptySet(),Instant.parse("2026-12-01T00:00:00Z"))
        assertEquals(3,ReviewMoments.recapDays(recap,month))
        assertEquals("another month is still loading",0,ReviewMoments.recapDays(recap,month.minusMonths(1)))
        assertEquals("loading or failed",0,ReviewMoments.recapDays(null,month))
        assertEquals(ReviewSuccess.monthRecap,ReviewMoments.recapClose(3))
        assertNull(ReviewMoments.recapClose(2));assertNull(ReviewMoments.recapClose(0))
    }
}
