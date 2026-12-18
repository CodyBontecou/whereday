package com.bontecou.whereday.platform.milestones

import java.io.File

/**
 * Upgrade cleanup only: removes the retired opt-in usage analytics state (its consent identifier, queue and
 * background jobs) without creating anything or sending requests. Safe to run on every start.
 */
object RetiredUsageAnalytics {
    const val DIRECTORY="usage-analytics"
    const val WORK_TAG="whereday-usage-analytics"
    val WORK_NAMES=listOf("whereday-usage-send","whereday-usage-recovery")

    /** [cancelTag] and [cancelUnique] are WorkManager's; injected for tests. Returns true when the old directory existed. */
    fun run(filesDir:File,cancelTag:(String)->Unit,cancelUnique:(String)->Unit):Boolean {
        val directory=File(filesDir,DIRECTORY)
        val existed=directory.exists()
        if(existed) directory.deleteRecursively()
        runCatching {cancelTag(WORK_TAG)}
        WORK_NAMES.forEach {name->runCatching {cancelUnique(name)}}
        return existed
    }
}
