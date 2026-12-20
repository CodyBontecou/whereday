package com.bontecou.whereday

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.bontecou.whereday.billing.PlanHistory
import com.bontecou.whereday.billing.PlanRetention

/** QA-only (mapQa): the real Subscription screen for an active subscriber with "Switch to Lifetime" enabled, on a synthetic
 *  in-memory fixture (no Play, no purchase). Tapping the button shows the Lifetime checkout stand-in and then the cancel step
 *  stand-in (the app opens Play's subscription page through PurchaseController.manageUri(); the fixture just says so).
 *  `adb shell am start -n com.bontecou.whereday.mapqa/com.bontecou.whereday.SwitchLifetimeDemoActivity` (renewing yearly) or
 *  `.SwitchLifetimeEndingDemoActivity` (auto-renew off). */
open class SwitchLifetimeDemoActivity:ComponentActivity() {
    protected open val fixtureName="renewing-yearly"
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        check(SubscriptionPreview.allowed(packageName,BuildConfig.BUILD_TYPE))
        val fixture=requireNotNull(SubscriptionPreview.fixture(fixtureName))
        val summary=PlanRetention.summary(fixture.billing,fixture.history,"whereday_individual")
        setContent {
            WheredayTheme(dark=false) {
                var step by remember {mutableStateOf(0)}
                Scaffold(containerColor=wd.surface,contentWindowInsets=WindowInsets.statusBars) {padding->
                    Column(Modifier.fillMaxSize().padding(padding).semantics {testTagsAsResourceId=true}) {
                        if(step>=1) Text("QA: Lifetime purchase granted. Next: cancel your subscription in Google Play.",
                            Modifier.padding(16.dp).testTag("qa-lifetime-granted"))
                        if(step>=2) Text("QA: cancel step opened Google Play subscriptions.",Modifier.padding(16.dp).testTag("qa-cancel-step"))
                        Box(Modifier.weight(1f)) {
                            SubscriptionScreen(summary,false,"https://play.google.com/store/account/subscriptions",::finish,::finish,
                                openManagement={step=maxOf(step,2)},switchToLifetime={step=1})
                        }
                        if(step==1) androidx.compose.material3.TextButton({step=2},Modifier.testTag("qa-open-cancel-step")) {Text("Continue to cancel")}
                    }
                }
            }
        }
    }
}

/** Same screen with auto-renew off: the plan reads "Ends", not "Renews". */
class SwitchLifetimeEndingDemoActivity:SwitchLifetimeDemoActivity() {
    override val fixtureName="ending-yearly"
}
