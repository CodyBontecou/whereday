package com.bontecou.whereday

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Webhook
import androidx.compose.material.icons.outlined.LocationOn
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.bontecou.whereday.data.AppSettings
import com.bontecou.whereday.domain.RecordingPreset
import java.text.NumberFormat

internal val RecordingPreset.titleRes get()=when(this) {
    RecordingPreset.places->R.string.recording_preset_places
    RecordingPreset.routes->R.string.recording_preset_routes
    RecordingPreset.everyStep->R.string.recording_preset_every_step
}
/** First run: the short version. */
internal val RecordingPreset.summaryRes get()=when(this) {
    RecordingPreset.places->R.string.recording_preset_places_summary
    RecordingPreset.routes->R.string.recording_preset_routes_summary
    RecordingPreset.everyStep->R.string.recording_preset_every_step_summary
}
/** "How Whereday listens": what each preset keeps, and how long it runs. */
internal val RecordingPreset.listeningBodyRes get()=when(this) {
    RecordingPreset.places->R.string.recording_preset_places_body
    RecordingPreset.routes->R.string.recording_preset_routes_body
    RecordingPreset.everyStep->R.string.recording_preset_every_step_body
}

/** "How Whereday listens" (iOS ListeningView, the Recording board): what is recording now, how much it keeps,
 *  the recording settings in effect, and what stays on the phone versus what leaves it. Values are the real settings. */
