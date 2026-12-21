package com.bontecou.whereday

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bontecou.whereday.data.VisitOverlap
import com.bontecou.whereday.domain.*
import com.bontecou.whereday.platform.AppGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/** A stop's display name and where it came from; a saved place wins over a geocoder result. */
internal data class PhotoStopName(val name:String,val address:String?,val saved:Boolean)

/** Everything the suggestions sheet reads or writes, so tests can supply fixed photos and an in-memory journal. */
internal interface PhotoVisitSuggestionSource {
    /** Photos readable and their original locations allowed. */
    fun canRead():Boolean
    suspend fun fixes(range:HistoryRange):List<PhotoFix>
    /** Arrival and departure of every stored visit; recorded and imported visits always win over suggestions. */
    suspend fun existingVisits():List<Pair<Instant,Instant?>>
    suspend fun savedPlaces():List<SavedPlace>
    /** Reverse geocoding; null when unavailable or turned off. */
    suspend fun reverse(coordinate:Coordinate):PhotoStopName?
    suspend fun save(visit:Visit)
    suspend fun dismissed():Set<String>
    suspend fun dismiss(id:String)
    fun permissions():Array<String>
}

internal class GraphPhotoVisitSuggestionSource(private val graph:AppGraph):PhotoVisitSuggestionSource {
    override fun canRead()=graph.photoAccess.current()!=com.bontecou.whereday.platform.PhotoLibraryAccess.None && graph.photoAccess.originalLocationsAllowed()
    override suspend fun fixes(range:HistoryRange)=graph.photoVisitFixes.fixes(range)
    override suspend fun existingVisits():List<Pair<Instant,Instant?>> {
        val visits=ArrayList<Pair<Instant,Instant?>>()
        graph.journalCommands.forEachVisit(com.bontecou.whereday.data.JournalDateRange(Instant.EPOCH,Instant.now())) {visits+=it.arrivedAt to it.departedAt}
        return visits
    }
    override suspend fun savedPlaces():List<SavedPlace> {
        val places=ArrayList<SavedPlace>()
        graph.journalCommands.forEachSavedPlace {places+=it}
        return places
    }
    override suspend fun reverse(coordinate:Coordinate):PhotoStopName? =
        try {graph.placeLookup.reverse(coordinate)?.let {PhotoStopName(it.name,it.address,false)}} catch(e:CancellationException) {throw e} catch(_:Exception) {null}
    override suspend fun save(visit:Visit) {graph.history.saveVisit(visit,null)}
    override suspend fun dismissed()=graph.preferences.settings.first().dismissedPhotoVisits
    override suspend fun dismiss(id:String) {graph.preferences.update {it.copy(dismissedPhotoVisits=it.dismissedPhotoVisits+id)}}
    override fun permissions()=graph.photoAccess.requestPermissions()+Manifest.permission.ACCESS_MEDIA_LOCATION
}

/** Suggested visits built from geotagged photos (iOS PhotoVisitSuggestionsView). Nothing is saved until the person adds it. */
@Composable internal fun PhotoVisitSuggestionsSheet(graph:AppGraph,onDismiss:()->Unit) {
    val source=remember(graph) {GraphPhotoVisitSuggestionSource(graph)}
    WorkspaceModalBottomSheet(onDismiss,fullHeight=true) {PhotoVisitSuggestionsPanel(source,onDismiss)}
}

