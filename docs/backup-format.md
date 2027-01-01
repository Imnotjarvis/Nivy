# The backup format

Backups are the only way to move data between phones: the app opts out of Android's own backups
(`allowBackup="false"`). The code is `BackupDataUseCase` (`shared/data/core/.../data/backup/`).

## The file

Settings > Back up now writes a zip holding one JSON file, encoded as UTF-16, and so does the weekly
backup. It holds the wallet as it is at one moment: every table and the settings are read in one
database transaction, and what's saved meanwhile waits for that alone, not for the file.

Importing takes that zip or the JSON file itself. A zip has to hold exactly one `.json` file, those in
its folders aside (a Mac adds one), and unzip to at most 256 MB. It's read straight from the zip, so
nothing else is ever written to the phone, wherever the zip says it goes. A file that isn't a zip is
read up to 32 million characters, a backup of about 100,000 transactions: any file on the phone can be
picked, and a film would take more memory than the app has.

The JSON is one object, `NivyCompleteData`. Every key is optional and an absent one reads as
empty, so a backup from an older version imports, and an older version can import a newer backup
(it ignores the keys it doesn't know).

| Key | Holds |
|---|---|
| `accounts`, `categories`, `transactions`, `budgets`, `loans`, `loanRecords`, `plannedPaymentRules`, `tags`, `tagAssociations`, `creditCards`, `accountValues`, `quickAdds`, `simulations`, `simulationItems`, `paymentSources`, `knownShops` | The database's rows, field for field (the entities' `@SerialName`s). `paymentSources` are the apps chosen for payments from notifications and the cards seen in them, with the account each pays from and, for one nobody has given an account yet, `guessed`. `knownShops` are the shops those payments are from, each with the last one's transaction, and the title and category it was added with; the name has a `+` before it for income from there. |
| `exchangeRates` | The exchange rates entered by hand (`manualOverride`). Downloaded ones aren't kept: they're downloaded again. |
| `settings` | One entry: `theme` (`LIGHT`, `DARK` or `AUTO`, the phone's; `AMOLED_DARK`, from when there were two dark themes, is read as `DARK`), `currency` (the base currency), `bufferAmount` (what's set aside of each month's salary; the savings goal, before the buckets) and `name`, which older versions need: empty, as the app no longer keeps one. |
| `sharedPrefs` | Every other setting as a string, under the name the app keeps it under (`SettingsInBackup.kt`): whether amounts are hidden (`hide_amounts`) and which (`amounts_to_hide`, of `BALANCES`, `INCOME` and `SPENDING`, with commas between them), the first day of the month, the date format, the number format, the colors, the bar, the corners (`phone` while they follow the phone's), the categories' order, the reminder, whether a payment added from a notification is told (`tell_payments`), the app lock, and the automatic payments taken back, by id. The buckets' are `buckets_salary`, `buckets_salary_from_income`, `buckets_carry_since` (`2026-06`; none while nothing carries over) and, when what's set aside is a share of the salary, `buckets_set_aside_share` (0 to 1). |

In the rows, IDs are UUID strings and times (`Instant` and `LocalDateTime` alike) are epoch
milliseconds. Tags keep Ivy Wallet's key names, `creationTime` and `lastSyncTime`.

A backup never carries Insights' OpenRouter key, the model it asks or its chat: they stay
on the phone they were set on (`BackupLeavesOutInsightsTest`).

Nor does it carry the payments read from notifications (`payment_notifications`), whether Nivy reads
them, or when it last heard one (`BackupPaymentSourcesTest`): a phone reads none until a person turns it
on there, which an import never does.

## The weekly backup

With "Back up every week" on, Nivy saves the same file by itself to a folder picked in Android's own
page (`WeeklyBackupUseCase`). It can be a folder a cloud's app keeps, and it stays when Nivy is
deleted. Nivy gets into that folder alone, without a storage permission.

- Turning it on saves the first one at once: a folder that can't take it leaves it off.
- WorkManager looks once a day whether a week has gone by since the last one, by its date, so one
  missed comes the day after. One that can't be saved is tried again each day, and Settings says so.
- The files are called `NivyWeeklyBackup_<date>-<time>.zip`. Nivy remembers those it saved since it
  was turned on, and after each new one deletes those past the last five. Nothing else in the folder is
  ever deleted: not another phone's, one from before, one renamed, nor a backup made by hand
  (`NivyBackup_<date>-<time>.zip`).
- One that fails halfway is deleted at once, or with the next one if the phone stopped the app.
- Its folder, its files and the last backup's date are kept in `BackupSettings`, never in a backup:
  the access to a folder is this phone's. Turned off, or with all data deleted, Nivy gives the access
  back and the files stay.

## Importing

- Every write happens in one database transaction, and the settings are put back when it fails: an
  import that fails leaves the wallet as it was.
- Rows an older version marked as deleted (`isDeleted`, for its cloud sync) are left out, before
  names are compared: one's name counts for nothing.
- An account or category with the same name as one already in the app (and, for an account, the
  same currency) is merged into it, unless the backup and the app both know either of them by its
  id: one they both know is updated, whatever its name is by now, and never merged with another.
- An account without a currency takes the backup's base currency.
- A tag's link to a transaction the backup doesn't hold is left out.
- What names a category that's in neither the backup nor the app comes in without one, as when a
  category is deleted: a budget counts the others it has, and one that counted no other stays out.
- An app or a card that payments are read for takes the backup's account, and is left out when that
  account is in neither the backup nor the app.
- A shop takes the backup's last payment, title and category. One the backup doesn't have stays.
- A backup from before credit cards had their own table gets one card per credit-card account, as
  the database migration does (`LegacyCreditCards.kt`).
- A repeating planned payment keeps the later of the last dates it has planned (`plannedUntil`), the
  backup's or the app's, as the payments planned since the backup stay. Those still to pay follow
  the plan as the backup has it, but for what was changed on them by hand, and one the backup has
  under another id, for the same day, is the backup's. A backup from before that date was kept gets
  the latest of its payments, as the database migration does.
- A planned payment whose days were changed since the backup (its start, repeat or end) goes back to the
  backup's, and its payments still to pay with it. The paid ones stay.
- A transfer to or from an account that's in neither the backup nor the app becomes a plain expense
  or income of the account that's there, as the database migration does
  (`TransfersOfDeletedAccounts.kt`). Older versions left those behind when an account was deleted.
- The settings are applied once the data is in. One the backup doesn't mention, or with a value it
  can't have, stays as it is.
- A backup in another base currency than the app's brings its own. What the app has in the one
  before, and the backup doesn't replace, is converted first, as when the currency is changed in
  Settings (`BaseCurrencyOnRestore`): the budgets, the loans and their records without an account,
  the salary, and the exchange rates set by hand, where one of the backup's wins. All of it is in
  the same transaction. A rate the phone doesn't have is downloaded before it starts; with none to be
  had the numbers stay as they are, and a message says so.
- A backup from before "Hide amounts" has the two settings it took the place of, `hide_current_balance`
  and `hide_income`: either one on turns it on, and both off leave it as it is.
- A backup from before there was a choice of which amounts it hides (`amounts_to_hide`), or one that
  names none of them, leaves the choice as it is: all of them, until some are chosen.
- The app lock is never applied, nor how long it waits while it's on: a backup made by someone else,
  or one without the key, mustn't switch it off or loosen it.
- The buckets come with their salary: a backup without one leaves the salary and the share as they
  are, and so does one whose salary isn't an amount or whose share isn't between 0 and 1.

## Changing the format

- Give every new field a default value, so older backups still decode, and never change an
  existing `@SerialName`.
- A new setting goes in the list in `SettingsInBackup.kt`: `SettingsInBackupTest` fails for one
  that's in no backup.
- Add the new data to the test backup `backups/nivy-2026-11.json`, which `shared/data/core` keeps
  twice (in `src/test/resources` and `src/androidTest/assets`), with its expected effect in
  `BackupDataUseCaseTest`. That test
  imports the file, exports it again and compares both, field by field;
  `BackupDataUseCaseAndroidTest` does the same on a device, through a real database and real
  files.
