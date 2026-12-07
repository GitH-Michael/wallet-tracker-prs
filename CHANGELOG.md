# Changelog

## 2.3.2

- **Bigger number pad**: the digits are now by far the biggest keys (larger figures, three wide columns, smaller gaps), like a phone keyboard. Delete and ✓ sit in a narrow column on the right.
- **Date**: "Other day" is now the wide tile, "Today" the small one.
- **Online purchases without a country**: with "Bought online" on, the country box says "Anywhere" and no country is saved, which suits subscriptions and apps that work anywhere. A country can still be picked for an online shop that belongs to one country, and the store remembers it next time. A city typed for an online purchase is kept (e.g. a cinema ticket bought on its site). The country list starts with "Anywhere (no country)".
- Fixed: opening an online purchase saved without a country filled in the last country used, and saving it again added that country.

## 2.3.1

Fixes for exchange rates, contributed by GitH-Michael (pull requests 2–6). Thank you!

- **A currency with no exchange rate yet is left out of totals** instead of being counted as if it were the main currency (100 in another currency no longer adds 100 € to the total). The "≈" line is hidden for it, and the warning on Home now says "Not counted in the total: no exchange rate yet for …". Once the rate is set or updated, everything counts again. The same goes for charts, budgets, credits and debts, trips and the Excel export (those cells stay blank).
- **Changing the main currency to one with no rate** now clears the old rates (they can't be recalculated) instead of keeping them with the wrong meaning, and the confirm message says so.
- A rate of 0 or less is never saved, and a transfer can no longer turn another currency's rate into 0.
- **Restoring a backup** with a damaged exchange rate now skips just that rate instead of failing the whole restore.
- Settling a credit or debt in a currency with no rate leaves the amount empty for you to type, instead of guessing it.

## 2.3.0

- **A new "new entry" page**: everything is built from the same few pieces. The type of entry and the accounts are tiles of the same size (accounts two per row), the category and its sub-category are one field ("Food › Bar") with the description right under it, the date is "Today" or "Other day", and the place is the city with its country box and the store.
- **"More options"**: what's used less often is in one short list that opens from a button under the page. One slim row per option: trip, paid through, fee paid, refund received, bought online, divide into categories, split between accounts, link to another entry, settle a credit or debt. Each row says what's chosen and opens its own small list. What's in use is shown under the button, so nothing set is ever hidden.
- **Fee and refund on the same payment**: both can now be added to a new payment and are saved with it.
- **New trip from an entry**: "New trip" in the trip list makes one on the spot (name and days), without leaving the entry. The trip list is compact and searchable.
- **Link to another entry**: the purchases are shown as in the Entries list, under their day, with a search.
- **Trips moved into Charts**: the bottom bar is now Home, Entries and Charts. Charts shows the trips of the chosen period under the map, with "All trips" and "New trip".
- **Map**: back to the theme's greys, with thin, readable names that keep clear of the pins. New pins in the theme's colour, with a soft glow, bigger where you spent more.
- **Number pad**: bigger digits, no more + / − / 00 keys, and it slides away when closed.
- "Bought online" takes less room, and the edit button next to the payment platforms is gone (they are managed in Settings).

## 2.2.0

- **Amounts in the currency you paid in**: everywhere (lists, Home, credits and debts, the map, Charts, trips) an amount shows in its own currency, with the main-currency equivalent small below. Totals that mix currencies show the main-currency total, with each currency below. The equivalent can be turned off in Settings → Currencies.
- **Political world map**: countries in different colours, borders, states, regions and provinces, and city names that appear as you zoom in. Pins mark the cities where you spent; pins close together join into a numbered group that opens when tapped. Double tap to zoom. Still fully offline.
- **Check against a bank statement**: open a statement and the app compares it with an account. It shows the bank's balance next to the app's, the lines missing in the app (added in one go) and entries the bank doesn't show.
- **The app's own number pad** for amounts: only one decimal separator (the app language's), plus + and − for quick sums.
- **"Bought online" is now a switch**: the city and country stay, e.g. a phone top-up bought online keeps its country, and a cinema ticket bought on its website keeps the cinema's city.
- City suggestions: big cities are found even when the Country box is set to another country. Picking a suggestion closes the list.
- Store suggestions appear from the 3rd character typed, under the field, and close when one is picked.
- Choosing a trip for an entry now opens a sheet of trip cards (the trip of that day comes first).
- Fee or refund: three buttons instead of a small menu.
- Smoother screen transitions, cards that react when pressed, and an animated total on the Home.

## 2.1.0

- **Trips**: a new "Trips" tab. A trip has a city, dates, a budget and limits for each category; its page shows what you spent (in total, per day and per category) and its own list of entries. Trip entries also appear in the main list with a ✈ mark, and a filter hides them.
- **Where you spent**: in a new entry, the city (suggestions from 150,000+ towns, offline), a small Country box that remembers the last one, an "Online" switch for online purchases, and the store name below.
- **World map** in Charts: the cities where you spent, sized by amount; tap one to see its total and open its entries. Full-screen map with zoom. A city the app doesn't know is placed once by tapping the map.
- **One payment, several categories**: divide a receipt among categories and sub-categories; charts and budgets count each part in its own category.
- **Credits paid back**: marking a credit as paid now records the money that came in, on the account you choose. Credits already marked as paid without an entry can be recorded from "Show settled".
- Excel export: new columns for city, country, trip and the parts of a divided payment.
- Guide and tours updated for the new features.
- Backups made with this version can't be opened by older versions.

## 2.0.2

- **A tour for every tab**: Entries, Charts and Settings now have their own quick tour, shown the first time you open them (Settings scrolls by itself to each part). All tours can be replayed from Settings → Guide.
- **Nicer tours**: each step has its own icon, "Step 3 of 8", progress dots, a pointer to the highlighted control, a soft pulse around it, and smooth movement from one control to the next.
- The guide's Charts explanation now matches the screen (the bars show spending over time).
- Screenshots on the project page are now in English.

## 2.0.1 — first public release

- **Quick tour**: the first time you open the Home, a short tour highlights each control and explains what it does. Replay it any time from Settings → Guide.
- **App guide** in Settings: every part of the app explained step by step, with a search ("What do you want to do?") and an "Open" button that takes you to the right screen.
- **Source code** link in Settings → About.

## 2.0.0

Wallet Tracker becomes free and open-source software (GPL-3.0).

- **Bank statements from any bank**: CSV and Excel files with automatic column detection (confirmed once per layout, then remembered), plus OFX/QFX, QIF, CAMT.053 and MT940. Transfers between your own accounts are recognised; already-imported lines are skipped.
- **Privacy**: a first-setup welcome explaining what the app does and doesn't do; Android cloud backup and phone-to-phone transfer disabled for the app's data; the app locks whenever it leaves the screen.
- **Fees** belong to their purchase: locked category "Commissioni", same account, date and platform as the purchase; deleting the purchase deletes its fee.
- **"Fee or refund?"** right in the new-expense screen: saved together with the payment.
- **Filters** with drop-down menus: categories and sub-categories, places, platforms, people, links.
- **Search in Settings**, including the settings inside sub-pages.
- **Home editor**: your real Home panels, moved by dragging, resized (small / normal / large) and hidden.
- General default sub-categories for new users.

## 1.0 – 1.9 — private development

Accounts in any currency, expenses/income/transfers, split payments, categories and sub-categories with Italian/English names, budgets, savings goals, recurring bills and reminders, credits and debts with an address book, places, payment platforms, linked fees and refunds, charts and monthly summary, search, five themes, app lock, backups, Excel export, exchange rates from the ECB and the UN (optionally through Tor).
