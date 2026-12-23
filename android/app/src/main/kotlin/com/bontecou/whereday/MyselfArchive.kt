package com.bontecou.whereday

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bontecou.whereday.platform.myself.*
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Opens a myself.md page (sign-in or a fix link) in a Custom Tab when the browser supports it, otherwise the browser itself.
 *  The Custom Tabs protocol is only these intent extras, so no extra library is needed. */
internal fun openMyselfPage(context:Context,url:String) {
    val intent=Intent(Intent.ACTION_VIEW,Uri.parse(url)).apply {
        putExtras(Bundle().apply {putBinder("android.support.customtabs.extra.SESSION",null)})
        if(context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {context.startActivity(intent)} catch(_:ActivityNotFoundException) {}
}

/** "Mar 2, 2025" for a "yyyy-MM-dd" day. */
@Composable internal fun myselfDay(day:String):String {
    val locale=androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    return runCatching {LocalDate.parse(day).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))}.getOrDefault(day)
}

/** What a run says (RECENT RUNS). Counts and dates only, never records. */
@Composable internal fun myselfRunSummary(run:MyselfRun):String {
    run.failure?.let {return stringResource(myselfFailureLine(it))}
    if(run.sentRecords==0) return stringResource(if(run.alreadyThere>0) R.string.myself_run_up_to_date_known else R.string.myself_run_up_to_date)
    return pluralStringResource(R.plurals.myself_run_sent,run.sentRecords,NumberFormat.getIntegerInstance().format(run.sentRecords))
}

internal fun myselfFailureLine(failure:MyselfRunFailure)=when(failure) {
    MyselfRunFailure.signedOut->R.string.myself_run_signed_out
    MyselfRunFailure.disconnected->R.string.myself_run_disconnected
    MyselfRunFailure.wrongApp->R.string.myself_run_wrong_app
    MyselfRunFailure.storageFull->R.string.myself_run_storage_full
    MyselfRunFailure.planInactive->R.string.myself_run_plan_inactive
    MyselfRunFailure.appPlanInactive->R.string.myself_run_app_plan_inactive
    MyselfRunFailure.consentRequired->R.string.myself_run_consent_required
    MyselfRunFailure.historyLimit->R.string.myself_run_history_limit
    MyselfRunFailure.network->R.string.myself_run_network
    MyselfRunFailure.unreadable->R.string.myself_run_unreadable
}

/** The fix on a failed run, if there is one. */
internal fun myselfFixTitle(failure:MyselfRunFailure):Int?=when(failure) {
    MyselfRunFailure.signedOut,MyselfRunFailure.disconnected,MyselfRunFailure.wrongApp->R.string.myself_fix_sign_in
    MyselfRunFailure.storageFull->R.string.myself_fix_storage
    MyselfRunFailure.planInactive,MyselfRunFailure.historyLimit->R.string.myself_fix_plans
    MyselfRunFailure.appPlanInactive->R.string.myself_fix_restore
    MyselfRunFailure.consentRequired->R.string.myself_fix_open
    MyselfRunFailure.network,MyselfRunFailure.unreadable->null
}

/** What the Connect screen says when "Connect to myself.md" didn't finish. Null for a cancel or a success. */
internal fun myselfConnectFailure(result:MyselfSignInResult?):Int?=when(result) {
    null,is MyselfSignInResult.Connected,MyselfSignInResult.Canceled->null
    MyselfSignInResult.PurchaseRequired->R.string.myself_connect_purchase_required
    MyselfSignInResult.ConsentRequired->R.string.myself_connect_consent_required
    MyselfSignInResult.Network->R.string.myself_connect_network
    MyselfSignInResult.Stale,is MyselfSignInResult.Failed->R.string.myself_connect_failed
}

/**
 * Connect to myself.md (canvas: Connect): what leaves the phone, PLACES ARE SENSITIVE, Continue with Google, and "Also send
 * history" (on by default). Signing in happens in a browser tab; the redirect comes back to MainActivity.
 */
