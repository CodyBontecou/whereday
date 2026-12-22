package com.bontecou.whereday

import com.bontecou.whereday.export.DataKind
import com.bontecou.whereday.export.ExportFormat
import com.bontecou.whereday.export.ExportOptions
import com.bontecou.whereday.export.ExportSelection
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class ArchiveRecipesTest {
    private val zone=ZoneId.of("America/New_York")
    private fun day(value:String)=LocalDate.parse(value).atStartOfDay(zone).toInstant()
    private fun endOf(value:String)=LocalDate.parse(value).plusDays(1).atStartOfDay(zone).toInstant().minusNanos(1)
    private val weekly=ExportSelection(format=ExportFormat.gpx,options=ExportOptions(kind=DataKind.points,from=day("2026-12-14"),until=endOf("2026-12-20"),zone=zone))

    @Test fun recipesRoundTripAndMatchTheExactSelection() {
        val recipes=listOf(ArchiveRecipe("a","Weekly GPX",weekly),ArchiveRecipe("b","Everything",ExportSelection(options=ExportOptions(zone=zone))))
        val decoded=ArchiveRecipeCodec.decode(ArchiveRecipeCodec.encode(recipes))
        assertEquals(recipes,decoded)
        assertEquals("a",decoded.matching(weekly)?.id)
        assertNull(decoded.matching(weekly.copy(splitDays=true)))
    }

    @Test fun damagedEntriesAreDroppedNotBroadened() {
        val good=ArchiveRecipeCodec.encode(listOf(ArchiveRecipe("a","Weekly GPX",weekly))).removeSuffix("]")
        val saved="$good,{\"id\":\"b\",\"name\":\"Broken\",\"selection\":\"{}\"},{\"id\":\"c\",\"name\":\"  \",\"selection\":\"x\"}]"
        assertEquals(listOf("a"),ArchiveRecipeCodec.decode(saved).map {it.id})
        assertEquals(emptyList<ArchiveRecipe>(),ArchiveRecipeCodec.decode("not json"))
        assertEquals(emptyList<ArchiveRecipe>(),ArchiveRecipeCodec.decode(null))
    }

    @Test fun rangeReadsTheSelectionsCivilDays() {
        assertEquals(ArchiveRange.AllTime,archiveRange(ExportOptions(zone=zone)))
        assertEquals(ArchiveRange.Between(LocalDate.parse("2026-12-14"),LocalDate.parse("2026-12-20")),archiveRange(weekly.options))
        assertEquals(ArchiveRange.Day(LocalDate.parse("2026-12-21")),archiveRange(ExportOptions(from=day("2026-12-21"),until=endOf("2026-12-21"),zone=zone)))
        assertEquals(ArchiveRange.Since(LocalDate.parse("2026-03-02")),archiveRange(ExportOptions(from=day("2026-03-02"),zone=zone)))
        assertEquals(ArchiveRange.Through(LocalDate.parse("2026-03-02")),archiveRange(ExportOptions(until=endOf("2026-03-02"),zone=zone)))
    }

    @Test fun countBoundsStayInsideRoomsMillisecondRange() {
        val (from,until)=countBounds(ExportOptions())
        assertEquals(Long.MIN_VALUE,from.toEpochMilli())
        assertEquals(Long.MAX_VALUE,until.toEpochMilli())
        assertEquals(weekly.options.from to weekly.options.until,countBounds(weekly.options))
    }

    @Test fun folderNameIsTheTreesLastSegment() {
        assertEquals("Whereday",archiveFolderName("content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FWhereday"))
        assertEquals("Download",archiveFolderName("content://com.android.externalstorage.documents/tree/primary%3ADownload"))
        assertNull(archiveFolderName(null))
        assertNull(archiveFolderName(""))
    }

    @Test fun sampleFileUsesTheFirstDayForDailyFilesAndTheLastOtherwise() {
        assertEquals("Whereday - Sunday 2026-12-20 - points.gpx",archiveSampleFile(weekly))
        assertEquals("Whereday - Monday 2026-12-14 - points.gpx",archiveSampleFile(weekly.copy(splitDays=true)))
        assertEquals("Whereday - Tuesday 2026-12-22 - all.json",archiveSampleFile(ExportSelection(options=ExportOptions(zone=zone)),today=LocalDate.parse("2026-12-22")))
    }

    @Test fun sentenceKeepsPunctuationWithItsChoiceAndSplitsWords() {
        val tokens=listOf("visits","all time","JSON","one file","the share sheet").mapIndexed {i,text->RecipeToken(text,"t$i") {}}
        val pieces=sentencePieces("Export my %1\$s from %2\$s as %3\$s, %4\$s, into %5\$s.",tokens)
        fun label(piece:SentencePiece)=when(piece) {is SentencePiece.Word->piece.text; is SentencePiece.Choice->"[${piece.token.text}]${piece.trailing}"}
        assertEquals(listOf("Export","my","[visits]","from","[all time]","as","[JSON],","[one file],","into","[the share sheet]."),pieces.map(::label))
        // A translation can reorder the choices; Japanese has no spaces, so its plain runs stay whole.
        val ja=sentencePieces("%2\$sの%1\$sを%3\$sで、%4\$s、%5\$sへエクスポート。",tokens)
        assertEquals(listOf("[all time]の","[visits]を","[JSON]で、","[one file]、","[the share sheet]へエクスポート。"),ja.map(::label))
    }
}
