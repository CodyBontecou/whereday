package com.bontecou.whereday

import java.time.*

/**
 * A "now" for tests that build a visit from now-1h to now-30min and look it up under the day of "now" (UTC).
 * Just after midnight UTC that visit would fall in yesterday, so the first two hours of the day use 23:00 the previous day
 * (still in the past, never in the future).
 */
fun sameDayInspectionNow(real:Instant):Instant {
    val dayStart=real.atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant()
    return if(Duration.between(dayStart,real)<Duration.ofHours(2)) dayStart.minusSeconds(3600) else real
}
