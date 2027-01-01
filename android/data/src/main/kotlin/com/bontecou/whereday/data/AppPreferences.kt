package com.bontecou.whereday.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

/**
 * A settings file that can't be parsed would otherwise fail every read, and nearly every
 * screen reads settings, so the app would crash on each launch until its storage was
 * cleared (which also deletes the journal). It is replaced with fresh settings instead.
 */
internal val settingsCorruptionHandler=ReplaceFileCorruptionHandler {AppPreferences.recoveredPreferences()}
/** [AppSettings.setupSwitch] before the service has started the setup recording. */
const val SETUP_SWITCH_PENDING="pending"
/** The stored value of the Automatic default transport mode. */
const val AUTOMATIC_TRAVEL_MODE="automatic"
private val Context.preferenceStore by preferencesDataStore("settings",corruptionHandler=settingsCorruptionHandler)
data class AppSettings(val onboarded: Boolean = false, val appearance: String = "system", val metric: Boolean = true, val distanceFilter: Int = 5, val stopAfterHours: Int = 0, val networkGeocoding: Boolean = true, val exportFolder: String? = null,
    val inferredEnabled: Boolean=true,val inferredGapMinutes: Int=30,val inferredMinimumMinutes: Int=0,val inferredMinimumPoints: Int=1,val exportConfiguration:String?=null,val showOutliers:Boolean=false,val photoEpoch:String="",val showPhotoMarkers:Boolean=false,val showPhotoImages:Boolean=true,val requestPhotoLocations:Boolean=false,val automaticPhotoSync:Boolean=false,
    val roadDisplayEnabled:Boolean=false,val roadAccessRevision:String="",val showPhotoDots:Boolean=false,
    /** Set once this install first has verified access; the post-onboarding paywall never returns after that, even if a plan lapses. */
    val accessGateCleared:Boolean=false,
    /** What the map shows (the Layers sheet). Road matching stays [roadDisplayEnabled]; outliers stay [showOutliers]. */
    val map:MapLayerSettings=MapLayerSettings(),
    /** How route points are chosen: a [com.bontecou.whereday.domain.RouteSamplingMode] key. */
    val routeSamplingMode:String=com.bontecou.whereday.domain.RouteSamplingMode.distance.key,
    val routeSampleIntervalSeconds:Int=com.bontecou.whereday.domain.RouteSamplingPolicy.DEFAULT_INTERVAL_SECONDS,
    /** Onboarding's "What should it remember for you?" choices, as stable keys; null until the step is answered. */
    val onboardingIntents:Set<String>?=null,
    /** Settings › Reminders › Day recap, a [com.bontecou.whereday.domain.RecapFrequency] key; null until first set or migrated. */
    val recapFrequency:String?=null,
    /** The recap's local time, minutes after midnight (21:00 by default). */
    val recapMinute:Int=com.bontecou.whereday.domain.RecapSettings.DEFAULT_MINUTE,
    val recapSkipQuiet:Boolean=true,
    /** Place names on the lock screen; counts only when off. */
    val recapPlaceNames:Boolean=false,
    /** Ids of Suggested-from-photos stops the person dismissed (iOS dismissedPhotoVisitSuggestions). */
    val dismissedPhotoVisits:Set<String> = emptySet(),
    /** Settings › How Whereday listens › Save battery when still (iOS saveBatteryWhenStill). */
    val saveBatteryWhenStill:Boolean=false,
    /** Settings › Recording › Default transport mode: a [com.bontecou.whereday.domain.TravelMode] name, or "automatic" (iOS defaultTravelMode). */
    val defaultTravelMode:String=AUTOMATIC_TRAVEL_MODE,
    /** Archive's saved export recipes as JSON (iOS exportSavedRecipes). */
    val exportRecipes:String?=null,
    /** Set once the example recipes were added, so deleted examples stay deleted (iOS exportSeededExampleRecipes). */
    val exportRecipesSeeded:Boolean=false,
    /**
     * The first recording started from setup, while its preset (Every step) still has an auto-stop: [SETUP_SWITCH_PENDING]
     * until the service starts it, then that session's id. When that auto-stop ends the recording switches to
     * [com.bontecou.whereday.domain.RecordingPreset.afterAutoStop] instead of stopping. Any other preset or auto-stop
     * choice drops it (see [withoutStaleSetupSwitch]); null for every other recording.
     */
    val setupSwitch:String?=null) {
    /** A hand-made preset or auto-stop (Settings, the listening screen) wins over the pending setup switch. */
    fun withoutStaleSetupSwitch()=if(setupSwitch!=null && recordingPreset?.afterAutoStop==null) copy(setupSwitch=null) else this
    /** Setup chose a preset: arm the switch when it would otherwise stop the recording after 2 hours. Finishing without recording clears it. */
    fun armingSetupSwitch()=copy(setupSwitch=if(recordingPreset?.afterAutoStop!=null) SETUP_SWITCH_PENDING else null)
    /** The service started [sessionId]: the armed switch (or one left by a session a restart interrupted) belongs to it. */
    fun claimingSetupSwitch(sessionId:String)=if(setupSwitch!=null && recordingPreset?.afterAutoStop!=null) copy(setupSwitch=sessionId) else copy(setupSwitch=null)
    /** The settings after the setup recording [sessionId] reaches its limit, or null when it must stop as usual. */
    fun switchingAtLimit(sessionId:String):AppSettings?=
        if(setupSwitch==sessionId) recordingPreset?.afterAutoStop?.let {applying(it).copy(setupSwitch=null)} else null
    /** The mode new outings start with; null (Automatic) keeps inferring it from GPS speed. */
    val defaultTravelModeChoice get()=com.bontecou.whereday.domain.TravelMode.entries.firstOrNull {it.name==defaultTravelMode}
    /** The evening recap as the scheduler reads it; an unset frequency is Off. */
    val recap get()=com.bontecou.whereday.domain.RecapSettings(com.bontecou.whereday.domain.RecapFrequency.fromKey(recapFrequency) ?: com.bontecou.whereday.domain.RecapFrequency.off,
        recapMinute.takeIf {it in 0 until 24*60} ?: com.bontecou.whereday.domain.RecapSettings.DEFAULT_MINUTE,recapSkipQuiet,recapPlaceNames)
    fun withRecap(value:com.bontecou.whereday.domain.RecapSettings)=copy(recapFrequency=value.frequency.key,recapMinute=value.minuteOfDay,recapSkipQuiet=value.skipQuietDays,recapPlaceNames=value.placeNames)
    val routeSampling get()=com.bontecou.whereday.domain.RouteSamplingPolicy(com.bontecou.whereday.domain.RouteSamplingMode.fromKey(routeSamplingMode),distanceFilter,
        routeSampleIntervalSeconds.takeIf {it in com.bontecou.whereday.domain.RouteSamplingPolicy.INTERVAL_OPTIONS} ?: com.bontecou.whereday.domain.RouteSamplingPolicy.DEFAULT_INTERVAL_SECONDS)
    /** The recording preset these settings match exactly, or null when they were tuned by hand (Custom). */
    val recordingPreset get()=com.bontecou.whereday.domain.RecordingPreset.matching(com.bontecou.whereday.domain.RouteSamplingMode.fromKey(routeSamplingMode),distanceFilter,stopAfterHours)
    /** Onboarding's preselection: the matching preset, Places + routes on untouched install defaults, otherwise none. */
    val onboardingPreset get()=AppSettings().let {fresh->com.bontecou.whereday.domain.RecordingPreset.onboardingChoice(com.bontecou.whereday.domain.RouteSamplingMode.fromKey(routeSamplingMode),distanceFilter,stopAfterHours,
        untouchedDefaults=routeSamplingMode==fresh.routeSamplingMode && distanceFilter==fresh.distanceFilter && stopAfterHours==fresh.stopAfterHours)}
    /** Writes a preset's sampling mode, distance filter and auto-stop, as iOS RecordingDetail.apply does; the interval is kept. */
    fun applying(preset:com.bontecou.whereday.domain.RecordingPreset)=copy(routeSamplingMode=preset.samplingMode.key,distanceFilter=preset.distanceMeters,stopAfterHours=preset.stopAfterHours)
    val inferenceRules get()=com.bontecou.whereday.domain.InferenceRules(java.time.Duration.ofMinutes(inferredGapMinutes.toLong()),java.time.Duration.ofMinutes(inferredMinimumMinutes.toLong()),inferredMinimumPoints)
}
/** The map's persisted layer choices, mirroring iOS's @AppStorage keys where they exist. */
data class MapLayerSettings(val path:Boolean=true,
    /** GPS dots start hidden on the map-first home, as in the design; one switch brings them back. */
    val points:Boolean=false,val visits:Boolean=true,val endpoints:Boolean=true,
    /** iOS showStraightLinePathSegments: fallback straight gaps beside road-matched stretches. */
    val straightGaps:Boolean=false,
    /** The route of the recording that is running now. */
    val liveSession:Boolean=true,
    /** iOS showVisitSuggestions: the "Are you here?" card. */
    val visitSuggestions:Boolean=false,
    /** Street tiles from the online provider show by default; Layers turns them off, and that choice is remembered. */
    val online:Boolean=true,
    /** Off by default: a movement is an origin-to-destination arc. On draws the recorded GPS route (iOS mapLayer.fullRoutes). */
    val fullRoutes:Boolean=false,
    /** iOS mapMinimumStayMinutes: finished stops shorter than this are left off the map; 0 shows every stop. */
    val minimumStayMinutes:Int=0) {
    companion object {
        val minimumStayOptions=listOf(0,5,10,15,30)
        fun normalizedMinimumStay(value:Int?):Int=if(value in minimumStayOptions) value!! else 0
    }
    /** Ongoing stays always show; only a finished stop shorter than the minimum is dropped (iOS filteredVisits). */
    fun filterVisits(visits:List<com.bontecou.whereday.domain.Visit>):List<com.bontecou.whereday.domain.Visit> {
        if(minimumStayMinutes<=0) return visits
        val minimum=java.time.Duration.ofMinutes(minimumStayMinutes.toLong())
        return visits.filter {v->v.departedAt?.let {java.time.Duration.between(v.arrivedAt,it)>=minimum} ?: true}
    }
    fun layers(outliers:Boolean)=com.bontecou.whereday.domain.MapLayers(path,points,visits,endpoints,outliers)
}
class AppPreferences internal constructor(private val store:DataStore<Preferences>,private val beforeRoadPolicyChange:(String)->Unit={}) {
    constructor(context:Context,beforeRoadPolicyChange:(String)->Unit={}):this(context.preferenceStore,beforeRoadPolicyChange)
    companion object {
        /** New-install defaults, except network place lookup stays off: the person's earlier choice is unknown. Online tiles stay on so the map still shows streets. */
        internal fun recoveredPreferences():Preferences=preferencesOf(Keys.geocoding to false)
    }
    private object Keys {
        val onboarded = booleanPreferencesKey("onboarded")
        val appearance = stringPreferencesKey("appearance")
        val metric = booleanPreferencesKey("metric")
        val distance = intPreferencesKey("distance_filter")
        val hours = intPreferencesKey("stop_after_hours")
        val geocoding = booleanPreferencesKey("network_geocoding")
        val folder = stringPreferencesKey("export_folder")
        val inferred = booleanPreferencesKey("inferred_enabled")
        val inferredGap = intPreferencesKey("inferred_gap_minutes")
        val inferredDuration = intPreferencesKey("inferred_minimum_minutes")
        val inferredPoints = intPreferencesKey("inferred_minimum_points")
        val outliers=booleanPreferencesKey("show_outliers")
        val photos=booleanPreferencesKey("show_photo_markers")
        val photoImages=booleanPreferencesKey("show_photo_images")
        val photoDots=booleanPreferencesKey("show_photo_dots")
        val autoPhotos=booleanPreferencesKey("automatic_photo_sync")
        val photoLocations=booleanPreferencesKey("request_photo_picker_locations")
        val photoEpoch=stringPreferencesKey("photo_selection_epoch")
        val exports = stringPreferencesKey("export_configuration_v1")
        val roadDisplay=booleanPreferencesKey("road_display_enabled")
        val roadRevision=stringPreferencesKey("road_access_revision")
        val accessGate=booleanPreferencesKey("access_gate_cleared")
        val mapPath=booleanPreferencesKey("map_show_path")
        val mapPoints=booleanPreferencesKey("map_show_points")
        val mapVisits=booleanPreferencesKey("map_show_visits")
        val mapEndpoints=booleanPreferencesKey("map_show_endpoints")
        val mapStraight=booleanPreferencesKey("showStraightLinePathSegments")
        val mapLive=booleanPreferencesKey("map_show_live_session")
        val mapSuggestions=booleanPreferencesKey("showVisitSuggestions")
        val mapOnline=booleanPreferencesKey("map_online_tiles")
        val mapFullRoutes=booleanPreferencesKey("mapLayer.fullRoutes")
        val mapMinimumStay=intPreferencesKey("mapMinimumStayMinutes")
        val routeMode=stringPreferencesKey("route_sampling_mode")
        val routeInterval=intPreferencesKey("route_sample_interval_seconds")
        val onboardingIntents=stringSetPreferencesKey("onboarding_intents")
        val recapFrequency=stringPreferencesKey("recap_frequency")
        val recapMinute=intPreferencesKey("recap_minute")
        val recapQuiet=booleanPreferencesKey("recap_skip_quiet")
        val recapNames=booleanPreferencesKey("recap_place_names")
        val dismissedPhotoVisits=stringSetPreferencesKey("dismissed_photo_visit_suggestions")
        val saveBatteryWhenStill=booleanPreferencesKey("saveBatteryWhenStill")
        val defaultTravelMode=stringPreferencesKey("defaultTravelMode")
        val exportRecipes=stringPreferencesKey("export_recipes_v1")
        val exportRecipesSeeded=booleanPreferencesKey("export_recipes_seeded")
        val setupSwitch=stringPreferencesKey("setup_recording_switch")
    }
    private fun read(p: Preferences) = AppSettings(p[Keys.onboarded] ?: false, p[Keys.appearance] ?: "system", p[Keys.metric] ?: true, p[Keys.distance] ?: 5, p[Keys.hours] ?: 0, p[Keys.geocoding] ?: true, p[Keys.folder],
        p[Keys.inferred] ?: true,p[Keys.inferredGap] ?: 30,p[Keys.inferredDuration] ?: 0,p[Keys.inferredPoints] ?: 1,p[Keys.exports],p[Keys.outliers] ?: false,p[Keys.photoEpoch].orEmpty(),p[Keys.photos] ?: false,p[Keys.photoImages] ?: true,p[Keys.photoLocations] ?: false,p[Keys.autoPhotos] ?: false,p[Keys.roadDisplay] ?: false,p[Keys.roadRevision].orEmpty(),p[Keys.photoDots] ?: false,p[Keys.accessGate] ?: false,
        MapLayerSettings(p[Keys.mapPath] ?: true,p[Keys.mapPoints] ?: false,p[Keys.mapVisits] ?: true,p[Keys.mapEndpoints] ?: true,p[Keys.mapStraight] ?: false,p[Keys.mapLive] ?: true,p[Keys.mapSuggestions] ?: false,p[Keys.mapOnline] ?: true,p[Keys.mapFullRoutes] ?: false,MapLayerSettings.normalizedMinimumStay(p[Keys.mapMinimumStay])),
        com.bontecou.whereday.domain.RouteSamplingMode.fromKey(p[Keys.routeMode]).key,p[Keys.routeInterval]?.takeIf {it in com.bontecou.whereday.domain.RouteSamplingPolicy.INTERVAL_OPTIONS} ?: com.bontecou.whereday.domain.RouteSamplingPolicy.DEFAULT_INTERVAL_SECONDS,
        p[Keys.onboardingIntents],p[Keys.recapFrequency],p[Keys.recapMinute]?.takeIf {it in 0 until 24*60} ?: com.bontecou.whereday.domain.RecapSettings.DEFAULT_MINUTE,
        p[Keys.recapQuiet] ?: true,p[Keys.recapNames] ?: false,p[Keys.dismissedPhotoVisits].orEmpty(),p[Keys.saveBatteryWhenStill] ?: false,
        p[Keys.defaultTravelMode]?.takeIf {stored->com.bontecou.whereday.domain.TravelMode.entries.any {it.name==stored}} ?: AUTOMATIC_TRAVEL_MODE,
        p[Keys.exportRecipes],p[Keys.exportRecipesSeeded] ?: false,p[Keys.setupSwitch]?.takeIf {it.length in 1..64})
    val settings = store.data.map(::read)
    suspend fun update(transform: (AppSettings) -> AppSettings) { store.edit { p ->
        val previous=read(p)
        val value=transform(previous).withoutStaleSetupSwitch()
        p[Keys.onboarded] = value.onboarded; p[Keys.appearance] = value.appearance; p[Keys.metric] = value.metric
        require(value.distanceFilter in listOf(5, 10, 25, 50, 100, 200))
        require(value.stopAfterHours in listOf(0, 1, 2, 4, 8, 12))
        require(value.photoEpoch.length<=128)
        p[Keys.photoEpoch]=value.photoEpoch
        p[Keys.dismissedPhotoVisits]=value.dismissedPhotoVisits
        p[Keys.saveBatteryWhenStill]=value.saveBatteryWhenStill
        require(value.defaultTravelMode==AUTOMATIC_TRAVEL_MODE || value.defaultTravelModeChoice!=null)
        p[Keys.defaultTravelMode]=value.defaultTravelMode
        p[Keys.photos]=value.showPhotoMarkers;p[Keys.photoImages]=value.showPhotoImages;p[Keys.photoLocations]=value.requestPhotoLocations;p[Keys.autoPhotos]=value.automaticPhotoSync
        p[Keys.photoDots]=value.showPhotoDots
        p[Keys.outliers]=value.showOutliers
        require(com.bontecou.whereday.domain.RouteSamplingMode.entries.any {it.key==value.routeSamplingMode})
        require(value.routeSampleIntervalSeconds in com.bontecou.whereday.domain.RouteSamplingPolicy.INTERVAL_OPTIONS)
        p[Keys.routeMode]=value.routeSamplingMode;p[Keys.routeInterval]=value.routeSampleIntervalSeconds
        p[Keys.distance] = value.distanceFilter; p[Keys.hours] = value.stopAfterHours; p[Keys.geocoding] = value.networkGeocoding
        require(value.inferredGapMinutes in listOf(15,30,60,120,240) && value.inferredMinimumMinutes in listOf(0,5,15,30,60) && value.inferredMinimumPoints in listOf(1,2,3,5,10))
        p[Keys.inferred]=value.inferredEnabled; p[Keys.inferredGap]=value.inferredGapMinutes; p[Keys.inferredDuration]=value.inferredMinimumMinutes; p[Keys.inferredPoints]=value.inferredMinimumPoints
        value.exportFolder?.let { p[Keys.folder] = it } ?: p.remove(Keys.folder)
        require(value.exportConfiguration==null || value.exportConfiguration.length<=16_384)
        value.exportConfiguration?.let {p[Keys.exports]=it} ?: p.remove(Keys.exports)
        require(value.exportRecipes==null || value.exportRecipes.length<=1_048_576)
        value.exportRecipes?.let {p[Keys.exportRecipes]=it} ?: p.remove(Keys.exportRecipes)
        p[Keys.exportRecipesSeeded]=value.exportRecipesSeeded
        value.setupSwitch?.let {p[Keys.setupSwitch]=it} ?: p.remove(Keys.setupSwitch)
        // Revision ownership belongs to this atomic edit, never to a caller's copied snapshot.
        if(value.networkGeocoding!=previous.networkGeocoding || value.roadDisplayEnabled!=previous.roadDisplayEnabled) {
            val revision=java.util.UUID.randomUUID().toString()
            beforeRoadPolicyChange(revision)
            p[Keys.roadRevision]=revision
        }
        p[Keys.roadDisplay]=value.roadDisplayEnabled
        p[Keys.accessGate]=value.accessGateCleared
        require(value.onboardingIntents==null || (value.onboardingIntents.size<=16 && value.onboardingIntents.all {it.length in 1..32}))
        value.onboardingIntents?.let {p[Keys.onboardingIntents]=it} ?: p.remove(Keys.onboardingIntents)
        require(value.recapFrequency==null || com.bontecou.whereday.domain.RecapFrequency.fromKey(value.recapFrequency)!=null)
        require(value.recapMinute in 0 until 24*60)
        value.recapFrequency?.let {p[Keys.recapFrequency]=it} ?: p.remove(Keys.recapFrequency)
        p[Keys.recapMinute]=value.recapMinute;p[Keys.recapQuiet]=value.recapSkipQuiet;p[Keys.recapNames]=value.recapPlaceNames
        value.map.let {map->
            p[Keys.mapPath]=map.path;p[Keys.mapPoints]=map.points;p[Keys.mapVisits]=map.visits;p[Keys.mapEndpoints]=map.endpoints
            p[Keys.mapStraight]=map.straightGaps;p[Keys.mapLive]=map.liveSession;p[Keys.mapSuggestions]=map.visitSuggestions;p[Keys.mapOnline]=map.online;p[Keys.mapFullRoutes]=map.fullRoutes;p[Keys.mapMinimumStay]=MapLayerSettings.normalizedMinimumStay(map.minimumStayMinutes)
        }
    } }
}
