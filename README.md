# Wallet Tracker

**A free, open-source and private expense tracker for Android.**
All your accounts, any currency. No account, no ads, no tracking: your data never leaves your phone.

<p>
  <img src="docs/screenshots/home.png" width="200" alt="Home">
  <img src="docs/screenshots/entries.png" width="200" alt="Entries">
  <img src="docs/screenshots/new-entry.png" width="200" alt="New entry">
  <img src="docs/screenshots/charts.png" width="200" alt="Charts">
</p>

## Private by design

- **No data collection, no telemetry, no analytics, no crash reports, no ads.** The app contains no tracking code and no Google or third-party libraries that phone home.
- **No account and no cloud.** Everything is stored only on your phone. Android's cloud backup is switched off for this app: nothing is copied to Google Drive or anywhere else.
- **Internet only for exchange rates**, and only when you ask (or on a schedule you choose): the official public rate files of the European Central Bank and, for currencies the ECB doesn't publish, the United Nations. Optionally through Tor (Orbot). With a crypto account, also public coin prices, only through Tor. Nothing about you is ever sent.
- **Your backups are your files**: export them where you want, restore them when you want.
- **Bank statements are read on the phone** and never sent anywhere.
- Optional app lock (PIN / fingerprint), amounts hidden with one tap, and the app is hidden in the recent-apps view.
- **Free and open source** under the GPL-3.0 license: anyone can read the code, check these promises, build it and improve it.

All the details are in [PRIVACY.md](PRIVACY.md).

## Features

- **Accounts in any currency** (bank, card, cash, savings…), with totals converted to your main currency.
- **Crypto accounts**: type how many coins you hold; their value in euro counts in your balance, with prices typed by you or downloaded through Tor. Buying or selling is a transfer from or to one of your accounts.
- **Expenses, income and transfers**, split payments across accounts, places, notes, payment platforms (PayPal and similar).
- **Categories and sub-categories**, fully editable, with names in Italian and English (an offline translator fills in the other language).
- **Fees and refunds linked to a purchase**, including an automatic fee for cards that charge on foreign-currency payments.
- **One payment, several categories**: a supermarket receipt split into groceries, home and so on.
- **Where you spent**: city, country and "bought online" for each entry, with suggestions from 150,000+ towns that work offline.
- **Amounts as paid**: each amount in the currency you paid in, with your main currency small below (optional).
- **Check against a bank statement**: see what's missing in the app and whether the balance matches the bank's.
- **Trips** (in Charts): a trip to a city with its own budget, limits for each category, and its own list of entries.
- **Credits and debts**: who owes you and whom you owe, with an address book, due dates and reminders; split a bill with friends. Marking a credit as paid records the money that came in.
- **Budgets, savings goals, recurring bills** with reminders.
- **Charts**, a political world map with pins on the cities where you spent, and a monthly summary.
- **Search and filters**: words, amounts, dates, categories, places, people…
- **Bank statement import from any bank** (see below), with duplicates detected and every line reviewed before saving.
- **Your Home, your way**: move, resize and hide the Home panels.
- **Built-in help**: a quick tour of every tab and of Settings, and a searchable step-by-step guide ("What do you want to do?").
- Five themes, light and dark, Italian and English.
- Export to Excel; automatic backups to a folder you choose.

<p>
  <img src="docs/screenshots/welcome.png" width="200" alt="First setup">
  <img src="docs/screenshots/home-editor.png" width="200" alt="Home editor">
  <img src="docs/screenshots/filters.png" width="200" alt="Filters">
  <img src="docs/screenshots/credits-debts.png" width="200" alt="Credits and debts">
</p>
<p>
  <img src="docs/screenshots/tour.png" width="200" alt="Quick tour">
  <img src="docs/screenshots/guide.png" width="200" alt="App guide">
</p>

## Bank statements from any bank

Download the statement file from your bank's website or app and open it in Wallet Tracker:

- **CSV** (any separator) and **Excel** (.xls, .xlsx): the app guesses which column holds the date, the description and the amount; you confirm once and it remembers that layout.
- Standard bank formats: **OFX/QFX**, **QIF**, **CAMT.053** (ISO 20022 XML) and **MT940**.

<img src="docs/screenshots/import-columns.png" width="200" alt="Import: file columns">

Lines already imported are skipped, transfers between your own accounts are recognised, and the app learns your choices (categories, transfers) for the next files.

## Install

Wallet Tracker needs **Android 10 or newer**.

1. Download the latest `WalletTracker-x.y.z.apk` from the [Releases](../../releases) page.
2. Open it on your phone and allow the installation.
3. To update, install the new APK over the old one: your data stays.

Official releases are signed with this certificate (SHA-256), which tools like AppVerifier or Obtainium can check:

```
2A:E3:65:A8:24:10:FE:F7:29:E7:DE:32:E9:8A:CF:08:69:4F:AE:23:FB:FE:29:8A:B5:03:A6:3C:57:59:CE:8D
```

## Build from source

You need JDK 21 and the Android SDK (platform 37).

```
./gradlew assembleDebug        # the app: app/build/outputs/apk/debug/
./gradlew testDebugUnitTest    # the tests (they also render the screens to app/build/screenshots/)
```

On Linux or macOS, if `./gradlew` says "permission denied", run `chmod +x gradlew` once. A release build without the maintainer's key is signed with your debug key: it works the same, but can't update an official install.

## Languages

Italian and English. Translations are welcome: see [CONTRIBUTING.md](CONTRIBUTING.md).

## Contributing

Bug reports, ideas and code are welcome. Please read [CONTRIBUTING.md](CONTRIBUTING.md) first, especially the privacy rules: **never attach real bank statements or backups**.

## License

Wallet Tracker is free software, released under the **GNU General Public License v3.0** (see [LICENSE](LICENSE)). You can use, study, share and modify it; copies and modified versions must stay free under the same license.

The offline place data is built into the app (nothing is downloaded) with [tools/geo](tools/geo/BuildGeoAssets.java) from:

- city names and positions: [GeoNames](https://www.geonames.org), licensed under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/);
- countries, states and provinces for the map: [Natural Earth](https://www.naturalearthdata.com), public domain.

---

### In italiano

Wallet Tracker è un'app Android **libera, open source e privata** per tenere traccia di spese ed entrate su tutti i tuoi conti, in qualsiasi valuta. **Nessun account, nessuna pubblicità, nessun tracciamento**: i dati restano solo sul telefono; internet serve solo per i tassi di cambio ufficiali (BCE e Nazioni Unite) e, con un conto cripto, i prezzi pubblici delle monete (solo tramite Tor), quando lo chiedi tu. Importa gli estratti conto di qualsiasi banca (CSV, Excel, OFX, QIF, CAMT.053, MT940). Scarica l'APK dalla pagina [Releases](../../releases); per aggiornare, installa il nuovo APK sopra il vecchio: i dati restano. Licenza GPL-3.0.
