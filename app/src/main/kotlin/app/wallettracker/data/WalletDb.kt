package app.wallettracker.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * The app's database: a plain SQLite file inside the app's private storage.
 * Bump DB_VERSION and add a step in onUpgrade for every schema change,
 * so existing data is never lost.
 */
class WalletDb(context: Context, name: String? = "wallet.db") : SQLiteOpenHelper(context, name, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        createV1(db)
        upgradeToV2(db)
        upgradeToV3(db) // a new install gets its sub-categories when the default categories are seeded
        upgradeToV4(db)
        upgradeToV5(db)
        upgradeToV6(db)
        upgradeToV7(db)
        upgradeToV8(db)
        upgradeToV9(db)
        HoldingsDb.upgradeToV10(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) upgradeToV2(db)
        if (oldVersion < 3) upgradeToV3(db)
        if (oldVersion < 4) upgradeToV4(db)
        if (oldVersion < 5) upgradeToV5(db)
        if (oldVersion < 6) upgradeToV6(db)
        if (oldVersion < 7) upgradeToV7(db)
        if (oldVersion < 8) {
            upgradeToV8(db)
            fillTranslations(db)
        }
        if (oldVersion < 9) upgradeToV9(db)
        if (oldVersion < 10) HoldingsDb.upgradeToV10(db)
        // A version-3 database already has the sub-categories: just give the built-in ones their emoji.
        if (oldVersion == 3) fillDefaultEmojis(db)
        // Versions 3–5 already have them: give the built-in ones their icon (category style).
        if (oldVersion in 3..5) fillDefaultIcons(db)
        if (oldVersion < 3) {
            seedSubcategories(db)
            // Tips became Regali › Mance: hide the old "Mance" category, but only if nothing uses it.
            db.execSQL(
                "UPDATE categories SET archived = 1 WHERE key = 'tips' " +
                    "AND id NOT IN (SELECT category_id FROM transactions WHERE category_id IS NOT NULL) " +
                    "AND id NOT IN (SELECT category_id FROM recurring WHERE category_id IS NOT NULL)"
            )
        }
    }

    // ---------- sub-categories ----------

    /** Adds the built-in sub-categories to existing built-in categories that have none yet. */
    fun seedSubcategories(db: SQLiteDatabase) {
        Defaults.subcategories.forEach { (key, names) ->
            val catId = db.rawQuery("SELECT id FROM categories WHERE key = ? ORDER BY id LIMIT 1", arrayOf(key)).use { c ->
                if (c.moveToFirst()) c.getLong(0) else null
            } ?: return@forEach
            val has = db.rawQuery("SELECT COUNT(*) FROM subcategories WHERE category_id = ?", arrayOf(catId.toString())).use { c ->
                c.moveToFirst() && c.getLong(0) > 0
            }
            if (!has) names.forEachIndexed { i, s ->
                db.insertOrThrow("subcategories", null, subcategoryValues(Subcategory(categoryId = catId, name = s.name, sort = i, emoji = s.emoji, icon = s.icon, names = s.names)))
            }
        }
    }

    /** Gives built-in sub-categories (matched by category key + name) their emoji, where none is set. */
    private fun fillDefaultEmojis(db: SQLiteDatabase) {
        Defaults.subcategories.forEach { (key, list) ->
            list.forEach { s ->
                db.execSQL(
                    "UPDATE subcategories SET emoji = ? WHERE emoji = '' AND name = ? COLLATE NOCASE " +
                        "AND category_id IN (SELECT id FROM categories WHERE key = ?)",
                    arrayOf(s.emoji, s.name, key),
                )
            }
        }
    }

    /** Gives built-in sub-categories their icon, where none is set. */
    private fun fillDefaultIcons(db: SQLiteDatabase) {
        Defaults.subcategories.forEach { (key, list) ->
            list.forEach { s ->
                db.execSQL(
                    "UPDATE subcategories SET icon = ? WHERE icon = '' AND name = ? COLLATE NOCASE " +
                        "AND category_id IN (SELECT id FROM categories WHERE key = ?)",
                    arrayOf(s.icon, s.name, key),
                )
            }
        }
    }

    /**
     * v8: where each entry was bought; fees/refunds linked to an entry; payment platforms (PayPal, Wise…);
     * names of categories and sub-categories in every app language.
     */
    internal fun upgradeToV8(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE transactions ADD COLUMN place TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE transactions ADD COLUMN linked_to INTEGER")
        db.execSQL("ALTER TABLE transactions ADD COLUMN link_kind TEXT")
        db.execSQL("ALTER TABLE transactions ADD COLUMN via_id INTEGER")
        db.execSQL("ALTER TABLE categories ADD COLUMN names TEXT NOT NULL DEFAULT '{}'")
        db.execSQL("ALTER TABLE subcategories ADD COLUMN names TEXT NOT NULL DEFAULT '{}'")
        db.execSQL("CREATE TABLE platforms(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, sort INTEGER NOT NULL DEFAULT 0)")
        // Credits and debts with people (the app's own address book); entries can repay a debt.
        db.execSQL("ALTER TABLE transactions ADD COLUMN debt_id INTEGER")
        db.execSQL("ALTER TABLE accounts ADD COLUMN foreign_fee REAL NOT NULL DEFAULT 0")
        db.execSQL(
            """CREATE TABLE people(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, phone TEXT NOT NULL DEFAULT '',
                email TEXT NOT NULL DEFAULT '', note TEXT NOT NULL DEFAULT '', created_at INTEGER NOT NULL DEFAULT 0)"""
        )
        db.execSQL(
            """CREATE TABLE debts(id INTEGER PRIMARY KEY AUTOINCREMENT, person_id INTEGER NOT NULL, direction TEXT NOT NULL,
                amount INTEGER NOT NULL, currency TEXT NOT NULL, note TEXT NOT NULL DEFAULT '', due_date INTEGER,
                origin_txn_id INTEGER, created_at INTEGER NOT NULL DEFAULT 0, closed INTEGER NOT NULL DEFAULT 0)"""
        )
    }

    /**
     * v9: city / country / online and trip of each entry, trips, bills divided into categories, and map
     * pins for cities typed by hand. Only adds things: the store stays in `place`.
     */
    internal fun upgradeToV9(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE transactions ADD COLUMN city TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE transactions ADD COLUMN country TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE transactions ADD COLUMN online INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE transactions ADD COLUMN trip_id INTEGER")
        db.execSQL(
            """CREATE TABLE trips(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, start_date INTEGER NOT NULL, end_date INTEGER NOT NULL,
                city TEXT NOT NULL DEFAULT '', country TEXT NOT NULL DEFAULT '', currency TEXT NOT NULL, budget INTEGER NOT NULL DEFAULT 0,
                limits TEXT NOT NULL DEFAULT '{}', note TEXT NOT NULL DEFAULT '', created_at INTEGER NOT NULL DEFAULT 0)"""
        )
        db.execSQL(
            """CREATE TABLE category_parts(id INTEGER PRIMARY KEY AUTOINCREMENT,
                tx_id INTEGER NOT NULL REFERENCES transactions(id) ON DELETE CASCADE,
                category_id INTEGER NOT NULL, subcategory_id INTEGER, amount INTEGER NOT NULL)"""
        )
        db.execSQL("CREATE INDEX idx_catpart_tx ON category_parts(tx_id)")
        db.execSQL("CREATE TABLE city_pins(key TEXT PRIMARY KEY, city TEXT NOT NULL, country TEXT NOT NULL, lat REAL NOT NULL, lon REAL NOT NULL)")
    }

    fun upsertTrip(t: Trip): Long = inTransaction { upsertIn(it, "trips", t.id, tripValues(t)) }

    /** Deletes a trip; its entries stay, just no longer in a trip. */
    fun deleteTrip(id: Long) = inTransaction { db ->
        db.execSQL("UPDATE transactions SET trip_id = NULL WHERE trip_id = ?", arrayOf<Any>(id))
        db.delete("trips", "id=?", arrayOf(id.toString()))
    }

    /** Puts the given entries in [tripId] (null = in no trip). Their fees follow. */
    fun setTrip(ids: Collection<Long>, tripId: Long?) = inTransaction { db ->
        ids.forEach { id ->
            db.execSQL("UPDATE transactions SET trip_id = ? WHERE id = ? OR (linked_to = ? AND link_kind = ?)", arrayOf<Any?>(tripId, id, id, LinkKind.FEE.name))
        }
    }

    /** Gives every entry of [store] that has no city yet this city (or "online"). Returns how many changed. */
    fun setStoreCity(store: String, city: String, country: String, online: Boolean): Int = inTransaction { db ->
        val cv = ContentValues().apply { put("city", city.trim()); put("country", country); put("online", if (online) 1 else 0) }
        db.update("transactions", cv, "place = ? COLLATE NOCASE AND city = '' AND online = 0", arrayOf(store.trim()))
    }

    fun upsertCityPin(p: CityPin) = writableDatabase.insertWithOnConflict("city_pins", null, pinValues(p), SQLiteDatabase.CONFLICT_REPLACE)

    private fun tripValues(t: Trip) = ContentValues().apply {
        put("name", t.name.trim()); put("start_date", t.startDate); put("end_date", t.endDate); put("city", t.city.trim()); put("country", t.country)
        put("currency", t.currency); put("budget", t.budget); put("note", t.note.trim())
        put("limits", org.json.JSONObject().apply { t.limits.forEach { (k, v) -> if (v > 0) put(k.toString(), v) } }.toString())
        put("created_at", if (t.createdAt == 0L) System.currentTimeMillis() else t.createdAt)
    }

    private fun pinValues(p: CityPin) = ContentValues().apply {
        put("key", pinKey(p.city, p.country)); put("city", p.city.trim()); put("country", p.country); put("lat", p.lat); put("lon", p.lon)
    }

    private fun limitsOf(s: String?): Map<Long, Long> = runCatching {
        val o = org.json.JSONObject(s ?: "{}")
        o.keys().asSequence().mapNotNull { k -> k.toLongOrNull()?.let { it to o.getLong(k) } }.toMap()
    }.getOrDefault(emptyMap())

    fun upsertPerson(p: Person): Long = inTransaction { upsertIn(it, "people", p.id, personValues(p)) }
    fun upsertDebt(d: Debt): Long = inTransaction { upsertIn(it, "debts", d.id, debtValues(d)) }
    fun deleteDebt(id: Long) = inTransaction { db ->
        db.execSQL("UPDATE transactions SET debt_id = NULL WHERE debt_id = ?", arrayOf<Any>(id))
        db.delete("debts", "id=?", arrayOf(id.toString()))
    }
    /** Deletes a person and their debts (entries that repaid them stay, just unlinked). */
    fun deletePerson(id: Long) = inTransaction { db ->
        db.execSQL("UPDATE transactions SET debt_id = NULL WHERE debt_id IN (SELECT id FROM debts WHERE person_id = ?)", arrayOf<Any>(id))
        db.delete("debts", "person_id=?", arrayOf(id.toString()))
        db.delete("people", "id=?", arrayOf(id.toString()))
    }

    private fun personValues(p: Person) = ContentValues().apply {
        put("name", p.name.trim()); put("phone", p.phone.trim()); put("email", p.email.trim()); put("note", p.note.trim())
        put("created_at", if (p.createdAt == 0L) System.currentTimeMillis() else p.createdAt)
    }
    private fun debtValues(d: Debt) = ContentValues().apply {
        put("person_id", d.personId); put("direction", d.direction.name); put("amount", d.amount); put("currency", d.currency)
        put("note", d.note.trim()); put("due_date", d.dueDate); put("origin_txn_id", d.originTxnId)
        put("created_at", if (d.createdAt == 0L) System.currentTimeMillis() else d.createdAt); put("closed", if (d.closed) 1 else 0)
    }

    /**
     * Gives existing sub-categories (and custom categories) their names in every app language:
     * built-in ones get the hand-written translation, the user's own ones go through the translator.
     */
    internal fun fillTranslations(db: SQLiteDatabase) {
        val builtIn = HashMap<Pair<String, String>, Map<String, String>>()
        Defaults.subcategories.forEach { (key, list) -> list.forEach { s -> builtIn[key to s.name.lowercase()] = s.names } }
        db.rawQuery(
            "SELECT s.id, s.name, c.key FROM subcategories s LEFT JOIN categories c ON c.id = s.category_id WHERE s.names = '{}'", null,
        ).use { c ->
            while (c.moveToNext()) {
                val names = builtIn[(c.getString(2) ?: "") to c.getString(1).lowercase()]
                    ?: app.wallettracker.domain.Translate.namesFor(c.getString(1), app.wallettracker.domain.Translate.IT)
                db.execSQL("UPDATE subcategories SET names = ? WHERE id = ?", arrayOf<Any>(namesJson(names), c.getLong(0)))
            }
        }
        db.rawQuery("SELECT id, name FROM categories WHERE name != '' AND names = '{}'", null).use { c ->
            while (c.moveToNext()) {
                val names = app.wallettracker.domain.Translate.namesFor(c.getString(1), app.wallettracker.domain.Translate.IT)
                db.execSQL("UPDATE categories SET names = ? WHERE id = ?", arrayOf<Any>(namesJson(names), c.getLong(0)))
            }
        }
    }

    fun upsertPlatform(p: Platform): Long = inTransaction { upsertIn(it, "platforms", p.id, ContentValues().apply { put("name", p.name.trim()); put("sort", p.sort) }) }

    /** Deletes a platform; entries paid through it keep their account, just without "through". */
    fun deletePlatform(id: Long) = inTransaction { db ->
        db.execSQL("UPDATE transactions SET via_id = NULL WHERE via_id = ?", arrayOf<Any>(id))
        db.delete("platforms", "id=?", arrayOf(id.toString()))
    }

    /** v7: savings goals. No link to the account table: a goal whose account is gone just counts by hand. */
    internal fun upgradeToV7(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE goals(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                target INTEGER NOT NULL,
                currency TEXT NOT NULL,
                saved INTEGER NOT NULL DEFAULT 0,
                account_id INTEGER,
                deadline INTEGER,
                color INTEGER NOT NULL,
                sort INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL DEFAULT 0
            )"""
        )
    }

    fun upsertGoal(g: Goal): Long = inTransaction { upsertIn(it, "goals", g.id, goalValues(g)) }
    fun deleteGoal(id: Long) = writableDatabase.delete("goals", "id=?", arrayOf(id.toString()))

    private fun goalValues(g: Goal) = ContentValues().apply {
        put("name", g.name); put("target", g.target); put("currency", g.currency); put("saved", g.saved)
        put("account_id", g.accountId); put("deadline", g.deadline); put("color", g.color); put("sort", g.sort)
        put("created_at", if (g.createdAt == 0L) System.currentTimeMillis() else g.createdAt)
    }

    /** v6: sub-categories get an icon in the same style as categories (instead of emoji). */
    internal fun upgradeToV6(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE subcategories ADD COLUMN icon TEXT NOT NULL DEFAULT ''")
    }

    /**
     * v5: bank statement import. Each account's balance date (existing accounts: the day of the
     * upgrade, i.e. the balances the user has today), the bank line id on entries, learned rules,
     * and the "Da gestire" list.
     */
    internal fun upgradeToV5(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE accounts ADD COLUMN balance_date INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE accounts SET balance_date = ${java.time.LocalDate.now().toEpochDay()}")
        db.execSQL("ALTER TABLE transactions ADD COLUMN import_ref TEXT")
        db.execSQL("CREATE INDEX idx_tx_import ON transactions(import_ref)")
        db.execSQL(
            """CREATE TABLE import_rules(
                key TEXT PRIMARY KEY,
                kind TEXT NOT NULL,
                category_id INTEGER,
                subcategory_id INTEGER,
                updated_at INTEGER NOT NULL)"""
        )
        db.execSQL(
            """CREATE TABLE inbox(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                type TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                account_id INTEGER,
                date INTEGER NOT NULL DEFAULT 0,
                amount INTEGER NOT NULL DEFAULT 0,
                description TEXT NOT NULL DEFAULT '',
                kind TEXT NOT NULL DEFAULT 'EXPENSE',
                category_id INTEGER,
                subcategory_id INTEGER,
                counter_account_id INTEGER,
                fee INTEGER NOT NULL DEFAULT 0,
                import_ref TEXT,
                duplicate_of INTEGER,
                expected INTEGER NOT NULL DEFAULT 0,
                resolved INTEGER NOT NULL DEFAULT 0)"""
        )
    }

    // ---------- import rules & inbox ----------

    fun upsertRuleIn(db: SQLiteDatabase, r: ImportRule) {
        db.insertWithOnConflict("import_rules", null, ContentValues().apply {
            put("key", r.key); put("kind", r.kind.name); put("category_id", r.categoryId); put("subcategory_id", r.subcategoryId)
            put("updated_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun insertInboxIn(db: SQLiteDatabase, i: InboxItem): Long = db.insertOrThrow("inbox", null, inboxValues(i))

    fun setInboxResolved(id: Long) = writableDatabase.execSQL("UPDATE inbox SET resolved = 1 WHERE id = ?", arrayOf<Any>(id))
    fun deleteInbox(id: Long) = writableDatabase.delete("inbox", "id = ?", arrayOf(id.toString()))

    /** Moves an account's starting balance (import history, bank correction) without touching anything else. */
    fun shiftStartBalanceIn(db: SQLiteDatabase, accountId: Long, delta: Long, newBalanceDate: Long? = null) {
        db.execSQL("UPDATE accounts SET start_balance = start_balance + ? WHERE id = ?", arrayOf(delta, accountId))
        if (newBalanceDate != null) db.execSQL("UPDATE accounts SET balance_date = ? WHERE id = ?", arrayOf(newBalanceDate, accountId))
    }

    private fun inboxValues(i: InboxItem) = ContentValues().apply {
        put("type", i.type.name); put("created_at", if (i.createdAt == 0L) System.currentTimeMillis() else i.createdAt)
        put("account_id", i.accountId); put("date", i.date); put("amount", i.amount); put("description", i.description)
        put("kind", i.kind.name); put("category_id", i.categoryId); put("subcategory_id", i.subcategoryId)
        put("counter_account_id", i.counterAccountId); put("fee", i.fee); put("import_ref", i.importRef)
        put("duplicate_of", i.duplicateOf); put("expected", i.expected); put("resolved", if (i.resolved) 1 else 0)
    }

    /** v4: an emoji and an optional colour for each sub-category. */
    internal fun upgradeToV4(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE subcategories ADD COLUMN emoji TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE subcategories ADD COLUMN color INTEGER")
    }

    fun upsertSubcategory(s: Subcategory): Long = inTransaction { upsertIn(it, "subcategories", s.id, subcategoryValues(s)) }

    /**
     * Deletes a sub-category. Entries and recurring items that used it move to [toCategoryId] /
     * [toSubcategoryId] (by default: the same category, no sub-category). Its budgets are removed.
     */
    fun deleteSubcategory(id: Long, toCategoryId: Long?, toSubcategoryId: Long?) = inTransaction { db ->
        val args = arrayOf(id.toString())
        listOf("transactions", "recurring", "category_parts").forEach { table ->
            db.update(table, ContentValues().apply {
                if (toCategoryId != null) put("category_id", toCategoryId)
                put("subcategory_id", toSubcategoryId)
            }, "subcategory_id = ?", args)
        }
        db.delete("budgets", "subcategory_id = ?", args)
        db.delete("subcategories", "id = ?", args)
    }

    /** v1: accounts, categories, entries and split parts. */
    internal fun createV1(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE accounts(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                currency TEXT NOT NULL DEFAULT 'EUR',
                start_balance INTEGER NOT NULL DEFAULT 0,
                color INTEGER NOT NULL,
                sort INTEGER NOT NULL DEFAULT 0,
                archived INTEGER NOT NULL DEFAULT 0)"""
        )
        db.execSQL(
            """CREATE TABLE categories(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                kind TEXT NOT NULL,
                key TEXT,
                name TEXT NOT NULL DEFAULT '',
                icon TEXT NOT NULL,
                color INTEGER NOT NULL,
                sort INTEGER NOT NULL DEFAULT 0,
                archived INTEGER NOT NULL DEFAULT 0)"""
        )
        db.execSQL(
            """CREATE TABLE transactions(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                kind TEXT NOT NULL,
                date INTEGER NOT NULL,
                amount INTEGER NOT NULL,
                category_id INTEGER REFERENCES categories(id),
                account_id INTEGER REFERENCES accounts(id),
                to_account_id INTEGER REFERENCES accounts(id),
                amount_in INTEGER,
                fee INTEGER NOT NULL DEFAULT 0,
                note TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL)"""
        )
        db.execSQL("CREATE INDEX idx_tx_date ON transactions(date)")
        db.execSQL(
            """CREATE TABLE split_parts(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                tx_id INTEGER NOT NULL REFERENCES transactions(id) ON DELETE CASCADE,
                account_id INTEGER NOT NULL REFERENCES accounts(id),
                amount INTEGER NOT NULL)"""
        )
        db.execSQL("CREATE INDEX idx_split_tx ON split_parts(tx_id)")
    }

    /** v3: sub-categories. Only adds things, so existing data is untouched. */
    internal fun upgradeToV3(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE subcategories(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                category_id INTEGER NOT NULL REFERENCES categories(id) ON DELETE CASCADE,
                name TEXT NOT NULL,
                sort INTEGER NOT NULL DEFAULT 0)"""
        )
        db.execSQL("ALTER TABLE transactions ADD COLUMN subcategory_id INTEGER")
        db.execSQL("ALTER TABLE recurring ADD COLUMN subcategory_id INTEGER")
        db.execSQL("ALTER TABLE budgets ADD COLUMN subcategory_id INTEGER")
    }

    /** v2: account types, recurring entries, budgets, exchange rates, main currency. */
    internal fun upgradeToV2(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE accounts ADD COLUMN type TEXT NOT NULL DEFAULT 'BANK'")
        db.execSQL("ALTER TABLE transactions ADD COLUMN recurring_id INTEGER")
        db.execSQL("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT NOT NULL)")
        db.execSQL("CREATE TABLE rates(currency TEXT PRIMARY KEY, per_main REAL NOT NULL, updated_at INTEGER NOT NULL)")
        db.execSQL(
            """CREATE TABLE budgets(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                category_id INTEGER REFERENCES categories(id) ON DELETE CASCADE,
                amount INTEGER NOT NULL)"""
        )
        db.execSQL(
            """CREATE TABLE recurring(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                kind TEXT NOT NULL,
                amount INTEGER NOT NULL,
                category_id INTEGER,
                account_id INTEGER,
                to_account_id INTEGER,
                fee INTEGER NOT NULL DEFAULT 0,
                note TEXT NOT NULL DEFAULT '',
                frequency TEXT NOT NULL,
                start_date INTEGER NOT NULL,
                next_date INTEGER NOT NULL,
                active INTEGER NOT NULL DEFAULT 1)"""
        )
    }

    // ---------- reading ----------

    fun loadAll(): AppData {
        val db = readableDatabase
        val accounts = db.rawQuery(
            "SELECT id,name,currency,start_balance,color,sort,archived,type,balance_date,foreign_fee FROM accounts ORDER BY sort,id", null
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    Account(
                        c.getLong(0), c.getString(1), c.getString(2), c.getLong(3), c.getInt(4), c.getInt(5), c.getInt(6) != 0,
                        runCatching { AccountType.valueOf(c.getString(7)) }.getOrDefault(AccountType.BANK),
                        balanceDate = c.getLong(8), foreignFeePct = c.getDouble(9),
                    )
                )
            }
        }
        val categories = db.rawQuery(
            "SELECT id,kind,key,name,icon,color,sort,archived,names FROM categories ORDER BY sort,id", null
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    Category(
                        c.getLong(0), CategoryKind.valueOf(c.getString(1)), c.stringOrNull(2), c.getString(3),
                        c.getString(4), c.getInt(5), c.getInt(6), c.getInt(7) != 0, namesOf(c.getString(8)),
                    )
                )
            }
        }
        val subcategories = db.rawQuery("SELECT id,category_id,name,sort,emoji,color,icon,names FROM subcategories ORDER BY sort,id", null).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    Subcategory(c.getLong(0), c.getLong(1), c.getString(2), c.getInt(3), c.getString(4), if (c.isNull(5)) null else c.getInt(5), c.getString(6), namesOf(c.getString(7)))
                )
            }
        }
        val platforms = db.rawQuery("SELECT id,name,sort FROM platforms ORDER BY sort,id", null).use { c ->
            buildList { while (c.moveToNext()) add(Platform(c.getLong(0), c.getString(1), c.getInt(2))) }
        }
        val people = db.rawQuery("SELECT id,name,phone,email,note,created_at FROM people ORDER BY name COLLATE NOCASE", null).use { c ->
            buildList { while (c.moveToNext()) add(Person(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.getLong(5))) }
        }
        val debts = db.rawQuery("SELECT id,person_id,direction,amount,currency,note,due_date,origin_txn_id,created_at,closed FROM debts ORDER BY id DESC", null).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val dir = runCatching { DebtDirection.valueOf(c.getString(2)) }.getOrNull() ?: continue
                    add(Debt(c.getLong(0), c.getLong(1), dir, c.getLong(3), c.getString(4), c.getString(5), c.longOrNull(6), c.longOrNull(7), c.getLong(8), c.getInt(9) != 0))
                }
            }
        }
        val splits = HashMap<Long, MutableList<SplitPart>>()
        db.rawQuery("SELECT tx_id,account_id,amount FROM split_parts ORDER BY id", null).use { c ->
            while (c.moveToNext()) splits.getOrPut(c.getLong(0)) { mutableListOf() }.add(SplitPart(c.getLong(1), c.getLong(2)))
        }
        val catParts = HashMap<Long, MutableList<CatPart>>()
        db.rawQuery("SELECT tx_id,category_id,subcategory_id,amount FROM category_parts ORDER BY id", null).use { c ->
            while (c.moveToNext()) catParts.getOrPut(c.getLong(0)) { mutableListOf() }.add(CatPart(c.getLong(1), c.longOrNull(2), c.getLong(3)))
        }
        val trips = db.rawQuery("SELECT id,name,start_date,end_date,city,country,currency,budget,limits,note,created_at FROM trips ORDER BY start_date DESC, id DESC", null).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    Trip(
                        id = c.getLong(0), name = c.getString(1), startDate = c.getLong(2), endDate = c.getLong(3), city = c.getString(4),
                        country = c.getString(5), currency = c.getString(6), budget = c.getLong(7), limits = limitsOf(c.getString(8)),
                        note = c.getString(9), createdAt = c.getLong(10),
                    )
                )
            }
        }
        val pins = db.rawQuery("SELECT city,country,lat,lon FROM city_pins", null).use { c ->
            buildList { while (c.moveToNext()) add(CityPin(c.getString(0), c.getString(1), c.getDouble(2), c.getDouble(3))) }
        }
        val txns = db.rawQuery(
            "SELECT id,kind,date,amount,category_id,account_id,to_account_id,amount_in,fee,note,created_at,recurring_id,subcategory_id,import_ref,place,linked_to,link_kind,via_id,debt_id," +
                "city,country,online,trip_id FROM transactions ORDER BY date DESC, created_at DESC, id DESC", null
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    add(
                        Txn(
                            id = id, kind = TxKind.valueOf(c.getString(1)), date = c.getLong(2), amount = c.getLong(3),
                            categoryId = c.longOrNull(4), accountId = c.longOrNull(5), toAccountId = c.longOrNull(6),
                            amountIn = c.longOrNull(7), fee = c.getLong(8), note = c.getString(9), createdAt = c.getLong(10),
                            splits = splits[id] ?: emptyList(), recurringId = c.longOrNull(11), subcategoryId = c.longOrNull(12),
                            importRef = c.stringOrNull(13), place = c.getString(14), linkedTo = c.longOrNull(15), debtId = c.longOrNull(18),
                            link = c.stringOrNull(16)?.let { k -> runCatching { LinkKind.valueOf(k) }.getOrNull() }, viaId = c.longOrNull(17),
                            city = c.getString(19), country = c.getString(20), online = c.getInt(21) != 0, tripId = c.longOrNull(22),
                            parts = catParts[id] ?: emptyList(),
                        )
                    )
                }
            }
        }
        val meta = db.rawQuery("SELECT key,value FROM meta", null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), c.getString(1)) }
        }
        val rates = db.rawQuery("SELECT currency,per_main,updated_at FROM rates", null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), Rate(c.getString(0), c.getDouble(1), c.getLong(2))) }
        }
        val budgets = db.rawQuery("SELECT category_id,amount,subcategory_id FROM budgets ORDER BY id", null).use { c ->
            buildList { while (c.moveToNext()) add(Budget(c.longOrNull(0), c.getLong(1), c.longOrNull(2))) }
        }
        val recurring = db.rawQuery(
            "SELECT id,kind,amount,category_id,account_id,to_account_id,fee,note,frequency,start_date,next_date,active,subcategory_id FROM recurring ORDER BY next_date,id", null
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    Recurring(
                        id = c.getLong(0), kind = TxKind.valueOf(c.getString(1)), amount = c.getLong(2),
                        categoryId = c.longOrNull(3), accountId = c.longOrNull(4), toAccountId = c.longOrNull(5),
                        fee = c.getLong(6), note = c.getString(7), frequency = Frequency.valueOf(c.getString(8)),
                        startDate = c.getLong(9), nextDate = c.getLong(10), active = c.getInt(11) != 0,
                        subcategoryId = c.longOrNull(12),
                    )
                )
            }
        }
        val rules = db.rawQuery("SELECT key,kind,category_id,subcategory_id FROM import_rules", null).use { c ->
            buildList {
                while (c.moveToNext()) add(ImportRule(c.getString(0), runCatching { TxKind.valueOf(c.getString(1)) }.getOrDefault(TxKind.EXPENSE), c.longOrNull(2), c.longOrNull(3)))
            }
        }
        val inbox = db.rawQuery(
            "SELECT id,type,created_at,account_id,date,amount,description,kind,category_id,subcategory_id,counter_account_id,fee,import_ref,duplicate_of,expected,resolved FROM inbox ORDER BY id DESC", null
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val type = runCatching { InboxType.valueOf(c.getString(1)) }.getOrNull() ?: continue
                    add(
                        InboxItem(
                            id = c.getLong(0), type = type, createdAt = c.getLong(2), accountId = c.longOrNull(3), date = c.getLong(4),
                            amount = c.getLong(5), description = c.getString(6), kind = runCatching { TxKind.valueOf(c.getString(7)) }.getOrDefault(TxKind.EXPENSE),
                            categoryId = c.longOrNull(8), subcategoryId = c.longOrNull(9), counterAccountId = c.longOrNull(10), fee = c.getLong(11),
                            importRef = c.stringOrNull(12), duplicateOf = c.longOrNull(13), expected = c.getLong(14), resolved = c.getInt(15) != 0,
                        )
                    )
                }
            }
        }
        val goals = db.rawQuery(
            "SELECT id,name,target,currency,saved,account_id,deadline,color,sort,created_at FROM goals ORDER BY sort,id", null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Goal(
                            id = c.getLong(0), name = c.getString(1), target = c.getLong(2), currency = c.getString(3), saved = c.getLong(4),
                            accountId = c.longOrNull(5), deadline = c.longOrNull(6), color = c.getInt(7), sort = c.getInt(8), createdAt = c.getLong(9),
                        )
                    )
                }
            }
        }
        return AppData(
            accounts, categories, txns,
            mainCurrency = meta["main_currency"] ?: "EUR",
            rates = rates, budgets = budgets, recurring = recurring, loaded = true,
            subcategories = subcategories, importRules = rules, inbox = inbox, goals = goals, platforms = platforms, people = people, debts = debts,
            trips = trips, cityPins = pins, holdings = HoldingsDb.load(db),
        )
    }

    fun isEmpty(): Boolean =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM accounts", null).use { c -> c.moveToFirst() && c.getLong(0) == 0L }

    // ---------- writing (each call is atomic) ----------

    fun upsertAccount(a: Account): Long = inTransaction { upsertAccountIn(it, a) }
    fun upsertCategory(c: Category): Long = inTransaction { upsertCategoryIn(it, c) }
    fun upsertTxn(t: Txn): Long = inTransaction { db ->
        val id = upsertTxnIn(db, t)
        // Its fees always share the purchase's day, account, platform, place and trip (the user's rule).
        if (t.id != 0L) {
            val acc = t.accountId ?: t.splits.maxByOrNull { it.amount }?.accountId
            db.execSQL(
                "UPDATE transactions SET date = ?, account_id = ?, via_id = ?, city = ?, country = ?, online = ?, trip_id = ? WHERE linked_to = ? AND link_kind = ?",
                arrayOf<Any?>(t.date, acc, t.viaId, t.city.trim(), t.country, if (t.online) 1 else 0, t.tripId, id, LinkKind.FEE.name),
            )
        }
        id
    }

    /** Saves a new purchase and its fee (linked to it) together: both, or neither. */
    fun insertWithFee(t: Txn, feeCents: Long): Long = insertWithLinked(t, feeFor(t, feeCents))

    /**
     * Saves a new entry and one entry linked to it (its fee or its refund) together: both, or neither.
     * [child] gets the new entry's id as its link.
     */
    fun insertWithLinked(t: Txn, child: Txn): Long = insertWithLinked(t, listOf(child))

    /** A payment and the entries that belong to it (its fee, its refund…), saved together, each linked to it. */
    fun insertWithLinked(t: Txn, children: List<Txn>): Long = inTransaction { db ->
        val id = upsertTxnIn(db, t)
        val base = if (t.createdAt == 0L) System.currentTimeMillis() else t.createdAt
        children.forEachIndexed { i, child -> upsertTxnIn(db, child.copy(id = 0, linkedTo = id, createdAt = base + 1 + i)) }
        id
    }
    fun upsertRecurring(r: Recurring): Long = inTransaction { upsertRecurringIn(it, r) }

    fun deleteTxn(id: Long) = inTransaction { db ->
        // Its fees go with it (they only exist because of it); its refunds stay, just no longer linked.
        db.execSQL("DELETE FROM split_parts WHERE tx_id IN (SELECT id FROM transactions WHERE linked_to = ? AND link_kind = ?)", arrayOf<Any>(id, LinkKind.FEE.name))
        db.execSQL("DELETE FROM transactions WHERE linked_to = ? AND link_kind = ?", arrayOf<Any>(id, LinkKind.FEE.name))
        db.execSQL("UPDATE transactions SET linked_to = NULL, link_kind = NULL WHERE linked_to = ?", arrayOf<Any>(id))
        db.delete("split_parts", "tx_id=?", arrayOf(id.toString()))
        db.delete("category_parts", "tx_id=?", arrayOf(id.toString()))
        db.delete("transactions", "id=?", arrayOf(id.toString()))
    }

    fun deleteAccount(id: Long) = writableDatabase.delete("accounts", "id=?", arrayOf(id.toString()))
    fun deleteCategory(id: Long) = writableDatabase.delete("categories", "id=?", arrayOf(id.toString()))
    fun deleteRecurring(id: Long) = writableDatabase.delete("recurring", "id=?", arrayOf(id.toString()))

    fun setMeta(key: String, value: String) = writableDatabase.insertWithOnConflict(
        "meta", null, ContentValues().apply { put("key", key); put("value", value) }, SQLiteDatabase.CONFLICT_REPLACE,
    )

    fun setRate(r: Rate) = inTransaction { setRateIn(it, r) }
    fun deleteRate(currency: String) = writableDatabase.delete("rates", "currency=?", arrayOf(currency))

    /** Replaces all budgets. */
    fun setBudgets(list: List<Budget>) = inTransaction { db ->
        db.delete("budgets", null, null)
        list.filter { it.amount > 0 }.forEach { b -> db.insertOrThrow("budgets", null, budgetValues(b)) }
    }

    /** Creates the entries that recurring items owe up to today and moves their next dates. */
    fun postRecurring(entries: List<Txn>, updated: List<Recurring>) = inTransaction { db ->
        entries.forEach { upsertTxnIn(db, it) }
        updated.forEach { upsertRecurringIn(db, it) }
    }

    /** Replaces every table with the given data, keeping ids (used by backup import). */
    fun replaceAll(data: AppData) = inTransaction { db ->
        listOf("holdings", "split_parts", "category_parts", "transactions", "trips", "city_pins", "budgets", "recurring", "rates", "meta", "import_rules", "inbox", "goals", "platforms", "debts", "people", "subcategories", "categories", "accounts").forEach {
            db.delete(it, null, null)
        }
        data.trips.forEach { db.insertOrThrow("trips", null, tripValues(it).apply { put("id", it.id) }) }
        data.cityPins.forEach { db.insertWithOnConflict("city_pins", null, pinValues(it), SQLiteDatabase.CONFLICT_REPLACE) }
        data.goals.forEach { db.insertOrThrow("goals", null, goalValues(it).apply { put("id", it.id) }) }
        data.platforms.forEach { p -> db.insertOrThrow("platforms", null, ContentValues().apply { put("id", p.id); put("name", p.name); put("sort", p.sort) }) }
        data.people.forEach { p -> db.insertOrThrow("people", null, personValues(p).apply { put("id", p.id) }) }
        data.debts.forEach { d -> db.insertOrThrow("debts", null, debtValues(d).apply { put("id", d.id) }) }
        data.importRules.forEach { upsertRuleIn(db, it) }
        data.inbox.forEach { db.insertOrThrow("inbox", null, inboxValues(it).apply { put("id", it.id) }) }
        data.accounts.forEach { db.insertOrThrow("accounts", null, accountValues(it).apply { put("id", it.id) }) }
        data.holdings.forEach { HoldingsDb.insert(db, it) }
        data.categories.forEach { db.insertOrThrow("categories", null, categoryValues(it).apply { put("id", it.id) }) }
        data.subcategories.forEach { db.insertOrThrow("subcategories", null, subcategoryValues(it).apply { put("id", it.id) }) }
        data.transactions.forEach { t ->
            db.insertOrThrow("transactions", null, txnValues(t).apply { put("id", t.id) })
            t.splits.forEach { db.insertOrThrow("split_parts", null, splitValues(t.id, it)) }
            if (t.hasParts) t.parts.forEach { db.insertOrThrow("category_parts", null, partValues(t.id, it)) }
        }
        data.recurring.forEach { db.insertOrThrow("recurring", null, recurringValues(it).apply { put("id", it.id) }) }
        data.budgets.forEach { db.insertOrThrow("budgets", null, budgetValues(it)) }
        data.rates.values.forEach { setRateIn(db, it) }
        db.insertWithOnConflict("meta", null, ContentValues().apply { put("key", "main_currency"); put("value", data.mainCurrency) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** Runs [block] in one database transaction: everything is saved, or nothing. */
    fun <T> inTransaction(block: (SQLiteDatabase) -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val result = block(db)
            db.setTransactionSuccessful()
            return result
        } finally {
            db.endTransaction()
        }
    }

    // ---------- helpers usable inside inTransaction ----------

    fun upsertAccountIn(db: SQLiteDatabase, a: Account): Long = upsertIn(db, "accounts", a.id, accountValues(a))

    fun saveCryptoAccount(a: Account, holdings: List<Holding>): Long = inTransaction { db ->
        val id = upsertAccountIn(db, a)
        HoldingsDb.replaceFor(db, id, holdings)
        id
    }

    fun updateHoldings(holdings: List<Holding>) = inTransaction { db -> holdings.forEach { HoldingsDb.insert(db, it) } }
    fun upsertCategoryIn(db: SQLiteDatabase, c: Category): Long = upsertIn(db, "categories", c.id, categoryValues(c))
    fun upsertRecurringIn(db: SQLiteDatabase, r: Recurring): Long = upsertIn(db, "recurring", r.id, recurringValues(r))

    fun upsertTxnIn(db: SQLiteDatabase, t: Txn): Long {
        val id = upsertIn(db, "transactions", t.id, txnValues(t))
        db.delete("split_parts", "tx_id=?", arrayOf(id.toString()))
        t.splits.forEach { db.insertOrThrow("split_parts", null, splitValues(id, it)) }
        db.delete("category_parts", "tx_id=?", arrayOf(id.toString()))
        if (t.hasParts) t.parts.forEach { db.insertOrThrow("category_parts", null, partValues(id, it)) }
        return id
    }

    fun setRateIn(db: SQLiteDatabase, r: Rate) {
        db.insertWithOnConflict(
            "rates", null,
            ContentValues().apply { put("currency", r.currency); put("per_main", r.perMain); put("updated_at", r.updatedAt) },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    private fun upsertIn(db: SQLiteDatabase, table: String, id: Long, cv: ContentValues): Long =
        if (id <= 0L) db.insertOrThrow(table, null, cv)
        else {
            db.update(table, cv, "id=?", arrayOf(id.toString()))
            id
        }

    private fun accountValues(a: Account) = ContentValues().apply {
        put("name", a.name); put("currency", a.currency); put("start_balance", a.startBalance)
        put("color", a.color); put("sort", a.sort); put("archived", if (a.archived) 1 else 0); put("type", a.type.name)
        put("balance_date", a.balanceDate)
        put("foreign_fee", a.foreignFeePct)
    }

    private fun categoryValues(c: Category) = ContentValues().apply {
        put("kind", c.kind.name); put("key", c.key); put("name", c.name); put("icon", c.icon)
        put("color", c.color); put("sort", c.sort); put("archived", if (c.archived) 1 else 0)
        put("names", namesJson(c.names))
    }

    private fun txnValues(t: Txn) = ContentValues().apply {
        put("kind", t.kind.name); put("date", t.date); put("amount", t.amount)
        put("category_id", t.categoryId); put("account_id", t.accountId); put("to_account_id", t.toAccountId)
        put("amount_in", t.amountIn); put("fee", t.fee); put("note", t.note)
        put("created_at", if (t.createdAt == 0L) System.currentTimeMillis() else t.createdAt)
        put("recurring_id", t.recurringId)
        put("subcategory_id", t.subcategoryId)
        put("import_ref", t.importRef)
        put("place", t.place.trim())
        put("linked_to", t.linkedTo); put("link_kind", t.link?.name); put("via_id", t.viaId); put("debt_id", t.debtId)
        // Online is how it was bought: the city and country stay (a phone plan's country, a cinema's city).
        put("city", t.city.trim()); put("country", t.country); put("online", if (t.online) 1 else 0)
        put("trip_id", t.tripId)
    }

    private fun partValues(txId: Long, p: CatPart) = ContentValues().apply {
        put("tx_id", txId); put("category_id", p.categoryId); put("subcategory_id", p.subcategoryId); put("amount", p.amount)
    }

    private fun subcategoryValues(s: Subcategory) = ContentValues().apply {
        put("category_id", s.categoryId); put("name", s.name); put("sort", s.sort)
        put("emoji", s.emoji); put("color", s.color); put("icon", s.icon)
        put("names", namesJson(s.names))
    }

    private fun splitValues(txId: Long, s: SplitPart) = ContentValues().apply {
        put("tx_id", txId); put("account_id", s.accountId); put("amount", s.amount)
    }

    private fun recurringValues(r: Recurring) = ContentValues().apply {
        put("kind", r.kind.name); put("amount", r.amount); put("category_id", r.categoryId)
        put("account_id", r.accountId); put("to_account_id", r.toAccountId); put("fee", r.fee); put("note", r.note)
        put("frequency", r.frequency.name); put("start_date", r.startDate); put("next_date", r.nextDate)
        put("active", if (r.active) 1 else 0)
        put("subcategory_id", r.subcategoryId)
    }

    private fun budgetValues(b: Budget) = ContentValues().apply {
        put("category_id", b.categoryId); put("amount", b.amount); put("subcategory_id", b.subcategoryId)
    }

    private fun Cursor.longOrNull(i: Int): Long? = if (isNull(i)) null else getLong(i)

    private fun namesJson(m: Map<String, String>): String = org.json.JSONObject().apply { m.forEach { (k, v) -> if (v.isNotBlank()) put(k, v) } }.toString()
    private fun namesOf(s: String?): Map<String, String> = runCatching {
        val o = org.json.JSONObject(s ?: "{}")
        o.keys().asSequence().associateWith { o.getString(it) }
    }.getOrDefault(emptyMap())
    private fun Cursor.stringOrNull(i: Int): String? = if (isNull(i)) null else getString(i)

    companion object {
        const val DB_VERSION = 10

        /** Key of a city on the map: its name without accents or case, and its country. */
        fun pinKey(city: String, country: String): String = Geo.norm(city) + "|" + country

        /** The fee of purchase [t]: same day, account and platform; it counts under "Commissioni". */
        fun feeFor(t: Txn, feeCents: Long, note: String = "") = Txn(
            kind = TxKind.EXPENSE, date = t.date, amount = feeCents,
            accountId = t.accountId ?: t.splits.maxByOrNull { it.amount }?.accountId,
            viaId = t.viaId, link = LinkKind.FEE, note = note,
            city = t.city, country = t.country, online = t.online, tripId = t.tripId,
        )
    }
}
