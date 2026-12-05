package app.wallettracker.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom

/** The app's named themes. LIME (black and lime) is the default. */
enum class AppTheme { LIME, EMBER, GLASS, NEON, MINIMAL }
enum class BackupFrequency { DAILY, WEEKLY }

/** How often the app fetches exchange rates by itself (checked when the app is opened). */
enum class RatesFrequency(val millis: Long) {
    NEVER(Long.MAX_VALUE),
    DAILY(20L * 3600_000), // a bit under a day, so opening it at a similar time each day still updates
    WEEKLY(7L * 24 * 3600_000),
    MONTHLY(30L * 24 * 3600_000),
}

/**
 * Settings that belong to this phone, not to the money data (so they are not in backups):
 * look, privacy, app lock, automatic backup folder.
 */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _theme = MutableStateFlow(enumOr(sp.getString("app_theme", null), AppTheme.LIME))
    val theme: StateFlow<AppTheme> = _theme.asStateFlow()

    /** When on, the app switches to the light theme (Clean minimal) while the phone is in light mode. */
    private val _followPhone = MutableStateFlow(sp.getBoolean("follow_phone", false))
    val followPhone: StateFlow<Boolean> = _followPhone.asStateFlow()

    fun setFollowPhone(on: Boolean) {
        sp.edit().putBoolean("follow_phone", on).apply()
        _followPhone.value = on
    }

    private val _privacy = MutableStateFlow(sp.getBoolean("privacy", false) || sp.getBoolean("privacy_on_start", false))
    val privacy: StateFlow<Boolean> = _privacy.asStateFlow()

    private val _privacyOnStart = MutableStateFlow(sp.getBoolean("privacy_on_start", false))
    val privacyOnStart: StateFlow<Boolean> = _privacyOnStart.asStateFlow()

    // ----- size of the entries in the Entries tab (1 = normal) -----
    private val _entryScale = MutableStateFlow(sp.getFloat("entry_scale", 1f))
    val entryScale: StateFlow<Float> = _entryScale.asStateFlow()

    fun setEntryScale(v: Float) {
        sp.edit().putFloat("entry_scale", v).apply()
        _entryScale.value = v
    }

    // ----- bank import: which app account each bank file belongs to (remembered) -----
    fun importAccount(source: String): Long? = sp.getLong("import_account_$source", 0L).takeIf { it > 0 }
    fun setImportAccount(source: String, id: Long) = sp.edit().putLong("import_account_$source", id).apply()

    /** The quick tour of the Home was seen (shown once; can be replayed from Settings → Guida). */
    var tourDone: Boolean
        get() = sp.getBoolean("tour_done", false)
        set(v) = sp.edit().putBoolean("tour_done", v).apply()

    /** The tour of a tab ("home", "entries", "charts") was seen. */
    fun tourSeen(id: String): Boolean = if (id == "home") tourDone else sp.getBoolean("tour_done_$id", false)
    fun setTourSeen(id: String) { if (id == "home") tourDone = true else sp.edit().putBoolean("tour_done_$id", true).apply() }
    fun setAllToursSeen(seen: Boolean) {
        sp.edit().putBoolean("tour_done", seen).putBoolean("tour_done_entries", seen).putBoolean("tour_done_charts", seen)
            .putBoolean("tour_done_settings", seen).apply()
    }

    /** The columns the user confirmed for a table layout (key: the layout's short key), as JSON. */
    fun importColumns(layoutKey: String): String? = sp.getString("import_columns_$layoutKey", null)
    fun setImportColumns(layoutKey: String, json: String) = sp.edit().putString("import_columns_$layoutKey", json).apply()

    /** Shop keys the user marked as transfers, with the other account: proposed the same way next time. */
    fun transferRules(): Map<String, Long> = runCatching {
        val o = org.json.JSONObject(sp.getString("import_transfer_rules", "{}")!!)
        o.keys().asSequence().associateWith { o.getLong(it) }
    }.getOrDefault(emptyMap())

    fun addTransferRules(rules: Map<String, Long>) {
        if (rules.isEmpty()) return
        val o = org.json.JSONObject(sp.getString("import_transfer_rules", "{}")!!)
        rules.forEach { (k, v) -> if (k.isNotBlank()) o.put(k, v) }
        sp.edit().putString("import_transfer_rules", o.toString()).apply()
    }

    // ----- automatic exchange rates (online, ECB) -----
    private val _ratesAuto = MutableStateFlow(enumOr(sp.getString("rates_auto", null), RatesFrequency.NEVER))
    val ratesAuto: StateFlow<RatesFrequency> = _ratesAuto.asStateFlow()

    fun setRatesAuto(f: RatesFrequency) {
        sp.edit().putString("rates_auto", f.name).apply()
        _ratesAuto.value = f
    }

    // ----- what each entry row shows (Settings → Data → Entries) -----
    private val _rowTitle = MutableStateFlow(enumOr(sp.getString("row_title", null), RowField.CATEGORY))
    val rowTitle: StateFlow<RowField> = _rowTitle.asStateFlow()
    private val _rowSubtitle = MutableStateFlow(enumOr(sp.getString("row_subtitle", null), RowField.SUBCATEGORY))
    val rowSubtitle: StateFlow<RowField> = _rowSubtitle.asStateFlow()

    // ----- amounts paid in another currency: show the main-currency equivalent small below (Settings → Currencies) -----
    private val _showMain = MutableStateFlow(sp.getBoolean("show_main_equivalent", true))
    val showMainEquivalent: StateFlow<Boolean> = _showMain.asStateFlow()
    fun setShowMainEquivalent(on: Boolean) { sp.edit().putBoolean("show_main_equivalent", on).apply(); _showMain.value = on }

    fun setRowTitle(f: RowField) { sp.edit().putString("row_title", f.name).apply(); _rowTitle.value = f }
    fun setRowSubtitle(f: RowField) { sp.edit().putString("row_subtitle", f.name).apply(); _rowSubtitle.value = f }

    // ----- Home panels: order and hidden ones (Settings → Home) -----
    private fun readHomeOrder(): List<HomeSection> {
        val saved = sp.getString("home_order", null)?.split(",")?.mapNotNull { n -> HomeSection.entries.firstOrNull { it.name == n } }.orEmpty()
        return saved + HomeSection.entries.filter { it !in saved } // panels added in a later version go at the end
    }
    private val _homeOrder = MutableStateFlow(readHomeOrder())
    val homeOrder: StateFlow<List<HomeSection>> = _homeOrder.asStateFlow()
    private val _homeHidden = MutableStateFlow(sp.getString("home_hidden", "")!!.split(",").mapNotNull { n -> HomeSection.entries.firstOrNull { it.name == n } }.toSet())
    val homeHidden: StateFlow<Set<HomeSection>> = _homeHidden.asStateFlow()

    fun setHomeOrder(list: List<HomeSection>) { sp.edit().putString("home_order", list.joinToString(",") { it.name }).apply(); _homeOrder.value = list }
    fun setHomeHidden(set: Set<HomeSection>) { sp.edit().putString("home_hidden", set.joinToString(",") { it.name }).apply(); _homeHidden.value = set }

    /** Size of each Home panel: 0 small, 1 normal (default), 2 large. Saved as "BALANCE:2,RECENT:0". */
    private val _homeSizes = MutableStateFlow(
        sp.getString("home_sizes", "")!!.split(",").mapNotNull { part ->
            val (n, v) = part.split(":").takeIf { it.size == 2 } ?: return@mapNotNull null
            HomeSection.entries.firstOrNull { it.name == n }?.let { s -> v.toIntOrNull()?.coerceIn(0, 2)?.let { s to it } }
        }.toMap()
    )
    val homeSizes: StateFlow<Map<HomeSection, Int>> = _homeSizes.asStateFlow()
    fun setHomeSize(s: HomeSection, size: Int) {
        val m = _homeSizes.value + (s to size.coerceIn(0, 2))
        sp.edit().putString("home_sizes", m.entries.joinToString(",") { "${it.key.name}:${it.value}" }).apply()
        _homeSizes.value = m
    }
    fun resetHome() {
        setHomeOrder(HomeSection.entries.toList()); setHomeHidden(emptySet())
        sp.edit().remove("home_sizes").apply(); _homeSizes.value = emptyMap()
    }

    // ----- "paid in a foreign currency" switch, remembered per account (on while travelling) -----
    fun abroad(accountId: Long): Boolean = sp.getBoolean("abroad_$accountId", false)
    fun setAbroad(accountId: Long, on: Boolean) = sp.edit().putBoolean("abroad_$accountId", on).apply()

    // ----- order of categories / sub-categories -----
    private val _categorySort = MutableStateFlow(enumOr(sp.getString("category_sort", null), CategorySort.MOST_USED))
    val categorySort: StateFlow<CategorySort> = _categorySort.asStateFlow()
    fun setCategorySort(s: CategorySort) { sp.edit().putString("category_sort", s.name).apply(); _categorySort.value = s }

    // ----- alerts when a credit/debt is past its due date -----
    private val _debtAlerts = MutableStateFlow(sp.getBoolean("debt_alerts", true))
    val debtAlerts: StateFlow<Boolean> = _debtAlerts.asStateFlow()
    fun setDebtAlerts(on: Boolean) { sp.edit().putBoolean("debt_alerts", on).apply(); _debtAlerts.value = on }
    var lastDebtAlertDay: Long
        get() = sp.getLong("last_debt_alert_day", 0L)
        set(v) = sp.edit().putLong("last_debt_alert_day", v).apply()

    /** The country chosen last in a new entry (the user doesn't move often): "" = the phone's own country. */
    var lastCountry: String
        get() = sp.getString("last_country", "").orEmpty()
        set(v) = sp.edit().putString("last_country", v).apply()

    /** Download the rates through Tor (the Orbot app), so nobody can see the phone fetched them. */
    private val _ratesViaTor = MutableStateFlow(sp.getBoolean("rates_via_tor", false))
    val ratesViaTor: StateFlow<Boolean> = _ratesViaTor.asStateFlow()

    fun setRatesViaTor(on: Boolean) {
        sp.edit().putBoolean("rates_via_tor", on).apply()
        _ratesViaTor.value = on
    }

    // ----- reminders for recurring entries (a phone notification) -----
    private val _remindersOn = MutableStateFlow(sp.getBoolean("reminders_on", false))
    val remindersOn: StateFlow<Boolean> = _remindersOn.asStateFlow()
    /** 0 = on the day, 1 = the day before. */
    private val _reminderDaysBefore = MutableStateFlow(sp.getInt("reminder_days_before", 0))
    val reminderDaysBefore: StateFlow<Int> = _reminderDaysBefore.asStateFlow()
    /** Time of day, in minutes after midnight (default 9:00). */
    private val _reminderTime = MutableStateFlow(sp.getInt("reminder_time", 9 * 60))
    val reminderTime: StateFlow<Int> = _reminderTime.asStateFlow()

    fun setRemindersOn(on: Boolean) {
        sp.edit().putBoolean("reminders_on", on).apply()
        _remindersOn.value = on
    }

    fun setReminderDaysBefore(d: Int) {
        sp.edit().putInt("reminder_days_before", d).apply()
        _reminderDaysBefore.value = d
    }

    fun setReminderTime(minutes: Int) {
        sp.edit().putInt("reminder_time", minutes).apply()
        _reminderTime.value = minutes
    }

    /** Day (epoch day) of the last reminder shown, so a day never gets two. */
    var lastReminderDay: Long
        get() = sp.getLong("last_reminder_day", 0L)
        set(v) = sp.edit().putLong("last_reminder_day", v).apply()

    private val _lastRatesOnline = MutableStateFlow(sp.getLong("last_rates_online", 0L))
    val lastRatesOnline: StateFlow<Long> = _lastRatesOnline.asStateFlow()

    fun setLastRatesOnline(t: Long) {
        sp.edit().putLong("last_rates_online", t).apply()
        _lastRatesOnline.value = t
    }

    /** Window marked secure: blank card in recent apps (even the live one), no screenshots. On by default. */
    private val _hideInRecents = MutableStateFlow(sp.getBoolean("hide_in_recents", true))
    val hideInRecents: StateFlow<Boolean> = _hideInRecents.asStateFlow()

    fun setHideInRecents(on: Boolean) {
        sp.edit().putBoolean("hide_in_recents", on).apply()
        _hideInRecents.value = on
    }

    private val _onboarded = MutableStateFlow(sp.getBoolean("onboarded", false))
    val onboarded: StateFlow<Boolean> = _onboarded.asStateFlow()

    // ----- app lock -----
    private val _lockEnabled = MutableStateFlow(sp.getString("pin_hash", null) != null)
    val lockEnabled: StateFlow<Boolean> = _lockEnabled.asStateFlow()

    private val _biometric = MutableStateFlow(sp.getBoolean("biometric", false))
    val biometric: StateFlow<Boolean> = _biometric.asStateFlow()

    val pinLength: Int get() = sp.getInt("pin_length", 4)

    // ----- automatic backup -----
    private val _backupUri = MutableStateFlow(sp.getString("backup_uri", null))
    val backupUri: StateFlow<String?> = _backupUri.asStateFlow()

    private val _backupFrequency = MutableStateFlow(enumOr(sp.getString("backup_frequency", null), BackupFrequency.WEEKLY))
    val backupFrequency: StateFlow<BackupFrequency> = _backupFrequency.asStateFlow()

    private val _lastBackup = MutableStateFlow(sp.getLong("last_backup", 0L))
    val lastBackup: StateFlow<Long> = _lastBackup.asStateFlow()

    fun setTheme(theme: AppTheme) {
        sp.edit().putString("app_theme", theme.name).apply()
        _theme.value = theme
    }

    fun setPrivacy(on: Boolean) {
        sp.edit().putBoolean("privacy", on).apply()
        _privacy.value = on
    }

    fun setPrivacyOnStart(on: Boolean) {
        sp.edit().putBoolean("privacy_on_start", on).apply()
        _privacyOnStart.value = on
    }

    fun setOnboarded(done: Boolean) {
        sp.edit().putBoolean("onboarded", done).apply()
        _onboarded.value = done
    }

    /** Stores only a salted hash of the PIN, never the PIN itself. */
    fun setPin(pin: String?) {
        if (pin == null) {
            sp.edit().remove("pin_hash").remove("pin_salt").putBoolean("biometric", false).apply()
            _lockEnabled.value = false
            _biometric.value = false
            return
        }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.toHex()
        sp.edit().putString("pin_salt", salt).putString("pin_hash", hash(salt, pin)).putInt("pin_length", pin.length).apply()
        _lockEnabled.value = true
    }

    fun checkPin(pin: String): Boolean {
        val salt = sp.getString("pin_salt", null) ?: return false
        return sp.getString("pin_hash", null) == hash(salt, pin)
    }

    fun setBiometric(on: Boolean) {
        sp.edit().putBoolean("biometric", on).apply()
        _biometric.value = on
    }

    fun setBackupUri(uri: String?) {
        sp.edit().putString("backup_uri", uri).apply()
        _backupUri.value = uri
    }

    fun setBackupFrequency(f: BackupFrequency) {
        sp.edit().putString("backup_frequency", f.name).apply()
        _backupFrequency.value = f
    }

    fun setLastBackup(time: Long) {
        sp.edit().putLong("last_backup", time).apply()
        _lastBackup.value = time
    }

    private fun hash(salt: String, pin: String): String =
        MessageDigest.getInstance("SHA-256").digest("$salt:$pin".toByteArray()).toHex()

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
        runCatching { enumValueOf<T>(name ?: default.name) }.getOrDefault(default)
}
