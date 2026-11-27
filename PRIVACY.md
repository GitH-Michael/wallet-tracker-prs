# Privacy policy

**Short version: Wallet Tracker collects nothing. Your data stays on your phone.**

## What the app stores, and where

Everything you enter (accounts, entries, categories, budgets, goals, people, credits and debts, settings) is stored **only on your phone**, inside the app's private storage. There is no account, no server and no cloud.

- **Android backup is turned off** for this app (`allowBackup="false"` and data-extraction rules that exclude everything): nothing is copied to Google Drive or moved by a phone-to-phone transfer.
- **Your own backups** are files the app writes only when you ask (or automatically, to a folder *you* choose). Where they go, and who you share them with, is up to you. They are plain JSON files, not encrypted: keep them somewhere safe.
- **Excel exports** and **imported bank statements** are handled the same way: read or written on the phone, only at your request. Bank files are read and then forgotten; only the entries you confirm are saved.

## What the app sends over the internet

Only one thing: **exchange rates**, and only when you tap "Update rates from the internet" (Settings → Currencies) or turn on automatic updates (off by default). The app downloads public files and sends no data about you:

| What | From |
|---|---|
| Euro reference rates | `https://www.ecb.europa.eu/stats/eurofxref/eurofxref-daily.xml` (European Central Bank) |
| Rates for currencies the ECB doesn't publish | `https://treasury.un.org/operationalrates/xsql2XML.php` (United Nations Treasury) |

The requests carry a generic browser identifier ("Mozilla/5.0"), no cookies and no identifiers. Like any connection, they reveal your IP address to those two public institutions; to hide it, turn on **"Download through Tor (Orbot)"** in Settings → Currencies.

There is **no analytics, no telemetry, no crash reporting, no advertising** and no third-party library that contacts any server.

Tapping **Source code** in Settings → About opens the project's page in your own browser; the app itself doesn't connect.

## Permissions

| Permission | Why |
|---|---|
| Internet | Only for the exchange-rate files above. |
| Biometric | Optional fingerprint / face unlock of the app lock. |
| Notifications | Optional reminders for recurring bills and overdue credits/debts. |
| Run at start-up | To re-arm those reminders after the phone restarts. |

Contacts are never read: when you pick someone from your phone's contacts, Android's own picker hands the app only that one contact.

## Security features

- Optional app lock with PIN and fingerprint; it locks again whenever you leave the app.
- The app's screen is hidden in the recent-apps view and can't be screenshotted (can be changed in Settings).
- Amounts can be hidden with one tap, and hidden at every start.

## Children

The app collects no data from anyone, children included.

## Changes

If this policy ever changes, the change will be visible in this file's history in the public repository, together with the code that does what it says.

## Contact

Open an issue on the project's page: https://github.com/Mirage-44/wallet-tracker/issues
