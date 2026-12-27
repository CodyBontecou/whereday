# Android: cancel a Play subscription server-side after a Lifetime purchase?

Status: write-up only. Not built; needs the owner's yes.

## Today
Lifetime owners with a renewing Play subscription get a one-time launch notice and, right after buying or restoring
Lifetime, Play's subscription page opens (`LifetimeCancelNotice`, `PurchaseController.manageUri()`). The person still has to tap Cancel in Play.

## Option: cancel from the purchase verifier worker
After verifying a Lifetime purchase, `worker/play-purchase-verifier` calls the Play Developer API
`purchases.subscriptionsv2.cancel` (or `purchases.subscriptions.cancel`) for the buyer's subscription token.

Pros
- No charge after Lifetime even if the person ignores the prompt; closes the gap for people who never reopen the app.
- Reuses the worker's existing Play service account.

Cons
- Cancelling someone's subscription without their tap is a billing action taken on their behalf. They may want the paid period to run out first, or may be buying Lifetime for a family member's account. The API cancels at the end of the period only for some flows; revoke/refund are separate and not wanted.
- The worker must be sure the subscription token belongs to the same buyer as the Lifetime purchase. A token sent by the client is untrusted: it needs to be taken from the verified Play purchase list for that user (e.g. via `obfuscatedExternalAccountId` or a server-side lookup), not accepted from the request body.
- The service account needs the "Manage orders and subscriptions" permission, which is broader than verification needs.
- Failure modes (token already expired, API error, race with Play's own state) need retry and an app fallback; the client prompt must stay as that fallback.
- iOS has no equivalent: Apple offers no developer-side cancel, so behaviour would differ across platforms.

## Recommendation
Keep the in-app prompts as the primary path. If the owner wants server-side cancel, do it behind a flag (off by default),
derive the token server-side, cancel only at period end, and keep the prompt as fallback.
