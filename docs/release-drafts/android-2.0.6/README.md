# Whereday Android 2.0.6 (13)

**Status (November 30, 2026): submitted to Google Play production at 100% (no staged rollout, at the owner's request).** In review; managed publishing is off, so it goes live as soon as Google approves it. Android only; no iOS release.

- **Source:** `main` at `06a5d832def06804ace4b0c11006b92d77fa7705` (merge of #224), clean tree.
- **Why now:** #224 / #221. The app never acknowledged Google Play purchases itself; only the purchase verifier did, after every check passed. Purchases the verifier refused or couldn't reach were refunded by Play. 2.0.6 acknowledges every completed purchase in the app.
- **Also ships everything on `main` since 2.0.5 (`26682d6c`):** Page One onboarding (#166, #177), subscription page and retention flow (#113), Play review release flag (#165), Restore on the Subscription page and after an unverified purchase (#218, #223, #225, #227), unconfigured-billing copy changes (#178), and the Lifetime price update (#235).
- **Not done before release:** a real license-tester purchase with the acknowledge fix (the issue's acceptance criteria). Only unit tests cover it (`PurchaseAcknowledgerTest`, 7 cases). The nightly heavy emulator tests have failed since at least 2026-11-23 (import-scale timeouts and map QA UI tests); they were not fixed for this release.

## Build

Same inputs as 2.0.5 (`docs/release-drafts/2.0.3/README.md`, "Android build inputs"): purchase verifier URL, lease public key, Play Cloud project `84338733279`, `playReviewEnabled=true`, all passed as `-P` flags.

`./android/gradlew -p android :domain:test :export:test :billing:test :platform:testReleaseUnitTest :app:testReleaseUnitTest :app:lintRelease :app:bundleRelease -Pwhereday.versionCode=13 -Pwhereday.versionName=2.0.6 …`: passed, 1,797 tests, 0 failures. `:app:checkReleasePurchaseVerifier` passed.

## Receipts

- Signed bundle `whereday-2.0.6-13.aab`, SHA-256 `1902a0af30b952749833b8797a13a25fb4d8ae14dfb1a9cc6411d6a385052d13`, upload certificate `e9c62a0e…5893c6`, verified by `release_bundle.py`.
- Play notes: `metadata/whereday/play/release-notes/2.0.6.json`, same text as 2.0.5 ("Reliability improvements and fixes."), 12 locales.
- `gplay release` edit `17316168402133342111`: production, version code 13, inProgress 0.2.
- Edit `04886397314190393406`: production track set to 2.0.6 (13) `completed`, no fraction (100%). `gplay rollout complete` failed with "COMPLETED release must not have fraction", so the track was updated directly with `gplay tracks update`.
- Track after the change: production 2.0.6 (13) completed, in review; 2.0.5 (8) and 2.0.4 (7) stay live until approval.
