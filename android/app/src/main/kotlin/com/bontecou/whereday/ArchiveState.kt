package com.bontecou.whereday

import com.bontecou.whereday.billing.AccessState
import com.bontecou.whereday.billing.BillingState

/** What Archive says about stored history. [loading] covers the first database read, so re-entry never flashes "Nothing recorded yet". */
internal enum class ArchiveHistory {loading,empty,stored}

internal fun archiveHistory(count:Long?)=when {
    count==null->ArchiveHistory.loading
    count<=0L->ArchiveHistory.empty
    else->ArchiveHistory.stored
}
