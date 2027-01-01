# The database

Nivy keeps everything in one Room database, `ivywallet.db`, defined by `NivyRoomDatabase`
(`shared/data/core/src/main/java/com/nivy/data/db/`). It's at version 147. Versions up to 130 come
from Ivy Wallet; Nivy's own start at 131. It's opened with a write-ahead log on every phone, so that
it can be read while a transaction is open. Something can then be saved between two reads: those that
have to agree, as a backup's do, are made in one `DatabaseTransaction.run { }`, with nothing else in
it, as what's to be saved meanwhile waits.

The oldest database the migrations upgrade is version 130, the one Nivy's first release had: Nivy
is installed as an app of its own, so it never opens a database of Ivy Wallet's. `migrateAll` in
`NivyRoomDatabaseMigrationTest` starts there.

## Changing the schema

1. Change the entities and raise `version` in `@Database`.
2. Prefer an `AutoMigration(from = N, to = N + 1)` in `autoMigrations`, with a comment saying
   what the version adds. Room works it out from the two exported schemas.
3. When Room can't (a rename, data moved between tables), write a `MigrationNtoM_What` class in
   `db/migration/` and add it to `NivyRoomDatabase.migrations()`.
4. Build once: Room exports the new schema to `shared/data/core/schemas/`. Commit that file. CI's
   "Room schemas are committed" step fails when a build changes or adds one, and the migration
   tests read them from there.
5. Extend `MigrationFrom132DataTest` (in `src/androidTest`). It writes real rows at version 132,
   runs every migration and checks the rows and the balances on the other side. Add rows for what
   the new version touches.
6. A new table or column usually belongs in backups too: see [backup-format.md](backup-format.md).

The app's database is opened with every migration (`addMigrations(*NivyRoomDatabase.migrations())`),
so a missing one fails the instrumented tests rather than wiping anyone's data.

## Taking a change back

A phone's database never goes back a version: a Nivy that knows only an older one stops as it opens,
with the data untouched. So a feature that needs a change to the schema comes in two pull requests:
the schema's first, with its backups and "Delete all data", then the feature. Reverting the second one
is safe on every phone. The first is never reverted: what it added goes with a new version.

## Payments from notifications

Three tables hold them. None has a column for a notification's title or text, nor may one be added:
only the payment is kept.

- `payment_notifications` is this phone's log: each payment read, whether it was added and why not,
  and the transaction it added, or the one entered by hand or planned that it's the same as. It's
  kept for 30 days (`KeptNotifications.deleteOld`, as Nivy opens too) and is never in a backup. A
  transaction deleted since leaves its row, which then reads as undone. Another notification of a
  payment already read has a row too (`SamePayment`, `about` that one): it's never listed, and its
  own repeats are known by it. `isCredit` is whether the card was said to be a credit card or a debit
  one. `accountId` and `creditCardId` are what Nivy put the payment on, so that one a person moved since
  is known, and left there; a deleted credit card leaves it on the account. `guessedAccount` is that
  account while nobody had said what its app or card pays from: once someone does, it moves from there.
- `payment_sources` holds the apps chosen and the cards seen in their notifications, each with the
  account it pays from, or that account's credit card. An app starts with the account used most, and is
  `guessed` until a person gives it one. It's in backups. A deleted credit card leaves it on the account
  (`CreditCardDao`). A deleted account leaves it too, but for its credit card: the app stays
  chosen, and its page asks for another account.
- `known_shops` has a row for each name that notifications give a shop, or a person, with the
  transaction of the last payment from there: the next one gets the title and category that transaction
  has by then. The last income from there has a row of its own, with a `+` before the name. `title` and
  `categoryId` are what that transaction was added with, for once it's deleted. It's kept as long as the
  data is, and is in backups.

## Data migrations

Changes that aren't about the schema (a setting to rewrite, files to tidy) go in
`app/src/main/java/com/nivy/wallet/migrations/`: a `Migration` with a key, listed in
`MigrationsManager`. They run two seconds after launch. Each is marked done in the preferences
only once it succeeds, so one that fails runs again on the next launch. Write each one so that
running it twice does no harm: deleting all data clears the preferences, and the marks with them,
so the data migrations run again on the next launch.

One of them drops the `settings` table, where versions before DataStore kept the settings. The
schema no longer has it, but a database that had it kept it, for `LegacySettingsMigration`,
DataStore's own, to copy its values on the first read; the data migrations start after that read.
That the values were copied is the one mark deleting all data keeps: they aren't to come back.
