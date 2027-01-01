# Nivy

A very low effort spiritual successor to [Ivy Wallet](https://github.com/Ivy-Apps/ivy-wallet).
It is the same Android money manager, made to run offline: no account, no Firebase and no analytics.
It goes online for exchange rates, for Italy's consumer prices, which Trends adjusts your net worth's
change by, and, only once you add an OpenRouter key of your own, for Insights.

Licensed under GPL-3.0, like the original (see [LICENSE](LICENSE)).

## Project structure

```
app/          the application
feature/      one module per screen (accounts, budgets, transactions, settings, ...)
widget/       home screen widgets
shared/
  base/       common utilities
  base-testing/  a clock, dispatchers and texts for the tests of every module
  data/       Room database, repositories and data models
  domain/     business logic
  payment-reader/  reads payment notifications, in a process without internet
  ui/         design system, navigation and shared components
buildSrc/     Gradle convention plugins
gradle/       version catalog and wrapper
config/       detekt rules, CodeQL's false alarms
scripts/      CI helper scripts
docs/         notes: installing, the database, the backup format, Cashew, conventions
.github/      CI, CodeQL and dependency workflows, Dependabot
```

## Build

```bash
./gradlew :app:assembleDebug
```

`./gradlew :app:assembleDemo` builds the app as it ships, R8-minified. CI builds and tests it on
every push to `main`, and signs it with Nivy's own key: that's the APK to install
([docs/install.md](docs/install.md)).

## Checks

```bash
./gradlew testDebugUnitTest
./gradlew :detekt :assertModuleGraph --no-configuration-cache
./gradlew :app:lintDebug
```

The instrumented tests need a device or an emulator:
`./gradlew :shared:data:core:connectedDebugAndroidTest :shared:domain:connectedDebugAndroidTest`.
CI runs all of these, and the top of [.github/workflows/build.yml](.github/workflows/build.yml)
says what runs when.

## Notes

- [Installing](docs/install.md): where to get the APK, a bad version, a new phone, building it yourself.
- [The database](docs/database.md): changing the schema, migrations and their tests.
- [The backup format](docs/backup-format.md): what a backup holds and how it imports.
- [Importing from Cashew](docs/cashew-import.md): what of Cashew's data file comes over, and how.
- [Conventions](docs/conventions.md): where code goes, errors, tests, and which of the next five a
  change needs.
- [Numbers](docs/numbers.md): one rule per number.
- [Insights](docs/insights.md): how an answer is made, and adding a panel to answers.
- [Design](docs/design.md): icons, layout and copy, for more than one page.
- [Pages](docs/pages.md): what each page shows.
- [Widgets](docs/widgets.md): the home screen widgets.
