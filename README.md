# Tova

A small, minimalist TODO app for Android, built with Kotlin and Jetpack Compose.
It uses the Everforest colour palette in both dark and light mode. Tasks can live
at the top level or inside folder-like groups, with swipe actions, batch
selection, and drag-and-drop moves between groups.

## Usage

- Tap a task/group to make it the target for the next added task. Tapping a group
  also folds or unfolds it.
- The list is bottom-anchored: earlier top-level items sit lower, and new tasks
  stack upward. Group headers stay above their children, so an expanded group's
  children occupy the space below its header.
- `+` adds a task. With nothing selected it goes to the top level; with a group
  selected it goes inside that group; with a task selected, that task becomes a
  group and the new task is added inside it.
- A selected task also has an explicit convert-to-group action in the top
  toolbar, which turns it into an empty group without adding anything.
- The chip above the composer shows the current add target; its `×` clears the
  selection.
- Swipe a task right to complete it, or left to mark it to do. A group completes
  automatically when every task inside it is complete.
- Long-press any row to enter selection mode. Selected rows are tinted; completed
  titles are struck through. Tap rows to add or remove them, then use the top
  toolbar to complete, mark to do, or delete the selection. Groups cascade to
  everything inside them.
- In selection mode, drag a row by its six-dot handle: drop before/after a row to
  reorder at that level, or drop on a group's middle to move the item inside it.
  This also handles moving items into, between, and out of groups.
- A single selected row in normal mode exposes convert, rename and delete in the
  top toolbar. Renaming reuses the composer: its `+` becomes a check button, and
  `×` above it cancels the edit. The overflow menu always available there has
  placeholder Settings, About, and License entries.
- Empty groups are kept so they can be filled again.
- Tasks and groups are persisted locally as a JSON tree in shared preferences;
  data from the old nested-task format is migrated on first launch.

The Nix flake provides the JDK, the Android SDK and Gradle, so the only host
requirement is Nix with flakes enabled.

## Toolchain

| Component | Version |
| --- | --- |
| JDK | 21 |
| Gradle | 9.9.3 (nixpkgs `gradle_9`) |
| Android Gradle Plugin | 9.5.3 |
| Kotlin | 2.5.0 |
| compileSdk / targetSdk | 37.1 / 37 |
| minSdk | 26 |
| Compose BOM | 2026.12.00 |

There is no Gradle wrapper. Everything runs the Gradle from this flake, so nothing
is downloaded from `services.gradle.org`. Keep `platformVersions` /
`buildToolsVersions` in `flake.nix`, `gradle/libs.versions.toml` and
`app/build.gradle.kts` (`compileSdk`, `buildToolsVersion`) in sync when bumping
any of these.

AGP 9 provides Kotlin support built in, so the `org.jetbrains.kotlin.android`
plugin is not applied. The Kotlin Gradle plugin is pinned in the root
`build.gradle.kts` buildscript; keep it in sync with `kotlin` in
`gradle/libs.versions.toml`.

## Common commands

Inside `nix develop`:

```console
gradle assembleDebug         # build the debug APK
gradle bundleRelease         # build the release AAB (for Google Play)
gradle installDebug          # install on a connected device/emulator
gradle lintDebug
gradle testDebugUnitTest
```

Or through the flake apps (they locate the repo root, so they work from any
subdirectory):

```console
nix run .#build-debug                # assembleDebug, copy to ./tova-debug.apk
nix run .#build-release              # assembleRelease, copy to ./tova-release.apk
nix run .#build-bundle               # bundleRelease, copy to ./tova-release.aab
nix run .#install-debug              # build, install, launch on the connected phone
nix run .#install-release            # build, re-sign, install, launch (see Signing)
nix run .#install-release -- --pkcs11  # ... re-signed with a YubiKey
nix run .#sign -- --pkcs11           # re-sign an APK or AAB with a YubiKey
nix run .#publish -- --pkcs11        # build, sign and upload the AAB to Play
nix run .#lint                       # lintDebug
nix run .#test                       # testDebugUnitTest
nix run .#clean
```

