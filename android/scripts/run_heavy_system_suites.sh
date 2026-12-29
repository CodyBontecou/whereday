#!/usr/bin/env bash
# The heavy workflow's system suites: each needs its own fresh installation, system permission state or
# build flags, so they run one after another on a single emulator. A failing suite no longer hides the
# ones after it: every suite runs, its results are kept under build/reports/system-suites/<suite>/,
# and the script fails at the end, naming each failed suite.
set -uo pipefail
failed=()
suite() {
  local name=$1 results=$2;shift 2
  echo "::group::$name"
  bash scripts/quiet_test_emulator.sh
  local started=$SECONDS
  if bash -c "$1";then echo "$name passed in $((SECONDS-started)) s";else echo "::error::$name failed after $((SECONDS-started)) s";failed+=("$name");fi
  if [ -n "$results" ] && [ -d "$results" ];then mkdir -p "build/reports/system-suites/$name";cp -R "$results/." "build/reports/system-suites/$name/";fi
  echo "::endgroup::"
}
./gradlew :automation-client:assembleDebug || exit 1
adb install -r automation-client/build/outputs/apk/debug/automation-client-debug.apk || exit 1
suite expanded-workspace '' 'bash scripts/test_expanded_workspace_ci.sh'
suite visit-link 'app/build/outputs/androidTest-results/connected/mapQa' './gradlew :app:connectedMapQaAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.bontecou.whereday.VisitLinkActivityTest'
suite current-location 'app/build/outputs/androidTest-results/connected/mapQa' './gradlew :app:connectedMapQaAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.bontecou.whereday.CurrentLocationFlowTest'
# Location fixtures grant OS permissions; remove the automation companion before the permission suites.
adb uninstall com.bontecou.whereday.automationclient || failed+=("uninstall-automation-client")
# Each system-permission class runs on its own fresh mapQa installation. Only the routing fixture runs with
# the synthetic routing build enabled; it creates no map session and sends no request to Geoapify.
suite data 'data/build/outputs/androidTest-results/connected/debug' './gradlew :data:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.notClass=com.bontecou.whereday.data.HistoryScalingTest,com.bontecou.whereday.data.PointMarkerScalingTest,com.bontecou.whereday.data.AppPreferencesUpgradeTest'
suite data-preferences-upgrade 'data/build/outputs/androidTest-results/connected/debug' './gradlew :data:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.bontecou.whereday.data.AppPreferencesUpgradeTest'
suite road-lifecycle 'app/build/outputs/androidTest-results/connected/mapQa' './gradlew :app:connectedMapQaAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.bontecou.whereday.RoadActivityLifecycleTest'
suite recording-denied 'app/build/outputs/androidTest-results/connected/mapQa' './gradlew :app:connectedMapQaAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.bontecou.whereday.RecordingPermissionDenialSystemTest'
suite recording-approximate 'app/build/outputs/androidTest-results/connected/mapQa' './gradlew :app:connectedMapQaAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.bontecou.whereday.RecordingApproximateSystemTest'
suite visits-only 'app/build/outputs/androidTest-results/connected/mapQa' './gradlew :app:connectedMapQaAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.bontecou.whereday.VisitMonitoringServiceTest,com.bontecou.whereday.VisitMonitoringScreenTest'
# These check that nothing starts without location permission. Since AGP 9, Gradle grants a library test app every
# permission when it installs it, so they are installed without that grant.
suite recording-generation '' 'bash scripts/run_ungranted_platform_tests.sh RecordingGenerationStartTest'
suite location-denied '' 'bash scripts/run_ungranted_platform_tests.sh RecordingCommandsTest VisitMonitoringCommandsTest'
suite road-consent-graph 'platform/build/outputs/androidTest-results/connected/debug' './gradlew :platform:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.bontecou.whereday.platform.RoadConsentGraphTest'
suite road-display-graph 'platform/build/outputs/androidTest-results/connected/debug' './gradlew :platform:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.bontecou.whereday.platform.RoadDisplayGraphTest'
suite journal-clear-graph 'platform/build/outputs/androidTest-results/connected/debug' './gradlew :platform:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.bontecou.whereday.platform.JournalClearGraphRecoveryTest'
suite clear-recovery '' 'ci_clear_serial=$(adb get-serialno); ci_clear_avd=$(adb -s "$ci_clear_serial" emu avd name | sed -n '"'"'1p'"'"' | tr -d '"'"'\r'"'"'); python3 scripts/verify_clear_recovery.py --adb "$(command -v adb)" --serial "$ci_clear_serial" --avd "$ci_clear_avd" --apk platform/build/outputs/apk/androidTest/debug/platform-debug-androidTest.apk --output build/reports/clear-recovery'
suite platform 'platform/build/outputs/androidTest-results/connected/debug' './gradlew :platform:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.bontecou.whereday.platform.PhotoLibraryControllerTest,com.bontecou.whereday.platform.PhotoSyncSpoolTest,com.bontecou.whereday.platform.PhotoLibraryAccessTest,com.bontecou.whereday.platform.AutomaticPhotoSyncTest,com.bontecou.whereday.platform.PhotoSourceTest,com.bontecou.whereday.platform.PhotoIdentityTest,com.bontecou.whereday.platform.RecordingNotificationTest,com.bontecou.whereday.platform.JournalClearReceiptTest,com.bontecou.whereday.platform.JournalClearAdmissionTest,com.bontecou.whereday.platform.FusedLocationSourceTest,com.bontecou.whereday.platform.MapLocationSourceTest,com.bontecou.whereday.platform.CurrentVisitLocationSourceTest,com.bontecou.whereday.platform.SystemPlaceLookupTest,com.bontecou.whereday.platform.GeocoderRequestsTest,com.bontecou.whereday.platform.PurchaseIdentityTest,com.bontecou.whereday.platform.AutomationControllerTest,com.bontecou.whereday.platform.AutomationExecutorTest,com.bontecou.whereday.platform.AutomationVisitLocationTest,com.bontecou.whereday.platform.AutomationAccessTest,com.bontecou.whereday.platform.AutomationProtocolTest,com.bontecou.whereday.platform.AutomationResultsTest,com.bontecou.whereday.platform.AutomationResultProviderTest,com.bontecou.whereday.platform.WebhookSettingsStoreTest,com.bontecou.whereday.platform.WebhookDeliveryTest,com.bontecou.whereday.platform.WebhookCoordinatorTest,com.bontecou.whereday.platform.WebhookWorkTest,com.bontecou.whereday.platform.WebhookControllerTest,com.bontecou.whereday.platform.ReviewMilestoneStoreTest,com.bontecou.whereday.platform.PlayReviewHostTest,com.bontecou.whereday.platform.ExportFilesTest,com.bontecou.whereday.platform.LegacyMarkdownPersistenceTest,com.bontecou.whereday.platform.LocalizedMarkdownFilesTest,com.bontecou.whereday.platform.HistoryImportTargetTest,com.bontecou.whereday.platform.DiskHistoryImportTest,com.bontecou.whereday.platform.GoogleHistoryImportTest,com.bontecou.whereday.platform.WheredayHistoryImportTest,com.bontecou.whereday.platform.ImportResourceBoundsTest,com.bontecou.whereday.platform.CountryFileExportTest,com.bontecou.whereday.platform.OutingFileExportTest,com.bontecou.whereday.platform.OutingMarkdownFilesTest,com.bontecou.whereday.platform.BulkOutingFileExportTest,com.bontecou.whereday.platform.ExportRecoveryTest,com.bontecou.whereday.platform.ExportSettingsTest,com.bontecou.whereday.platform.ScheduledMergeTest,com.bontecou.whereday.platform.ScheduledDocumentWriterTest,com.bontecou.whereday.platform.ScheduledExportCoordinatorTest,com.bontecou.whereday.platform.ScheduledExportWorkTest'
suite geoapify-routing 'app/build/outputs/androidTest-results/connected/mapQa' './gradlew :app:connectedMapQaAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.bontecou.whereday.GeoapifyRoutingConfigurationTest -Pwhereday.geoapifyNearbyEnabled=false -Pwhereday.geoapifyRoutingEnabled=true -Pwhereday.geoapifyApiKey=whereday-routing-qa-synthetic-not-production'
if [ ${#failed[@]} -gt 0 ];then echo "::error::Failed system suites: ${failed[*]}";exit 1;fi
echo "All system suites passed"
