package com.bontecou.whereday.platform.milestones

import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class RetiredUsageAnalyticsTest {
    @Test fun deletesTheOldStateAndCancelsItsWork() {
        val files=Files.createTempDirectory("files").toFile()
        val old=File(files,"usage-analytics").apply {mkdirs()}
        File(old,"consent.json").writeText("""{"id":"synthetic"}""")
        File(old,"queue").mkdirs();File(old,"queue/1.json").writeText("{}")
        val keep=File(files,"exports").apply {mkdirs()}
        val tags=mutableListOf<String>();val names=mutableListOf<String>()
        assertTrue(RetiredUsageAnalytics.run(files,{tags+=it},{names+=it}))
        assertFalse(old.exists())
        assertTrue(keep.exists())
        assertEquals(listOf("whereday-usage-analytics"),tags)
        assertEquals(listOf("whereday-usage-send","whereday-usage-recovery"),names)
        // Every later start: nothing to delete, still harmless.
        assertFalse(RetiredUsageAnalytics.run(files,{tags+=it},{names+=it}))
        files.deleteRecursively()
    }

    @Test fun aFailingCancelDoesNotStopTheCleanup() {
        val files=Files.createTempDirectory("files").toFile()
        File(files,"usage-analytics").mkdirs()
        val names=mutableListOf<String>()
        RetiredUsageAnalytics.run(files,{error("WorkManager not initialized")},{names+=it;error("boom")})
        assertFalse(File(files,"usage-analytics").exists())
        assertEquals(2,names.size)
        files.deleteRecursively()
    }
}
