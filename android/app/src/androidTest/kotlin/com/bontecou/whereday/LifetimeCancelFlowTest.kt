package com.bontecou.whereday

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.bontecou.whereday.billing.*
import org.junit.*
import org.junit.Assert.*

/** The Lifetime cancel prompts of #387 on synthetic billing state: no Play, verifier or purchase is involved. */
class LifetimeCancelFlowTest {
    @get:Rule val compose=createComposeRule()
    @Before fun guard() {check(InstrumentationRegistry.getInstrumentation().targetContext.packageName=="com.bontecou.whereday.mapqa")}

    private val yearly=StoreProduct("whereday_individual",StorePlan.yearly,"$29.99",29_990_000,"USD")
    private val weekly=StoreProduct("whereday_individual",StorePlan.weekly,"$2.99",2_990_000,"USD")
    private val lifetime=StoreProduct("whereday_export_lifetime",StorePlan.lifetime,"$79.99",79_990_000,"USD")
    private val bought=mutableListOf<StorePlan>()

    private fun showPaywall(state:BillingState,manageUri:String?=null,opened:MutableList<String> = mutableListOf()) {
        compose.setContent {MaterialTheme {
            val handler=object:androidx.compose.ui.platform.UriHandler {override fun openUri(uri:String) {opened+=uri}}
            CompositionLocalProvider(LocalManageSubscriptionUri provides manageUri,androidx.compose.ui.platform.LocalUriHandler provides handler) {
                Paywall(state,false,{bought+=it},{},{},initialPage=2)
            }
        }}
    }

    @Test fun subscriberBuyingLifetimeIsToldToCancelFirst() {
        val opened=mutableListOf<String>()
        showPaywall(BillingState(AccessState.free,listOf(yearly,weekly,lifetime),autoRenewing=true,activeProductId="whereday_individual",renewalKnown=true),"https://play.example/manage",opened)
        compose.onNodeWithTag("paywall-plan-lifetime").performScrollTo().performClick()
        compose.onNodeWithTag("paywall-buy").performClick()
        compose.onNodeWithTag("paywall-lifetime-warning").assertIsDisplayed()
        assertTrue("nothing is bought before the person confirms",bought.isEmpty())
        compose.onNodeWithTag("paywall-lifetime-manage").performClick()
        assertEquals(listOf("https://play.example/manage"),opened)
        compose.onNodeWithTag("paywall-buy").performClick()
        compose.onNodeWithTag("paywall-lifetime-confirm").performClick()
        assertEquals(listOf(StorePlan.lifetime),bought)
    }

    @Test fun buyingLifetimeWithoutASubscriptionIsNotWarned() {
        showPaywall(BillingState(AccessState.free,listOf(yearly,weekly,lifetime)))
        compose.onNodeWithTag("paywall-plan-lifetime").performScrollTo().performClick()
        compose.onNodeWithTag("paywall-buy").performClick()
        compose.onNodeWithTag("paywall-lifetime-warning").assertDoesNotExist()
        assertEquals(listOf(StorePlan.lifetime),bought)
    }

    @Test fun lifetimeOwnerSeesNoSubscriptionOffers() {
        showPaywall(BillingState(AccessState.active,listOf(yearly,weekly,lifetime),activeProductId="whereday_export_lifetime",subscriptionRenewing=true,renewalKnown=true))
        compose.onNodeWithTag("paywall-plan-lifetime").assertExists()
        compose.onNodeWithTag("paywall-plan-yearly").assertDoesNotExist()
        compose.onNodeWithTag("paywall-plan-weekly").assertDoesNotExist()
    }

    @Test fun launchNoticeOffersPlayAndDismiss() {
        var managed=0;var dismissed=0
        compose.setContent {MaterialTheme {LifetimeCancelNoticeDialog({managed++},{dismissed++})}}
        compose.onNodeWithTag("lifetime-cancel-notice").assertIsDisplayed()
        compose.onNodeWithTag("lifetime-cancel-notice-manage").performClick()
        compose.onNodeWithTag("lifetime-cancel-notice-dismiss").performClick()
        assertEquals(1,managed);assertEquals(1,dismissed)
    }

    @Test fun launchNoticeHostShowsOnceDismissesAndOpensPlay() {
        val store=LifetimeCancelNoticeStore(InstrumentationRegistry.getInstrumentation().targetContext).also {it.shown=false}
        val state=checkNotNull(SubscriptionPreview.fixture("lifetime-renewing")).billing
        val requests=kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity=1)
        var opened=0
        var launches by mutableStateOf(0)
        compose.setContent {MaterialTheme {
            // Recomposing the host (a new launch of the same screen) must not show the notice a second time.
            key(launches) {LifetimeCancelNoticeHost(state,"whereday_individual",store,requests) {opened++}}
        }}
        compose.onNodeWithTag("lifetime-cancel-notice").assertIsDisplayed()
        compose.onNodeWithTag("lifetime-cancel-notice-dismiss").performClick()
        compose.onNodeWithTag("lifetime-cancel-notice").assertDoesNotExist()
        assertEquals(0,opened)
        launches++
        compose.waitForIdle()
        compose.onNodeWithTag("lifetime-cancel-notice").assertDoesNotExist()
        // "Manage in Google Play" opens Play's page (the app wires openPlay to PurchaseController.manageUri()).
        store.shown=false
        launches++
        compose.onNodeWithTag("lifetime-cancel-notice-manage").performClick()
        assertEquals(1,opened)
        compose.onNodeWithTag("lifetime-cancel-notice").assertDoesNotExist()
    }
}