@Composable internal fun ListeningScreen(settings:AppSettings,active:Boolean,back:()->Unit,onRecord:(()->Unit)?,openVisitsOnly:()->Unit,
    openSends:()->Unit,openPermissions:()->Unit,setGeocoding:(Boolean)->Unit,choosePreset:(RecordingPreset)->Unit,setSaveBattery:(Boolean)->Unit={}) {
    BackHandler(onBack=back)
    val number=NumberFormat.getIntegerInstance(LocalConfiguration.current.locales[0])
    Column(Modifier.fillMaxSize().background(wd.surface).semantics {testTagsAsResourceId=true}.testTag("listening-screen")) {
        WdTopBar(stringResource(R.string.listening_bar),back,backLabel=stringResource(R.string.common_back))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom=28.dp)) {
            Text(stringResource(R.string.listening_title),Modifier.padding(horizontal=20.dp).padding(top=4.dp).semantics {heading()},style=WdType.pageTitle.copy(fontSize=34.sp,lineHeight=40.sp),color=wd.textPrimary)
            // Status: navy ink card with the live dot while recording.
            Row(Modifier.padding(horizontal=16.dp).padding(top=16.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(wd.inkCard).padding(start=20.dp,end=12.dp,top=16.dp,bottom=16.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(if(active) wd.liveDot else wd.onInkCardMuted))
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(if(active) R.string.map_redesign_recording else R.string.map_redesign_standby).uppercase(),style=WdType.caption2.copy(fontSize=10.sp,letterSpacing=0.12.em),color=wd.onInkCardMuted)
                    Text(stringResource(if(active) R.string.listening_status_on else R.string.listening_status_off),style=WdType.title3.copy(fontWeight=FontWeight.Normal),color=wd.onInkCard)
                }
                if(onRecord!=null) Box(Modifier.heightIn(min=40.dp).clip(CircleShape).background(if(active) wd.onInkCard else Color.Transparent)
                    .then(if(active) Modifier else Modifier.border(1.dp,wd.onInkCardMuted,CircleShape)).clickable(role=Role.Button,onClick=onRecord).padding(horizontal=16.dp).testTag("listening-toggle"),contentAlignment=Alignment.Center) {
                    Text(stringResource(if(active) R.string.shortcut_stop else R.string.shortcut_start),style=MaterialTheme.typography.labelLarge.copy(fontSize=14.sp),color=if(active) wd.inkCard else wd.onInkCard)
                }
            }
            WdSectionHeader(stringResource(R.string.listening_remember))
            Column(Modifier.padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                // Custom filters, timers and time-based sampling select no preset (iOS ba63da5b); Custom says so.
                val current=settings.recordingPreset
                RecordingPreset.entries.forEach {preset->
                    ListeningMode(stringResource(preset.titleRes),stringResource(preset.listeningBodyRes),selected=preset==current,
                        modifier=Modifier.testTag("listening-preset-${preset.key}")) {choosePreset(preset)}
                }
                if(current==null) ListeningMode(stringResource(R.string.recording_preset_custom),stringResource(R.string.recording_preset_custom_body),selected=true,
                    modifier=Modifier.testTag("listening-preset-custom"),onClick=null)
                ListeningMode(stringResource(R.string.visits_title),stringResource(R.string.listening_mode_visits_body),selected=false,onClick=openVisitsOnly)
            }
            WdCard(Modifier.padding(horizontal=16.dp).padding(top=12.dp)) {
                if(settings.routeSampling.mode==com.bontecou.whereday.domain.RouteSamplingMode.distance)
                    WdRow {Text(stringResource(R.string.settings_distance),Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge);Text(stringResource(R.string.settings_meters,number.format(settings.distanceFilter)),style=WdType.caption,color=wd.textMuted)}
                else WdRow {Text(stringResource(R.string.settings_route_mode),Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge)
                    Text(routeSamplingSummary(settings),Modifier.testTag("listening-route-summary"),style=WdType.caption,color=wd.textMuted)}
                WdRow {Text(stringResource(R.string.settings_stop_after),Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge)
                    Text(if(settings.stopAfterHours==0) stringResource(R.string.settings_never) else stringResource(R.string.settings_hours,number.format(settings.stopAfterHours)),style=WdType.caption,color=wd.textMuted)}
                WdToggleRow(stringResource(R.string.listening_save_battery),settings.saveBatteryWhenStill,setSaveBattery,Modifier.testTag("listening-save-battery"),detail=stringResource(R.string.listening_save_battery_body),divider=false)
            }
            WdSectionHeader(stringResource(R.string.listening_stays_leaves))
            WdCard(Modifier.padding(horizontal=16.dp)) {
                WdRow {Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.listening_journal),style=MaterialTheme.typography.bodyLarge,color=wd.textPrimary)
                    Text(stringResource(R.string.listening_journal_where),style=MaterialTheme.typography.bodyMedium,color=wd.textMuted)
                }}
                WdToggleRow(stringResource(R.string.listening_place_names),settings.networkGeocoding,setGeocoding,Modifier.testTag("listening-geocoding"),detail=stringResource(R.string.listening_place_names_body))
                WdNavRow(stringResource(R.string.listening_sends),icon=Icons.Outlined.Webhook,onClick=openSends)
                WdNavRow(stringResource(R.string.settings_permissions),icon=Icons.Outlined.LocationOn,divider=false,onClick=openPermissions)
            }
            Text(stringResource(R.string.listening_footer),Modifier.padding(horizontal=24.dp).padding(top=20.dp),style=WdType.serifBody.copy(fontStyle=FontStyle.Italic),color=wd.textMuted)
        }
    }
}

@Composable internal fun ListeningMode(title:String,body:String,selected:Boolean,modifier:Modifier=Modifier,onClick:(()->Unit)?) {
    val shape=RoundedCornerShape(20.dp)
    Row(modifier.fillMaxWidth().clip(shape).background(if(selected) wd.secondaryContainer else wd.containerLow)
        .then(if(onClick!=null) Modifier.clickable(role=Role.Button,onClick=onClick) else Modifier).semantics {this.selected=selected}
        .padding(16.dp),horizontalArrangement=Arrangement.spacedBy(14.dp)) {
        Box(Modifier.padding(top=3.dp).size(20.dp).clip(CircleShape).border(2.dp,if(selected) wd.inkRust else wd.outline,CircleShape),contentAlignment=Alignment.Center) {
            if(selected) Box(Modifier.size(10.dp).clip(CircleShape).background(wd.inkRust))
        }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
            Text(title,style=WdType.title3.copy(fontWeight=FontWeight.Normal),color=wd.textPrimary)
            Text(body,style=MaterialTheme.typography.bodyMedium,color=wd.textMuted)
        }
    }
}