@Composable internal fun MyselfConnectSheet(account:MyselfAccount,historyFrom:String?,onDismiss:()->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var sendHistory by rememberSaveable {mutableStateOf(true)}
    var starting by remember {mutableStateOf(false)}
    var startFailed by remember {mutableStateOf(false)}
    val result by account.lastResult.collectAsStateWithLifecycle()
    LaunchedEffect(result) {if(result is MyselfSignInResult.Connected) {account.consumeResult();onDismiss()}}
    fun begin() {
        starting=true;startFailed=false;account.consumeResult()
        scope.launch {
            try {openMyselfPage(context,account.signIn.begin(MyselfOAuth.Provider.google,sendHistory && historyFrom!=null))}
            catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;startFailed=true}
            finally {starting=false}
        }
    }
    WorkspaceModalBottomSheet(onDismissRequest={account.consumeResult();onDismiss()},fullHeight=true) {
        Column(Modifier.fillMaxWidth().semantics {testTagsAsResourceId=true}.testTag("myself-connect").verticalScroll(rememberScrollState()).padding(horizontal=24.dp).padding(bottom=32.dp),
            verticalArrangement=Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment=Alignment.Top) {
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.myself_connect_eyebrow).uppercase(),style=WdType.eyebrow.copy(letterSpacing=0.18.em),color=wd.textMuted)
                    Text(stringResource(R.string.myself_connect_title),Modifier.semantics {heading()},style=WdType.title2,color=wd.textPrimary)
                }
                WdCircleButton(Icons.Outlined.Close,stringResource(R.string.myself_connect_close),{account.consumeResult();onDismiss()},Modifier.testTag("myself-connect-close"))
            }
            Text(stringResource(R.string.myself_connect_body),style=MaterialTheme.typography.bodyLarge,color=wd.textMuted)
            WdCard {
                listOf(Icons.Outlined.Lock to R.string.myself_connect_point_private,Icons.Outlined.AutoAwesome to R.string.myself_connect_point_agents,
                    Icons.Outlined.Groups to R.string.myself_connect_point_sharing).forEachIndexed {i,(icon,text)->
                    WdRow(divider=i<2) {
                        Icon(icon,null,Modifier.size(18.dp),tint=wd.accent)
                        Text(stringResource(text),Modifier.weight(1f),style=WdType.caption,color=wd.textPrimary)
                    }
                }
            }
            Column(Modifier.testTag("myself-places-sensitive"),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.myself_connect_places_title).uppercase(),style=WdType.caption.copy(fontWeight=FontWeight.SemiBold,letterSpacing=0.08.em),color=wd.inkRust)
                Text(stringResource(R.string.myself_connect_places_body),style=WdType.caption,color=wd.textMuted)
            }
            (if(startFailed) R.string.myself_connect_network else myselfConnectFailure(result))?.let {
                ExportCallout(stringResource(it),textModifier=Modifier.testTag("myself-connect-failure"),warning=true)
            }
            WdButton(stringResource(R.string.myself_connect_google),::begin,Modifier.fillMaxWidth().testTag("myself-connect-google"),
                emphasis=WdEmphasis.primary,enabled=!starting,busy=starting)
            if(historyFrom!=null) WdCard {
                ExportToggleRow(stringResource(R.string.myself_connect_history),sendHistory,modifier=Modifier.testTag("myself-send-history"),divider=false,
                    detail=stringResource(R.string.myself_connect_history_from,myselfDay(historyFrom))) {sendHistory=it}
            }
            Text(stringResource(R.string.myself_connect_footer),style=WdType.caption2,color=wd.textMuted)
        }
    }
}

/** MYSELF.MD ACCOUNT: who this phone sends to, with CHANGE (or CONNECT) and STOP SENDING TO MYSELF.MD. */
@Composable internal fun MyselfAccountSection(account:MyselfAccount,connect:()->Unit,stop:()->Unit) {
    val context=LocalContext.current
    val connected by account.connected.collectAsStateWithLifecycle()
    val status by account.status.collectAsStateWithLifecycle()
    LaunchedEffect(connected) {if(connected) account.refreshStatus()}
    WdSectionHeader(stringResource(R.string.myself_account_header))
    ExportCard(Modifier.testTag("myself-account")) {
        WdRow(divider=connected) {
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Text(if(!connected) stringResource(R.string.myself_account_not_connected)
                    else status?.accountEmail ?: status?.accountName ?: stringResource(R.string.myself_account_connected),
                    style=WdType.caption.copy(fontWeight=FontWeight.Medium),color=wd.textPrimary)
                val used=status?.usedBytes;val quota=status?.quotaBytes
                if(connected && used!=null && quota!=null && quota>0)
                    Text(stringResource(R.string.myself_account_storage,Formatter.formatShortFileSize(context,used),Formatter.formatShortFileSize(context,quota)),
                        style=WdType.caption2,color=wd.textMuted)
            }
            TextButton(onClick=connect,modifier=Modifier.heightIn(min=44.dp).testTag("myself-account-change")) {
                Text(stringResource(if(connected) R.string.myself_account_change else R.string.myself_account_connect).uppercase(),
                    style=WdType.caption2.copy(fontWeight=FontWeight.Bold,letterSpacing=0.08.em),color=wd.accent)
            }
        }
        if(connected) WdNavRow(stringResource(R.string.myself_stop_sending).uppercase(),Modifier.testTag("myself-stop-sending"),divider=false,destructive=true,onClick=stop)
    }
}

