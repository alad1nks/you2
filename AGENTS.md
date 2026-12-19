# Working on you2

Follow [.agents/skills/pr-workflow/SKILL.md](.agents/skills/pr-workflow/SKILL.md)
when starting a task or preparing a pull request. Check the working tree first. Start new work
on a task branch from fast-forwarded `main`, preserve local changes, and continue existing work
on its branch. Only open a PR when requested. Merging requires separate authorization.

## Where to make changes

- Start at [App.kt](shared/src/commonMain/kotlin/com/alad1nks/you2/ui/App.kt) for routing, Koin,
  theme and language. Keep shared screens, navigation, auth and NFC state in `shared/src/commonMain`.
  Use the platform source sets for adapters and the four app hosts for launch and OS integration.
- Put models and validation in `core/model`, repository contracts and Firestore document mapping in
  `core/data`. `MainViewModel` uses `WishesRepository` directly. Theme and language go through
  `core/domain`, `SettingsRepository` and `core/storage`. Register dependencies in the owning Koin module.
- For cloud changes, check **both** Android's `FirestoreWishesRepository` in `core/data` and
  `NativeCloudRepository` in `shared` with its Swift, JS and JVM providers. Review the corresponding
  rules and emulator tests. Keep private state scoped to the signed-in UID across retries and late callbacks.
  All four hosts use Firebase. Keep demo data and the fixed clock out of signed-in fallback states.
- Reuse `core/designsystem` tokens, components and `AppIcons`. Update the matching XML file in
  `values`, `values-ru` and `values-kk` under [composeResources](resources/src/commonMain/composeResources).
  Check [asset provenance](resources/ASSETS.md) and compact, tablet and wide layouts for UI changes.
- Use [the version catalog](gradle/libs.versions.toml) and the Gradle wrapper. Keep JDK 25 native
  credential access in `desktopApp` so shared JVM code and screenshot tests can run on JDK 21.

## Firebase and pairing

Normal app launches, including localhost, use the configured Firebase project. Run automated
integration tests with `demo-you2` and local emulators. Keep client config files, signing keys,
OAuth JSON, App Check debug tokens, real invitation codes and NFC URLs out of commits and logs.
Building or testing does not require deploying Firebase or editing live records.

Preserve permanent membership. Creating an invitation already reserves a one-member space.
Renewal requires a fresh code. Only waiting NFC claims can be cancelled. For changes spanning
the mobile clients, callables and link associations, read [functions/README.md](functions/README.md).
Firebase Hosting serves `hosting/public` separately from the Kotlin/JS app in `webApp`.

## Checks by change

Run relevant checks from the root. On Windows use `.\gradlew.bat` in place of `./gradlew`.
See [Validation](README.md#validation) for prerequisites, emulator commands and device checks.

| Change | Checks |
| --- | --- |
| Kotlin or shared behavior | `./gradlew ktlintCheck :shared:jvmTest` and focused tests for changed behavior |
| Android | `./gradlew :shared:testAndroidHostTest :androidApp:assembleDebug` |
| iOS or a Kotlin/Swift bridge | Build the `iosApp` scheme on macOS, including the Swift host |
| Desktop | `./gradlew :desktopApp:test :desktopApp:jar` and emulator tests for cloud changes |
| Web | `./gradlew :webApp:jsBrowserProductionWebpack`, browser emulator tests and the Node locale test as relevant |
| Rules, NFC or Hosting | [Firebase tests](README.md#firebase-emulator-tests) for the affected rules, handlers or page |
| Documentation | Check links, paths and commands against source and workflows |

Review the diff and run `git diff --check`. Report which checks ran and any platform or credential limitations.

## Visual changes and screenshot references

If a change affects visuals (including layout, text, fonts, assets, themes, or seeded data),
you must update screenshot references through CI **before creating a PR**:

1. Commit and push the changes to the task branch.
2. Run the **Generate screenshots** workflow (`generate-screenshots.yml`) for that branch:
   `gh workflow run generate-screenshots.yml --ref <branch>`.
3. Find the corresponding run with `gh run list --workflow generate-screenshots.yml --branch <branch>`
   and wait for it to succeed: `gh run watch <run-id> --exit-status`.
4. Pull the generated commit: `git pull --ff-only origin <branch>`.
5. Review the generated PNG differences before creating the requested PR. If the visual changes are wrong,
   fix them and repeat the generation and pull steps.

Generation and verification use Ubuntu 24.04, Amazon Corretto JDK 21, and Xvfb.
Do not commit references generated on macOS or Windows. The workflow rejects `main` and tags,
commits only `shared/src/jvmTest/screenshots/`, and does not force-push. If another commit lands
during generation, pull and rerun. An unchanged reference set produces no commit, but the run
must still succeed. Do not continue to PR creation after a failed generation.

See [Screenshot regression tests](README.md#screenshot-regression-tests) for verification and report locations.
