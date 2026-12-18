plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.test.retry) apply false
}

// On CI only, a failed JVM/Robolectric test gets one retry. A test that passes on the retry does not fail the build;
// it is listed as flaky in the job summary (.github/scripts/flaky_tests.py). More than 10 failures is a real
// breakage, so nothing is retried. Locally tests run once.
val retryTestsOnCi = providers.environmentVariable("CI").map { it == "true" }.orElse(false)
subprojects {
    apply(plugin = "org.gradle.test-retry")
    tasks.withType<Test>().configureEach {
        extensions.configure<org.gradle.testretry.TestRetryTaskExtension> {
            maxRetries.set(retryTestsOnCi.map { if (it) 1 else 0 })
            maxFailures.set(10)
        }
    }
}