@Composable internal fun PhotoVisitSuggestionsPanel(source:PhotoVisitSuggestionSource,onDone:()->Unit,now:()->Instant={Instant.now()}) {
    val scope=rememberCoroutineScope()
    var weeks by rememberSaveable {mutableIntStateOf(PhotoVisitSuggestionRange.defaultWeeks)}
    var canRead by remember {mutableStateOf(source.canRead())}
    var suggestions by remember {mutableStateOf<List<SuggestedPhotoVisit>>(emptyList())}
    var names by remember {mutableStateOf<Map<String,PhotoStopName>>(emptyMap())}
    var loading by remember {mutableStateOf(false)}
    var failed by remember {mutableStateOf(false)}
    var message by remember {mutableStateOf<Int?>(null)}
    var adding by remember {mutableStateOf<String?>(null)}
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {canRead=source.canRead()}
    val zone=ZoneId.systemDefault()
    val clock=rememberClockFormatter()
    val dateTime=remember(clock) {java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM,java.time.format.FormatStyle.SHORT).withLocale(java.util.Locale.getDefault()).withZone(zone)}
    val fallbackName=stringResource(R.string.photo_suggestions_stop)

    LaunchedEffect(weeks,canRead) {
        if(!canRead) return@LaunchedEffect
        loading=true;failed=false
        try {
            val range=PhotoVisitSuggestionRange.range(weeks,now(),zone)
            val photos=source.fixes(range)
            // A suggestion must end inside the window, as iOS filters by departedAt >= range start.
            val kept=PhotoVisitClusterer.removingOverlaps(PhotoVisitClusterer.cluster(photos).filter {it.departedAt>=range.from},source.existingVisits(),source.dismissed())
                .sortedByDescending {it.arrivedAt}
            suggestions=kept
            loading=false
            // Saved places name a stop first; reverse geocoding covers the rest.
            val places=source.savedPlaces()
            val resolved=names.toMutableMap()
            for(s in kept) if(s.id !in resolved) PhotoVisitClusterer.savedPlace(s.coordinate,places)?.let {resolved[s.id]=PhotoStopName(it.name,it.address,true)}
            names=resolved.toMap()
            for(s in kept) if(s.id !in resolved) source.reverse(s.coordinate)?.let {resolved[s.id]=it;names=resolved.toMap()}
        } catch(e:CancellationException) {throw e}
        catch(_:Exception) {failed=true;loading=false}
    }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=20.dp).padding(bottom=24.dp).testTag("photo-visit-suggestions"),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(stringResource(R.string.photo_suggestions_title),Modifier.weight(1f).semantics {heading()},style=WdType.title2,color=wd.textPrimary)
            TextButton(onDone,Modifier.testTag("photo-visit-done")) {Text(stringResource(R.string.photo_suggestions_done))}
        }
        if(!canRead) {
            Text(stringResource(R.string.photo_suggestions_no_access),Modifier.testTag("photo-visit-access-message"),style=MaterialTheme.typography.bodyMedium,color=wd.textMuted)
            WdButton(stringResource(R.string.photo_suggestions_allow),{request.launch(source.permissions())},Modifier.testTag("photo-visit-allow"))
        } else {
            Text(stringResource(R.string.photo_suggestions_range,weeks),Modifier.testTag("photo-visit-range"),style=WdType.caption,color=wd.textMuted)
            if(loading) Text(stringResource(R.string.photo_suggestions_loading),Modifier.testTag("photo-visit-loading"),style=MaterialTheme.typography.bodyMedium,color=wd.textMuted)
            else if(failed) Text(stringResource(R.string.photo_suggestions_failed),Modifier.testTag("photo-visit-failed"),style=MaterialTheme.typography.bodyMedium,color=wd.inkRust)
            else if(suggestions.isEmpty()) Text(stringResource(R.string.photo_suggestions_empty,weeks),Modifier.testTag("photo-visit-empty"),style=MaterialTheme.typography.bodyMedium,color=wd.textMuted)
            suggestions.forEachIndexed {index,suggestion->
                val resolved=names[suggestion.id]
                WdCard(Modifier.fillMaxWidth().testTag("photo-visit-row-$index")) {
                    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text(resolved?.name ?: fallbackName,Modifier.testTag("photo-visit-suggestion-$index"),style=MaterialTheme.typography.titleMedium.copy(fontWeight=FontWeight.SemiBold),color=wd.textPrimary)
                        Text(stringResource(R.string.photo_suggestions_detail,dateTime.format(suggestion.arrivedAt),clock.format(suggestion.departedAt),
                            pluralStringResource(R.plurals.photo_suggestions_photos,suggestion.photoCount,suggestion.photoCount)),style=WdType.caption,color=wd.textMuted)
                        WdButton(stringResource(R.string.photo_suggestions_add),{
                            if(adding!=null) return@WdButton
                            adding=suggestion.id
                            scope.launch {
                                try {
                                    val stamp=now()
                                    // A margin past the newest photo can land in the future; a stored visit cannot.
                                    val visit=Visit(coordinate=suggestion.coordinate,arrivedAt=suggestion.arrivedAt,departedAt=minOf(suggestion.departedAt,stamp),
                                        name=resolved?.name ?: fallbackName,address=resolved?.address,source=VisitSource.manual,confirmation=Confirmation.confirmed,
                                        confirmedAt=stamp,updatedAt=stamp,placeSource=if(resolved!=null && !resolved.saved) "coreLocationGeocode" else "userEntered")
                                    source.save(visit)
                                    message=null
                                    suggestions=suggestions.filter {it.id!=suggestion.id}
                                } catch(e:CancellationException) {throw e}
                                catch(_:VisitOverlap) {message=R.string.photo_suggestions_overlap}
                                catch(_:Exception) {message=R.string.photo_suggestions_add_failed}
                                finally {adding=null}
                            }
                        },Modifier.testTag("photo-visit-add-$index"),emphasis=WdEmphasis.primary,enabled=adding==null)
                        WdButton(stringResource(R.string.photo_suggestions_dismiss),{
                            scope.launch {
                                try {source.dismiss(suggestion.id);suggestions=suggestions.filter {it.id!=suggestion.id}}
                                catch(e:CancellationException) {throw e} catch(_:Exception) {message=R.string.photo_suggestions_add_failed}
                            }
                        },Modifier.testTag("photo-visit-dismiss-$index"))
                    }
                }
            }
            message?.let {Text(stringResource(it),Modifier.testTag("photo-visit-message"),style=MaterialTheme.typography.bodyMedium,color=wd.inkRust)}
            WdButton(stringResource(R.string.photo_suggestions_further_back),{weeks+=PhotoVisitSuggestionRange.defaultWeeks},Modifier.testTag("photo-visit-further-back"),enabled=!loading)
        }
    }
}
