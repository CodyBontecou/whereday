package com.bontecou.whereday

import android.content.Context
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.res.stringResource
import com.bontecou.whereday.billing.BillingState
import com.bontecou.whereday.billing.LifetimeCancelPrompt
import com.bontecou.whereday.platform.PurchaseController

/** Remembers that the launch notice was shown, so a Lifetime owner sees it once. */
internal class LifetimeCancelNoticeStore(context:Context) {
    private val prefs=context.getSharedPreferences("lifetime_cancel_notice",Context.MODE_PRIVATE)
    var shown:Boolean get()=prefs.getBoolean("shown",false); set(value) {prefs.edit().putBoolean("shown",value).apply()}
}

/**
 * Lifetime doesn't cancel a Play subscription. Right after a Lifetime purchase or restore this opens Play's subscription page;
 * at launch it shows a one-time dismissible notice with a "Manage in Google Play" button.
 */
@Composable internal fun LifetimeCancelNotice(purchases:PurchaseController) {
    val context=LocalContext.current.applicationContext
    val uri=LocalUriHandler.current
    val live by purchases.state.collectAsState()
    val state=rememberSubscriptionPresentation(live,com.bontecou.whereday.billing.PlanHistory()).billing
    val store=remember {LifetimeCancelNoticeStore(context)}
    LifetimeCancelNoticeHost(state,purchases.subscriptionId,store,purchases.cancelSubscriptionRequests) {runCatching {uri.openUri(purchases.manageUri())}}
}

/** The notice's behaviour on a given billing state: shown once at launch, and replaced by [openPlay] right after a purchase. */
@Composable internal fun LifetimeCancelNoticeHost(state:BillingState,subscriptionId:String,store:LifetimeCancelNoticeStore,
    requests:kotlinx.coroutines.flow.Flow<Unit>,openPlay:()->Unit) {
    var notice by remember {mutableStateOf(false)}
    LaunchedEffect(Unit) {requests.collect {store.shown=true;notice=false;openPlay()}}
    LaunchedEffect(state.access,state.activeProductId,state.subscriptionRenewing,state.renewalKnown) {
        if(LifetimeCancelPrompt.showNoticeAtLaunch(state,subscriptionId,store.shown)) {store.shown=true;notice=true}
    }
    if(notice) LifetimeCancelNoticeDialog({notice=false;openPlay()},{notice=false})
}

@Composable internal fun LifetimeCancelNoticeDialog(onManage:()->Unit,onDismiss:()->Unit) {
    AlertDialog(onDismissRequest=onDismiss,
        text={Text(stringResource(R.string.subscription_lifetime_also_renewing))},
        confirmButton={TextButton(onManage,Modifier.testTag("lifetime-cancel-notice-manage")) {Text(stringResource(R.string.subscription_manage_play))}},
        dismissButton={TextButton(onDismiss,Modifier.testTag("lifetime-cancel-notice-dismiss")) {Text(stringResource(R.string.onboarding_not_now))}},
        modifier=Modifier.semantics {testTagsAsResourceId=true}.testTag("lifetime-cancel-notice"))
}
