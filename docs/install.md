# Installing Nivy

## The APK to install

CI builds it on every push to `main`, every night with new commits, and on a manual run: the
**demo** build. It's the app as it ships, R8-minified and not debuggable, named Nivy, and the same
run installs it on an emulator and goes through onboarding to Home. It's there only once every check
of that run has passed. Nothing is published anywhere.

1. On GitHub, open Actions > Build, and the latest run on `main` with a green tick.
2. On its Summary page, under Artifacts, download **apk-demo**: a zip, kept for 3 days.
3. On the phone, unzip it in the files app and open `app-demo.apk`. Android asks once to allow
   installing from the files app.

No recent run, or only one for a change to the docs, which builds no APK? Actions > Build > Run
workflow, on `main`, with "build".

Android offers to **update** the Nivy you have. If it refuses the APK, don't delete Nivy to get past
that: its data would go with it.

## The signing key

A phone takes an APK as an update only from the key that signed the app it has. The APK from `main`
is signed with Nivy's own key. It's a secret of the repository's `signing` environment, which GitHub
gives to runs on `main` only and shows to no one. Only the `sign` job in `build.yml` uses it,
through `scripts/signApk.sh`; `CERTIFICATE` there is the key's fingerprint, the same in every APK.

Until December 2026, Nivy was signed with the debug key committed to the repository (`debug.jks`),
and anyone could have made an update for it. The new signature carries that key's word that it hands
over, so the first APK with it still installs as an update. After that one, a phone refuses the old
key.

- **The owner keeps a copy** of the key and its password. If the copies are lost while GitHub still
  has it, a new key can take over the same way. Lost everywhere, Nivy can't be updated any more:
  only installed as another app, with a backup imported into it.
- **If someone else may have the key**, a new one takes over at once. Until the phone has that
  update, the stolen key can still make one.

## Trying a branch

A branch's run has no APK for Nivy itself: its `apk-before-signing` is signed with the public key,
and a phone with Nivy refuses it. Its **apk-debug** installs beside Nivy as Nivy Debug
(`com.ivy.wallet.offline.test`), with a graphite icon and data of its own.

## Versions

An APK's version comes from the commit it's built from (`app/build.gradle.kts`): the version name
is the commit's date, and the version code the minutes from 2024-01-01 to its time. A later commit's
APK therefore always installs over an earlier one's, wherever either was built.

## Building it yourself

`./gradlew :app:assembleDemo` builds the same app into `app/build/outputs/apk/demo/`, signed with
the public key: it doesn't install over a Nivy from `main`.

The `release` build type is still there for an APK signed with a key of your own. It reads
`keystore.properties` at the repository root; it and `release.jks` are in `.gitignore`:

```properties
storeFile=release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

`./gradlew :app:assembleRelease` then builds it into `app/build/outputs/apk/release/`. It installs as
`com.ivy.wallet.offline`, a separate app from the demo build: move your data with a backup.
