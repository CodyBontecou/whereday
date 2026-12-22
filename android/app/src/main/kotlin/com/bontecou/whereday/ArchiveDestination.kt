package com.bontecou.whereday

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where the Archive's Export goes, as on iOS (`ArchiveDestination`). Android has no Obsidian vault export (owner decision). */
internal enum class ArchiveDestination {
    /** The chosen export folder, or the share sheet when no folder is chosen. */
    files,
    /** Route points sent through the webhook (Dawarich or another server), set up in Server settings. */
    server,
    /** Visits and points as myself.md records, sent to the person's own myself.md account. The name is what
     *  `MyselfAccount.DESTINATION_MYSELF` reads, so the daily export knows to send there. */
    myself;

    companion object {fun parse(value:String?)=entries.firstOrNull {it.name==value} ?: files}
}

/** The Archive destination choice. One instance per process so the sheet, the sentence and the footer agree. */
internal class ArchiveDestinationStore(private val preferences:SharedPreferences) {
    private val mutable=MutableStateFlow(ArchiveDestination.parse(preferences.getString(KEY,null)))
    val destination:StateFlow<ArchiveDestination> =mutable.asStateFlow()

    fun select(destination:ArchiveDestination) {
        preferences.edit().putString(KEY,destination.name).apply()
        mutable.value=destination
    }

    companion object {
        private const val KEY="destination"
        @Volatile private var instance:ArchiveDestinationStore?=null
        fun get(context:Context)=instance ?: synchronized(this) {
            instance ?: ArchiveDestinationStore(context.applicationContext.getSharedPreferences("archive_destination",Context.MODE_PRIVATE)).also {instance=it}
        }
    }
}

/** What the Archive knows about the webhook without touching its endpoint or credentials, which are secrets. */
internal data class ArchiveServerStatus(val configured:Boolean,val format:String?,val error:String?)

/** The sentence's destination phrase: "Files › Whereday", "the share sheet" or "my Dawarich server". */
@Composable internal fun archiveDestinationPhrase(destination:ArchiveDestination,folder:String?,server:ArchiveServerStatus):String=when(destination) {
    ArchiveDestination.files->folder?.let {stringResource(R.string.archive_destination_folder,it)} ?: stringResource(R.string.archive_destination_share)
    ArchiveDestination.server->stringResource(if(server.configured) R.string.archive_destination_my_server else R.string.archive_destination_dawarich)
    ArchiveDestination.myself->stringResource(R.string.myself_destination_phrase)
}

/** Actions the Send to sheet offers. Each closes the sheet first when it leaves the Archive (pickers, Server settings). */
internal class ArchiveDestinationActions(
    val select:(ArchiveDestination)->Unit,val chooseFolder:()->Unit,val exportToFolder:()->Unit,val share:()->Unit,val saveAs:()->Unit,
    val serverSettings:()->Unit,val done:()->Unit,
    /** myself.md: open Connect (CONNECT or CHANGE), and the stop-sending dialog. */
    val connectMyself:()->Unit={},val stopMyself:()->Unit={},
)

/**
 * SEND TO (iOS `destinationChoiceSection` with its folder or server section): the destination choice, then the folder and
 * one-off actions for Files, or the server status and Server settings for Dawarich. Server settings is the screen that used to
 * live in Settings › Webhook.
 */
