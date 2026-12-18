package com.bontecou.whereday.platform

/** Where a purchase or restore started. Presentation and setup-count labels only (docs/analytics/app-milestones.md). */
enum class PurchaseSource {
    /** The last onboarding step ("Start my free week") and its All plans sheet. */
    onboarding,
    /** The required plan screen right after onboarding. */
    gate,
    /** Starting to record needed a plan. */
    recording,
    export,
    settings,
    webhook,
}

/** Location permission as onboarding sees it. Android cannot tell a first request from an earlier denial, so that is [unknown]. */
enum class LocationAuthorization { unknown, foreground, always, denied }
