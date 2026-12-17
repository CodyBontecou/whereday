package com.bontecou.whereday

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * QA-only (mapQa): the real [LifetimeCancelNoticeHost] on a synthetic "Lifetime owned, subscription still renewing" billing state
 * (the `lifetime-renewing` fixture). "Forget" clears the remembered "shown" flag so the next start shows the notice again. "Simulate purchase" emits the request that follows a verified Lifetime purchase. Nothing here touches Play.
 */
class LifetimeCancelDemoActivity:ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        check(SubscriptionPreview.allowed(packageName,BuildConfig.BUILD_TYPE))
        val store=LifetimeCancelNoticeStore(applicationContext)
        val billing=checkNotNull(SubscriptionPreview.fixture("lifetime-renewing")).billing
        val requests=MutableSharedFlow<Unit>(extraBufferCapacity=1)
        setContent {
            WheredayTheme(dark=false) {
                var playOpened by remember {mutableStateOf(0)}
                Column(Modifier.fillMaxSize().padding(24.dp).semantics {testTagsAsResourceId=true}) {
                    Text("Lifetime cancel demo",Modifier.testTag("demo-title"))
                    Text("Play opened: $playOpened",Modifier.testTag("demo-play-opened"))
                    Button({store.shown=false},Modifier.testTag("demo-forget-notice")) {Text("Forget that the notice was shown")}
                    Button({requests.tryEmit(Unit)},Modifier.testTag("demo-simulate-purchase")) {Text("Simulate purchase")}
                    LifetimeCancelNoticeHost(billing,"whereday_individual",store,requests) {playOpened++}
                }
            }
        }
    }
}
