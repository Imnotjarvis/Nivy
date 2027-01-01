# Conventions

How the code is laid out, and the rules the checks enforce or that keep numbers consistent.

What's in this file holds for every change. Some changes need another one beside it too:

- A number the app works out, as a total, a budget, a plan, a loan, a rate or a payment read from a
  notification: [numbers.md](numbers.md).
- How anything looks, reads, moves or answers a tap, how an amount is written or hidden, and icons:
  [design.md](design.md).
- What a page shows: [pages.md](pages.md), under the page's name, and design.md.
- Insights, or a panel for its answers: [insights.md](insights.md), and What Insights sends, in
  numbers.md.
- A home screen widget: [widgets.md](widgets.md).
- The database, or what a backup holds: [database.md](database.md) and
  [backup-format.md](backup-format.md).

## Modules

`app` → `feature/*` → `widget/*` → `shared:ui:components` → `shared:ui:navigation` →
`shared:ui:core` → `shared:domain` → `shared:data:core` → `shared:data:model` → `shared:base`.
A module only depends on those to its right, and features don't depend on each other, with two
exceptions:
- `feature:main` shows `feature:home` and `feature:accounts` as two of its four tabs; `app` hands
  it the other two, Budgets and Trends.
- `feature:import-data` uses `feature:onboarding`'s view model: an import made during onboarding
  finishes it, or is skipped.

The rules are in the root `build.gradle.kts`, checked by `./gradlew :assertModuleGraph`, and
allow only these two links.

`widget:look` holds what the home screen widgets share: their colors and corners, text in the app's
font, the buttons that add a transaction, what the settings choose of all that (`WidgetLook`), and
what a widget needs of the app (`widgetNeeds`). By the same rules a widget depends on no other
widget module but this one, and this one on none.

What the tests of several modules share is in modules of its own, never among the app's code:
`shared:base-testing`, `shared:data:model-testing`, `shared:data:core-testing` and
`shared:ui:testing`. Only tests depend on them, and they on each other, which the same rules check,
so none of it is in the app.

`shared:payment-reader`, which reads the notifications of the banks and wallets the person chose,
depends on no other module; the rest gets it through `shared:domain`. It runs in a process of its
own, `:reader`, which the app's manifest keeps offline, and hands over the payment alone, never a
notification's title or text (`Handover`). `StaysOfflineTest`, and `PaymentReaderProcessTest` in
`app`, hold it to that. The main process takes it in at `PaymentHandover`, which can be the first
thing that starts it: whatever that call uses reads the settings itself, as nothing a screen sets is
set then.

## Where code goes

- **Data access:** repositories in `shared:data:core` (`com.nivy.data.repository`), over Room's
  DAOs.
- **Logic:** use cases, `<Name>UseCase` classes with named suspend functions, in
  `com.nivy.domain.usecase.<area>` (shared) or in a feature's own `usecase` package. A use case
  takes `DispatchersProvider` rather than using `Dispatchers.IO` itself, so tests run it on
  `TestDispatchersProvider`. The older `*Act` classes are gone; don't bring the pattern back.
- **Writes:** a change of several rows is one database transaction, `DatabaseTransaction.run { }`,
  in the use case or repository that makes it: cut short, none of it stays.
- **Screens:** a `ComposeViewModel` per screen, its state and events next to it. One of a screen
  that isn't legacy (`isLegacy`) is cleared as the screen is left, or covered by another page,
  except where the screen says it stays (`keptWhileCovered`), as Insights does, whose answer may
  still be on its way: it's then cleared only once the page is left for good (`KeptPages`).
- **UI pieces:** a dialog or component that one feature uses lives in that feature;
  `shared:ui:components` holds what two or more use.

## Names that stay Ivy Wallet's

The code is in `com.nivy`, but what a phone stores by name keeps the name Ivy Wallet gave it, or
an update would lose it: the app ID (`com.ivy.wallet.offline`), the database, DataStore and
preferences file names, the add-transaction intent action, and the six classes the system finds by
class name (`RootActivity`, `PaymentTileService`, the three widget receivers and
`TransactionReminderWorker`). The manifest writes those classes' names in full.

`com.nivy.paymentreader.PaymentListener` is Nivy's own, and stays too: Android keeps the access to
notifications a person gave under that name, so another name or package would lose it.

## Files

Keep a file under about 600 lines; none of the app's own is over 800, only a few tests are. Split a
screen by part, in the same package: the entry point and layout, its sections and its dialogs. What
another file of the split uses becomes `internal`.

## Errors

- Detekt flags a swallowed exception and a catch of `Exception` or `Throwable`. Catch what can
  be thrown. Where any failure has to end the same way (a result, a message), keep the catch-all
  with the reason beside it, and rethrow `CancellationException` in coroutines.
- A failure of something the user did (a save, an import, a download) is shown, not only
  logged. A view model writes what the person asked for through `UserWrites.save(message) { }`
  where a button adds, saves or pays, as the phone clicks for it, and through
  `UserWrites.run(message) { }` for the rest: when the database, or the settings' file, refuses, they
  show the message, and the screen stays as it was. `UserWrites.refuse(message)` says why a save
  isn't tried.
