package com.bontecou.whereday

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import com.bontecou.whereday.data.SavedPlacesChanged
import com.bontecou.whereday.domain.SavedPlaceMergePlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.bontecou.whereday.domain.PlaceVisitIndex
import com.bontecou.whereday.domain.SavedPlace
import com.bontecou.whereday.domain.UnsavedPlaceSuggestion
import com.bontecou.whereday.domain.Visit
import com.bontecou.whereday.platform.AppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Locale

/** The iOS PlaceRhythm, ported: visit count, median stay, time this year and seconds present per weekday × hour. */
internal class PlaceRhythm(visits:List<Visit>,now:Instant,private val zone:ZoneId) {
    val visitCount=visits.size
    val typicalStay:Duration?
    val timeThisYear:Duration
    /** [weekday 1..7 (ISO, Monday=1)][hour 0..23] seconds. */
    private val cells=Array(8) {LongArray(24)}
    private val maximum:Long
    enum class Part {mornings,midday,afternoons,evenings,nights}
    enum class Leaning {weekday,weekend,any}
    init {
        val durations=visits.mapNotNull {v->v.departedAt?.takeIf {it>v.arrivedAt}?.let {Duration.between(v.arrivedAt,it)}}.sorted()
        typicalStay=durations.getOrNull(durations.size/2)
        val yearStart=now.atZone(zone).toLocalDate().withDayOfYear(1).atStartOfDay(zone).toInstant()
        var year=0L
        for(visit in visits) {
            val end=minOf(visit.departedAt ?: now,now)
            if(!end.isAfter(visit.arrivedAt)) continue
            year+=maxOf(0,Duration.between(maxOf(visit.arrivedAt,yearStart),end).seconds)
            // A week is enough to show the pattern without walking a stale open visit hour by hour.
            val rhythmEnd=minOf(end,visit.arrivedAt.plus(Duration.ofDays(7)))
            var cursor=visit.arrivedAt
            while(cursor<rhythmEnd) {
                val local=cursor.atZone(zone)
                val hourEnd=local.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant()
                val segmentEnd=minOf(hourEnd,rhythmEnd)
                cells[local.dayOfWeek.value][local.hour]+=Duration.between(cursor,segmentEnd).seconds
                cursor=segmentEnd
            }
        }
        timeThisYear=Duration.ofSeconds(year)
        maximum=cells.maxOf {it.maxOrNull() ?: 0}
    }
    /** 0 means never; 1–3 are thirds of the busiest hour. */
    fun level(weekday:Int,hour:Int):Int {
        val value=cells[weekday][hour]
        if(value<=0 || maximum<=0) return 0
        return minOf(3,((value.toDouble()/maximum)*3).toInt()+1)
    }
    private val peak:Pair<Int,Int>? get() {
        if(maximum<=0) return null
        for(day in 1..7) for(hour in 0..23) if(cells[day][hour]==maximum) return day to hour
        return null
    }
    /** An honest one-line read of the pattern, e.g. mostly weekday evenings; null below three visits. */
    val summary:Pair<Leaning,Part>? get() {
        val (_,hour)=peak ?: return null
        if(visitCount<3) return null
        val total=cells.sumOf {it.sum()}
        val weekend=cells[6].sum()+cells[7].sum()
        val part=when(hour) {in 5..10->Part.mornings;in 11..13->Part.midday;in 14..16->Part.afternoons;in 17..21->Part.evenings;else->Part.nights}
        val leaning=when {total>0 && weekend.toDouble()/total>=0.6->Leaning.weekend;total>0 && weekend.toDouble()/total<=0.15->Leaning.weekday;else->Leaning.any}
        return leaning to part
    }
    companion object {
        fun duration(value:Duration):String {
            val minutes=maxOf(0,value.toMinutes())
            if(minutes<60) return "${minutes}m"
            val hours=minutes/60
            if(hours>=48) return "${hours/24}d ${hours%24}h"
            return if(minutes%60==0L) "${hours}h" else "${hours}h ${minutes%60}m"
        }
        fun hours(value:Duration)=if(value<Duration.ofHours(1)) duration(value) else "${value.toHours()}h"
    }
}

