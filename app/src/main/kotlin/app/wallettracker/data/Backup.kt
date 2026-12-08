package app.wallettracker.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Backup file format: one JSON file with every account, category, entry,
 * recurring item, budget and exchange rate. The user saves it wherever they like.
 * Nothing is sent anywhere. Version 1 files (before currencies/recurring) still import.
 */
object Backup {
    private const val FORMAT = "wallettracker-backup"
    private const val VERSION = 9 // 9 = crypto holdings, 3 = sub-categories, 4 = their emoji and colour, 5 = bank import, 6 = savings goals, 7 = places, 8 = cities, trips, bills divided into categories

    fun export(data: AppData): String {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", VERSION)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("mainCurrency", data.mainCurrency)
        root.put("accounts", JSONArray().apply {
            data.accounts.forEach { a ->
                put(JSONObject().apply {
                    put("id", a.id); put("name", a.name); put("currency", a.currency); put("type", a.type.name)
                    put("startBalance", a.startBalance); put("color", a.color); put("sort", a.sort); put("archived", a.archived)
                    put("balanceDate", a.balanceDate); put("foreignFeePct", a.foreignFeePct)
                })
            }
        })
        root.put("categories", JSONArray().apply {
            data.categories.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id); put("kind", c.kind.name); put("key", c.key ?: JSONObject.NULL); put("name", c.name)
                    put("icon", c.icon); put("color", c.color); put("sort", c.sort); put("archived", c.archived); put("names", namesJson(c.names))
                })
            }
        })
        root.put("subcategories", JSONArray().apply {
            data.subcategories.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id); put("categoryId", s.categoryId); put("name", s.name); put("sort", s.sort)
                    put("emoji", s.emoji); put("color", s.color ?: JSONObject.NULL); put("icon", s.icon); put("names", namesJson(s.names))
                })
            }
        })
        root.put("transactions", JSONArray().apply {
            data.transactions.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id); put("kind", t.kind.name); put("date", t.date); put("amount", t.amount)
                    put("categoryId", t.categoryId ?: JSONObject.NULL)
                    put("accountId", t.accountId ?: JSONObject.NULL)
                    put("toAccountId", t.toAccountId ?: JSONObject.NULL)
                    put("amountIn", t.amountIn ?: JSONObject.NULL)
                    put("recurringId", t.recurringId ?: JSONObject.NULL)
                    put("subcategoryId", t.subcategoryId ?: JSONObject.NULL)
                    put("importRef", t.importRef ?: JSONObject.NULL)
                    put("place", t.place)
                    put("linkedTo", t.linkedTo ?: JSONObject.NULL); put("link", t.link?.name ?: JSONObject.NULL); put("viaId", t.viaId ?: JSONObject.NULL)
                    put("debtId", t.debtId ?: JSONObject.NULL)
                    put("fee", t.fee); put("note", t.note); put("createdAt", t.createdAt)
                    put("splits", JSONArray().apply {
                        t.splits.forEach { s -> put(JSONObject().apply { put("accountId", s.accountId); put("amount", s.amount) }) }
                    })
                    put("city", t.city); put("country", t.country); put("online", t.online); put("tripId", t.tripId ?: JSONObject.NULL)
                    if (t.hasParts) put("parts", JSONArray().apply {
                        t.parts.forEach { p ->
                            put(JSONObject().apply { put("categoryId", p.categoryId); put("subcategoryId", p.subcategoryId ?: JSONObject.NULL); put("amount", p.amount) })
                        }
                    })
                })
            }
        })
        root.put("trips", JSONArray().apply {
            data.trips.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id); put("name", t.name); put("startDate", t.startDate); put("endDate", t.endDate); put("city", t.city)
                    put("country", t.country); put("currency", t.currency); put("budget", t.budget); put("note", t.note); put("createdAt", t.createdAt)
                    put("limits", JSONObject().apply { t.limits.forEach { (k, v) -> put(k.toString(), v) } })
                })
            }
        })
        root.put("holdings", JSONArray().apply {
            data.holdings.forEach { h ->
                put(JSONObject().apply {
                    put("accountId", h.accountId); put("symbol", h.symbol); put("amount", h.amount)
                    h.priceEur?.let { put("priceEur", it) }; put("pricedAt", h.pricedAt); h.priceSource?.let { put("priceSource", it) }
                })
            }
        })
        root.put("cityPins", JSONArray().apply {
            data.cityPins.forEach { p -> put(JSONObject().apply { put("city", p.city); put("country", p.country); put("lat", p.lat); put("lon", p.lon) }) }
        })
        root.put("recurring", JSONArray().apply {
            data.recurring.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id); put("kind", r.kind.name); put("amount", r.amount)
                    put("categoryId", r.categoryId ?: JSONObject.NULL); put("accountId", r.accountId ?: JSONObject.NULL)
                    put("toAccountId", r.toAccountId ?: JSONObject.NULL); put("fee", r.fee); put("note", r.note)
                    put("frequency", r.frequency.name); put("startDate", r.startDate); put("nextDate", r.nextDate); put("active", r.active)
                    put("subcategoryId", r.subcategoryId ?: JSONObject.NULL)
                })
            }
        })
        root.put("budgets", JSONArray().apply {
            data.budgets.forEach { b ->
                put(JSONObject().apply {
                    put("categoryId", b.categoryId ?: JSONObject.NULL); put("amount", b.amount)
                    put("subcategoryId", b.subcategoryId ?: JSONObject.NULL)
                })
            }
        })
        root.put("importRules", JSONArray().apply {
            data.importRules.forEach { r ->
                put(JSONObject().apply {
                    put("key", r.key); put("kind", r.kind.name)
                    put("categoryId", r.categoryId ?: JSONObject.NULL); put("subcategoryId", r.subcategoryId ?: JSONObject.NULL)
                })
            }
        })
        root.put("inbox", JSONArray().apply {
            data.inbox.forEach { i ->
                put(JSONObject().apply {
                    put("id", i.id); put("type", i.type.name); put("createdAt", i.createdAt); put("accountId", i.accountId ?: JSONObject.NULL)
                    put("date", i.date); put("amount", i.amount); put("description", i.description); put("kind", i.kind.name)
                    put("categoryId", i.categoryId ?: JSONObject.NULL); put("subcategoryId", i.subcategoryId ?: JSONObject.NULL)
                    put("counterAccountId", i.counterAccountId ?: JSONObject.NULL); put("fee", i.fee)
                    put("importRef", i.importRef ?: JSONObject.NULL); put("duplicateOf", i.duplicateOf ?: JSONObject.NULL)
                    put("expected", i.expected); put("resolved", i.resolved)
                })
            }
        })
        root.put("rates", JSONArray().apply {
            data.rates.values.forEach { r -> put(JSONObject().apply { put("currency", r.currency); put("perMain", r.perMain); put("updatedAt", r.updatedAt) }) }
        })
        root.put("people", JSONArray().apply {
            data.people.forEach { p -> put(JSONObject().apply { put("id", p.id); put("name", p.name); put("phone", p.phone); put("email", p.email); put("note", p.note); put("createdAt", p.createdAt) }) }
        })
        root.put("debts", JSONArray().apply {
            data.debts.forEach { d ->
                put(JSONObject().apply {
                    put("id", d.id); put("personId", d.personId); put("direction", d.direction.name); put("amount", d.amount); put("currency", d.currency)
                    put("note", d.note); put("dueDate", d.dueDate ?: JSONObject.NULL); put("originTxnId", d.originTxnId ?: JSONObject.NULL)
                    put("createdAt", d.createdAt); put("closed", d.closed)
                })
            }
        })
        root.put("platforms", JSONArray().apply {
            data.platforms.forEach { p -> put(JSONObject().apply { put("id", p.id); put("name", p.name); put("sort", p.sort) }) }
        })
        root.put("goals", JSONArray().apply {
            data.goals.forEach { g ->
                put(JSONObject().apply {
                    put("id", g.id); put("name", g.name); put("target", g.target); put("currency", g.currency); put("saved", g.saved)
                    put("accountId", g.accountId ?: JSONObject.NULL); put("deadline", g.deadline ?: JSONObject.NULL)
                    put("color", g.color); put("sort", g.sort); put("createdAt", g.createdAt)
                })
            }
        })
        return root.toString(1)
    }

    /** Parses and checks a backup. Throws IllegalArgumentException with a short reason if it's not valid. */
    fun import(text: String): AppData {
        val root = try { JSONObject(text) } catch (e: Exception) { throw IllegalArgumentException("not a backup file") }
        require(root.optString("format") == FORMAT) { "not a Wallet Tracker backup" }
        require(root.optInt("version") in 1..VERSION) { "backup made by a newer app version" }

        val accounts = root.getJSONArray("accounts").objects().map { o ->
            Account(
                id = o.getLong("id"), name = o.getString("name"), currency = o.optString("currency", "EUR"),
                startBalance = o.optLong("startBalance"), color = o.getInt("color"), sort = o.optInt("sort"),
                archived = o.optBoolean("archived"),
                type = runCatching { AccountType.valueOf(o.optString("type", "BANK")) }.getOrDefault(AccountType.BANK),
                balanceDate = o.optLong("balanceDate"), foreignFeePct = o.optDouble("foreignFeePct", 0.0),
            )
        }
        val categories = root.getJSONArray("categories").objects().map { o ->
            Category(
                id = o.getLong("id"), kind = CategoryKind.valueOf(o.getString("kind")),
                key = if (o.isNull("key")) null else o.getString("key"), name = o.optString("name"),
                icon = o.getString("icon"), color = o.getInt("color"), sort = o.optInt("sort"), archived = o.optBoolean("archived"),
                names = namesOf(o.optJSONObject("names")),
            )
        }
        val accountIds = accounts.map { it.id }.toSet()
        val categoryIds = categories.map { it.id }.toSet()
        val subcategories = root.optJSONArray("subcategories")?.objects()?.map { o ->
            Subcategory(
                o.getLong("id"), o.getLong("categoryId"), o.getString("name"), o.optInt("sort"),
                emoji = o.optString("emoji", ""), color = if (!o.has("color") || o.isNull("color")) null else o.getInt("color"),
                icon = o.optString("icon", ""), names = namesOf(o.optJSONObject("names")),
            )
        }?.filter { it.categoryId in categoryIds } ?: emptyList()
        val subIds = subcategories.map { it.id }.toSet()
        fun sub(id: Long?) = id?.takeIf { it in subIds } // a missing sub-category just becomes "none"
        val txns = root.getJSONArray("transactions").objects().map { o ->
            val t = Txn(
                id = o.getLong("id"), kind = TxKind.valueOf(o.getString("kind")), date = o.getLong("date"),
                amount = o.getLong("amount"), categoryId = o.longOrNull("categoryId"), accountId = o.longOrNull("accountId"),
                toAccountId = o.longOrNull("toAccountId"), amountIn = o.longOrNull("amountIn"), fee = o.optLong("fee"),
                note = o.optString("note"), createdAt = o.optLong("createdAt"),
                splits = o.optJSONArray("splits")?.objects()?.map { s -> SplitPart(s.getLong("accountId"), s.getLong("amount")) } ?: emptyList(),
                recurringId = o.longOrNull("recurringId"),
                subcategoryId = sub(o.longOrNull("subcategoryId")),
                importRef = if (!o.has("importRef") || o.isNull("importRef")) null else o.getString("importRef"),
                place = o.optString("place", ""),
                linkedTo = o.longOrNull("linkedTo"),
                link = if (!o.has("link") || o.isNull("link")) null else runCatching { LinkKind.valueOf(o.getString("link")) }.getOrNull(),
                viaId = o.longOrNull("viaId"),
                debtId = o.longOrNull("debtId"),
                city = o.optString("city", ""), country = o.optString("country", ""), online = o.optBoolean("online"),
                tripId = o.longOrNull("tripId"),
                parts = o.optJSONArray("parts")?.objects()?.mapNotNull { p ->
                    p.getLong("categoryId").takeIf { it in categoryIds }?.let { CatPart(it, sub(p.longOrNull("subcategoryId")), p.getLong("amount")) }
                }?.takeIf { it.size > 1 } ?: emptyList(),
            )
            val refs = listOfNotNull(t.accountId, t.toAccountId) + t.splits.map { it.accountId }
            require(refs.all { it in accountIds }) { "an entry points to a missing account" }
            require(t.categoryId == null || t.categoryId in categoryIds) { "an entry points to a missing category" }
            t
        }
        val recurring = root.optJSONArray("recurring")?.objects()?.map { o ->
            Recurring(
                id = o.getLong("id"), kind = TxKind.valueOf(o.getString("kind")), amount = o.getLong("amount"),
                categoryId = o.longOrNull("categoryId"), accountId = o.longOrNull("accountId"), toAccountId = o.longOrNull("toAccountId"),
                fee = o.optLong("fee"), note = o.optString("note"), frequency = Frequency.valueOf(o.getString("frequency")),
                startDate = o.getLong("startDate"), nextDate = o.getLong("nextDate"), active = o.optBoolean("active", true),
                subcategoryId = sub(o.longOrNull("subcategoryId")),
            )
        } ?: emptyList()
        val budgets = root.optJSONArray("budgets")?.objects()?.map { o -> Budget(o.longOrNull("categoryId"), o.getLong("amount"), o.longOrNull("subcategoryId")) }
            ?.filter { it.subcategoryId == null || it.subcategoryId in subIds }
            ?.filter { it.categoryId == null || it.categoryId in categoryIds } ?: emptyList()
        // A rate of 0 or less, or not a number, is left out (that currency simply has no rate); the rest restores normally.
        val rates = root.optJSONArray("rates")?.objects()?.mapNotNull { o ->
            val c = o.getString("currency")
            val perMain = o.optDouble("perMain", Double.NaN).takeIf(::usableRate) ?: return@mapNotNull null
            c to Rate(c, perMain, o.optLong("updatedAt"))
        }?.toMap() ?: emptyMap()
        val main = root.optString("mainCurrency", accounts.firstOrNull()?.currency ?: "EUR")
        val rules = root.optJSONArray("importRules")?.objects()?.mapNotNull { o ->
            val kind = runCatching { TxKind.valueOf(o.getString("kind")) }.getOrNull() ?: return@mapNotNull null
            ImportRule(o.getString("key"), kind, o.longOrNull("categoryId")?.takeIf { it in categoryIds }, sub(o.longOrNull("subcategoryId")))
        } ?: emptyList()
        val inbox = root.optJSONArray("inbox")?.objects()?.mapNotNull { o ->
            val type = runCatching { InboxType.valueOf(o.getString("type")) }.getOrNull() ?: return@mapNotNull null
            InboxItem(
                id = o.getLong("id"), type = type, createdAt = o.optLong("createdAt"), accountId = o.longOrNull("accountId")?.takeIf { it in accountIds },
                date = o.optLong("date"), amount = o.optLong("amount"), description = o.optString("description"),
                kind = runCatching { TxKind.valueOf(o.optString("kind")) }.getOrDefault(TxKind.EXPENSE),
                categoryId = o.longOrNull("categoryId")?.takeIf { it in categoryIds }, subcategoryId = sub(o.longOrNull("subcategoryId")),
                counterAccountId = o.longOrNull("counterAccountId")?.takeIf { it in accountIds }, fee = o.optLong("fee"),
                importRef = if (!o.has("importRef") || o.isNull("importRef")) null else o.getString("importRef"),
                duplicateOf = o.longOrNull("duplicateOf"), expected = o.optLong("expected"), resolved = o.optBoolean("resolved"),
            )
        } ?: emptyList()
        val platforms = root.optJSONArray("platforms")?.objects()?.map { o -> Platform(o.getLong("id"), o.getString("name"), o.optInt("sort")) } ?: emptyList()
        val platformIds = platforms.map { it.id }.toSet()
        val people = root.optJSONArray("people")?.objects()?.map { o ->
            Person(o.getLong("id"), o.getString("name"), o.optString("phone"), o.optString("email"), o.optString("note"), o.optLong("createdAt"))
        } ?: emptyList()
        val personIds = people.map { it.id }.toSet()
        val debts = root.optJSONArray("debts")?.objects()?.mapNotNull { o ->
            val dir = runCatching { DebtDirection.valueOf(o.getString("direction")) }.getOrNull() ?: return@mapNotNull null
            Debt(
                o.getLong("id"), o.getLong("personId"), dir, o.getLong("amount"), o.optString("currency", main), o.optString("note"),
                o.longOrNull("dueDate"), o.longOrNull("originTxnId"), o.optLong("createdAt"), o.optBoolean("closed"),
            )
        }?.filter { it.personId in personIds } ?: emptyList()
        val debtIds = debts.map { it.id }.toSet()
        val txnIds = txns.map { it.id }.toSet()
        val goals = root.optJSONArray("goals")?.objects()?.map { o ->
            Goal(
                id = o.getLong("id"), name = o.getString("name"), target = o.getLong("target"), currency = o.optString("currency", main),
                saved = o.optLong("saved"), accountId = o.longOrNull("accountId")?.takeIf { it in accountIds },
                deadline = o.longOrNull("deadline"), color = o.getInt("color"), sort = o.optInt("sort"), createdAt = o.optLong("createdAt"),
            )
        } ?: emptyList()
        val trips = root.optJSONArray("trips")?.objects()?.map { o ->
            val lim = o.optJSONObject("limits")
            Trip(
                id = o.getLong("id"), name = o.getString("name"), startDate = o.getLong("startDate"), endDate = o.getLong("endDate"),
                city = o.optString("city"), country = o.optString("country"), currency = o.optString("currency", main),
                budget = o.optLong("budget"), note = o.optString("note"), createdAt = o.optLong("createdAt"),
                limits = lim?.keys()?.asSequence()?.mapNotNull { k -> k.toLongOrNull()?.takeIf { it in categoryIds }?.let { it to lim.getLong(k) } }?.toMap() ?: emptyMap(),
            )
        } ?: emptyList()
        val tripIds = trips.map { it.id }.toSet()
        val pins = root.optJSONArray("cityPins")?.objects()?.map { o -> CityPin(o.getString("city"), o.optString("country"), o.getDouble("lat"), o.getDouble("lon")) } ?: emptyList()
        return AppData(
            accounts, categories, txns, main, rates, budgets, recurring, loaded = true,
            subcategories = subcategories, importRules = rules, inbox = inbox, goals = goals, platforms = platforms, people = people, debts = debts,
            trips = trips, cityPins = pins,
            holdings = root.optJSONArray("holdings")?.objects()?.mapNotNull { o ->
                val accountId = o.getLong("accountId")
                if (accounts.none { it.id == accountId && it.isCrypto }) return@mapNotNull null
                Holding(
                    accountId = accountId, symbol = o.getString("symbol"),
                    amount = o.getString("amount").takeIf { it.toBigDecimalOrNull() != null } ?: return@mapNotNull null,
                    priceEur = o.optString("priceEur").takeIf { it.toBigDecimalOrNull() != null },
                    pricedAt = o.optLong("pricedAt"), priceSource = if (o.has("priceSource")) o.getString("priceSource") else null,
                )
            }?.distinctBy { it.accountId to it.symbol } ?: emptyList(),
        ).let { d ->
            // A link, platform or trip pointing to something not in the file is simply dropped.
            d.copy(transactions = d.transactions.map { t ->
                t.copy(
                    linkedTo = t.linkedTo?.takeIf { it in txnIds }, link = t.link?.takeIf { t.linkedTo in txnIds },
                    viaId = t.viaId?.takeIf { it in platformIds }, debtId = t.debtId?.takeIf { it in debtIds },
                    tripId = t.tripId?.takeIf { it in tripIds },
                )
            })
        }
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
    private fun namesJson(m: Map<String, String>) = JSONObject().apply { m.forEach { (k, v) -> put(k, v) } }
    private fun namesOf(o: JSONObject?): Map<String, String> = o?.keys()?.asSequence()?.associateWith { o.getString(it) } ?: emptyMap()
    private fun JSONObject.longOrNull(name: String): Long? = if (!has(name) || isNull(name)) null else getLong(name)
}