/** MYSELF.MD RECORDS: the format is fixed, so this only explains it (canvas: Options). */
@Composable internal fun MyselfRecordsFormatSection() {
    WdSectionHeader(stringResource(R.string.myself_format_header))
    ExportCard(Modifier.testTag("myself-records-format")) {
        WdRow(divider=false) {
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.myself_records).uppercase(),style=WdType.caption.copy(fontWeight=FontWeight.Medium,letterSpacing=0.08.em),color=wd.textPrimary)
                Text(stringResource(R.string.myself_records_help),style=WdType.caption2,color=wd.textMuted)
            }
        }
    }
}

/** Stop sending: the phone stops; what's on myself.md stays (canvas: Remove). */
@Composable internal fun MyselfStopDialog(openUrl:String?,stop:()->Unit,dismiss:()->Unit) {
    val context=LocalContext.current
    WorkspaceAlertDialog(onDismissRequest=dismiss,
        title={Text(stringResource(R.string.myself_stop_title))},
        text={Text(stringResource(R.string.myself_stop_body))},
        confirmButton={TextButton(onClick={dismiss();stop()},modifier=Modifier.testTag("myself-stop-confirm")) {Text(stringResource(R.string.myself_stop_confirm),color=wd.inkRust)}},
        dismissButton={Row {
            if(openUrl!=null) TextButton(onClick={dismiss();openMyselfPage(context,openUrl)}) {Text(stringResource(R.string.myself_open))}
            TextButton(onClick=dismiss,modifier=Modifier.testTag("myself-stop-cancel")) {Text(stringResource(R.string.myself_cancel))}
        }})
}

/** RECENT RUNS (canvas: Runs): the last runs with counts and dates, a failed run's fix, and history progress. */
@Composable internal fun MyselfRecentRuns(account:MyselfAccount,signIn:()->Unit,plans:()->Unit,modifier:Modifier=Modifier) {
    val context=LocalContext.current
    val state by account.sendState.collectAsStateWithLifecycle()
    val zone=remember {ZoneId.systemDefault()}
    val locale=androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val time=remember(locale) {DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM,FormatStyle.SHORT).withLocale(locale)}
    WdCard(modifier.semantics {testTagsAsResourceId=true}.testTag("myself-recent-runs")) {
        WdRow {
            Text(stringResource(R.string.myself_runs_header).uppercase(),style=WdType.eyebrow.copy(letterSpacing=0.18.em),color=wd.textMuted)
            Spacer(Modifier.weight(1f))
            state.backfillFrom?.takeIf {state.historyPending}?.let {
                Text(stringResource(R.string.myself_runs_history,myselfDay(it)).uppercase(),Modifier.testTag("myself-history-pending"),style=WdType.caption2,color=wd.textMuted)
            }
        }
        if(state.runs.isEmpty()) WdRow(divider=false) {
            Text(stringResource(R.string.myself_runs_empty),Modifier.testTag("myself-runs-empty"),style=WdType.caption,color=wd.textMuted)
        }
        state.runs.take(5).forEachIndexed {i,run->
            val kind=stringResource(when(run.kind) {
                MyselfRun.Kind.scheduled->R.string.myself_run_kind_scheduled
                MyselfRun.Kind.manual->R.string.myself_run_kind_manual
                MyselfRun.Kind.backfill->R.string.myself_run_kind_backfill
            })
            WdRow(Modifier.testTag("myself-run"),divider=i<minOf(state.runs.size,5)-1) {
                Icon(if(run.succeeded) Icons.Outlined.Check else Icons.Outlined.ErrorOutline,null,Modifier.size(16.dp),tint=if(run.succeeded) wd.accent else wd.inkRust)
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                    Text(myselfRunSummary(run),style=WdType.caption.copy(fontWeight=FontWeight.Medium),color=if(run.succeeded) wd.textPrimary else wd.inkRust)
                    Text(stringResource(R.string.myself_run_when,run.finishedAt.atZone(zone).format(time),kind),style=WdType.caption2,color=wd.textMuted)
                    if(i==0) run.failure?.let {failure->myselfFixTitle(failure)?.let {title->
                        TextButton(onClick={
                            when {
                                failure.needsSignIn->signIn()
                                failure==MyselfRunFailure.appPlanInactive->plans()
                                else->openMyselfPage(context,run.fixUrl ?: account.status.value?.openUrl ?: MyselfServer.base)
                            }
                        },modifier=Modifier.heightIn(min=44.dp).testTag("myself-run-fix"),contentPadding=PaddingValues(0.dp)) {
                            Text(stringResource(title).uppercase()+if(failure.needsSignIn || failure==MyselfRunFailure.appPlanInactive) "" else " ↗",
                                style=WdType.caption2.copy(fontWeight=FontWeight.Bold,letterSpacing=0.08.em),color=wd.accent)
                        }
                    }}
                }
            }
        }
    }
}
