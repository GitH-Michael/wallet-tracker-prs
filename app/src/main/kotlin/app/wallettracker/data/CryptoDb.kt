package app.wallettracker.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase

// Crypto wallets in the database (schema versions 9 and 10): two account columns and the holdings table.

/** Version 9: crypto wallet accounts (chain, watch key) and what each wallet holds. */
internal fun upgradeToV9(db: SQLiteDatabase) {
    db.execSQL("ALTER TABLE accounts ADD COLUMN chain TEXT")
    db.execSQL("ALTER TABLE accounts ADD COLUMN watch_key TEXT NOT NULL DEFAULT ''")
    db.execSQL(
        """CREATE TABLE holdings(id INTEGER PRIMARY KEY AUTOINCREMENT,
            account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
            symbol TEXT NOT NULL, name TEXT NOT NULL DEFAULT '', contract TEXT, amount TEXT NOT NULL,
            price_eur TEXT, refreshed_at INTEGER NOT NULL DEFAULT 0)"""
    )
}

/** Version 10: each holding keeps who gave its price, so the CoinGecko credit shows after a restart too. */
internal fun upgradeToV10(db: SQLiteDatabase) {
    db.execSQL("ALTER TABLE holdings ADD COLUMN price_source TEXT")
}

internal fun loadHoldings(db: SQLiteDatabase): List<Holding> =
    db.rawQuery("SELECT account_id,symbol,name,contract,amount,price_eur,refreshed_at,price_source FROM holdings ORDER BY account_id,id", null).use { c ->
        buildList {
            while (c.moveToNext()) add(
                Holding(
                    accountId = c.getLong(0), symbol = c.getString(1), name = c.getString(2),
                    contract = if (c.isNull(3)) null else c.getString(3), amount = c.getString(4),
                    priceEur = if (c.isNull(5)) null else c.getString(5), refreshedAt = c.getLong(6),
                    priceSource = if (c.isNull(7)) null else PriceProvider.entries.firstOrNull { it.name == c.getString(7) },
                )
            )
        }
    }

/** A wallet's holdings after a successful refresh replace the old ones. */
internal fun replaceHoldingsIn(db: SQLiteDatabase, accountId: Long, list: List<Holding>) {
    db.delete("holdings", "account_id=?", arrayOf(accountId.toString()))
    list.forEach { h ->
        db.insertOrThrow("holdings", null, ContentValues().apply {
            put("account_id", accountId); put("symbol", h.symbol); put("name", h.name); put("contract", h.contract)
            put("amount", h.amount); put("price_eur", h.priceEur); put("refreshed_at", h.refreshedAt)
            put("price_source", h.priceSource?.name)
        })
    }
}

fun WalletDb.replaceHoldings(accountId: Long, list: List<Holding>) = inTransaction { replaceHoldingsIn(it, accountId, list) }
