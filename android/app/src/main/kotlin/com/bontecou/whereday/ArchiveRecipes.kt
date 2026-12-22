package com.bontecou.whereday

import android.content.Context
import android.content.SharedPreferences
import com.bontecou.whereday.export.ExportOptions
import com.bontecou.whereday.export.ExportSelection
import com.bontecou.whereday.export.ExportSelectionCodec
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** A named Archive recipe, as on iOS (`SavedExportRecipe`): the whole export selection under a name of the person's choosing. */
internal data class ArchiveRecipe(val id:String,val name:String,val selection:ExportSelection)

/** Stored as a JSON array of {id, name, selection}; selection uses the export settings codec. Entries that fail to decode are dropped, never broadened. */
internal object ArchiveRecipeCodec {
    const val maxRecipes=50
    const val maxNameLength=80

    fun encode(recipes:List<ArchiveRecipe>):String=JsonArray().apply {
        recipes.take(maxRecipes).forEach {recipe->
            add(JsonObject().apply {
                addProperty("id",recipe.id);addProperty("name",recipe.name)
                addProperty("selection",ExportSelectionCodec.encode(recipe.selection))
            })
        }
    }.toString()

    fun decode(saved:String?):List<ArchiveRecipe> {
        if(saved.isNullOrBlank()) return emptyList()
        val array=runCatching {JsonParser.parseString(saved).asJsonArray}.getOrNull() ?: return emptyList()
        return array.mapNotNull {element->
            runCatching {
                val json=element.asJsonObject
                val name=json["name"].asString.trim()
                require(name.isNotEmpty() && name.length<=maxNameLength)
                ArchiveRecipe(json["id"].asString,name,ExportSelectionCodec.decode(json["selection"].asString))
            }.getOrNull()
        }.distinctBy {it.id}.take(maxRecipes)
    }
}

/** The recipe whose selection is exactly the current one, which names the Archive page (iOS `matchingRecipe`). */
internal fun List<ArchiveRecipe>.matching(selection:ExportSelection)=firstOrNull {it.selection==selection}

/** Saved Archive recipes. One instance per process so every screen sees the same list. */
internal class ArchiveRecipeStore(private val preferences:SharedPreferences) {
    private val mutable=MutableStateFlow(ArchiveRecipeCodec.decode(preferences.getString(KEY,null)))
    val recipes:StateFlow<List<ArchiveRecipe>> =mutable.asStateFlow()

    fun save(name:String,selection:ExportSelection):ArchiveRecipe? {
        val trimmed=name.trim().take(ArchiveRecipeCodec.maxNameLength)
        if(trimmed.isEmpty()) return null
        val recipe=ArchiveRecipe(UUID.randomUUID().toString(),trimmed,selection)
        write((mutable.value.filterNot {it.selection==selection}+recipe).takeLast(ArchiveRecipeCodec.maxRecipes))
        return recipe
    }

    fun delete(id:String)=write(mutable.value.filterNot {it.id==id})

    private fun write(recipes:List<ArchiveRecipe>) {
        mutable.value=recipes
        preferences.edit().putString(KEY,ArchiveRecipeCodec.encode(recipes)).apply()
    }

    companion object {
        private const val FILE="archive_recipes"
        private const val KEY="recipes"
        @Volatile private var shared:ArchiveRecipeStore?=null
        fun get(context:Context):ArchiveRecipeStore=shared ?: synchronized(this) {
            shared ?: ArchiveRecipeStore(context.applicationContext.getSharedPreferences(FILE,Context.MODE_PRIVATE)).also {shared=it}
        }
    }
}

/** Which of the sentence's date phrasings applies (iOS `rangePhrase`); dates are civil days in the selection's zone. */
internal sealed interface ArchiveRange {
    data object AllTime:ArchiveRange
    data class Since(val first:LocalDate):ArchiveRange
    data class Through(val last:LocalDate):ArchiveRange
    data class Day(val day:LocalDate):ArchiveRange
    data class Between(val first:LocalDate,val last:LocalDate):ArchiveRange
}

internal fun archiveRange(options:ExportOptions):ArchiveRange {
    val from=options.from.takeIf {it!=ExportOptions.allDatesStart}?.atZone(options.zone)?.toLocalDate()
    val until=options.until.takeIf {it!=Instant.MAX}?.atZone(options.zone)?.toLocalDate()
    return when {
        from==null && until==null->ArchiveRange.AllTime
        until==null->ArchiveRange.Since(from!!)
        from==null->ArchiveRange.Through(until)
        from==until->ArchiveRange.Day(from)
        else->ArchiveRange.Between(from,until)
    }
}

/** Room stores instants as epoch milliseconds, so the open-ended bounds are clamped before a count query. */
internal fun countBounds(options:ExportOptions):Pair<Instant,Instant> {
    fun clamp(value:Instant)=when {
        value.isBefore(Instant.ofEpochMilli(Long.MIN_VALUE))->Instant.ofEpochMilli(Long.MIN_VALUE)
        value.isAfter(Instant.ofEpochMilli(Long.MAX_VALUE))->Instant.ofEpochMilli(Long.MAX_VALUE)
        else->value
    }
    return clamp(options.from) to clamp(options.until)
}

/** The first file name an export would produce, for the WHAT YOU'LL GET card. */
internal fun archiveSampleFile(selection:ExportSelection,today:LocalDate=LocalDate.now(selection.options.zone),zone:ZoneId=selection.options.zone):String? {
    val range=archiveRange(selection.options)
    val day=when(range) {
        ArchiveRange.AllTime->today
        is ArchiveRange.Since->if(selection.splitDays) range.first else today
        is ArchiveRange.Through->range.last
        is ArchiveRange.Day->range.day
        is ArchiveRange.Between->if(selection.splitDays) range.first else range.last
    }
    val type=if(selection.outings) "outing" else selection.options.kind.name
    return runCatching {com.bontecou.whereday.export.FilenamePlanner.path(selection.filename,selection.format,day,type=type,zone=zone)}.getOrNull()
}