/**
 * The Place board (iOS PlaceDetailView): map, name, actions, the three figures, the weekday × hour rhythm and recent visits.
 * [index] is the library's own, so a visit counts for one place only and the totals match the list; null while it loads.
 */
@Composable internal fun PlaceDetailScreen(graph:AppGraph,place:SavedPlace,index:PlaceVisitIndex?,back:()->Unit,edit:()->Unit,places:List<SavedPlace> = emptyList(),unsaved:UnsavedPlaceSuggestion?=null,metric:Boolean=true,onSaved:()->Unit={},openVisit:(Visit)->Unit) {
    BackHandler(onBack=back)
    val zone=ZoneId.systemDefault()
    val locale=LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val visits=remember(index,place.id,unsaved?.id) {index?.let {if(unsaved==null) it.visits(place) else unsaved.visits(it)}}
    val scope=rememberCoroutineScope()
    var renaming by rememberSaveable {mutableStateOf(false)}
    var draftName by rememberSaveable {mutableStateOf("")}
    var noting by rememberSaveable {mutableStateOf(false)}
    var draftNote by rememberSaveable {mutableStateOf("")}
    var merging by rememberSaveable {mutableStateOf(false)}
    var pending by remember {mutableStateOf<Pair<SavedPlace,SavedPlaceMergePlan>?>(null)}
    var failure by remember {mutableStateOf<Int?>(null)}
    var working by remember {mutableStateOf(false)}
    fun run(error:Int,after:()->Unit={},block:suspend ()->Unit) {
        if(working) return
        working=true;failure=null
        scope.launch {try {block();after()} catch(e:Exception) {if(e is CancellationException) throw e;failure=if(e is SavedPlacesChanged) R.string.saved_changed else error} finally {working=false}}
    }
    val rhythm=remember(visits) {visits?.let {PlaceRhythm(it,Instant.now(),zone)}}
    val ink=placeInk(place.id)
    PlaceDetailDialogs(graph,place,places,index,metric,noting,draftNote,{draftNote=it},{noting=false},merging,{merging=false},pending,{pending=it},{error,after,block->run(error,after,block)})
    Column(Modifier.fillMaxSize().background(wd.surface).verticalScroll(rememberScrollState()).semantics {testTagsAsResourceId=true}.testTag("place-detail")) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal=12.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
            WdBackChip(stringResource(R.string.shell_places),back,Modifier.testTag("place-detail-back"))
            Spacer(Modifier.weight(1f))
            if(unsaved!=null) WdExtendedFab(stringResource(R.string.saved_save_place),Icons.Outlined.Add,{run(R.string.place_detail_save_error,onSaved) {graph.savedPlaces.save(place,null)}},Modifier.testTag("place-detail-save"))
            else WdExtendedFab(stringResource(R.string.place_detail_edit),Icons.Outlined.Edit,edit,Modifier.testTag("place-detail-edit"))
        }
        // A still sketch of the match radius in the place's ink; the journal map shows the real streets.
        PlaceRadiusSketch(ink,place.radius,Modifier.padding(horizontal=16.dp).fillMaxWidth().height(180.dp))
        Column(Modifier.padding(start=20.dp,end=20.dp,top=20.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text(if(unsaved!=null) stringResource(R.string.saved_unsaved_label).uppercase() else place.kind?.let {stringResource(it.label).uppercase()} ?: stringResource(R.string.place_detail_kind).uppercase(),style=WdType.caption2.copy(letterSpacing=0.127.em),color=wd.textMuted)
            Text(place.name,style=WdType.pageTitle.copy(fontSize=34.sp,lineHeight=40.sp),color=wd.textPrimary,modifier=Modifier.semantics {heading()})
            place.address?.let {Text(it,style=MaterialTheme.typography.bodyMedium,color=wd.textMuted)}
            Text(stringResource(R.string.place_detail_radius,place.radius.toInt()),style=WdType.caption2,color=wd.textMuted)
            if(!place.notes.isNullOrBlank()) Text(place.notes.orEmpty(),Modifier.padding(top=8.dp).testTag("place-notes"),style=MaterialTheme.typography.bodyMedium,color=wd.textPrimary)
        }
        if(unsaved==null) {
            Row(Modifier.padding(horizontal=16.dp).padding(top=12.dp).horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                WdChip(stringResource(R.string.place_detail_rename),false,{draftName=place.name;renaming=true},Modifier.heightIn(min=44.dp).testTag("place-rename"),enabled=!working)
                WdChip(stringResource(if(place.notes.isNullOrBlank()) R.string.place_detail_add_note else R.string.place_detail_edit_note),false,{draftNote=place.notes.orEmpty();noting=true},Modifier.heightIn(min=44.dp).testTag("place-note"),enabled=!working)
                if(places.size>1) WdChip(stringResource(R.string.place_detail_merge),false,{merging=true},Modifier.heightIn(min=44.dp).testTag("place-merge"),enabled=!working)
            }
            if(renaming) Row(Modifier.padding(horizontal=16.dp).padding(top=8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                OutlinedTextField(draftName,{draftName=it},singleLine=true,colors=wdTextFieldColors(),modifier=Modifier.weight(1f).testTag("place-rename-field"))
                TextButton(enabled=draftName.isNotBlank() && !working,onClick={run(R.string.place_detail_save_error,{renaming=false}) {graph.savedPlaces.save(place.copy(name=draftName.trim()),place)}},modifier=Modifier.testTag("place-rename-save")) {Text(stringResource(R.string.visit_save))}
                TextButton(onClick={renaming=false}) {Text(stringResource(R.string.visit_cancel),color=wd.textMuted)}
            }
            failure?.let {Text(stringResource(it),Modifier.padding(horizontal=20.dp,vertical=8.dp),style=MaterialTheme.typography.bodyMedium,color=wd.inkRust)}
        }
        val value=rhythm
        if(value==null) WdLoading() else {
            Row(Modifier.padding(horizontal=16.dp).padding(top=16.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(wd.containerLow).padding(horizontal=20.dp,vertical=16.dp),
                horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                PlaceFigure(java.text.NumberFormat.getIntegerInstance(locale).format(value.visitCount),stringResource(R.string.place_detail_visits),Modifier.weight(1f),Modifier.testTag("place-figure-visits"))
                PlaceFigure(value.typicalStay?.let {PlaceRhythm.duration(it)} ?: "—",stringResource(R.string.place_detail_typical),Modifier.weight(1f))
                PlaceFigure(PlaceRhythm.hours(value.timeThisYear),stringResource(R.string.place_detail_this_year,LocalDate.now(zone).year),Modifier.weight(1f))
            }
            Column(Modifier.padding(horizontal=16.dp).padding(top=12.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(wd.containerLow).padding(horizontal=20.dp,vertical=16.dp).testTag("place-rhythm"),
                verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Row(Modifier.fillMaxWidth().padding(bottom=8.dp),verticalAlignment=Alignment.Bottom) {
                    Text(stringResource(R.string.place_detail_rhythm).uppercase(),Modifier.weight(1f),style=WdType.eyebrow,color=wd.textMuted)
                    value.summary?.let {(leaning,part)->Text(rhythmSummary(leaning,part),style=WdType.serifBody.copy(fontStyle=FontStyle.Italic),color=wd.textPrimary)}
                }
                val firstDay=WeekFields.of(locale).firstDayOfWeek
                val hours=7..22
                val dots=wd.dialTick.copy(alpha=0.6f)
                (0 until 7).forEach {offset->
                    val day=firstDay.plus(offset.toLong())
                    Row(Modifier.fillMaxWidth().height(14.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text(day.getDisplayName(TextStyle.NARROW_STANDALONE,locale),Modifier.width(22.dp),style=WdType.caption2.copy(fontSize=10.sp),color=wd.textMuted)
                        Canvas(Modifier.weight(1f).fillMaxHeight()) {
                            val step=size.width/hours.count()
                            hours.forEachIndexed {i,hour->
                                val level=value.level(day.value,hour)
                                val radius=floatArrayOf(1.5f,3f,4.5f,6f)[level]*density
                                drawCircle(if(level==0) dots else ink,radius,androidx.compose.ui.geometry.Offset(step*i+step/2,size.height/2))
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(start=22.dp,top=4.dp)) {
                    hours.forEach {hour->Text(if(hour in setOf(7,11,15,19,22)) "$hour" else "",Modifier.weight(1f),style=WdType.caption2.copy(fontSize=10.sp),color=wd.textMuted)}
                }
            }
            val recent=visits.orEmpty().take(5)
            Column(Modifier.padding(horizontal=16.dp).padding(top=12.dp,bottom=24.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(wd.containerLow).padding(vertical=8.dp)) {
                Text(stringResource(R.string.place_detail_recent).uppercase(),Modifier.padding(horizontal=20.dp,vertical=8.dp),style=WdType.eyebrow,color=wd.textMuted)
                if(recent.isEmpty()) Text(stringResource(R.string.place_detail_no_visits),Modifier.padding(horizontal=20.dp,vertical=8.dp),style=MaterialTheme.typography.bodyMedium,color=wd.textMuted)
                recent.forEachIndexed {index,visit->
                    if(index>0) WdDivider(Modifier.padding(start=20.dp))
                    Row(Modifier.fillMaxWidth().clickable(role=Role.Button) {openVisit(visit)}.heightIn(min=56.dp).padding(horizontal=20.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text(visitRange(visit,zone,locale),Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge,color=wd.textPrimary)
                        Text(visit.departedAt?.let {PlaceRhythm.duration(Duration.between(visit.arrivedAt,it))} ?: stringResource(R.string.timeline_redesign_now),style=WdType.caption,color=wd.textMuted)
                    }
                }
            }
        }
    }
}

/** Note editor and merge flow for [PlaceDetailScreen]. */
@Composable private fun PlaceDetailDialogs(graph:AppGraph,place:SavedPlace,places:List<SavedPlace>,index:PlaceVisitIndex?,metric:Boolean,noting:Boolean,draftNote:String,setNote:(String)->Unit,closeNote:()->Unit,
    merging:Boolean,closeMerge:()->Unit,pending:Pair<SavedPlace,SavedPlaceMergePlan>?,setPending:(Pair<SavedPlace,SavedPlaceMergePlan>?)->Unit,run:(Int,()->Unit,suspend ()->Unit)->Unit) {
    if(noting) WorkspaceAlertDialog(onDismissRequest=closeNote,title={Text(stringResource(if(place.notes.isNullOrBlank()) R.string.place_detail_add_note else R.string.place_detail_edit_note),style=WdType.title2)},
        text={OutlinedTextField(draftNote,setNote,minLines=3,colors=wdTextFieldColors(),modifier=Modifier.fillMaxWidth().semantics {testTagsAsResourceId=true}.testTag("place-note-field"))},
        confirmButton={TextButton(modifier=Modifier.semantics {testTagsAsResourceId=true}.testTag("place-note-save"),onClick={run(R.string.place_detail_save_error,closeNote) {graph.savedPlaces.save(place.copy(notes=draftNote.trim().ifEmpty {null}),place)}}) {Text(stringResource(R.string.visit_save),fontWeight=FontWeight.SemiBold)}},
        dismissButton={TextButton(onClick=closeNote) {Text(stringResource(R.string.visit_cancel),color=wd.textMuted)}})
    if(merging && pending==null) WorkspaceAlertDialog(onDismissRequest=closeMerge,title={Text(stringResource(R.string.place_detail_merge_pick),style=WdType.title2)},
        text={PlaceMergePicker(place,places,index,metric) {other->
            run(R.string.place_detail_merge_error,{}) {
                val plan=withContext(Dispatchers.Default) {
                    SavedPlaceMergePlan.build(place,other,places,graph.history.dao.rangeVisits(Instant.EPOCH,Instant.now().plusSeconds(86_400)).map {it.value})
                }
                setPending(other to plan)
            }
        }},confirmButton={},dismissButton={TextButton(onClick=closeMerge) {Text(stringResource(R.string.visit_cancel),color=wd.textMuted)}})
    pending?.let {(other,plan)->WorkspaceAlertDialog(onDismissRequest={setPending(null);closeMerge()},title={Text(stringResource(R.string.place_detail_merge_confirm_title,plan.removedName,plan.keptName),style=WdType.title2)},
        text={Column(Modifier.verticalScroll(rememberScrollState()).semantics {testTagsAsResourceId=true},verticalArrangement=Arrangement.spacedBy(12.dp)) {
            if(plan.radiusGrows) Text(stringResource(R.string.place_detail_merge_radius,stringResource(R.string.nearby_meters,NumberFormat.getIntegerInstance(LocalConfiguration.current.locales[0] ?: Locale.getDefault()).format(plan.mergedRadius))),Modifier.testTag("place-merge-radius"),color=wd.textPrimary)
            if(!plan.coversRemovedPlace) Text(stringResource(R.string.place_detail_merge_far,plan.removedName),Modifier.testTag("place-merge-far"),color=wd.inkRust)
            // Last, because it ends with "This can't be undone."
            Text(stringResource(R.string.place_detail_merge_confirm_body,plan.affectedVisitCount,plan.keptName,plan.removedName),color=wd.textPrimary)
        }},
        confirmButton={TextButton(modifier=Modifier.semantics {testTagsAsResourceId=true}.testTag("place-merge-confirm"),onClick={run(R.string.place_detail_merge_error,{setPending(null);closeMerge()}) {graph.savedPlaces.merge(place,other)}}) {Text(stringResource(R.string.place_detail_merge_action),color=wd.inkRust,fontWeight=FontWeight.SemiBold)}},
        dismissButton={TextButton(onClick={setPending(null);closeMerge()}) {Text(stringResource(R.string.visit_cancel),color=wd.textMuted)}})}
}

/** Picks the saved place to fold into [place], nearest first, with its distance and visit count (iOS PlaceMergePicker). */
@Composable private fun PlaceMergePicker(place:SavedPlace,places:List<SavedPlace>,index:PlaceVisitIndex?,metric:Boolean,pick:(SavedPlace)->Unit) {
    val locale=LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    var query by rememberSaveable {mutableStateOf("")}
    val others=remember(place,places) {places.filter {it.id!=place.id}.map {it to place.coordinate.distanceTo(it.coordinate)}.sortedBy {it.second}}
    val matches=remember(others,query,locale) {val key=savedPlaceSearchKey(query.trim(),locale);others.filter {key in savedPlaceSearchKey(it.first.name,locale)}}
    Column(Modifier.semantics {testTagsAsResourceId=true},verticalArrangement=Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(query,{query=it},placeholder={Text(stringResource(R.string.visit_saved_search))},singleLine=true,colors=wdTextFieldColors(),
            leadingIcon={Icon(Icons.Outlined.Search,null,tint=wd.textMuted)},modifier=Modifier.fillMaxWidth().testTag("place-merge-search"))
        LazyColumn(Modifier.weight(1f,fill=false).testTag("place-merge-list")) {
            if(matches.isEmpty()) item {Text(stringResource(R.string.saved_no_match),Modifier.padding(vertical=12.dp),style=MaterialTheme.typography.bodyMedium,color=wd.textMuted)}
            items(matches,key={it.first.id}) {(other,distance)->
                Row(Modifier.fillMaxWidth().clickable(role=Role.Button) {pick(other)}.testTag("place-merge-${other.id}").heightIn(min=56.dp).padding(vertical=8.dp),
                    horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(placeInk(other.id)))
                    Column(Modifier.weight(1f)) {
                        Text(other.name,style=MaterialTheme.typography.bodyLarge,color=wd.textPrimary)
                        Text(stringResource(R.string.nearby_distance,nearbyDistanceText(distance,metric,locale)),style=WdType.caption,color=wd.textMuted)
                    }
                    index?.let {Text(placeVisitCount(it.visits(other).size),style=WdType.caption,color=wd.textMuted)}
                }
            }
        }
        Text(stringResource(R.string.place_detail_merge_hint,place.name),style=WdType.caption,color=wd.textMuted)
    }
}

@Composable private fun PlaceFigure(value:String,label:String,modifier:Modifier,valueModifier:Modifier=Modifier) {
    Column(modifier,verticalArrangement=Arrangement.spacedBy(2.dp)) {
        Text(value,valueModifier,style=WdType.figure.copy(fontSize=28.sp),color=wd.textPrimary,maxLines=1)
        Text(label.uppercase(),style=WdType.caption2.copy(fontSize=10.sp,letterSpacing=0.1.em),color=wd.textMuted,maxLines=2)
    }
}

@Composable private fun rhythmSummary(leaning:PlaceRhythm.Leaning,part:PlaceRhythm.Part):String {
    val partText=stringResource(when(part) {
        PlaceRhythm.Part.mornings->R.string.place_rhythm_mornings;PlaceRhythm.Part.midday->R.string.place_rhythm_midday
        PlaceRhythm.Part.afternoons->R.string.place_rhythm_afternoons;PlaceRhythm.Part.evenings->R.string.place_rhythm_evenings
        PlaceRhythm.Part.nights->R.string.place_rhythm_nights
    })
    return stringResource(when(leaning) {PlaceRhythm.Leaning.weekday->R.string.place_rhythm_weekday;PlaceRhythm.Leaning.weekend->R.string.place_rhythm_weekend;else->R.string.place_rhythm_any},partText)
}

private fun visitRange(visit:Visit,zone:ZoneId,locale:Locale):String {
    val day=visit.arrivedAt.atZone(zone).toLocalDate()
    val dayLabel=day.format(DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale,"EEEMMMd"),locale))
    val time=DateTimeFormatter.ofPattern("HH:mm").withZone(zone)
    return visit.departedAt?.let {"$dayLabel · ${time.format(visit.arrivedAt)} – ${time.format(it)}"} ?: "$dayLabel · ${time.format(visit.arrivedAt)}"
}

/** The board's paper map card: a faint street grid with the match radius ring and centre pin in the place's ink. */
@Composable private fun PlaceRadiusSketch(ink:Color,radius:Double,modifier:Modifier) {
    val street=wd.border;val paper=wd.containerHigh;val surface=wd.surface
    val description=stringResource(R.string.place_detail_map_description,radius.toInt())
    Canvas(modifier.clip(RoundedCornerShape(28.dp)).background(paper).semantics {contentDescription=description}) {
        val step=size.width/6
        for(i in 1..6) {
            drawLine(street,androidx.compose.ui.geometry.Offset(step*i,0f),androidx.compose.ui.geometry.Offset(step*i,size.height),1.2f*density)
            drawLine(street,androidx.compose.ui.geometry.Offset(0f,size.height/4*i),androidx.compose.ui.geometry.Offset(size.width,size.height/4*i),1.2f*density)
        }
        val ring=(size.minDimension*0.18f+(radius/300.0).coerceIn(0.0,1.0).toFloat()*size.minDimension*0.18f)
        drawCircle(ink.copy(alpha=0.14f),ring,center)
        drawCircle(ink,ring,center,style=androidx.compose.ui.graphics.drawscope.Stroke(1.5f*density,pathEffect=androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4f*density,4f*density))))
        drawCircle(surface,13f*density,center)
        drawCircle(ink,10f*density,center)
    }
}
