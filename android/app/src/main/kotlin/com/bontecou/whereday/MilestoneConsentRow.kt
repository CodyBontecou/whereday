package com.bontecou.whereday

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bontecou.whereday.platform.milestones.WelcomeConsent

/**
 * The cover's setup-counts line (docs/analytics/app-milestones.md): one quiet sentence in opt-out regions, or one compact
 * question with No thanks / Allow in opt-in regions. Nothing while the region is unknown or once the person has decided.
 * The two text buttons sit right-aligned under the question, so it stays compact at large font sizes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun MilestoneConsentRow(welcome:WelcomeConsent,enabled:Boolean,allow:()->Unit,decline:()->Unit) {
    when(welcome) {
        WelcomeConsent.none->Unit
        WelcomeConsent.notice->Text(stringResource(R.string.milestones_notice),Modifier.fillMaxWidth().testTag("onboarding-analytics-notice"),
            style=WdType.caption,color=wd.textMuted)
        WelcomeConsent.prompt->Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(0.dp)) {
            Text(stringResource(R.string.milestones_prompt),Modifier.testTag("onboarding-analytics-notice"),style=WdType.caption,color=wd.textPrimary)
            // Two quiet text buttons, right-aligned; they wrap under each other only when the font is very large.
            FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp,Alignment.End)) {
                val colors=ButtonDefaults.textButtonColors(contentColor=wd.accent)
                TextButton(decline,Modifier.heightIn(min=48.dp).testTag("onboarding-analytics-decline"),enabled=enabled,colors=colors) {
                    Text(stringResource(R.string.milestones_decline),style=WdType.caption.copy(fontWeight=FontWeight.SemiBold))
                }
                TextButton(allow,Modifier.heightIn(min=48.dp).testTag("onboarding-analytics-allow"),enabled=enabled,colors=colors) {
                    Text(stringResource(R.string.milestones_allow),style=WdType.caption.copy(fontWeight=FontWeight.SemiBold))
                }
            }
        }
    }
}
