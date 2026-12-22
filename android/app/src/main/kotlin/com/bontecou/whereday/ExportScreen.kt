package com.bontecou.whereday

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bontecou.whereday.platform.AppGraph
import com.bontecou.whereday.platform.ExportFileRequest
import com.bontecou.whereday.platform.PreparedExport
import com.bontecou.whereday.platform.ExportPickerPhase
import com.bontecou.whereday.platform.ExportDeliveryNotice
import com.bontecou.whereday.platform.ExportDeliveryException
import com.bontecou.whereday.platform.exportDeliveryNotice
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalConfiguration
import java.text.NumberFormat
import com.bontecou.whereday.data.*
import com.bontecou.whereday.export.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.map
import java.time.Instant
import com.bontecou.whereday.domain.InferenceRules
import androidx.compose.ui.res.pluralStringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.atomic.AtomicBoolean

private enum class ExportUiOperation {preview,delivery}
private data class ExportPreviewRequest(val format:ExportFormat,val options:ExportOptions,val outings:Boolean,val inference:InferenceRules?,val locale:String)
private data class ExportPreviewResult(val request:ExportPreviewRequest,val text:String)

@OptIn(ExperimentalLayoutApi::class)
@Composable fun ExportScreen(graph: AppGraph,renderPreview:suspend (ExportFormat,ExportOptions,Boolean,InferenceRules?)->String={f,o,outings,inference->graph.exports.preview(f,o,outings,inference)},onSettings:(()->Unit)?=null) {
    val importing by graph.historyImports.state.collectAsStateWithLifecycle()
    if(importing.phase!=com.bontecou.whereday.platform.HistoryImportPhase.idle) {HistoryImportScreen(graph.historyImports);return}
    val restoring by graph.backupRestore.state.collectAsStateWithLifecycle()
    if(restoring.phase!=com.bontecou.whereday.platform.BackupRestorePhase.idle) {BackupRestoreScreen(graph.backupRestore);return}
    // Server settings (Dawarich and other webhooks) opens from the Send to sheet, as on iOS; it used to live in Settings › Webhook.
    var serverSettings by rememberSaveable {mutableStateOf(false)}
    if(serverSettings) {WebhookScreen(graph,stringResource(R.string.archive_back)) {serverSettings=false};return}
    // Null until the first read so re-entering Archive does not flash "0 route points" / "Nothing recorded yet".
    val count by remember(graph) {graph.history.dao.pointCount().map<Long,Long?> {it}}.collectAsStateWithLifecycle(null)
    val history=archiveHistory(count)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val purchase by graph.purchases.state.collectAsStateWithLifecycle()
    val planHistory by graph.purchases.planHistory.collectAsStateWithLifecycle()
    // Only this card's render inputs may be synthetic. Delivery, locks and checkout below keep the live purchase.
    val presentation=rememberSubscriptionPresentation(purchase,planHistory,SubscriptionPresentationOwner.export)
    val subscription=com.bontecou.whereday.billing.PlanRetention.summary(presentation.billing,presentation.history,graph.purchases.subscriptionId)
    val checkout by graph.purchases.checkoutInFlight.collectAsStateWithLifecycle()
    val loadedSettings by graph.preferences.settings.collectAsStateWithLifecycle(initialValue=null)
    val settings=loadedSettings ?: AppSettings()
    val saved by graph.exportSettings.state.collectAsStateWithLifecycle()
    val selection=saved.selection
    val format=selection.format
    val options=selection.options
    val kind=options.kind
    val filename=selection.filename
    val splitDays=selection.splitDays
    val extraFormats=selection.additionalFormats
    val ready=saved.ready && !saved.saving && saved.error==null && loadedSettings!=null
    val picker by graph.exportPicker.state.collectAsStateWithLifecycle()
    val pending=picker.request?.takeIf {it.active}
    var pickerRequest by rememberSaveable {mutableStateOf<String?>(null)}
    LaunchedEffect(Unit) {graph.exportPicker.refresh()}
    var progress by remember { mutableStateOf<ExportCounts?>(null) }
    var exportJob by remember { mutableStateOf<Job?>(null) }
    var preview by remember { mutableStateOf<ExportPreviewResult?>(null) }
    var failedPreview by remember {mutableStateOf<ExportPreviewRequest?>(null)}
    var notice by remember { mutableStateOf<ExportDeliveryNotice?>(null) }
    var savedFiles by remember {mutableStateOf<Int?>(null)}
    val shareTitle=stringResource(R.string.export_delivery_share_title)
    val number=NumberFormat.getIntegerInstance(LocalConfiguration.current.locales[0])
    var operation by remember {mutableStateOf<ExportUiOperation?>(null)}
    val busy=operation!=null
    val canEdit=saved.ready && saved.failure==null && loadedSettings!=null && !busy
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val active=remember {AtomicBoolean(true)}
    val request=ExportPreviewRequest(format,options,selection.outings,settings.inferenceRules.takeIf {settings.inferredEnabled},com.bontecou.whereday.platform.AndroidHistoryLocale.capture(context).toLanguageTag())
    val latestRequest=rememberUpdatedState(request)
    LaunchedEffect(request) {preview=null;failedPreview=null;if(operation==ExportUiOperation.preview) exportJob?.cancel()}
    DisposableEffect(lifecycle) {
        val observer=LifecycleEventObserver {_,event->if(event==Lifecycle.Event.ON_STOP) {exportJob?.cancel();preview=null;failedPreview=null}}
        lifecycle.addObserver(observer)
        onDispose {active.set(false);exportJob?.cancel();lifecycle.removeObserver(observer)}
    }
    val saver=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri=result.data?.data.takeIf {result.resultCode==android.app.Activity.RESULT_OK}
        val id=pickerRequest
        pickerRequest=null
        graph.exportPicker.result(id,uri,result.data?.flags ?: 0)
    }
    fun deliver(destination:String) {
        if(operation!=null || !ready || !picker.loaded || picker.busy || pending!=null || !active.get() || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) || latestRequest.value!=request) return
        operation=ExportUiOperation.delivery;notice=null;savedFiles=null;progress=null
        exportJob=scope.launch {
            var prepared:PreparedExport?=null
            var keepPrepared=false
            try {
                val task=currentCoroutineContext().job
                prepared=graph.exports.prepare(ExportFileRequest(extraFormats+format,options.copy(kind=kind),filename,splitDays,outings=selection.outings,inference=request.inference)) {counts->if(task.isActive) progress=counts}
                when(destination) {
                    "share" -> context.startActivity(android.content.Intent.createChooser(graph.exports.share(prepared),shareTitle))
                    "folder" -> {
                        val folder=settings.exportFolder ?: throw ExportDeliveryException(ExportDeliveryNotice.folderRequired)
                        val saved=graph.exports.saveToFolder(prepared,android.net.Uri.parse(folder))
                        savedFiles=saved.size;notice=ExportDeliveryNotice.saved
                    }
                    else -> {
                        if(prepared.files.size!=1) throw ExportDeliveryException(ExportDeliveryNotice.multipleFiles)
                        val request=graph.exports.beginPicker(prepared)
                        keepPrepared=true;pickerRequest=request.id
                        graph.exportPicker.refresh()
                        saver.launch(graph.exports.pickerIntent(request.id))
                    }
                }
            } catch(e:Exception) {if(e is CancellationException) throw e;notice=exportDeliveryNotice(e)}
            finally {
                // Keep shared files for receivers; subsequent preparation cleans cache entries older than a day.
                if(destination!="share" && prepared!=null) withContext(NonCancellable) {
                    val retained=keepPrepared || runCatching {graph.exports.pickerState()?.let {it.id==prepared.id && it.active}==true}.getOrDefault(true)
                    if(!retained) graph.exports.discard(prepared)
                }
                operation=null;progress=null
            }
        }
    }
    fun showPreview() {
        if(operation!=null || !ready || !active.get() || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) || latestRequest.value!=request) return
        operation=ExportUiOperation.preview;notice=null;failedPreview=null;preview=null
        exportJob=scope.launch {
            try {
                val text=renderPreview(request.format,request.options,request.outings,request.inference)
                currentCoroutineContext().ensureActive()
                if(active.get() && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && latestRequest.value==request) preview=ExportPreviewResult(request,text)
            } catch(e:Exception) {if(e is CancellationException) throw e;if(latestRequest.value==request) failedPreview=request}
            finally {operation=null}
        }
    }
    // Several documents may be chosen together only as the numbered files of one Whereday backup (as on iOS).
    val importer=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {uris->
        if(uris.isNotEmpty()) {
            val locale=com.bontecou.whereday.platform.AndroidHistoryLocale.capture(context)
            graph.backupRestore.select(uris.map {com.bontecou.whereday.platform.AndroidHistoryImportInput(context,it)}) {single->graph.historyImports.select(single,locale=locale)}
        }
    }
    val deliverable=!busy && ready && picker.loaded && !picker.busy && pending==null
    // Without a plan the pinned buttons show a lock and open the plans, rather than failing with a notice far down the page.
    val locked=exportDeliveryLocked(purchase)
    var plans by rememberSaveable {mutableStateOf(false)}
    val buy:(com.bontecou.whereday.billing.StorePlan)->Unit={plan->
        val activity=generateSequence(context) {(it as? android.content.ContextWrapper)?.baseContext}.filterIsInstance<android.app.Activity>().firstOrNull()
        if(activity!=null) graph.purchases.purchase(activity,plan,com.bontecou.whereday.platform.PurchaseSource.export)
    }
    val restore:()->Unit={graph.purchases.restore(com.bontecou.whereday.platform.PurchaseSource.export)}
    if(plans) PaywallDialog(purchase,checkout,buy,restore,dismiss={plans=false},entry=PaywallEntry.export,source=com.bontecou.whereday.platform.PurchaseSource.export)
    fun deliverOrUnlock(destination:String) {if(locked) {notice=null;plans=true} else deliver(destination)}
    val stacked=LocalDensity.current.fontScale>=1.3f
    val recipeStore=remember(context) {ArchiveRecipeStore.get(context)}
    val recipes by recipeStore.recipes.collectAsStateWithLifecycle()
    val matchingRecipe=recipes.matching(selection)
    var allOptions by rememberSaveable {mutableStateOf(false)}
    var sendTo by rememberSaveable {mutableStateOf(false)}
    val destinationStore=remember(context) {ArchiveDestinationStore.get(context)}
    val destination by destinationStore.destination.collectAsStateWithLifecycle()
    val webhook by graph.webhookController.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {graph.webhookController.refresh()}
    val webhookSettings=webhook.state?.configuration?.settings
    val server=ArchiveServerStatus(configured=webhookSettings?.enabled==true,format=webhookSettings?.format?.let {recipeFormatName(it)},
        error=webhook.failure?.let {webhookFailureText(it)})
    val folderName=archiveFolderName(settings.exportFolder)
    // myself.md as the destination: records go to the person's own myself.md account, not files.
    val myself=graph.myself
    val toMyself=destination==ArchiveDestination.myself
    val myselfConnected by myself.connected.collectAsStateWithLifecycle()
    val myselfSending by myself.sending.collectAsStateWithLifecycle()
    val myselfStatus by myself.status.collectAsStateWithLifecycle()
    var connectingMyself by rememberSaveable {mutableStateOf(false)}
    var stoppingMyself by rememberSaveable {mutableStateOf(false)}
    var myselfHistoryFrom by remember {mutableStateOf<String?>(null)}
    LaunchedEffect(connectingMyself) {if(connectingMyself) myselfHistoryFrom=myself.historyStart()}
    val automatic by graph.automaticExportController.state.collectAsStateWithLifecycle()
    fun connectMyself() {sendTo=false;allOptions=false;if(locked) {notice=null;plans=true} else connectingMyself=true}
    fun sendToMyself() {
        when {
            locked->{notice=null;plans=true}
            !myselfConnected->connectMyself()
            else->scope.launch {myself.send(com.bontecou.whereday.platform.myself.MyselfRun.Kind.manual)}
        }
    }
    fun selectDestination(choice:ArchiveDestination) {
        // Free plans see myself.md locked behind the plans, as every other paid export is.
        if(choice==ArchiveDestination.myself && locked) {sendTo=false;notice=null;plans=true;return}
        destinationStore.select(choice)
        if(choice==ArchiveDestination.myself && !myselfConnected) connectMyself()
    }
    if(connectingMyself) MyselfConnectSheet(myself,myselfHistoryFrom) {connectingMyself=false}
    if(stoppingMyself) MyselfStopDialog(myselfStatus?.openUrl,stop={scope.launch {
        myself.stopSending();com.bontecou.whereday.platform.myself.MyselfSendWorker.cancel(context)
    }},dismiss={stoppingMyself=false})
    val folderPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {uri->if(uri!=null) graph.settingsActions.folder(uri.toString())}
    // Route points in the Archive's range go to the server through the webhook queue, as iOS "Send N files" does.
    fun sendToServer() {
        if(locked) {notice=null;plans=true;return}
        if(!server.configured) {sendTo=false;serverSettings=true;return}
        if(!busy && ready && !webhook.busy) graph.webhookController.sendHistory(options.copy(kind=DataKind.points))
    }
    if(sendTo) WorkspaceModalBottomSheet(onDismissRequest={sendTo=false},fullHeight=true) {
        ArchiveDestinationSheetContent(destination,folderName,server,enabled=canEdit,deliverable=deliverable,canSaveAs=!splitDays && (extraFormats+format).size==1,
            plans=purchase.enforced,actions=ArchiveDestinationActions(
                select=::selectDestination,
                chooseFolder={folderPicker.launch(null)},
                exportToFolder={sendTo=false;deliverOrUnlock("folder")},
                share={sendTo=false;deliverOrUnlock("share")},
                saveAs={sendTo=false;deliverOrUnlock("save")},
                serverSettings={sendTo=false;serverSettings=true},
                done={sendTo=false},
                connectMyself=::connectMyself,stopMyself={stoppingMyself=true}),myself=myself)
    }
    var savingRecipe by rememberSaveable {mutableStateOf(false)}
    var newRecipeName by rememberSaveable {mutableStateOf("")}
    var deletingRecipe by remember {mutableStateOf<ArchiveRecipe?>(null)}
    val suggestedRecipeName="${recipeFormatName(format)}, ${archiveRangePhrase(options).replaceFirstChar {it.titlecase(LocalConfiguration.current.locales[0])}}"
    // Counts for WHAT YOU'LL GET: visits and route points inside the date range, re-read when the range or stored history changes.
    var outcome by remember {mutableStateOf<ArchiveOutcome?>(null)}
    LaunchedEffect(options.from,options.until,kind,selection.outings,count) {
        val (from,until)=countBounds(options)
        outcome=runCatching {
            withContext(Dispatchers.IO) {
                ArchiveOutcome(visits=if(kind==DataKind.points || selection.outings) null else graph.history.dao.commandVisitCount(from,until),
                    points=if(kind==DataKind.visits || selection.outings) null else graph.history.dao.rangePointCount(from,until),outings=selection.outings)
            }
        }.getOrNull()
    }
    if(savingRecipe) WorkspaceAlertDialog(onDismissRequest={savingRecipe=false},
        title={Text(stringResource(R.string.archive_save_recipe_title))},
        text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.archive_save_recipe_body))
            OutlinedTextField(value=newRecipeName,onValueChange={if(it.length<=ArchiveRecipeCodec.maxNameLength) newRecipeName=it},singleLine=true,
                label={Text(stringResource(R.string.archive_save_recipe_name))},colors=wdTextFieldColors(),modifier=Modifier.fillMaxWidth().testTag("archive-recipe-name"))
        }},
        confirmButton={TextButton(onClick={savingRecipe=false;recipeStore.save(newRecipeName,selection)},enabled=newRecipeName.isNotBlank() && canEdit,modifier=Modifier.testTag("archive-recipe-save")) {Text(stringResource(R.string.archive_save_recipe_confirm))}},
        dismissButton={TextButton(onClick={savingRecipe=false}) {Text(stringResource(R.string.automatic_export_cancel))}})
    deletingRecipe?.let {recipe->WorkspaceAlertDialog(onDismissRequest={deletingRecipe=null},
        title={Text(stringResource(R.string.archive_delete_recipe_title,recipe.name))},
        confirmButton={TextButton(onClick={deletingRecipe=null;recipeStore.delete(recipe.id)},modifier=Modifier.testTag("archive-recipe-delete")) {Text(stringResource(R.string.archive_delete_recipe_confirm),color=wd.inkRust)}},
        dismissButton={TextButton(onClick={deletingRecipe=null}) {Text(stringResource(R.string.automatic_export_cancel))}})}
    // ALL OPTIONS (iOS optionsSheet(.all)): every export choice the sentence doesn't show, plus import.
    if(allOptions) WorkspaceModalBottomSheet(onDismissRequest={allOptions=false},fullHeight=true) {
        Column(Modifier.fillMaxWidth().semantics {testTagsAsResourceId=true}.testTag("archive-all-options").verticalScroll(rememberScrollState()).padding(bottom=32.dp)) {
            Row(Modifier.fillMaxWidth().padding(start=24.dp,end=8.dp,top=4.dp,bottom=4.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(stringResource(R.string.archive_all_options),Modifier.weight(1f).semantics {heading()},style=WdType.title2,color=wd.textPrimary)
                ExportLink(stringResource(R.string.archive_done),{allOptions=false},Modifier.testTag("export-options-done"))
            }
            WdSectionHeader(stringResource(R.string.export_redesign_section_recipe))
            val kinds=mapOf("visits" to stringResource(R.string.export_data_visits),"points" to stringResource(R.string.export_data_points),"all" to stringResource(R.string.export_data_all),"outings" to stringResource(R.string.export_data_outings))
            ExportCard {
                if(!toMyself) ExportChoiceRow(stringResource(R.string.export_format),format.name,ExportFormat.entries.map { it.name },enabled=canEdit,labelFor={recipeFormatName(ExportFormat.valueOf(it))}) { graph.exportSettings.update(selection.copy(format=ExportFormat.valueOf(it))) }
                ExportChoiceRow(stringResource(R.string.export_data),if(selection.outings) "outings" else kind.name,DataKind.entries.map {it.name}+"outings",enabled=canEdit,divider=false,labelFor={kinds.getValue(it)}) {
                    graph.exportSettings.update(if(it=="outings") selection.copy(outings=true) else selection.copy(outings=false,options=options.copy(kind=DataKind.valueOf(it))))
                }
            }
            if(selection.outings) WdSectionFooter(stringResource(R.string.export_outings_help))
            WdSectionHeader(stringResource(R.string.export_redesign_section_send))
            ExportCard {
                WdNavRow(stringResource(R.string.archive_destination_title),Modifier.testTag("archive-open-destination"),value=archiveDestinationPhrase(destination,folderName,server),
                    icon=when(destination) {ArchiveDestination.server->Icons.Outlined.Dns;ArchiveDestination.myself->Icons.Outlined.Cloud;else->Icons.Outlined.Folder},divider=false) {allOptions=false;sendTo=true}
            }
            if(toMyself) {
                MyselfRecordsFormatSection()
                MyselfAccountSection(myself,::connectMyself) {allOptions=false;stoppingMyself=true}
            }
            ExportFilters(options,{graph.exportSettings.update(selection.copy(options=it))},kind,outings=selection.outings,enabled=canEdit,settingsReady=loadedSettings!=null && saved.ready)
            val presets=mapOf("readable" to FilenamePlanner.readablePattern,"compact" to FilenamePlanner.compactPattern,"folders" to FilenamePlanner.datedFoldersPattern)
            val presetLabels=mapOf("readable" to stringResource(R.string.export_filename_readable),"compact" to stringResource(R.string.export_filename_compact),"folders" to stringResource(R.string.export_filename_folders),"custom" to stringResource(R.string.export_filename_custom))
            if(toMyself) WdSectionFooter(stringResource(R.string.myself_options_help))
            if(!toMyself) {
            WdSectionHeader(stringResource(R.string.export_redesign_section_files))
            ExportCard {
                ExportChoiceRow(stringResource(R.string.export_filename_preset),presets.entries.firstOrNull {it.value==filename}?.key ?: "custom",presets.keys.toList(),enabled=canEdit,labelFor={presetLabels.getValue(it)}) {graph.exportSettings.update(selection.copy(filename=presets.getValue(it)))}
                OutlinedTextField(value=filename,onValueChange={if(it.length<=4096) graph.exportSettings.update(selection.copy(filename=it))},enabled=canEdit,label={Text(stringResource(R.string.export_filename_template))},
                    textStyle=WdType.monoBody,colors=wdTextFieldColors(),shape=RoundedCornerShape(10.dp),modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=12.dp).testTag("export-filename"))
                WdDivider(Modifier.padding(start=16.dp))
                ExportToggleRow(stringResource(if(selection.outings) R.string.export_split_outing else R.string.export_split_day),splitDays,enabled=canEdit,modifier=Modifier.testTag("export-split"),divider=false) {graph.exportSettings.update(selection.copy(splitDays=it))}
            }
            WdSectionFooter(stringResource(R.string.export_filename_help))
            WdSectionHeader(stringResource(R.string.export_additional_formats))
            ExportCard {
                val extras=ExportFormat.entries.filter {it!=format}
                extras.forEach {extra -> ExportToggleRow(recipeFormatName(extra),extra in extraFormats,enabled=canEdit,modifier=Modifier.testTag("export-extra-${extra.name}"),divider=extra!=extras.last()) {enabled ->graph.exportSettings.update(selection.copy(additionalFormats=if(enabled) extraFormats+extra else extraFormats-extra))}}
            }
            }
            WdSectionHeader(stringResource(R.string.export_redesign_section_import))
            ExportCard {
                WdNavRow(stringResource(R.string.export_import),icon=Icons.Outlined.FileUpload,divider=false,enabled=!busy) {allOptions=false;importer.launch(arrayOf("application/json","text/*","application/octet-stream"))}
            }
            WdSectionFooter(stringResource(R.string.export_import_help)+" "+stringResource(R.string.backup_import_help))
        }
    }
    Column(Modifier.fillMaxSize().background(wd.surface).semantics {testTagsAsResourceId=true}.testTag("export-screen")) {
        // Settings lives behind Archive beside the phone tab bar (iOS ExportView's toolbar gear). The gear holds its place in the
        // header and stays pinned at the top once the page scrolls, so it is reachable however far down Archive was left.
        var gearSlotY by remember {mutableStateOf<Float?>(null)}
        var pageTop by remember {mutableStateOf(0f)}
        Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned {pageTop=it.positionInRoot().y}) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=20.dp)) {
            WdPageHeader(matchingRecipe?.name ?: stringResource(R.string.archive_new_recipe),eyebrow=stringResource(R.string.export_redesign_eyebrow)) {
                if(onSettings!=null) Spacer(Modifier.size(44.dp).onGloballyPositioned {gearSlotY=it.positionInRoot().y})
            }
            // Saved recipes, as on iOS: tap loads one, long-press deletes it, "+ Save this" names the current choices.
            ArchiveRecipeChips(recipes,matchingRecipe,enabled=canEdit,apply={graph.exportSettings.update(it.selection)},
                delete={deletingRecipe=it},save={newRecipeName=suggestedRecipeName;savingRecipe=true},Modifier.padding(top=6.dp))
            // The Archive sentence: data, range, format, layout and destination. Data, format and layout cycle in place;
            // range and destination open All options, where their full controls live.
            run {
                val dataChoices=DataKind.entries.map {it.name}+"outings"
                val current=if(selection.outings) "outings" else kind.name
                val locale=LocalConfiguration.current.locales[0]
                val dataLabels=mapOf("visits" to stringResource(R.string.export_data_visits),"points" to stringResource(R.string.export_data_points),"all" to stringResource(R.string.archive_recipe_all),"outings" to stringResource(R.string.export_data_outings))
                val formats=ExportFormat.entries
                if(toMyself) ArchiveRecipeSentence(stringResource(R.string.myself_recipe_sentence),listOf(
                    RecipeToken(dataLabels.getValue(current).lowercase(locale),"recipe-data") {
                        val next=dataChoices[(dataChoices.indexOf(current)+1)%dataChoices.size]
                        graph.exportSettings.update(if(next=="outings") selection.copy(outings=true) else selection.copy(outings=false,options=options.copy(kind=DataKind.valueOf(next))))
                    },
                    RecipeToken(archiveRangePhrase(options),"recipe-range") {allOptions=true},
                    RecipeToken(archiveDestinationPhrase(destination,folderName,server),"recipe-destination") {sendTo=true},
                ),enabled=canEdit,onAllOptions={allOptions=true},Modifier.padding(horizontal=24.dp).padding(top=14.dp))
                else ArchiveRecipeSentence(stringResource(R.string.archive_recipe_sentence_full),listOf(
                    RecipeToken(dataLabels.getValue(current).lowercase(locale),"recipe-data") {
                        val next=dataChoices[(dataChoices.indexOf(current)+1)%dataChoices.size]
                        graph.exportSettings.update(if(next=="outings") selection.copy(outings=true) else selection.copy(outings=false,options=options.copy(kind=DataKind.valueOf(next))))
                    },
                    RecipeToken(archiveRangePhrase(options),"recipe-range") {allOptions=true},
                    RecipeToken(recipeFormatName(format),"recipe-format") {graph.exportSettings.update(selection.copy(format=formats[(formats.indexOf(format)+1)%formats.size]))},
                    RecipeToken(stringResource(if(!splitDays) R.string.archive_recipe_single else if(selection.outings) R.string.archive_recipe_split_outing else R.string.archive_recipe_split),"recipe-split") {graph.exportSettings.update(selection.copy(splitDays=!splitDays))},
                    RecipeToken(archiveDestinationPhrase(destination,folderName,server),"recipe-destination") {sendTo=true},
                ),enabled=canEdit,onAllOptions={allOptions=true},Modifier.padding(horizontal=24.dp).padding(top=14.dp))
            }
            if(history==ArchiveHistory.empty) ExportCallout(stringResource(R.string.export_redesign_empty_body),Modifier.exportInset().padding(top=16.dp),title=stringResource(R.string.export_redesign_empty_title))
            // A build without Play billing has nothing to sell and nothing locked, so it shows no plan card.
            if(presentation.billing.enforced) Box(Modifier.exportInset().padding(top=16.dp)) {
                val uriHandler=androidx.compose.ui.platform.LocalUriHandler.current
                ExportAccessCard(presentation.billing,checkout,buy={plan->presentation.storeAction {buy(plan)}},restore={presentation.storeAction {restore()}},
                    manage=if(subscription.managesInPlay)
                        {{presentation.storeAction {runCatching {uriHandler.openUri(graph.purchases.manageUri())}}}} else null,
                    offersCancel=subscription.offersCancel)
            }
            saved.failure?.let {ExportCallout(exportSettingsText(it),Modifier.exportInset().padding(top=12.dp),warning=true) {
                WdButton(stringResource(if(saved.ready) R.string.export_settings_retry else R.string.export_settings_reset),{if(saved.ready) graph.exportSettings.retry() else graph.exportSettings.reset()})
            }}
            if(saved.saving) ExportBusyLine(stringResource(R.string.export_settings_saving),Modifier.padding(horizontal=24.dp).padding(top=12.dp))
            // WHAT YOU'LL GET (iOS outcomeCard): what the recipe holds, in counts and the first file's name. Tapping it previews.
            ArchiveOutcomeCard(outcome,sample=if(toMyself) null else archiveSampleFile(selection),
                formats=if(toMyself) listOf(stringResource(R.string.myself_records)) else (listOf(format)+extraFormats.sortedBy {it.ordinal}).map(::recipeFormatName),
                enabled=!busy && ready,onClick={showPreview()},Modifier.exportInset().padding(top=18.dp))
            if(toMyself) {
                // The daily export sends what's new to myself.md (iOS: the schedule row and RECENT RUNS).
                val schedule=automatic.state.settings.schedule
                val at=java.time.LocalTime.of(schedule.hour,schedule.minute).format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT).withLocale(LocalConfiguration.current.locales[0]))
                WdCard(Modifier.exportInset().padding(top=12.dp)) {
                    ExportToggleRow(stringResource(R.string.myself_repeat_title,at),automatic.state.settings.enabled,
                        enabled=myselfConnected && automatic.loaded && !automatic.busy,modifier=Modifier.testTag("myself-repeat"),divider=false,
                        detail=stringResource(if(myselfConnected) R.string.myself_repeat_detail else R.string.myself_repeat_connect_first)) {
                        if(locked) {notice=null;plans=true} else graph.automaticExportController.setEnabled(it)
                    }
                }
                if(myselfConnected) MyselfRecentRuns(myself,signIn=::connectMyself,plans={notice=null;plans=true},Modifier.exportInset().padding(top=12.dp))
            }
            count?.let {stored->Text(pluralStringResource(R.plurals.export_stored_points,stored.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),number.format(stored)),Modifier.padding(horizontal=24.dp).padding(top=8.dp).testTag("export-history-count"),style=WdType.caption,color=wd.textMuted)}
            if(operation==ExportUiOperation.preview) Column(Modifier.exportInset().padding(top=12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {ExportProgress();ExportLink(stringResource(R.string.export_delivery_cancel_preparation),{exportJob?.cancel()},Modifier.testTag("export-cancel-operation"))}
            if(failedPreview==request) Text(stringResource(R.string.export_preview_failed),Modifier.padding(horizontal=24.dp).padding(top=12.dp).testTag("export-preview-error"),style=MaterialTheme.typography.bodyMedium,color=wd.inkRust)
            preview?.takeIf {it.request==request}?.let {result->
                val shape=RoundedCornerShape(18.dp)
                Box(Modifier.exportInset().padding(top=12.dp).fillMaxWidth().heightIn(max=360.dp).clip(shape).background(wd.card).border(1.dp,wd.border,shape)) {
                    SelectionContainer {Text(result.text,Modifier.verticalScroll(rememberScrollState()).padding(12.dp).testTag("export-preview-result"),style=WdType.caption2,color=wd.textPrimary)}
                }
            }
            picker.notice?.let {ExportCallout(exportDeliveryText(it,savedFiles),Modifier.exportInset().padding(top=12.dp),warning=it.isFailure)}
            if(pending!=null) {
                ExportCallout(stringResource(R.string.export_delivery_pending_help),Modifier.exportInset().padding(top=12.dp),title=stringResource(R.string.export_delivery_pending,pending.displayName)) {
                    if(pending.destination!=null) WdButton(stringResource(R.string.export_delivery_resume),{graph.exportPicker.resume(pending.id)},enabled=!busy && !picker.busy,emphasis=WdEmphasis.primary)
                    WdButton(stringResource(R.string.export_delivery_choose),{scope.launch {
                        try {pickerRequest=pending.id;saver.launch(graph.exports.pickerIntent(pending.id));graph.exportPicker.refresh()}
                        catch(e:Exception) {if(e is CancellationException) throw e;notice=exportDeliveryNotice(e,ExportDeliveryNotice.unavailable)}
                    }},enabled=!busy && !picker.busy)
                    ExportLink(stringResource(R.string.export_delivery_cancel_pending),{graph.exportPicker.cancel(pending.id)},destructive=true)
                }
            } else if(picker.notice!=null && picker.request==null) ExportLink(stringResource(R.string.export_delivery_discard),{graph.exportPicker.discardInterrupted()},Modifier.exportInset())
        }
        if(onSettings!=null) {
            val minTop=with(LocalDensity.current) {12.dp.toPx()}
            // Once the header scrolls away the pinned gear sits on a toolbar band, so it never floats over a chip or row beneath it.
            val pinned=gearSlotY.let {it!=null && it-pageTop<=minTop}
            if(pinned) Column(Modifier.fillMaxWidth().background(wd.surface).pointerInput(Unit) {awaitPointerEventScope {while(true) awaitPointerEvent().changes.forEach {it.consume()}}}.testTag("archive-toolbar")) {
                Spacer(Modifier.height(12.dp+48.dp+8.dp))
                WdDivider()
            }
            WdCircleButton(androidx.compose.material.icons.Icons.Outlined.Settings,stringResource(R.string.shell_settings),onSettings,
                Modifier.align(Alignment.TopEnd).offset {androidx.compose.ui.unit.IntOffset(0,maxOf(minTop,(gearSlotY ?: pageTop+minTop)-pageTop).toInt())}
                    .padding(end=24.dp).testTag("archive-settings"))
        }
        }
        // Pinned above the floating tab bar like iOS's export footer. It scrolls itself when large text outgrows its cap.
        Column(Modifier.fillMaxWidth().background(wd.surface).heightIn(max=320.dp)) {
            WdDivider()
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=16.dp).padding(top=12.dp,bottom=10.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                notice?.let {ExportCallout(exportDeliveryText(it,savedFiles),textModifier=Modifier.testTag("export-delivery-notice"),warning=it.isFailure)}
                if(destination==ArchiveDestination.server) {
                    webhook.failure?.let {ExportCallout(webhookFailureText(it),textModifier=Modifier.testTag("archive-server-notice"),warning=true)}
                    webhook.feedback?.let {ExportCallout(webhookFeedbackText(it),textModifier=Modifier.testTag("archive-server-notice"))}
                }
                if(locked) Row(Modifier.fillMaxWidth().testTag("export-locked"),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Lock,null,Modifier.size(16.dp),tint=wd.textMuted)
                    Text(stringResource(R.string.export_delivery_locked),Modifier.weight(1f),style=WdType.caption,color=wd.textMuted)
                }
                if(operation==ExportUiOperation.delivery || picker.busy) ExportProgress()
                progress?.let {Text(stringResource(R.string.export_delivery_progress,number.format(it.visits),number.format(it.points)),style=WdType.caption,color=wd.textMuted)}
                if(operation==ExportUiOperation.delivery && exportJob?.isActive==true) ExportLink(stringResource(R.string.export_delivery_cancel_preparation),{exportJob?.cancel()},Modifier.testTag("export-cancel-operation"))
                // iOS footer: Preview beside the primary action. Export goes to the chosen folder, otherwise the share sheet.
                val toServer=destination==ArchiveDestination.server
                val toFolder=!toServer && !toMyself && settings.exportFolder!=null
                val fileCount=if(splitDays) null else (extraFormats+format).size
                val exportLabel=when {
                    locked->stringResource(R.string.archive_unlock_export)
                    toMyself && myselfSending->stringResource(R.string.myself_sending)
                    toMyself && !myselfConnected->stringResource(R.string.myself_connect_first)
                    toMyself->stringResource(R.string.myself_send)
                    toServer && webhook.busy->stringResource(R.string.archive_server_sending)
                    toServer && !server.configured->stringResource(R.string.archive_server_connect)
                    toServer->stringResource(R.string.archive_server_send)
                    fileCount!=null->pluralStringResource(R.plurals.archive_export_files,fileCount,number.format(fileCount))
                    else->stringResource(R.string.archive_export_daily_files)
                }
                val previewButton:@Composable (Modifier)->Unit={WdButton(stringResource(if(operation==ExportUiOperation.preview) R.string.export_preview_loading else R.string.archive_preview),{showPreview()},it.testTag("export-preview-start"),enabled=!busy && ready)}
                val exportButton:@Composable (Modifier)->Unit={WdButton(exportLabel,{if(toMyself) sendToMyself() else if(toServer) sendToServer() else deliverOrUnlock(if(toFolder) "folder" else "share")},it.testTag("export-run"),emphasis=WdEmphasis.primary,
                    enabled=if(toMyself) !myselfSending else if(toServer) !busy && ready && !webhook.busy else deliverable,
                    busy=operation==ExportUiOperation.delivery || toServer && webhook.busy || toMyself && myselfSending,
                    icon=if(locked) Icons.Outlined.Lock else if(toMyself) Icons.Outlined.Cloud else if(toServer) Icons.Outlined.Dns else if(toFolder) Icons.Outlined.Folder else Icons.Outlined.IosShare)}
                if(stacked) {exportButton(Modifier);previewButton(Modifier)}
                else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {previewButton(Modifier.weight(1f));exportButton(Modifier.weight(1.6f))}
            }
        }
    }
}