@Composable internal fun ArchiveDestinationSheetContent(
    destination:ArchiveDestination,folder:String?,server:ArchiveServerStatus,enabled:Boolean,deliverable:Boolean,
    canSaveAs:Boolean,plans:Boolean,actions:ArchiveDestinationActions,
    /** This install's myself.md connection; null hides the choice (tests and previews). */
    myself:com.bontecou.whereday.platform.myself.MyselfAccount?=null,
) {
    Column(Modifier.fillMaxWidth().semantics {testTagsAsResourceId=true}.testTag("archive-destination-sheet").verticalScroll(rememberScrollState()).padding(bottom=32.dp)) {
        Row(Modifier.fillMaxWidth().padding(start=24.dp,end=8.dp,top=4.dp,bottom=4.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(stringResource(R.string.archive_destination_title),Modifier.weight(1f).semantics {heading()},style=WdType.title2,color=wd.textPrimary)
            ExportLink(stringResource(R.string.archive_done),actions.done,Modifier.testTag("archive-destination-done"))
        }
        WdSectionHeader(stringResource(R.string.archive_destination_title))
        ExportCard {
            DestinationChoice(ArchiveDestination.files,destination,Icons.Outlined.Folder,R.string.archive_destination_files_title,R.string.archive_destination_files_detail,enabled,divider=true,actions.select)
            DestinationChoice(ArchiveDestination.server,destination,Icons.Outlined.Dns,R.string.archive_destination_server_title,R.string.archive_destination_server_detail,enabled,divider=myself!=null,actions.select)
            if(myself!=null) DestinationChoice(ArchiveDestination.myself,destination,Icons.Outlined.Cloud,R.string.myself_destination_title,R.string.myself_destination_detail,enabled,divider=false,actions.select)
        }
        when(destination) {
            ArchiveDestination.files->{
                WdSectionHeader(stringResource(R.string.archive_export_folder_header))
                ExportCard {
                    WdNavRow(stringResource(if(folder==null) R.string.archive_choose_folder else R.string.archive_change_folder),Modifier.testTag("archive-choose-folder"),
                        value=folder,icon=Icons.Outlined.Folder,enabled=enabled,onClick=actions.chooseFolder)
                    WdNavRow(stringResource(R.string.export_delivery_export_folder),Modifier.testTag("export-folder"),icon=Icons.Outlined.Folder,enabled=deliverable && folder!=null,onClick=actions.exportToFolder)
                    WdNavRow(stringResource(R.string.export_delivery_share_export),Modifier.testTag("export-share"),icon=Icons.Outlined.IosShare,enabled=deliverable,onClick=actions.share)
                    WdNavRow(stringResource(R.string.export_delivery_save_export_as),Modifier.testTag("export-save-as"),icon=Icons.Outlined.Save,divider=false,enabled=deliverable && canSaveAs,onClick=actions.saveAs)
                }
                WdSectionFooter(stringResource(if(plans) R.string.export_delivery_folder_plan_policy else R.string.export_delivery_folder_policy_free))
            }
            ArchiveDestination.server->{
                WdSectionHeader(stringResource(R.string.archive_server_header))
                ExportCard {
                    WdRow(Modifier.testTag("archive-server-status")) {
                        Icon(Icons.Outlined.Dns,null,Modifier.size(20.dp),tint=wd.textMuted)
                        Text(stringResource(if(server.configured) R.string.archive_server_connected else R.string.archive_server_not_connected).uppercase(),Modifier.weight(1f),
                            style=WdType.caption.copy(fontWeight=FontWeight.Medium,letterSpacing=0.08.em),color=if(server.configured) wd.textPrimary else wd.textMuted)
                        server.format?.takeIf {server.configured}?.let {Text(it.uppercase(),style=WdType.caption2.copy(fontWeight=FontWeight.SemiBold),color=wd.textMuted)}
                    }
                    server.error?.let {WdRow {Text(it,style=WdType.caption,color=wd.inkRust)}}
                    WdNavRow(stringResource(if(server.configured) R.string.archive_server_settings else R.string.archive_server_connect),Modifier.testTag("archive-server-settings"),
                        divider=false,onClick=actions.serverSettings)
                }
                WdSectionFooter(stringResource(R.string.archive_server_help))
            }
            ArchiveDestination.myself->if(myself!=null) {
                MyselfAccountSection(myself,actions.connectMyself,actions.stopMyself)
                WdSectionFooter(stringResource(R.string.myself_destination_help))
                MyselfRecordsFormatSection()
            }
        }
    }
}

@Composable private fun DestinationChoice(choice:ArchiveDestination,current:ArchiveDestination,icon:androidx.compose.ui.graphics.vector.ImageVector,title:Int,detail:Int,
    enabled:Boolean,divider:Boolean,select:(ArchiveDestination)->Unit) {
    val selected=choice==current
    WdRow(Modifier.testTag("archive-destination-${choice.name}").selectable(selected,enabled=enabled,role=Role.RadioButton) {select(choice)},divider=divider) {
        Icon(icon,null,Modifier.size(20.dp),tint=wd.accent)
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
            Text(stringResource(title).uppercase(),style=WdType.caption.copy(fontWeight=FontWeight.Medium,letterSpacing=0.08.em),color=if(enabled) wd.textPrimary else wd.textMuted)
            Text(stringResource(detail),style=MaterialTheme.typography.bodySmall,color=wd.textMuted)
        }
        if(selected) Icon(Icons.Outlined.Check,null,Modifier.size(18.dp),tint=wd.accent)
    }
}
