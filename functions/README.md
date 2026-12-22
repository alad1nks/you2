# NFC pairing functions

Android/iOS handlers, Web, Desktop and a Hosting fallback page are included. Nothing is deployed
by building the app. A physical NFC test still needs the Functions/rules/Hosting
release and App Check setup described below. Store installation and deferred links
are outside this test flow.

## Data

Provision each physical kit administratively in Firestore:

- `nfcKits/{kitId}`: `active: true`, `ownerA: null`, `ownerB: null`, `coupleId: null`.
- Two `nfcTags/{sha256HexOfToken}` documents: `kitId` and `slot` (`A` or `B`).
- Tokens are 32 cryptographically random bytes encoded as unpadded base64url
  (43 characters). Hash the exact UTF-8 token with SHA-256, not the full URL.

The function writes `nfcClaims/{uid}` with `kitId`, `slot`, `status` and `coupleId`.
Only that user can read their claim. Clients cannot read kit/tag documents or
write any NFC documents. Do not put real tag tokens in source control or logs.
Existing manually provisioned kits using this schema do not need to be recreated.

## Permanent membership

The guarantee applies to Firebase Auth UIDs and the provisioned kit records.
A one-member invitation space already reserves its owner's profile. The owner can
issue a fresh invitation, but cannot reactivate a superseded code. Once two UIDs
are recorded, neither member can delete the space or profile, clear or redirect
the profile link, replace a member, or release the paired kit through client
writes or these callables. Signing out only ends the local session. Members can
still delete wishes and photos. Storage authorization uses the Firestore member
list and cannot change it.

This assumes consistent initial records and stable UID and tag mappings. A new
UID is a different account. Privileged operators and Admin SDK code with write
access bypass client rules and can break these invariants, including by deleting
a profile, reassigning a UID or reprovisioning a tag. Preserve all membership
records together during maintenance and restores. NFC rejects inconsistent
reservations instead of repairing them.

## Calls

`claimNfcTag({ token, expectedUserId })` uses the caller's Firebase Auth identity, requires an
existing `users/{uid}` profile, and returns `{ status: 'waiting' | 'paired', coupleId }`.
Both functions require App Check, use `us-central1`, and allow up to two instances.
`expectedUserId` must match Firebase Auth; it prevents a delayed request from
claiming under a different account after sign-out/sign-in. It grants no permissions.
The first user waits; the second distinct user creates the existing app's couple
schema (`memberIds`, `inviteId: null`, `createdAt`) and updates both user profiles.
Completion fills a still-blank profile name with `you2` so every host can load the pair.
Existing names are preserved and either user can rename themselves later.
Clients can listen to their own claim and existing profile for completion.

`cancelNfcClaim({ expectedUserId })` releases only the caller's waiting slot. It is idempotent and
also works for deactivated kits. Completed pairs cannot be cancelled by this API.

Transactions make concurrent claims and retries safe. A user can reserve only one
kit. Accounts with any existing shared space (including a one-person invitation
space) cannot claim. Ordinary invitations remain available while waiting: NFC
checks both profiles again before pairing and never overwrites an existing space.
If an invite wins, the waiting user can cancel their NFC claim. There is no automatic
data migration, pair unlinking, tag transfer or lost-tag recovery in this step.

Static URLs are bearer credentials: copying a tag copies its claim capability.
App Check does not prove physical possession and is not per-user rate limiting.
Before a public product launch, define sales activation/recovery and abuse limits.

## Local checks

Use the existing project Node/CLI through `./scripts/firebase.sh`; the helper does
not install global tools or alter shell profiles. Functions dependencies are local
and locked in `functions/package-lock.json`. On a fresh checkout, use `npm ci` in
`firebase-tests` and `functions` with a supported Node runtime.

On Windows, use `.\scripts\firebase.ps1` in place of `./scripts/firebase.sh`.
It looks for Node on PATH and then in the Gradle cache. Use `.\gradlew.bat` for Gradle.

From the repository root:

