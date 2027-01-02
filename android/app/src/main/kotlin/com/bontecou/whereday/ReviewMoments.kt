package com.bontecou.whereday

import com.bontecou.whereday.domain.Confirmation
import com.bontecou.whereday.domain.MONTH_RECAP_MIN_DAYS
import com.bontecou.whereday.domain.ReviewSuccess
import com.bontecou.whereday.domain.Visit
import com.bontecou.whereday.domain.VisitSource
import java.time.YearMonth

/** Which finished tasks count as review moments, decided from what the person tapped rather than from what was saved. */
internal object ReviewMoments {
    /** The success to record once the save of a visit succeeds: only an explicit "Confirm visit" on a detected visit the person
     * left unchanged. [edited] is any change they made to its place, times or notes, which makes it a correction. */
    fun visitSave(original:Visit?,confirmTapped:Boolean,edited:Boolean):ReviewSuccess?=
        if(confirmTapped && !edited && original!=null && original.source!=VisitSource.manual && original.confirmation==Confirmation.unconfirmed) ReviewSuccess.visitConfirmed else null

    /** Recorded days of the month on screen; 0 while it loads, after a failed load, or while [recap] is still another month's. */
    fun recapDays(recap:MonthRecap?,month:YearMonth):Int=recap?.takeIf {it.month==month}?.recordedDays ?: 0

    /** The success to record when the person closes a month recap that showed [recordedDays]. */
    fun recapClose(recordedDays:Int):ReviewSuccess?=ReviewSuccess.monthRecap.takeIf {recordedDays>=MONTH_RECAP_MIN_DAYS}
}