The build apps take an optional output path, e.g.
`nix run .#build-release -- /tmp/tova.apk`. `.#apk-debug` and `.#apk` are
aliases for `build-debug` (the default app, so `nix run .` does too),
`.#apk-release` and `.#release` alias `build-release`, `.#bundle` aliases
`build-bundle`, and `.#install` aliases `install-debug`.

## App bundle (AAB)

Google Play takes an Android App Bundle (`.aab`) instead of an APK, and lets
Play generate split APKs per device:

```console
nix run .#build-bundle               # bundleRelease, copy to ./tova-release.aab
```

The raw output is `app/build/outputs/bundle/release/app-release.aab`. The AAB is
signed by Gradle with the `release` signing config when `keystore.properties`
exists, otherwise with the debug key (see [Signing](#signing)); Play rejects an
AAB signed with the debug key. To sign (or re-sign) it with your own keystore or
a YubiKey, pass it to the same signer used for APKs:

```console
nix run .#sign -- ./tova-release.aab              # local keystore
nix run .#sign -- --pkcs11 ./tova-release.aab     # YubiKey
```

To check an AAB locally, use `bundletool` to turn it into APKs:

```console
bundletool build-apks --bundle=app/build/outputs/bundle/release/app-release.aab \
  --output=/tmp/tova.apks --mode=universal
```

> The apps shell out to Gradle outside the Nix sandbox. Nixpkgs no longer provides
> `buildGradleAndroidApplication`, and a reproducible offline Gradle build would
> require vendoring every Maven artifact.

## Publishing to Google Play

`nix run .#publish` builds the bundle, signs it with your key and uploads it
through the Play Developer API, so the YubiKey never leaves your machine and no
signing key is needed in CI:

```console
nix run .#publish -- --pkcs11                          # internal, completed
nix run .#publish -- --pkcs11 --status draft           # park it as a draft
nix run .#publish -- --pkcs11 --track production \
  --status inProgress --fraction 0.1 --release-name 1.2.0
nix run .#publish -- --pkcs11 --no-build ./tova-release.aab
```

It runs `bundleRelease`, re-signs the AAB (removing Gradle's debug signature),
uploads it and updates the chosen track. The `versionCode` is taken from the
upload response, so remember to bump it in `app/build.gradle.kts` for every
release — the API rejects duplicates.

Options: `--track` (`internal` default, `alpha`, `beta`, `production`),
`--status` (`completed` default, `draft`, `inProgress`, `halted`), `--fraction`,
`--release-name`, `--package`, `--no-build`, plus the signer flags `--pkcs11`,
`--alias`, `--slot`, `--lib`.

### One-time setup

1. In a Google Cloud project, enable the **Google Play Android Developer API**.
2. Create a **service account** and a JSON key for it.
3. In the Play Console, go to **Users and permissions**, invite the service
   account's email and grant release permissions (admin, or "Release to testing
   tracks" plus "Release apps to production"). Permissions can take a while to
   propagate.
4. Save the JSON key as `~/.config/tova/play-service-account.json` with mode
   `600`, or point `PLAY_SERVICE_ACCOUNT` / `--service-account` at it.
5. The app must already exist in the Play Console — the API cannot create a new
   app, so the first AAB has to be uploaded manually once.

## NixOS notes

The dev shell exports
`GRADLE_OPTS=-Dorg.gradle.project.android.aapt2FromMavenOverride=$ANDROID_HOME/build-tools/36.0.0/aapt2`
because the aapt2 binary that AGP downloads from Maven is built for generic Linux
and cannot run on NixOS.

If you invoke Gradle outside the dev shell (for example from Android Studio, which
also needs to be pointed at the Nix Gradle instead of a wrapper), set the same
property yourself.

## Emulator

```console
nix develop .#emulator
avdmanager create avd -n tova -k "system-images;android-36;google_apis_playstore;x86_64"
emulator -avd tova
```

The emulator shell is only exposed on x86_64 hosts. Hardware acceleration needs
`/dev/kvm` (add your user to the `kvm` group on NixOS).

## App identity

The package is `dev.serephus.tova` (`namespace` and `applicationId` in
`app/build.gradle.kts`), the project name is `tova` (`settings.gradle.kts`), and
the display name is `app_name` in `app/src/main/res/values/strings.xml`.

## Dependencies

All versions are in `gradle/libs.versions.toml`. Add an entry there and reference
it as `libs.<alias>` in `app/build.gradle.kts`. Dependabot updates Gradle,
GitHub Actions and Nix inputs weekly.

## Repository settings

The flake also declares the GitHub repository itself through
[nixit](https://github.com/serephus/nixit) (`githubRepositories.tova`):
description, topics, visibility, merge/auto-merge policy, rulesets and Actions
defaults. The `pr` ruleset requires a status check named `build`, which is why the
CI job carries that exact name.

## Signing

Debug builds work out of the box with the SDK's debug key. For release builds
create `keystore.properties` in the project root (gitignored) if you want Gradle
to sign them:

```properties
storeFile=release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Without it, `assembleRelease` and `bundleRelease` fall back to the debug key. That
is fine for local testing but not for publishing.

`nix run .#install-release` always re-signs the built APK with your own key
before installing it, so the debug-key fallback is replaced:

- by default with `~/.android/tova-release.keystore` (created on first use,
  password `tova`, override with `APP_KEYSTORE` /
  `APP_KEYSTORE_PASSWORD`), or
- with a PKCS#11 token such as a YubiKey when `--pkcs11` is passed.

Re-sign an existing APK or AAB without installing:

```console
nix run .#sign -- [--pkcs11] [APK|AAB]
```

Without an argument it signs `app/build/outputs/apk/release/app-release.apk`.
APKs go through `apksigner`; AABs are JARs, so they go through `jarsigner`
(Play's v1 JAR signature). The kind is inferred from the `.aab` extension, and
any signature Gradle already put on the bundle is removed before re-signing.
The PIN is prompted for and passed to the signer through the environment, so it
never shows up in `ps` or your shell history. `APP_PKCS11_PIN` (e.g. from
`pass`), `APP_PKCS11_LIB`, `APP_PKCS11_SLOT` and `APP_PKCS11_ALIAS` can be set
for scripting.

### YubiKey

The signing key lives in PIV slot `9c` (Digital Signature). Once per key:

```console
ykman piv keys generate --pin-policy once --algorithm RSA2048 9c pubkey.pem
ykman piv certificates generate --subject "CN=Tova" 9c pubkey.pem
```

Then check what the token sees and sign:

```console
nix run .#sign -- --list
nix run .#sign -- --pkcs11 app/build/outputs/apk/release/app-release.apk
nix run .#sign -- --pkcs11 app/build/outputs/bundle/release/app-release.aab
nix run .#install-release -- --pkcs11
```

Android and Play accept RSA 2048/3072/4096 and EC P-256 keys; a P-384/P-521 key
cannot sign APKs or AABs. Use PIN policy `once` (not `always`) because Java's
PKCS#11 provider cannot re-enter the PIN for every signature. If signing fails
with `CKR_USER_NOT_LOGGED_IN`, regenerate the key with `--pin-policy once`.

On NixOS the token needs pcscd (`services.pcscd.enable = true`); the dev shell
provides `pcsc_scan`, `pkcs11-tool` and `ykman`. If touch policy is `always`,
touch the key once per signature scheme while it blinks.

## Layout

```text
flake.nix                  # devShells (default, emulator), apps, GitHub repo settings
flake.lock                 # nixpkgs, flake-utils, nixit pins
app/build.gradle.kts       # Android module, signing, dependencies
gradle/libs.versions.toml  # version catalog
app/src/main/kotlin/dev/serephus/tova/
  MainActivity.kt            # edge-to-edge Compose host
  data/TaskStore.kt          # JSON persistence via shared preferences
  model/Task.kt              # task tree and pure helpers
  ui/TodoScreen.kt           # task list, rows, composer, dialogs
  ui/TodoState.kt            # state holder, mutations and persistence
  ui/theme/                  # Everforest palette, typography, Material theme
app/src/test/                # JVM tests for the tree, moves, and state
```