```sh
./scripts/firebase.sh emulators:exec --project demo-you2 --only firestore "node --test functions/test/callable.test.js"
./scripts/firebase.sh emulators:exec --project demo-you2 --only hosting "node hosting/test.mjs"
./gradlew :shared:jvmTest --tests '*NfcPairingTest' --tests '*NfcDialogTest'
./gradlew :androidApp:assembleDebug
```

From `firebase-tests`, `npm run test:nfc` runs the transaction logic with an emulator
adapter plus existing Firestore rule tests. `npm test` includes NFC and Storage.
The callable test above uses the real Admin SDK against the Firestore emulator and
invokes exported handlers; it does not simulate production App Check attestation or
validate the HTTP token-verification middleware. Production attestation and actual
NFC dispatch must be checked on physical devices after deployment.

## Android test setup

1. Sign in with `./scripts/firebase.sh login`. No global npm/Firebase installation
   is necessary if the existing project CLI and Gradle Node runtime are present.
2. Prepare Hosting associations with the **SHA-256 signing certificate of the APK
   being installed**:
   `node hosting/prepare.mjs ANDROID_SHA256`.
   Use `./gradlew :androidApp:signingReport` or keytool to obtain the fingerprint.
   Generated `.well-known` files are ignored by Git because they are signing-specific.
   `hosting/verify.mjs` validates them before Hosting deployment.
3. Review and deploy the prepared release when authorized:
   `./scripts/firebase.sh deploy --project you2-ae09a --only functions:nfc,firestore:rules,hosting`.
   This updates Functions, Rules and Hosting.
   It does not create, reset or overwrite kit documents or user data.
4. Install `androidApp/build/outputs/apk/debug/androidApp-debug.apk` on each Android
   device. Debug builds use the App Check debug provider; release builds contain
   only the Play Integrity provider. Enable/configure App Check for the Firebase app.
5. Sign in, tap a registered test keyring and confirm the account. The App Check SDK prints a **device
   debug token** in local Logcat. Register it in Firebase Console → App Check → app
   menu → Manage debug tokens, then retry. Do this for each test installation.
   Keep these tokens out of Git and public logs. Do not disable function enforcement.
6. Use different, unpaired accounts for A and B. Existing one-person invitation
   spaces also count as occupied. Verify A waits, B completes, both show the pair,
   retries preserve the pair and a third account cannot take either tag.

If Android cached a failed domain verification before Hosting was deployed, request
verification again with `adb shell pm verify-app-links --re-verify com.alad1nks.you2`
and inspect `adb shell pm get-app-links com.alad1nks.you2`. Test a real NFC tap and
an ordinary HTTPS link. An explicit adb intent can test routing in isolation but
is not proof of domain verification.

## Android release checks

Verify the actual APK with `apksigner verify --print-certs you2.apk`. Register its
certificate SHA-256 in Firebase and SHA-1 for Google sign-in. For Play distribution,
check the app signing certificate in Play Console separately from the upload key.
Pass all trusted SHA-256 fingerprints as one comma-separated argument in colon-delimited
hex, e.g. `node hosting/prepare.mjs "CI_SHA256,PLAY_SHA256"`. This replaces both
association files. Include the iOS argument below to retain Universal Links.
Omit debug certificates before public launch.

For association changes alone, deploy with
`./scripts/firebase.sh deploy --only hosting --project you2-ae09a`.
Run `node hosting/test.mjs --live` to compare the published files with local output.
Install the APK on a separate device if debug is signed differently. Check
`adb shell pm get-app-links com.alad1nks.you2` for `verified` and open a test
link without specifying a package.

