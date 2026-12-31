# Installing Nivy

## The APK to install

CI builds it on every push to `main`, every night with new commits, and on a manual run: the
**demo** build. It's the app as it ships, R8-minified and not debuggable, named Nivy, and the same
run installs it on an emulator and goes through onboarding to Home. It's there only once every check
of that run has passed. Nothing is published anywhere.

1. On GitHub, open Actions > Build, and the latest run on `main` with a green tick.
2. On its Summary page, under Artifacts, download **apk-demo**: a zip, kept for 3 days.
3. Before an update, tap Settings > Back up now in the Nivy you have: a version that doesn't open
   can't make a backup.
4. On the phone, unzip it in the files app and open `app-demo.apk`. Android asks once to allow
   installing from the files app.

No recent run, or only one for a change to the docs, which builds no APK? Actions > Build > Run
workflow, on `main`, with "build".

Android offers to **update** the Nivy you have. If it refuses the APK, don't delete Nivy to get past
that: its data would go with it.

## If a new version is bad

Android doesn't install an older APK over a newer one, and Nivy's data goes with it if it's deleted.
The way back is a newer version without the change: on GitHub, revert its pull request, and the run
on `main` after the merge builds the APK, which updates Nivy like any other. A pull request that
changed the database is never reverted ([Taking a change back](database.md#taking-a-change-back)):
that one needs a fix instead.

The data stays on the phone meanwhile, even if Nivy doesn't open. If the bad version spoiled it,
use Settings > Delete all data, then import the backup from before the update: imported over what's
there, a backup doesn't take away what was added since. Deleting also turns off the lock, the weekly
backup and the payments from notifications: set again what a backup leaves out, as in step 3 below.

## On a new phone

Android's cloud backup leaves Nivy out, so its data moves with a backup of Nivy's own:

1. On the old phone, Settings > Back up now, and send the file to the new one. With the old phone
   lost, it's the newest weekly backup, if its folder was a cloud's.
2. On the new one, install the APK, tap "Import backup file" as Nivy starts, and choose the file.
3. In Settings, set again what a backup leaves out: the switches under Appearance and Adding
   transactions, Lock app, Back up every week and its folder, and the OpenRouter key and model of
   Insights. In Payments from notifications, turn on Add payments and let Nivy read notifications:
   the apps, and the accounts they pay from, come with the backup.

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