- A write the phone has no room for never closes the app. A setting shown before it's written goes
  back to what's kept when `UserWrites` says it wasn't; what the app notes by itself, that nobody
  asked for (the account last chosen, when a backup was saved), is only logged; and exchange rates
  or consumer prices that can't be stored end as a failed download. What the rates are downloaded for,
  a new base currency or "Back to the market rate", isn't saved then either, and its message says so.
- Android can close the app while its file picker is open, and what waited for the file goes with
  it. `RootViewModel` then says that the file wasn't saved, or that nothing was imported, and to
  start again, and deletes the empty file just made; only the weekly backup's folder goes on by
  itself.
- Time in the file picker counts for the app lock, which gives it a minute at least. The file picked
  is still saved or read once the app is locked; what then shows over the app, as a share sheet,
  waits for the unlock (`RootViewModel.onceUnlocked`).
- Nothing of a payment read from a notification is ever logged, nor the message of a failure on its
  way in, which can hold it: `orLogged` logs only its kind and where it was.

## Checks

- Kotlin compiler warnings fail the build, its extra ones too, detekt allows no issue, and lint
  fails on errors and on any security finding, its own or from Google's further rules.
- The text fields call `BasicTextField` with a value and its changes, which Compose 1.13 deprecates
  for a field that holds its text itself (`TextFieldState`). Until they move to it, each says so with
  `@Suppress("DEPRECATION")`.
- zizmor allows no finding in the workflows. An action is pinned to a commit with its release beside
  it (`@3d3c42e5… # v7.0.1`), as a version can be moved to other code; Dependabot raises both, once
  a release is a week old. A checkout doesn't keep the run's token (`persist-credentials: false`).
  `uvx zizmor .` runs it on your machine.
- CodeQL fails on a critical or high finding. A false alarm passes once
  `config/codeql/false-alarms.txt` says why it is one.
- Unit tests: JUnit 4 with kotest matchers and MockK, named in backticks, with `// given`, `// when`
  and `// then`. A clock stopped at a time (`FixedTimeProvider`), times in UTC (`TestTimeConverter`)
  and dispatchers that run at once (`TestDispatchersProvider`) live in `shared:base-testing`, which
  the next two hand on. Fake DAOs, and settings kept in memory (`InMemoryPreferencesDataStore`),
  live in `shared:data:core-testing`, and what the screens' tests share in `shared:ui:testing`:
  `NivyPreview` gives a page the app's theme and state, and a clock stopped on the same day on every
  run (`PreviewClock`) unless the test gives its own, `wordsOn` reads what a text says on a day,
  `phoneAt2x` is the phone for a picture that keeps its pixels, `PhoneWindow` gives a page the
  phone's bars and its keyboard, `PanelsFrame` puts panels in it as an answer has them,
  `PageTapTest` taps a page and its sheets by what they read, `HiddenAmountsTest` finds the amounts
  still read on a page and its sheets while the app hides them, `LaidOutTest` finds what's level
  with what and what's cut, at any width and text size, `onWallpaper` gives the phone a picture for
  wallpaper, `FingerTest` moves a finger over a page, for what the page does and what the phone
  clicks or ticks meanwhile, `TestLock` locks and unlocks the app over a page, `SplitNumbers` splits
  a month's salary over the transactions a test gives it, `InPlaceFrames.kt` compares a change's
  frames, `MenuMotionTest` opens a menu and closes it, for what moves with it, and
  `HomeScreenWidget.kt` inflates a widget, lays it out and reads it as a launcher does, on a phone
  set to Arabic too (`inArabic`).
- Screenshot tests (Paparazzi) cover light, dark and minimal colors. After a UI change, record
  their reference images on CI (Actions > Build > Run workflow > `record-screenshots`, on your
  branch). The run's `screenshots` artifact holds the changes as a patch: apply it at the
  repository root with `git apply screenshots.patch`, then commit and push. CI never pushes
  itself: a pull request only counts the checks of a push like yours.
- What a screenshot test draws, a page with sample data, lives with the tests (`...Sample.kt`), never
  in the app's code, and there are no `@Preview` functions: the pictures show more, and are checked.
- To see a UI change before recording anything, `scripts/previewScreenshots.sh AccountsPanel`
  runs only the screenshot tests whose class matches, in seconds once the build is warm. It
  records nothing, and writes a sheet a test to `build/screenshots/`: each picture beside its
  reference image, in each of the test's colors. `--as A`, then `--as B` after changing the code,
  puts the versions side by side.
- On CI two machines share the unit and screenshot tests (`scripts/testTasks.sh`), and a module that
  didn't change takes its results from the cache. At night all of them run again on `main`, as some
  use random data.
- CI's jobs start from saved Gradle caches. The test job completes them with the libraries of every
  module (`downloadLibraries`), so a new library or module needs no change to the workflows.
- Instrumented tests (`src/androidTest` in `shared:data:core` and `shared:domain`) cover what
  needs a real database or real files: migrations, balances, backups.
- `main` takes changes through pull requests only, squash-merged, once these checks pass:
  `checks`, `build`, `test`, `demo`, `device`, `lint`, `Analyze (java-kotlin)`, `submit` and
  `review`.