Enable the Play Integrity API and confirm the Cloud project link in Play Console.
App Links verification does not verify App Check. With the default
`PLAY_RECOGNIZED` requirement, an unpublished APK cannot pass attestation.
Test the Play-distributed build on a physical device before sign-off.
See [Firebase's distribution guidance](https://firebase.google.com/docs/app-check/android/play-integrity-provider).

## iOS preparation

The host forwards Universal Links and background NFC NDEF URL payloads to the same
coordinator. Google sign-in URL callbacks retain their existing handling. Pending
claims survive restart and are bound to an account once submitted. The Xcode target
includes FirebaseFunctions, FirebaseAppCheck, Associated Domains and App Attest.
Debug uses the App Check debug provider. Release uses App Attest.

For a physical iPhone, configure Apple signing and Associated Domains, register
App Check and supply the actual **application identifier prefix** (usually the Team
ID) with `node hosting/prepare.mjs ANDROID_SHA256 PREFIX.com.alad1nks.you2`. Then
publish the AASA file and install a signed build. An unsigned simulator build tests
compilation only; it cannot validate an NFC tap or production attestation.

With the Android association already prepared, run
`node hosting/prepare.mjs --ios PREFIX.com.alad1nks.you2` to update just the AASA file.
You can also pass the full application identifier in `YOU2_APPLE_APP_ID`. The association
must match the signed app and cover `/nfc/*`. Until it is published, sign in and use
**I have a keyring link** on the unpaired screen. Pasting still requires App Check.

## Web and Desktop

1. Register the Firebase Web app with [App Check and reCAPTCHA Enterprise](https://firebase.google.com/docs/app-check/web/recaptcha-enterprise-provider).
   Allow `you2-ae09a.web.app` for the site key and Firebase Authentication. Set
   `YOU2_RECAPTCHA_SITE_KEY` to the **public site key** before the Gradle build.
   Keep secret keys and debug tokens out of the bundle. The ordinary Web build can run
   without the key, but the protected pairing callables require successful attestation.
2. Prepare both mobile associations above. Run `./gradlew :webApp:stagePairingWeb` and
   `node hosting/verify.mjs --pairing`. This copies the production distribution without
   source maps into the ignored `hosting/public/app/` directory. Restage before each
   Hosting release, including releases from a clean checkout. Deploy Hosting and the
   updated NFC functions only as part of an authorized release.
3. Test the fallback **Продолжить в браузере** on a valid keyring URL. It is shown only
   when the Web bundle is present. The page passes the token in a same-origin fragment.
   Web removes it from history before Firebase starts. An unconfirmed link lives in
   memory until the tab reloads. Reopen or paste it again after a reload.
4. On Desktop, paste a link, open the browser and sign in with the same account. A
   one-use loopback redirect keeps the link out of process arguments. The browser checks
   the expected UID and asks for confirmation. A different account must be rejected.
   No Firebase credentials are passed between apps. Desktop polls the account's own
   Firestore claim and profile every 15 seconds. Open the waiting status in the browser
   to cancel explicitly. Closing either window does not cancel the reservation.

## UI and release checks

The shared UI opens authentication for an incoming tag, binds it to the first
signed-in account immediately and asks for confirmation once the profile is ready.
An interrupted scan requires confirmation again. Once the server confirms a
reservation, the client discards the token and restores status from Firestore.
Closing a scan does not cancel a reservation. Reopen a waiting reservation from
settings to cancel it. If cancellation is interrupted, check the status again and
retry cancellation only if the reservation is still present.
The pending token is not displayed. Late callbacks after account changes are ignored.
On Android the pending file is in `noBackupFilesDir`; on iOS it is in app preferences.

Check these scenarios on the test kit before release:

- Scan while signed out, sign in and switch accounts before confirming. The new
  account must not inherit the scan.
- Close the waiting dialog, reopen it in settings, cancel and restart. The slot
  must remain free. Repeat with cancellation from another device on the same account.
- Complete the pair from the other keyring while cancelling. If pairing wins,
  both accounts must show the shared space. If cancellation wins, only the second
  account should be waiting.
- Interrupt connectivity while waiting, then reconnect. Recover the reservation
  without scanning again. An unregistered tag should not prompt again after restart.

No screenshot references have been generated on macOS. Before creating a PR, run
Generate screenshots on the task branch in CI and review the PNG changes as required
by AGENTS.md. No PR or deployment is created automatically by these instructions.
