package com.bontecou.whereday.export

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** A date range that moves with the calendar, with the bounds iOS uses for the same preset. */
enum class ExportDatePreset {
    /** Midnight seven days ago through today: eight calendar days, so a weekly export run at any hour drops nothing. */
    last7Days,
    thisMonth;
    fun firstDay(today:LocalDate):LocalDate=when(this) {last7Days->today.minusDays(7);thisMonth->today.withDayOfMonth(1)}
}

/** With a [datePreset], the dates and zone in [options] are only the last resolved copy: read them through [resolved]. */
data class ExportSelection(val format:ExportFormat=ExportFormat.json,val additionalFormats:Set<ExportFormat> =emptySet(),
    val options:ExportOptions=ExportOptions(),val filename:String=FilenamePlanner.defaultPattern,val splitDays:Boolean=false,val outings:Boolean=false,
    val datePreset:ExportDatePreset?=null) {
    init {require(filename.length<=4096)}
    /** This selection with its rolling range, if any, worked out for the day of [now] in [zone]. */
    fun resolved(now:Instant=Instant.now(),zone:ZoneId=ZoneId.systemDefault()):ExportSelection {
        val preset=datePreset ?: return this
        val today=now.atZone(zone).toLocalDate()
        return copy(options=options.copy(from=preset.firstDay(today).atStartOfDay(zone).toInstant(),until=today.plusDays(1).atStartOfDay(zone).toInstant().minusNanos(1),zone=zone))
    }
    /** True when both export the same files: the order of formats and the day a rolling range was last resolved don't count. */
    fun sameExport(other:ExportSelection,now:Instant=Instant.now(),zone:ZoneId=ZoneId.systemDefault()):Boolean {
        fun ExportSelection.comparable()=resolved(now,zone).copy(format=ExportFormat.json,additionalFormats=additionalFormats+format)
        return comparable()==other.comparable()
    }
}

/** Invalid saved filters require explicit reset; never silently broaden an export to all history. */
object ExportSelectionCodec {
    fun encode(value:ExportSelection):String=JsonObject().apply {
        addProperty("version",2);addProperty("format",value.format.name);addProperty("outings",value.outings)
        add("additionalFormats",com.google.gson.JsonArray().apply {value.additionalFormats.sortedBy {it.ordinal}.forEach {add(it.name)}})
        addProperty("filename",value.filename);addProperty("splitDays",value.splitDays)
        value.datePreset?.let {addProperty("datePreset",it.name)}
        val o=value.options
        addProperty("kind",o.kind.name);addProperty("from",o.from.toString());addProperty("until",o.until.toString());addProperty("zone",o.zone.id)
        o.startTime?.let {addProperty("startTime",it.toString())};o.endTime?.let {addProperty("endTime",it.toString())}
        addProperty("completedOnly",o.completedOnly);addProperty("minimumVisitMinutes",o.minimumVisitMinutes)
        addProperty("excludeOutliers",o.excludeOutliers);o.maximumAccuracy?.let {addProperty("maximumAccuracy",it)}
        addProperty("visitCoordinates",o.visitCoordinates);addProperty("visitName",o.visitName);addProperty("visitAddress",o.visitAddress)
        addProperty("visitNotes",o.visitNotes);addProperty("visitDuration",o.visitDuration)
        addProperty("pointAltitude",o.pointAltitude);addProperty("pointSpeed",o.pointSpeed);addProperty("pointAccuracy",o.pointAccuracy);addProperty("pointOutlier",o.pointOutlier)
    }.toString()

    fun decode(saved:String?):ExportSelection {
        if(saved==null) return ExportSelection()
        require(saved.length<=16_384)
        val json=JsonParser.parseString(saved).asJsonObject
        fun text(name:String):String {val v=json[name];require(v?.isJsonPrimitive==true && v.asJsonPrimitive.isString);return v.asString}
        fun boolean(name:String):Boolean {val v=json[name];require(v?.isJsonPrimitive==true && v.asJsonPrimitive.isBoolean);return v.asBoolean}
        fun long(name:String):Long {val v=json[name];require(v?.isJsonPrimitive==true && v.asJsonPrimitive.isNumber);return requireNotNull(v.asString.toLongOrNull())}
        val version=long("version");require(version in 1L..2L)
        val outings=if(version==2L) boolean("outings") else {require(!json.has("outings"));false}
        val maximum=json["maximumAccuracy"]?.let {require(it.isJsonPrimitive && it.asJsonPrimitive.isNumber);it.asDouble.also {v->require(v.isFinite() && v>0)}}
        val formats=json["additionalFormats"].asJsonArray.map {require(it.isJsonPrimitive && it.asJsonPrimitive.isString);ExportFormat.valueOf(it.asString)}.toSet()
        return ExportSelection(ExportFormat.valueOf(text("format")),formats,
            ExportOptions(kind=DataKind.valueOf(text("kind")),from=Instant.parse(text("from")),until=Instant.parse(text("until")),zone=ZoneId.of(text("zone")),
                startTime=json["startTime"]?.let {LocalTime.parse(text("startTime"))},endTime=json["endTime"]?.let {LocalTime.parse(text("endTime"))},
                completedOnly=boolean("completedOnly"),minimumVisitMinutes=long("minimumVisitMinutes"),excludeOutliers=boolean("excludeOutliers"),maximumAccuracy=maximum,
                visitCoordinates=boolean("visitCoordinates"),visitName=boolean("visitName"),visitAddress=boolean("visitAddress"),visitNotes=boolean("visitNotes"),visitDuration=boolean("visitDuration"),
                pointAltitude=boolean("pointAltitude"),pointSpeed=boolean("pointSpeed"),pointAccuracy=boolean("pointAccuracy"),pointOutlier=boolean("pointOutlier")),
            text("filename"),boolean("splitDays"),outings,json["datePreset"]?.let {ExportDatePreset.valueOf(text("datePreset"))})
    }
}
