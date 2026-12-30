# Selavu (செலவு): an expense manager for Android

Log what you spend and what you earn, see where the money went, and know how much is left in
your budget. Everything stays on the phone: no account, no bank linking, and no `INTERNET`
permission.

**Download:** the latest build is the `Selavu.apk` in the
[`selavu-latest` release](https://github.com/Akrishna87/selavu/releases/tag/selavu-latest), or from the
[download page](https://akrishna87.github.io/Akrishna87/apps/).

## What it does

**Home**
- Day, Week, Month or Year at the top; ‹ › step through them, and tapping the label goes back to today
- Balance: the money in that currency's accounts now (credit card dues taken off), with the
  period's income, spending and net under it
- Every entry, grouped by day with each day's total; tap one to change or delete it
- Big **Expense** and **Income** buttons at the bottom

**Adding an entry**
- Amount, category (the last one you used is already picked), date (Today, Yesterday or any day), and a note
- **Repeat** every day, week, month or year: rent, salary, subscriptions and EMIs are then logged on
  their own when they come due. A monthly entry on the 31st lands on the last day of shorter months.
- Long-press the app icon for **Add expense** and **Add income** shortcuts

**Accounts and currencies**
- Bank accounts, credit cards, cash and wallets, each with its own currency and opening balance
  (a card's is what's owed). Home lists them with their balances; tap one for its history
- **Currency groups**: when accounts are in more than one currency, a switcher (₹ · $ · …) shows one
  group at a time. Totals, budgets and reports are per currency and never converted or mixed
- **Transfers** between your own accounts aren't spending or income. Between currencies you enter
  both sides, what was sent and what arrived
- The main currency is the group Home and Reports open on

**Credit cards**
- Optional credit limit (with the credit available), statement day and due day
- Each bill: what was owed on the statement date, what's been paid since, and what's left, with
  "₹3,000 due 5 Nov", due soon in orange and overdue in red on Home
- **Pay bill** opens a transfer into the card with the amount due filled in
- **Card bill reminders** (Settings): a notification from three days before the due date while
  something is still unpaid, checked once a day on the phone

**Budget**
- A spending budget per currency, weekly or monthly
- Home shows how much is left, a bar that turns amber then red, and how much you can spend a day for
  the rest of the period

**Reports**
- A donut chart of spending (or income) by category, with each category's amount and share
- Bars by day (for a week or month) or by month (for a year), and the average a day
- Tap a category to see its entries

**Settings**
- Categories: add, rename, change the emoji and colour, or remove one (its entries move to another)
- Repeating entries: see what's coming next, and stop any of them
- Main currency (₹ by default, with Indian digit grouping: ₹1,25,000), and whether weeks start on Monday or Sunday
- **Export** to **Excel** (one .xlsx workbook with Entries, Accounts and Budgets sheets), **CSV** (three
  files in a folder you choose) or **both**, for Excel, Google Sheets or a backup
- **Import** any of those files, several at once: accounts and budgets are added, and entries already
  there are skipped. Older CSV exports import too

## How it's built

Kotlin and Jetpack Compose (Material 3), light and dark themes following the phone. The ledger is one
JSON file in the app's private storage, written atomically with the previous copy kept as a backup.
The money, period, budget, repeat and CSV logic lives in `core/` with no Android code, and is covered
by unit tests (`app/src/test`).

## Building

```
./gradlew testReleaseUnitTest assembleRelease
```

The [workflow](.github/workflows/apk.yml) runs the unit tests, builds the APK, installs it on
an Android 14 emulator and runs [`ci/smoke-test.sh`](ci/smoke-test.sh) (update from the last published
build, add an expense and an income,
a repeating entry, a budget, the reports, delete, restart, the shortcut), then publishes the APK with
the test's screenshots as the `selavu-latest` release.

### Signing

Android takes an update only from the key that signed the installed app. `signing/sideload.keystore`
is public, so published builds are signed with a private key, `signing/release.p12`, which is locked
with the `RELEASE_KEY_PASSWORD` repository secret. `signing/rotation.lineage` tells phones that it took
over from the old key, so installed copies update in place and Android 9+ then refuses the old key.
Android 8 only knows the old one.

To set it up once, add the secret (at least 20 characters, and keep a copy in a password manager: without
it no more updates can be made), then run the
[Signing key](https://github.com/Akrishna87/selavu/actions/workflows/signing-key.yml) workflow. Until then,
builds use the old key.
