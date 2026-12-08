# Contributing to Wallet Tracker

Thank you for helping! Bug reports, ideas, translations and code are all welcome.

## Privacy first: never share real financial data

- **Never attach real bank statements, backups, Excel exports or screenshots with real amounts** to an issue or pull request. Everything on GitHub is public.
- If your bank's file isn't read correctly, share only its **column names** and two or three **made-up rows** in the same format (same separators, date and number style).

## Reporting a bug

Open an issue with: what you did, what you expected, what happened, your Android version and the app version (Settings → About).

## The project's rules (please keep them)

1. **No tracking, ever.** No analytics, telemetry, crash reporting, ads or remote configuration.
2. **No new network access.** The only internet use is downloading public exchange-rate files and, for crypto accounts, public coin prices (only through Tor), when the user asks. Anything else must be discussed in an issue first.
3. **No Google Play Services, Firebase or proprietary libraries.** Keep dependencies to AndroidX/Compose and only what is really needed.
4. **The user's data stays on the phone** and must survive updates: any change to the database needs a migration and a test that upgrades real-looking data without losing anything.
5. **Italian and English texts** for every new string (`values/strings.xml` and `values-it/strings.xml`).

## Building and testing

You need JDK 21 and the Android SDK (platform 37).

```
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

The tests run on your computer (Robolectric) and also render every main screen to `app/build/screenshots/`, so UI changes can be reviewed as images. Please add a test for new features.

Code is Kotlin with Jetpack Compose (Material 3). Money is always stored as whole cents (`Long`).

## Translations

Copy `app/src/main/res/values/strings.xml` to `values-<language>/strings.xml` (for example `values-pt`), translate the texts, and add the language to `res/xml/locales_config.xml`. Keep placeholders like `%1$s` and `%1$d` as they are.

## Bank formats

The import reads CSV/Excel tables (guessing the columns) and the standard OFX, QIF, CAMT.053 and MT940 formats. To improve the guessing for your language or bank, see `TableImport.kt` (column names) and `ImportPlanner.kt` (transfer words, category keywords), and add a test with made-up data to `StatementParseTest.kt`.

## License

By contributing you agree that your contribution is released under the project's license, the GNU General Public License v3.0.
