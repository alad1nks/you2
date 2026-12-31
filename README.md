# you2

you2 is a shared wish list for two people. Partners can plan a trip, save a gift idea or pick
a film, then turn a completed wish into a memory. The app uses Kotlin Multiplatform and Compose
Multiplatform on Android, iOS, Desktop (JVM) and Web (Kotlin/JS).

[Quick start](#quick-start) · [Platform setup](#platform-setup) · [Code organization](#code-organization) ·
[Firebase](#firebase) · [Validation](#validation) · [CI and distribution](#ci-and-distribution)

## Using you2

Guests can preview all three tabs. Each partner signs in with a separate account. Before pairing,
**Us** shows personal settings and the other tabs explain how to connect. The selected tab survives
sign-in. After pairing, both accounts see the same wishes, memories and counters.

- In **Wishes**, filter by category (adventures, presents, plans, movies, TV series or other)
  or sort by newest, oldest or soonest. Soonest uses the deadline or start of a date range
  and puts undated wishes last. Date badges show upcoming, current and overdue wishes.
  Either partner can mark a wish complete at any time.
- **Memories** groups completed wishes by completion month. Edit the memory, restore the wish to
  the active list or delete it after confirmation.
- **Us** shows the couple and shared counts. Edit your display name, switch between light and dark
  themes, choose English, Russian, Kazakh or the system language, or sign out.

A wish needs a title of up to 80 characters. Descriptions and memory text each allow 500 characters.
Add a cover and up to 12 attachments. Open a photo from wish or memory details to browse the gallery
by swipe, thumbnail or arrow key. Pinch to zoom up to 5×, double-tap or double-click for 3×, and drag
to pan. Return to fitted size to swipe. A tap toggles the controls. Close, Escape or Back returns to
the same place in details.

### Connecting two accounts

**Choose one pairing method before creating an invitation.** Creating a code reserves the creator's
account for that space, even after the code expires. The account can issue a replacement code but
cannot join another invitation or claim an NFC kit. Completed pairs are permanent. Signing out leaves
membership intact. The app has no unlink or account deletion flow.

- **Invitation on any platform.** One person chooses **Invite your partner** and shares the code
  privately. The other chooses **I have an invite code** and pastes it. Codes are single-use and
  expire after 24 hours. Reopening the dialog shows the current code. Creating a new code permanently
  invalidates the previous one.
- **Keyring links on all platforms.** Each person uses a different link from the same provisioned
  kit, signs in and confirms the displayed account. Paste a link using **I have a keyring link**
  or tap the keyring on Android or iOS. Desktop opens Web for confirmation with the same account.
  The first waits for the second. Closing the
  dialog keeps the reservation. Reopen it from settings to check or cancel a waiting claim.
  See [NFC keyring pairing](#nfc-keyring-pairing) for device and backend requirements.

## Quick start

Install Git and JDK 21 to launch the Gradle wrapper. The [daemon configuration](gradle/gradle-daemon-jvm.properties)
selects Amazon Corretto 21. Gradle can download toolchains and dependencies on the first run.
Use the [wrapper](gradle/wrapper/gradle-wrapper.properties) and [version catalog](gradle/libs.versions.toml)
for the pinned Gradle, Kotlin, Compose, Android and library versions.

```sh
git clone https://github.com/alad1nks/you2.git
cd you2
./gradlew :shared:jvmTest
```

Run commands from the repository root. In PowerShell use `.\gradlew.bat` in place of `./gradlew`.
The shared tests exercise the UI and data logic without a Firebase account or mobile device.
For a headless Linux machine, run Compose tests under `xvfb-run --auto-servernum`.

**Normal app launches use live Firebase**, including Desktop and the Web development server on
localhost. Registrations, password resets, pairing and writes affect real accounts. Use the
[emulator tests](#firebase-emulator-tests) for isolated integration work.

| Target | Start or build | Local requirements |
| --- | --- | --- |
| [Android](#android) | `./gradlew :androidApp:assembleDebug` | Android SDK 37.1 and `androidApp/google-services.json` |
| [iOS](#ios) | Run the `iosApp` scheme in Xcode | macOS, ARM64 device or simulator, Firebase plist |
| [Desktop](#desktop) | `./gradlew :desktopApp:run` | Graphical session, OS credential store, Gradle-managed JDK 25 |
| [Web](#web) | `./gradlew :webApp:jsBrowserDevelopmentRun` | Browser and authorized localhost domain for sign-in |

## Platform setup

All four clients support email/password registration, sign-in, password reset, session restoration,
sign-out, Google sign-in and private wish photos. Configure the providers in
[Firebase Authentication](#firebase) for the same project across clients. Keep downloaded client
files local as listed in [.gitignore](.gitignore). Never bundle service-account keys in an app.

### Android

The [application](androidApp/build.gradle.kts) uses `com.alad1nks.you2`, compile SDK 37 with minor
API level 1, target SDK 37 and minimum API 28. Set the SDK location in Android Studio or via `sdk.dir`
in an untracked `local.properties`. Download the Android Firebase configuration to
`androidApp/google-services.json` before building, including for debug builds.

For [Google sign-in](https://firebase.google.com/docs/auth/android/google-signin), register SHA-1
and SHA-256 fingerprints for each applicable certificate (debug, release and Play App Signing).
Use `./gradlew :androidApp:signingReport` to inspect local variants. Download the updated JSON.
It must include a Web OAuth client so the Google Services plugin generates `default_web_client_id`,
and `storage_bucket` for photos. Test Credential Manager on a device or emulator with Google Play
services and a Google account.

```sh
./gradlew :androidApp:assembleDebug
./gradlew :androidApp:installDebug
```

The APK is `androidApp/build/outputs/apk/debug/androidApp-debug.apk`. Installation requires a
connected device or emulator. For signed builds see [Release signing](#release-signing).

### iOS

Use macOS and Xcode 26.2 or newer with the iOS 18.2 deployment target. Open
[iosApp.xcodeproj](iosApp/iosApp.xcodeproj) and let Swift Package Manager resolve Firebase and
GoogleSignIn. For a device build, set `TEAM_ID` in the ignored
`iosApp/Configuration/Signing.local.xcconfig` or pass it to xcodebuild. Check the bundle ID in
[Config.xcconfig](iosApp/Configuration/Config.xcconfig).

Download `GoogleService-Info.plist` for `com.alad1nks.you2` into `iosApp/iosApp/` beside
[iOSApp.swift](iosApp/iosApp/iOSApp.swift). Keep `Info.plist` intact. The synchronized source folder
bundles the Firebase plist. For [Google sign-in](https://firebase.google.com/docs/auth/ios/google-signin),
check that it contains `CLIENT_ID` and that `GOOGLE_REVERSED_CLIENT_ID` in `Config.xcconfig`
matches `REVERSED_CLIENT_ID`. SwiftUI forwards Google callbacks and handles incoming NFC links.

The **Compile Kotlin Framework** phase runs `:shared:embedAndSignAppleFrameworkForXcode`. SwiftUI
hosts Compose through the static `Shared` framework. These macOS commands build the framework
for an ARM64 simulator and device respectively.

```sh
./gradlew :shared:linkDebugFrameworkIosSimulatorArm64
./gradlew :shared:linkReleaseFrameworkIosArm64
```

Run or archive the full app in Xcode. The unsigned simulator build can compile without the plist.
Running the app requires the plist. NFC and production attestation require a signed device build.

### Desktop

[desktopApp](desktopApp/build.gradle.kts) resolves Amazon Corretto 25 for compilation, tests,
launch and packaging. The host uses Java's Foreign Function & Memory API for refresh tokens in
Windows Credential Manager, macOS Keychain or Linux Secret Service. The Gradle tasks enable native
access. Linux needs `libsecret-1.so.0` and an unlocked Secret Service provider such as GNOME Keyring.
If credentials cannot be saved, authentication fails. A failed removal keeps the session open for
another sign-out attempt. Offline startup shows the guest flow and retains the credential for retry.

Email/password works with the default project configuration.
For [desktop Google OAuth](https://developers.google.com/identity/protocols/oauth2/native-app),
configure the consent screen and create a **Desktop app** OAuth client in the same project.
Add test users if needed. Choose one configuration method and restart the app.

- Put exactly one `client_secret_*.json` in `desktopApp/`. Gradle packages this installed-app
  configuration as `you2-google-desktop-client.json`. Supply it separately on build machines.
- Set `YOU2_GOOGLE_DESKTOP_CLIENT_ID` and `YOU2_GOOGLE_DESKTOP_CLIENT_SECRET` at runtime.
  Setting the ID switches both values to the environment.

Without a client ID the Google button stays hidden. The flow opens a system browser and listens
temporarily on a random loopback port. Signing out of you2 leaves the browser's Google session intact.

Desktop uses [Firebase Auth REST](https://firebase.google.com/docs/reference/rest/auth) and the
signed-in user's ID token for Firestore and Storage. For another project set `YOU2_FIREBASE_API_KEY`,
`YOU2_FIREBASE_PROJECT_ID` and `YOU2_FIREBASE_STORAGE_BUCKET` (bucket name without `gs://`) together.
If the Web key is restricted to browser referrers, use a separate project key for Identity Toolkit
and Secure Token on Desktop. Desktop lacks App Check attestation for Firestore and Storage.

Build an installer with `./gradlew :desktopApp:packageDistributionForCurrentOS` on the target OS.
DMG, MSI and DEB installers bundle the runtime and appear under `desktopApp/build/compose/binaries`.

### Web

The Kotlin/JS app loads the Firebase JS SDK through Gradle. Public client configuration lives in
[WebAuthClient.kt](shared/src/jsMain/kotlin/com/alad1nks/you2/auth/WebAuthClient.kt).
Add `localhost` without a scheme or port to Firebase Authentication's authorized domains. Open the
URL printed by Gradle and allow Google sign-in popups. Authorize any deployed hostname as well.
Photo saves use Web Locks and `localStorage`, so use HTTPS or localhost with site storage enabled.
See [Web image storage](#web-image-storage) for bucket CORS.

`./gradlew :webApp:jsBrowserDistribution` writes static files to
`webApp/build/dist/js/productionExecutable`. The [browser host](webApp/src/webMain) builds separately
from the [Firebase Hosting fallback](hosting/public/index.html). For link pairing, configure
`YOU2_RECAPTCHA_SITE_KEY` and [stage the browser build](functions/README.md#web-and-desktop)
under `hosting/public/app/`.

## Code organization

[settings.gradle.kts](settings.gradle.kts) lists the Gradle modules. The iOS host is an Xcode
project. Kotlin source sets use `commonMain` for shared code and `androidMain`, `iosMain`,
`jvmMain` and `jsMain` for platform adapters.

| Location | Responsibility |
| --- | --- |
| [androidApp](androidApp) | `MainActivity`, manifest, App Links, App Check providers and Android signing |
| [iosApp](iosApp/iosApp) | SwiftUI host, Swift Firebase providers, photo picker, Universal Links and NFC |
| [desktopApp](desktopApp) | JVM window, native credential storage, OAuth resources and installers |
| [webApp](webApp) | Browser entry point, HTML, CSS and locale bridge |
| [shared](shared/src) | App entry point, navigation, session state, platform adapters and UI integration tests |
| [feature](feature) | One Compose Multiplatform library per screen or dialog flow |
| [core/ui](core/ui) | Adaptive layouts, tab navigation, locale selection, wish presentation and image components |
| [core/model](core/model) | Users, couples, wishes, completions, dates, images and draft validation |
| [core/data](core/data) | Repository contracts, document mapping, Android Firestore and uploads, demo fixtures |
| [core/domain](core/domain) | Theme and language use cases |
| [core/storage](core/storage) | `common` preferences API, `datastore` for Android/iOS/JVM, `js` for Web |
| [core/designsystem](core/designsystem) | Reusable UI, icons, colors, typography, spacing and shapes |
| [resources](resources) | Localized strings, fonts, category illustrations and loading indicators |
| [functions](functions) | NFC claim and cancellation callables and tests |
| [hosting](hosting) | NFC fallback page, association file generation and verification |
| [firebase-tests](firebase-tests) | Project Firebase CLI, rules tests and NFC transaction tests |

### Screen modules

The screen split draws on the [Now in Android modularization guide](https://github.com/android/nowinandroid/blob/main/docs/ModularizationLearningJourney.md).
`:shared` owns navigation and connects the screens through callbacks and Compose content slots.
Each `:feature:<name>` module owns its UI and local state. Features depend on the core libraries
and resources they use. They can be built independently of `:shared` and other screens.

| Area | Modules under [feature](feature) |
| --- | --- |
| Entry and pairing | `guest`, `auth`, `cloud`, `unpaired`, `nfc` |
| Main tabs | `wishes`, `memories`, `us` |
| Forms, details and dialogs | `wish-form`, `wish-details`, `memory-editor`, `image-viewer`, `settings` |

[feature/build.gradle.kts](feature/build.gradle.kts) configures Android, iOS, JVM and browser
targets and common Compose dependencies. Each screen declares its additional dependencies in its
own build script. For example, [wish-form](feature/wish-form) contains the form, its saved state
and state tests. [WishRoutes.kt](shared/src/commonMain/kotlin/com/alad1nks/you2/ui/WishRoutes.kt)
connects the form to the platform photo picker and connects details to the viewer and memory editor.

### Following a change through the app

[App.kt](shared/src/commonMain/kotlin/com/alad1nks/you2/ui/App.kt) starts Koin with `CommonModules`
and the modules supplied by the host. `AuthViewModel` tracks the session. `CloudSpaceGate` handles
loading, error and unpaired states. Private screens are keyed by user ID. `PairedNavigation` tracks
the active tab, category, sort order and overlays.

`MainViewModel` observes `WishesRepository.space` and sends mutations directly to the repository.
Wishes, Memories and Us read the same `PairedSpace`. Follow the appropriate implementation when
changing a field or write operation.

- Android uses `FirestoreWishesRepository` in
  [core/data](core/data/src/androidMain/kotlin/com/alad1nks/you2/core/data/repository).
- iOS, Web and Desktop use `NativeCloudRepository` in
  [shared](shared/src/commonMain/kotlin/com/alad1nks/you2/cloud) with `FirebaseCloudProvider` in Swift,
  `WebCloudProvider` in Kotlin/JS or `DesktopCloudProvider` on JVM.

All app hosts supply the current local date and their cloud repository. The defaults in `DataModule`
include `InMemoryWishesRepository` and `DemoDateSource` for deterministic UI work. Alex and Mia's
12 active wishes and four memories use a fixed date of October 28, 2026. Their content stays in
English across locales. Failed cloud loads never substitute this data.

### Settings persistence

Theme and language flow through `core/domain`, `SettingsRepository`, `Storage` and the platform's
`AppPreferences`. After preferences load, an unset theme resolves to light and unknown language
codes resolve to the system language. DataStore writes `you2.preferences_pb` in Android's `filesDir`,
the iOS Documents directory or Desktop's `java.io.tmpdir`. The OS may clear Desktop preferences.
Web uses `dark_theme` and `language` in the current origin's `localStorage`.

### Design and resources

Use the [you2 Figma design](https://www.figma.com/design/4NzqzLDkOMaaGQGKYhEeuT/you2-%E2%80%94-Our-wishes),
[asset guide](resources/ASSETS.md) and [design sources](resources/design) for visual work. Reuse
`AppTheme` and `AppIcons`. Update the relevant XML file in `values`, `values-ru` and `values-kk`
under [composeResources](resources/src/commonMain/composeResources) together.

Layout depends on available width. Tablet spacing starts at 600 dp. Wishes use two columns at
760 dp and three at 1000 dp. At 1000 dp, forms, details, memories and profile sections can sit
side by side. At a full window width of 1200 dp, a navigation rail at least 104 dp wide replaces
bottom navigation. Authentication and the image viewer retain the full window.

## Firebase

The clients target `you2-ae09a`. Enable Email/Password and Google in Firebase Authentication,
configure a Google support email, create the default Firestore database and enable Storage
(`you2-ae09a.firebasestorage.app`). Ordinary invitations and wish operations use client access
under [firestore.rules](firestore.rules) and [storage.rules](storage.rules). NFC also needs
Cloud Functions, App Check, link associations and provisioned kits.

### Firestore data and sync

| Document | Purpose |
| --- | --- |
| `users/{uid}` | Display name and `coupleId`. The partner can read the paired profile. |
| `couples/{coupleId}` | Member IDs, current invitation ID or null, and creation timestamp |
| `invites/{code}` | Owner, space, expiry and one-time consumer. Clients cannot list invitations. |
| `couples/{coupleId}/wishes/{wishId}` | Content, author, timestamps and optional completion (date, author, memory) |
| `nfcClaims/{uid}` | Server-managed reservation status readable by that account |
| `nfcKits/{kitId}` and `nfcTags/{tokenHash}` | Provisioned records inaccessible to clients |

Invitation creation and acceptance update the related documents atomically. The rules check
the resulting membership with `getAfter`. Only a fresh code may replace the current one.
Owners can inspect historical codes. Other signed-in users can read only the current, unused,
unexpired invitation for a one-member space if they know its code. Keep device clocks accurate
for expiry. Two simultaneous acceptances cannot add a third member.

A pending invitation lets its owner read the space, renew the code and edit their own name.
Shared wishes and photos require two distinct members, whether they paired by invitation or NFC.
Reading a partner's profile requires both accounts to appear in that space's member list and both
profiles to point to the same space.

Wish dates are local calendar dates (`YYYY-MM-DD`, years 0001–9999). Writes use server timestamps.
Completion preserves the first successful author and date. Restoring a wish clears its completion.
Retries reuse the document ID. Initial profile creation, pairing, completion and photo uploads
need connectivity. Clients load the full wish collection.

- **Android and iOS** listen for changes and can display cached data. Some edits can queue
  offline. Signing out clears displayed state and detaches listeners. Already submitted SDK writes
  and the Firestore disk cache can survive sign-out.
- **Web** uses realtime listeners and an in-memory cache. Transactions require a connection.
  An offline cache miss cannot initialize a new profile.
- **Desktop** polls every 15 seconds and refreshes after successful writes. Reads include the
  full list even when unchanged and can incur charges. The
  [Firestore REST client](https://firebase.google.com/docs/firestore/use-rest-api) uses consistent
  read times, atomic commits, document-version preconditions and bounded conflict retries.
  It has no persistent Firestore cache or offline write queue.

### Storage rules for wish images

Clients stage selections locally, resize to at most 2048 pixels on the longest edge and encode
JPEG without the original metadata. Android and iOS use system pickers. Desktop accepts JPEG and
PNG files. Closing the form without saving uploads nothing.

1. Save the wish before uploading. A failed upload can leave a wish without its photos. Retry in
   the current session or select the photos again if staged files are gone.
2. Upload each file to a fresh `couples/{coupleId}/wishes/{wishId}/{imageId}.jpg` path.
   Firestore accepts bundled category keys or private paths for that wish. Use authenticated
   downloads and fall back to category artwork if an image is unavailable.
3. Update Firestore references before removing superseded files. Per-account cleanup queues check
   server references before deleting and retry later. Clearing app or browser data can lose the
   queue. Desktop keeps it under `~/.you2/image-cleanup/`. Orphan cleanup is best effort.

Both members can read and create objects for an existing wish. Storage checks the wish again on
deletion and only allows cleanup after the file is absent from both the cover and attachments
or the wish itself is gone. Listing, overwrites and metadata updates are denied. Image IDs allow 1–128 letters,
digits, underscores or hyphens. The rules require a matching extension and MIME type (`.jpg`,
`.png` or `.webp`) and a nonempty file up to 5 MiB. They do not inspect image bytes, restrict
optional metadata on creation or cap aggregate uploads. The 12-attachment limit applies to the
Firestore document. Avoid persistent download-token URLs. Existing tokens may still grant access
after rules change and require separate review and revocation.

### Web image storage

Authenticated browser downloads need bucket CORS. [storage.cors.json](storage.cors.json) allows
GET from the two Firebase domains and `http://localhost:8080` and `http://localhost:8081`.
Include any additional origin and port before applying it. CORS and Firebase Authentication's
authorized domains are separate settings. See the
[Firebase CORS guide](https://firebase.google.com/docs/storage/web/download-files#cors_configuration).

### NFC keyring pairing

Android App Links and iOS Universal Links accept `https://you2-ae09a.web.app/nfc/<token>`
with a 43-character base64url token. Treat real URLs as private credentials. The app binds the
scan to the first signed-in account, waits for a server-confirmed profile and asks for confirmation.
After a successful reservation, the app discards the token and observes the user's claim.
A waiting claim can be cancelled. The second distinct account completes the pair.

`claimNfcTag` and `cancelNfcClaim` run in `us-central1` with Firebase Auth and App Check.
Both check `expectedUserId` against the authenticated UID. Debug builds use the App Check debug
provider. Release builds use Play Integrity on Android and App Attest on iOS.

[firebase.json](firebase.json) rewrites `/nfc/**` to a Russian-language fallback page.
When the Web build is staged, the page offers to continue in the browser. Desktop opens
the same Web build and follows the signed-in user's claim and profile through Firestore.
Web uses reCAPTCHA Enterprise. There are no store links or automatic claims.
See [NFC setup and testing](functions/README.md) for kit provisioning, signing certificates,
Associated Domains, App Check registration, deployment and physical-device tests.

## Validation

Run the checks relevant to your changes. [AGENTS.md](AGENTS.md) describes the branch and PR workflow.

```sh
./gradlew ktlintCheck :feature:jvmTest :shared:jvmTest
./gradlew :shared:testAndroidHostTest :androidApp:assembleDebug
./gradlew :desktopApp:test :desktopApp:jar
./gradlew :webApp:jsBrowserProductionWebpack
node --test webApp/src/webTest/app-locale.test.cjs
```

- `ktlintCheck` uses [.editorconfig](.editorconfig). `ktlintFormat` applies formatting fixes.
- `:feature:jvmTest` runs JVM tests for sorting, grouping, form restoration and image zoom.
- `:shared:jvmTest` runs common tests for models, navigation, document mapping and NFC,
  plus JVM tests for auth, cloud state, image handling and Compose journeys. Run a subset with
  `./gradlew :shared:jvmTest --tests '*NfcPairingTest' --tests '*NfcDialogTest'`.
- `:shared:testAndroidHostTest` covers locale handling and viewer system bars with Robolectric.
  `:desktopApp:test` includes a Windows Credential Manager test with a disposable entry.
- For Swift bridge changes, build the `iosApp` scheme as well as the Kotlin framework.
  See [PR checks](.github/workflows/pr-checks.yml) for the unsigned simulator build command.

### Firebase emulator tests

Use Java 21 and Node.js 24.12+ with npm. Chrome is needed for the headless JS tests.
The [project CLI](firebase-tests/package.json) uses `demo-you2` with local emulators.
[firebase.json](firebase.json) sets Firestore to port 8185 and Storage to 9199. Run suites
sequentially so each can bind its ports. No production credentials are needed.

```sh
npm --prefix firebase-tests ci
npm --prefix firebase-tests test
```

This runs Firestore and Storage rules tests and NFC transactions. For just Firestore and NFC use
`npm --prefix firebase-tests run test:nfc`. To exercise the callable handlers with the Admin SDK,
install the separate [Functions dependencies](functions/package.json). CI tests with Node 24 and
the deployed runtime is configured for Node 22.

```sh
npm --prefix functions ci --ignore-scripts
./scripts/firebase.sh emulators:exec --project demo-you2 --only firestore "node --test functions/test/callable.test.js"
```

Run the Web and Desktop adapters against both emulators to cover pairing, wish and memory changes,
access isolation and private photo operations. Desktop skips its integration tests without Firestore
and skips its photo case without Storage.

```sh
./scripts/firebase.sh emulators:exec --project demo-you2 --only firestore,storage "./gradlew :shared:jsBrowserTest"
./scripts/firebase.sh emulators:exec --project demo-you2 --only firestore,storage \
  "./gradlew :shared:jvmTest --tests '*DesktopFirestoreIntegrationTest'"
```

On Windows replace `./scripts/firebase.sh` with `.\scripts\firebase.ps1`. This PowerShell example
quotes the emulator list and uses the batch wrapper inside the command.

```powershell
.\scripts\firebase.ps1 emulators:exec --project demo-you2 --only "firestore,storage" `
  ".\gradlew.bat :shared:jvmTest --tests *DesktopFirestoreIntegrationTest"
```

Run the Hosting tests with temporary associations, a disposable Web fixture and the project CLI.
They leave your prepared files alone.

```sh
node --test --test-concurrency=1 hosting/pairing.test.mjs hosting/release.test.mjs webApp/src/webTest/app-locale.test.cjs
```

For a [full release check](functions/README.md#release-preparation), set the three public inputs first.
`hosting/prepare.mjs` normally replaces **both** ignored files in `hosting/public/.well-known/`.
Pass all Android fingerprints together and include the Apple app ID as an argument or through
`YOU2_APPLE_APP_ID` to retain iOS associations. Use `--ios` to update only the Apple association.

```sh
node hosting/prepare.mjs --release
./gradlew :webApp:stagePairingWeb
node hosting/verify.mjs --pairing --release
./scripts/firebase.sh emulators:exec --project demo-you2 --only hosting "node hosting/test.mjs --pairing"
```

### Screenshot regression tests

Roborazzi captures the shared Compose UI on JVM. References live in
[shared/src/jvmTest/screenshots](shared/src/jvmTest/screenshots). Plain `:shared:jvmTest` exercises
interactions without pixel verification. Compare pixels on Ubuntu 24.04 with Amazon Corretto 21 and Xvfb.

```sh
xvfb-run --auto-servernum ./gradlew :shared:verifyRoborazziJvm
```

For visual changes, including copy, fonts, assets, themes and seeded data, run
[Generate screenshots](.github/workflows/generate-screenshots.yml) on the pushed task branch
**before opening a PR**. Follow the [exact commands in AGENTS.md](AGENTS.md#visual-changes-and-screenshot-references).
Wait for success even if no files change. Pull with `--ff-only` and inspect the changed PNGs.
If the branch advances during generation, pull and rerun. Never commit Windows or macOS references.

Local reports are under `shared/build/reports/roborazzi` and `shared/build/reports/tests/jvmTest`.
Comparison images are under `shared/build/outputs/roborazzi`. GitHub Actions uploads
`screenshot-test-reports` for verification and `generated-screenshot-reports` for generation.

### Device checks

Use designated test accounts and hardware for the flows that local tests cannot verify.

- Check email registration, password reset, Google sign-in and cancellation, session restoration
  after restart, sign-out and account switching. Check Desktop credential persistence on each OS.
- With two accounts, create and accept an invitation, rename both profiles, edit and complete a
  wish, change its memory and restore it. Check offline behavior, retries after reconnect, photo
  replacement and deletion, and that another account cannot see the previous session's data.
- Check all three languages, enlarged text, narrow windows, keyboard and Back behavior, and
  restoration of mobile system bars after closing the image viewer.
- Test [NFC on physical devices](functions/README.md#ui-and-release-checks). Local handlers and
  simulator builds cannot verify tag dispatch, domain associations or production App Check.

## CI and distribution

| Workflow | Trigger | Result |
| --- | --- | --- |
| [PR checks](.github/workflows/pr-checks.yml) | PR to `main` or `master` | Builds, lint, screenshots, Firebase tests |
| [Generate screenshots](.github/workflows/generate-screenshots.yml) | Manual on a feature branch | Updates references |
| [Android CI](.github/workflows/build-and-deploy.yml) | Push to `main` | Tests, signs and uploads `you2.apk` to Actions |
| [Release](.github/workflows/release.yml) | Push to `release/*` | Tests, signs and uploads `you2.aab` to Actions |

PR checks build Android debug, the iOS release framework and unsigned Swift simulator app, production
JS webpack and JVM jars. They compile Desktop Java and run Desktop tests on Linux and Windows.
Firebase jobs cover rules, NFC callable handlers, Hosting and both Web and Desktop with
Firestore and Storage emulators. Device dispatch, signed associations and attestation still need
[release checks](functions/README.md#ui-and-release-checks).

### Release signing

For local Android releases, place `release-key.jks` at the repository root and set
`SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` and `SIGNING_KEY_PASSWORD` in the environment.
Debug builds need no release key.

```sh
./gradlew :androidApp:assembleRelease :androidApp:bundleRelease
```

Look under `androidApp/build/outputs/apk/release` and `androidApp/build/outputs/bundle/release`.
Release builds shrink code and resources. Archive `androidApp/build/outputs/mapping/release/mapping.txt`
with the published version.

Android CI builds restore the full `GOOGLE_SERVICES_JSON` secret, which fork PRs cannot access.
The signing workflows use `KEYSTORE_BASE64`, `KEY_ALIAS`, `KEY_PASSWORD` and `KEYSTORE_PASSWORD`.
Push a reviewed commit to `release/internal-*` to build a signed AAB in Actions and skip the
download site even if a token is available. The artifact expires after one day and is accessible
to users with read access to the repository.
For other release branches and Android CI, the [site copy job](.github/workflows/publish-android.yml) updates
`alad1nks/alad1nks.github.io` under `you2/` when the Actions secret `ACCESS_TOKEN` has write access
to that repository. A missing secret produces a warning and skips the copy. A rejected token or
failed push fails the job. These workflows do not submit releases to Google Play.

### Firebase deployment

App builds and publishing workflows do not deploy Firebase. The following commands change the
live project. Use them only for an authorized release after running the emulator tests. Review
existing dates, bucket permissions and download tokens before updating rules. Allow Storage
rules to read the default Firestore database when prompted.

```sh
./scripts/firebase.sh deploy --project you2-ae09a --only "firestore:rules,storage"
gcloud storage buckets update gs://you2-ae09a.firebasestorage.app --cors-file=storage.cors.json
```

The first command uses the project Firebase CLI after login. The second requires the Google Cloud
CLI and applies the reviewed CORS policy. For the separate Functions and Hosting release, follow
[the NFC deployment guide](functions/README.md#release-preparation) and
[verify the published associations](functions/README.md#android-release-checks).
