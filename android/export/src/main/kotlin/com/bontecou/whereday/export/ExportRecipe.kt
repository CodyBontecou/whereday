package com.bontecou.whereday.export

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.util.UUID

/** A named export setup saved in Archive (iOS SavedExportRecipe). */
data class ExportRecipe(val id:String,val name:String,val selection:ExportSelection) {
    companion object {
        const val MAX_COUNT=50
        const val MAX_NAME_LENGTH=100
        fun create(name:String,selection:ExportSelection)=ExportRecipe(UUID.randomUUID().toString(),name.trim(),selection.resolved())
        /** First visit: two recipes that show what a recipe can be. They delete like any other. */
        fun examples(dailyName:String,weeklyName:String)=listOf(
            create(dailyName,ExportSelection(ExportFormat.markdown,options=ExportOptions(kind=DataKind.all),filename="Whereday/Daily Track - {date}",splitDays=true,datePreset=ExportDatePreset.thisMonth)),
            create(weeklyName,ExportSelection(ExportFormat.gpx,options=ExportOptions(kind=DataKind.points),filename=FilenamePlanner.readablePattern,datePreset=ExportDatePreset.last7Days)))
    }
}

/**
 * The saved list as JSON. Unknown fields are ignored and missing ones take their defaults, except the format, data and dates:
 * a recipe whose subject or range can't be read is left out, so it never exports more than its owner chose.
 */
object ExportRecipeCodec {
    private val required=listOf("format","kind","from","until")
    fun encode(recipes:List<ExportRecipe>):String=JsonObject().apply {
        addProperty("version",1)
        add("recipes",JsonArray().apply {recipes.forEach {recipe->add(JsonObject().apply {
            addProperty("id",recipe.id);addProperty("name",recipe.name)
            add("selection",JsonParser.parseString(ExportSelectionCodec.encode(recipe.selection)))
        })}})
    }.toString()
    fun decode(saved:String?):List<ExportRecipe> {
        if(saved==null) return emptyList()
        val entries=runCatching {JsonParser.parseString(saved).asJsonObject.getAsJsonArray("recipes").toList()}.getOrNull() ?: return emptyList()
        return entries.mapNotNull {entry->runCatching {
            val json=entry.asJsonObject
            val name=json["name"].asString.trim();require(name.isNotEmpty())
            val stored=json.getAsJsonObject("selection");require(required.all(stored::has))
            val complete=JsonParser.parseString(ExportSelectionCodec.encode(ExportSelection())).asJsonObject
            stored.entrySet().forEach {(key,value)->complete.add(key,value)}
            ExportRecipe(json["id"].asString,name,ExportSelectionCodec.decode(complete.toString()))
        }.getOrNull()}.distinctBy {it.id}.take(ExportRecipe.MAX_COUNT)
    }
}
