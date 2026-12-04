@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.wallettracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Add
import androidx.compose.foundation.layout.fillMaxHeight
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.items
import app.wallettracker.ui.label
import app.wallettracker.ui.allNames
import app.wallettracker.ui.theme.WShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.BorderStroke
import app.wallettracker.ui.CategoryFields
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import app.wallettracker.ui.theme.LocalExtraColors
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Place
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.SuggestionChip
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.wallettracker.domain.Suggest
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wallettracker.R
import app.wallettracker.data.Account
import app.wallettracker.data.Category
import app.wallettracker.data.CategoryKind
import app.wallettracker.data.SplitPart
import app.wallettracker.data.CatPart
import app.wallettracker.ui.PlaceBlock
import app.wallettracker.ui.PlaceValue
import app.wallettracker.ui.CompactCategoryField
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.InputChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.mutableStateListOf
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import app.wallettracker.domain.Money
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.CategoryIcons
import app.wallettracker.ui.ColorDot
import app.wallettracker.ui.Dates
import app.wallettracker.ui.IconBadge
import app.wallettracker.ui.displayName
import app.wallettracker.ui.formatMoney
import app.wallettracker.ui.kindLabel
import app.wallettracker.ui.rateToInput
import java.time.LocalDate

@Composable
fun EditTransactionScreen(
    vm: AppViewModel, txId: Long, initialKind: TxKind?, onClose: () -> Unit,
    /** Opened from an entry's details to add its fee or refund. */
    linkTo: Long? = null, linkKind: app.wallettracker.data.LinkKind? = null,
    /** Opened from "Crediti e debiti" to log the repayment of this debt. */
    repayDebt: Long? = null,
    /** Opened from a trip's own entries: the new entry belongs to that trip. */
    presetTrip: Long? = null,
) {
    val ctx = LocalContext.current
    val data by vm.data.collectAsState()
    val existing = remember(data.loaded) { data.transactions.find { it.id == txId } }

    var initialized by rememberSaveable { mutableStateOf(false) }
    var kind by rememberSaveable { mutableStateOf(initialKind ?: TxKind.EXPENSE) }
    var amountText by rememberSaveable { mutableStateOf("") }
    var categoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var subcategoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var accountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var toAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var split by rememberSaveable { mutableStateOf(false) }
    val splitTexts = remember { mutableStateMapOf<Long, String>() }
    var feeText by rememberSaveable { mutableStateOf("") }
    var receivedText by rememberSaveable { mutableStateOf("") }
    var updateRate by rememberSaveable { mutableStateOf(true) }
    var date by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var note by rememberSaveable { mutableStateOf("") }
    var place by rememberSaveable { mutableStateOf("") } // the store
    var city by rememberSaveable { mutableStateOf("") }
    var country by rememberSaveable { mutableStateOf("") }
    var online by rememberSaveable { mutableStateOf(false) }
    var tripId by rememberSaveable { mutableStateOf<Long?>(null) }
    /** The trip was chosen by hand (or kept from the saved entry): the date no longer changes it. */
    var tripTouched by rememberSaveable { mutableStateOf(false) }
    // A bill divided into categories: the first category is the one chosen above, it gets what's left.
    var catSplit by rememberSaveable { mutableStateOf(false) }
    val partRows = remember { mutableStateListOf<PartRow>() }
    var linkedTo by rememberSaveable { mutableStateOf<Long?>(null) }
    var link by rememberSaveable { mutableStateOf<app.wallettracker.data.LinkKind?>(null) }
    var viaId by rememberSaveable { mutableStateOf<Long?>(null) }
    var pickLink by remember { mutableStateOf(false) }
    var debtId by rememberSaveable { mutableStateOf<Long?>(null) }
    // A new payment can carry its fee or its refund, filled in right here (saved together, linked).
    var extra by rememberSaveable { mutableStateOf<app.wallettracker.data.LinkKind?>(null) }
    var extraText by rememberSaveable { mutableStateOf("") }
    /** False = the fee follows the amount as [extraPct] (tenths of a percent); true = typed by hand. */
    var extraTyped by rememberSaveable { mutableStateOf(false) }
    var extraPct by rememberSaveable { mutableStateOf(10) }
    var refundAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var refundDate by rememberSaveable { mutableStateOf<Long?>(null) } // null = same day as the payment
    var refundNote by rememberSaveable { mutableStateOf("") }
    var pickRefundDate by remember { mutableStateOf(false) }
    // A card with a foreign-payment fee (Settings → Accounts) starts with the fee chosen while travelling:
    // remembered per card, as before (choose "Nessuna" when back home).
    LaunchedEffect(accountId, initialized) {
        val acc = accountId?.let { data.accountById[it] } ?: return@LaunchedEffect
        if (initialized && existing == null && link == null && acc.foreignFeePct > 0 && vm.abroad(acc.id) && extra == null) {
            extra = app.wallettracker.data.LinkKind.FEE
            extraTyped = false
            extraPct = kotlin.math.round(acc.foreignFeePct * 10).toInt()
        }
    }
    var pickDebt by remember { mutableStateOf(false) }

    /** This entry repays [id]: the right kind, what's left as the amount, and (for money coming back) the Refunds category. */
    fun applyDebt(id: Long) {
        val d = data.debts.firstOrNull { it.id == id } ?: return
        debtId = id
        val owesMe = d.direction == app.wallettracker.data.DebtDirection.OWED_TO_ME
        kind = if (owesMe) TxKind.INCOME else TxKind.EXPENSE
        split = false
        amountText = Money.toInput(data.debtRemaining(d))
        if (owesMe) {
            categoryId = data.categories.firstOrNull { it.key == "refunds" && !it.archived }?.id
            subcategoryId = null
            // Money back for a shared purchase also shows under that purchase.
            d.originTxnId?.takeIf { data.txnById.containsKey(it) }?.let { linkedTo = it; link = app.wallettracker.data.LinkKind.REFUND }
        }
        if (note.isBlank()) note = data.personById[d.personId]?.name.orEmpty()
    }

    /** Links this entry to [parentId] as its fee or refund, and fills in the sensible defaults. */
    fun applyLink(parentId: Long, k: app.wallettracker.data.LinkKind) {
        val p = data.txnById[parentId] ?: return
        linkedTo = parentId
        link = k
        accountId = p.accountId ?: p.splits.maxByOrNull { it.amount }?.accountId ?: accountId
        split = false
        subcategoryId = null
        extra = null
        if (k == app.wallettracker.data.LinkKind.FEE) {
            // Locked to the purchase: category "Commissioni", same account, day and platform.
            kind = TxKind.EXPENSE
            categoryId = null
            date = p.date
            viaId = p.viaId
            place = ""
            catSplit = false
            debtId = null
            // The usual case (a card payment abroad): 1% of it, ready; one tap changes it.
            if (amountText.isBlank()) amountText = Money.toInput((p.amount * 10 + 500) / 1000)
        } else {
            kind = TxKind.INCOME
            categoryId = data.categories.firstOrNull { it.key == "refunds" && !it.archived }?.id
        }
    }
    var showErrors by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }

    LaunchedEffect(data.loaded) {
        if (initialized || !data.loaded) return@LaunchedEffect
        val t = existing
        if (t != null) {
            kind = t.kind
            amountText = Money.toInput(t.amount)
            categoryId = t.categoryId
            subcategoryId = t.subcategoryId
            accountId = t.accountId
            toAccountId = t.toAccountId
            split = t.isSplit
            t.splits.forEach { splitTexts[it.accountId] = Money.toInput(it.amount) }
            feeText = Money.toInput(t.fee)
            receivedText = t.amountIn?.let { Money.toInput(it) } ?: ""
            date = t.date
            note = t.note
            place = t.place
            city = t.city
            country = t.country.ifBlank { vm.lastCountry() }
            online = t.online
            tripId = t.tripId
            tripTouched = true
            if (t.hasParts) {
                catSplit = true
                categoryId = t.parts[0].categoryId
                subcategoryId = t.parts[0].subcategoryId
                partRows.clear()
                partRows.addAll(t.parts.drop(1).map { PartRow(it.categoryId, it.subcategoryId, Money.toInput(it.amount)) })
            }
            linkedTo = t.linkedTo
            link = t.link
            viaId = t.viaId
            debtId = t.debtId
        } else {
            // New entry: start from the account used most recently.
            accountId = data.transactions.firstOrNull { it.accountId != null }?.accountId
                ?.takeIf { id -> data.activeAccounts.any { it.id == id } }
                ?: data.activeAccounts.firstOrNull()?.id
            country = vm.lastCountry()
            // During a trip, a new entry belongs to it (one tap removes it).
            if (presetTrip != null && data.tripById.containsKey(presetTrip)) { tripId = presetTrip; tripTouched = true }
            else tripId = data.tripOn(date)?.id
        }
        if (existing == null && linkTo != null && linkKind != null) applyLink(linkTo, linkKind)
        if (existing == null && repayDebt != null) applyDebt(repayDebt)
        initialized = true
    }
    // A new entry's trip follows its date (until chosen by hand).
    LaunchedEffect(date, initialized) {
        if (initialized && existing == null && !tripTouched) tripId = data.tripOn(date)?.id
    }

    // Accounts offered: active ones, plus any archived account this entry already uses.
    val accounts = remember(data, existing) {
        val used = setOfNotNull(existing?.accountId, existing?.toAccountId) + (existing?.splits?.map { it.accountId } ?: emptyList())
        data.accounts.filter { !it.archived || it.id in used }
    }
    val categoryKind = if (kind == TxKind.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
    val categories = remember(data, kind, existing) {
        data.categories.filter { it.kind == categoryKind && (!it.archived || it.id == existing?.categoryId) }
    }
    val currency = (accountId ?: splitTexts.keys.firstOrNull())?.let { data.accountById[it]?.currency } ?: data.mainCurrency
    val toCurrency = toAccountId?.let { data.accountById[it]?.currency }
    val crossCurrency = kind == TxKind.TRANSFER && toCurrency != null && toCurrency != currency

    // ----- validation -----
    // Splitting only makes sense for a payment (expense), not for money coming in.
    val splitting = split && kind == TxKind.EXPENSE
    val amount = Money.parse(amountText)
    val parts = if (splitting) {
        splitTexts.mapNotNull { (acc, txt) -> Money.parse(txt)?.takeIf { it > 0 }?.let { SplitPart(acc, it) } }
    } else emptyList()
    val partsSum = parts.sumOf { it.amount }
    // The sub-category is required when the chosen category has any (the user's choice).
    val subsHere = data.subsOf(categoryId)
    // A fee of a purchase: everything but the amount and the note comes from the purchase (locked).
    val feeParent = if (link == app.wallettracker.data.LinkKind.FEE) linkedTo?.let { data.txnById[it] }?.takeIf { it.id != existing?.id } else null
    val isFeeForm = feeParent != null
    // The fee/refund filled in on this screen: only for a new payment that isn't itself linked.
    val showExtras = existing == null && kind == TxKind.EXPENSE && link == null
    val autoFee = ((amount ?: 0L) * extraPct + 500) / 1000
    val extraCents: Long? = if (extra == app.wallettracker.data.LinkKind.FEE && !extraTyped) autoFee else Money.parse(extraText)
    // A bill divided into categories: the rows below, and what's left for the first category.
    val catSplitting = catSplit && kind == TxKind.EXPENSE && !isFeeForm
    val rowAmounts = if (catSplitting) partRows.map { Money.parse(it.text) ?: 0L } else emptyList()
    val firstShare = (amount ?: 0L) - rowAmounts.sum()
    val problem: Int? = when {
        amount == null || amount <= 0 -> R.string.err_amount
        showExtras && extra != null && (extraCents ?: 0L) <= 0L -> R.string.err_extra_amount
        kind != TxKind.TRANSFER && categoryId == null && link != app.wallettracker.data.LinkKind.FEE -> R.string.err_category
        kind != TxKind.TRANSFER && subsHere.isNotEmpty() && subsHere.none { it.id == subcategoryId } -> R.string.subcategory_required
        kind != TxKind.TRANSFER && !splitting && accountId == null -> R.string.err_account
        splitting && parts.size == 1 && partsSum == amount -> R.string.split_one_account
        splitting && parts.size < 2 -> R.string.err_split_two
        splitting && partsSum != amount -> R.string.err_split_sum
        kind == TxKind.TRANSFER && (accountId == null || toAccountId == null) -> R.string.err_transfer_accounts
        kind == TxKind.TRANSFER && accountId == toAccountId -> R.string.err_transfer_same
        crossCurrency && (Money.parse(receivedText) ?: 0L) <= 0L -> R.string.err_received
        catSplitting && partRows.isEmpty() -> R.string.err_parts_none
        catSplitting && partRows.any { it.categoryId == null } -> R.string.err_category
        catSplitting && partRows.any { r -> data.subsOf(r.categoryId).let { s -> s.isNotEmpty() && s.none { it.id == r.subcategoryId } } } -> R.string.subcategory_required
        catSplitting && rowAmounts.any { it <= 0L } -> R.string.err_parts_amount
        catSplitting && firstShare <= 0L -> R.string.err_parts_sum
        else -> null
    }

    fun save() {
        if (problem != null || amount == null) {
            showErrors = true
            return
        }
        val isTransfer = kind == TxKind.TRANSFER
        // A transfer between currencies tells us the real rate: optionally keep it for the totals.
        val received = Money.parse(receivedText)
        if (crossCurrency && updateRate && received != null && received > 0 && toCurrency != null) {
            val implied = received.toDouble() / amount // units of toCurrency per unit of currency
            val main = data.mainCurrency
            when {
                currency == main -> vm.setRate(toCurrency, implied)
                toCurrency == main -> vm.setRate(currency, 1.0 / implied)
                else -> data.fx.perMain(currency)?.takeIf { it > 0.0 }?.let { vm.setRate(toCurrency, it * implied) }
            }
        }
        val base =
            Txn(
                id = existing?.id ?: 0,
                kind = kind,
                date = date,
                amount = amount,
                categoryId = if (isTransfer) null else categoryId,
                subcategoryId = if (isTransfer) null else subcategoryId?.takeIf { s -> subsHere.any { it.id == s } },
                accountId = if (splitting) null else accountId,
                toAccountId = if (isTransfer) toAccountId else null,
                amountIn = if (crossCurrency) Money.parse(receivedText) else null,
                fee = if (isTransfer) Money.parse(feeText) ?: 0L else 0L,
                note = note.trim(),
                createdAt = existing?.createdAt ?: 0L,
                splits = parts,
                // Kept as they were: the bank line it came from (so it's never imported twice) and its recurring entry.
                importRef = existing?.importRef,
                recurringId = existing?.recurringId,
                place = if (isTransfer) "" else place.trim(),
                linkedTo = if (isTransfer) null else linkedTo,
                link = if (isTransfer || linkedTo == null) null else link,
                viaId = if (isTransfer) null else viaId?.takeIf { id -> data.platforms.any { it.id == id } },
                debtId = if (isTransfer) null else debtId?.takeIf { id -> data.debts.any { it.id == id } },
                city = if (isTransfer || online) "" else city.trim(),
                country = if (isTransfer || online || city.isBlank()) "" else country,
                online = !isTransfer && online,
                tripId = tripId?.takeIf { id -> data.tripById.containsKey(id) },
                parts = if (catSplitting && categoryId != null) {
                    val sub = subcategoryId?.takeIf { s -> subsHere.any { it.id == s } }
                    (listOf(CatPart(categoryId!!, sub, firstShare)) + partRows.mapIndexed { i, r -> CatPart(r.categoryId!!, r.subcategoryId, rowAmounts[i]) })
                        .groupBy { it.categoryId to it.subcategoryId }.map { (k, l) -> CatPart(k.first, k.second, l.sumOf { it.amount }) }
                        .takeIf { it.size > 1 } ?: emptyList()
                } else emptyList(),
            )
        // A fee takes everything from its purchase: category "Commissioni", account, day, platform, place, trip.
        val toSave = if (feeParent != null) base.copy(
            kind = TxKind.EXPENSE, categoryId = null, subcategoryId = null, splits = emptyList(), place = "", debtId = null,
            accountId = feeParent.accountId ?: feeParent.splits.maxByOrNull { it.amount }?.accountId ?: accountId,
            date = feeParent.date, viaId = feeParent.viaId, city = feeParent.city, country = feeParent.country,
            online = feeParent.online, tripId = feeParent.tripId, parts = emptyList(),
        ) else base
        if (!toSave.online && toSave.city.isNotBlank()) vm.setLastCountry(toSave.country)
        // The fee or refund filled in on this screen is saved together with the payment, linked to it.
        val cents = extraCents ?: 0L
        val child: Txn? = if (!showExtras || cents <= 0L) null else when (extra) {
            app.wallettracker.data.LinkKind.FEE -> app.wallettracker.data.WalletDb.feeFor(toSave, cents)
            app.wallettracker.data.LinkKind.REFUND -> Txn(
                kind = TxKind.INCOME, date = refundDate ?: toSave.date, amount = cents,
                categoryId = data.categories.firstOrNull { it.key == "refunds" && !it.archived }?.id,
                accountId = refundAccountId?.takeIf { id -> accounts.any { it.id == id } } ?: toSave.accountId ?: toSave.splits.maxByOrNull { it.amount }?.accountId,
                note = refundNote.trim(), link = app.wallettracker.data.LinkKind.REFUND, tripId = toSave.tripId,
            )
            null -> null
        }
        if (child != null) vm.saveTxnWithLinked(toSave, child) else vm.saveTxn(toSave)
        onClose()
    }

    /** "Nessuna / Commissione / Rimborso" in the new payment's dropdown. */
    fun chooseExtra(k: app.wallettracker.data.LinkKind?) {
        extra = k
        val acc = accountId?.let { data.accountById[it] }
        // A card with a foreign-payment fee remembers the choice for its next payments.
        if (acc != null && acc.foreignFeePct > 0) vm.setAbroad(acc.id, k == app.wallettracker.data.LinkKind.FEE)
        when (k) {
            app.wallettracker.data.LinkKind.FEE -> {
                extraTyped = false
                extraPct = acc?.foreignFeePct?.takeIf { it > 0 }?.let { kotlin.math.round(it * 10).toInt() } ?: 10
            }
            app.wallettracker.data.LinkKind.REFUND -> { extraText = ""; extraTyped = true; refundAccountId = accountId; refundDate = null }
            null -> Unit
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close)) }
                },
                title = { Text(stringResource(if (existing != null) R.string.edit_entry else R.string.new_entry)) },
                actions = {
                    if (existing != null) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete))
                        }
                    }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!isFeeForm) SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                TxKind.entries.forEachIndexed { i, k ->
                    SegmentedButton(
                        selected = kind == k,
                        onClick = {
                            kind = k
                            val c = categoryId?.let { data.categoryById[it] }
                            if (c != null && c.kind != (if (k == TxKind.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE)) {
                                categoryId = null
                                subcategoryId = null
                            }
                            if (k != TxKind.EXPENSE) split = false
                        },
                        shape = SegmentedButtonDefaults.itemShape(i, TxKind.entries.size, WShape.segment),
                        icon = {}, // no tick: "Trasferimento interno" needs the room (it wraps onto two lines)
                        modifier = Modifier.height(56.dp), // same height for all three
                    ) { Text(kindLabel(ctx, k), maxLines = 2, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge) }
                }
            }

            AmountInput(amountText, Money.symbol(currency), autoFocus = existing == null) { amountText = it }

            if (feeParent != null) {
                // Category, account, platform and day are the purchase's: shown, not editable.
                FeeLockedCard(data, feeParent)
            } else if (kind != TxKind.TRANSFER) {
                CategoryFields(
                    categories = categories,
                    subcategories = data.subcategories,
                    categoryId = categoryId,
                    subcategoryId = subcategoryId,
                    showErrors = showErrors && link != app.wallettracker.data.LinkKind.FEE,
                    // New ones can be made right here, without losing what's already typed.
                    onCreateCategory = { name, names -> vm.quickAddCategory(name, categoryKind, names) },
                    onCreateSubcategory = { catId, name, emoji, color, names -> vm.quickAddSubcategory(catId, name, emoji, color, names) },
                    data = data,
                ) { c, s ->
                    categoryId = c
                    subcategoryId = s
                }
            }

            // One bill, several categories (e.g. a club: ticket, drinks and food on the same bill).
            if (kind == TxKind.EXPENSE && !isFeeForm) {
                CategorySplitToggle(catSplit) { on -> catSplit = on; if (on && partRows.isEmpty()) partRows.add(PartRow()) }
                AnimatedVisibility(catSplitting) {
                    PartsEditor(data, categories, partRows, firstShare, amount ?: 0L, currency, categoryId, subcategoryId, showErrors)
                }
            }

            if (isFeeForm) {
                // nothing more to choose: see the locked card above
            } else if (kind == TxKind.TRANSFER) {
                FieldLabel(stringResource(R.string.from_account))
                AccountChips(accounts, accountId) { accountId = it }
                FieldLabel(stringResource(R.string.to_account))
                AccountChips(accounts, toAccountId) { toAccountId = it }
                MoneyField(feeText, stringResource(R.string.fee), Money.symbol(currency)) { feeText = it }
                if (crossCurrency) {
                    MoneyField(receivedText, stringResource(R.string.received_amount), Money.symbol(toCurrency)) { receivedText = it }
                    val received = Money.parse(receivedText)
                    if (amount != null && amount > 0 && received != null && received > 0) {
                        val implied = received.toDouble() / amount
                        Text(
                            stringResource(R.string.implied_rate, "1 ${Money.symbol(currency)} = ${rateToInput(implied)} ${Money.symbol(toCurrency)}"),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Row(
                            Modifier.fillMaxWidth().clip(WShape.small).clickable { updateRate = !updateRate },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = updateRate, onCheckedChange = { updateRate = it })
                            Text(stringResource(R.string.use_rate_for_totals), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            } else {
                FieldLabel(stringResource(if (kind == TxKind.INCOME) R.string.to_account else R.string.paid_with))
                AnimatedVisibility(!split) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        accounts.forEach { a ->
                            FilterChip(
                                selected = accountId == a.id,
                                onClick = { accountId = a.id },
                                label = { Text(a.name) },
                                leadingIcon = { ColorDot(Color(a.color)) },
                            )
                        }
                    }
                }
                // Split is a separate switch, clearly different from the accounts above. Payments only.
                if (kind == TxKind.EXPENSE && accounts.size >= 2) {
                    SplitToggle(split) { split = it }
                }
                AnimatedVisibility(splitting) {
                    SplitEditor(accounts, splitTexts, amount ?: 0L, currency)
                }
                // Paid through PayPal, Wise… (the money still comes from the account above).
                PlatformChips(vm, data.platforms, viaId) { viaId = it }
            }

            if (!isFeeForm) {
                FieldLabel(stringResource(R.string.date))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val today = LocalDate.now().toEpochDay()
                    FilterChip(selected = date == today, onClick = { date = today }, label = { Text(stringResource(R.string.today)) })
                    AssistChip(
                        onClick = { pickDate = true },
                        label = { Text(Dates.short(date)) },
                        leadingIcon = { Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(18.dp)) },
                    )
                }
                // The trip it belongs to (set by itself during a trip).
                if (data.trips.isNotEmpty()) TripField(data, tripId) { tripId = it; tripTouched = true }
            }

            // Links: this payment's own fee/refund (filled in here), or this entry belongs to another one,
            // or it repays a credit/debt. Big, clear buttons (the user's choice).
            if (kind != TxKind.TRANSFER) {
                val hasLinkedParent = linkedTo?.let { data.txnById[it] }?.takeIf { it.id != existing?.id } != null && link != null
                val canRepay = debtId == null && data.openDebts.isNotEmpty() && !isFeeForm
                if (showExtras || !hasLinkedParent || canRepay) FieldLabel(stringResource(R.string.links_optional))
                if (showExtras) {
                    val payAcc = accountId?.let { data.accountById[it] }
                    ExtraSection(
                        extra = extra, onChoose = ::chooseExtra,
                        amountText = if (extra == app.wallettracker.data.LinkKind.FEE && !extraTyped) (if (autoFee > 0) Money.toInput(autoFee) else "") else extraText,
                        onAmount = { extraText = it; extraTyped = true },
                        symbol = Money.symbol(currency), purchase = amount ?: 0L, currency = currency,
                        cardPct = payAcc?.foreignFeePct ?: 0.0, chosenPct = if (extraTyped) null else extraPct,
                        onPct = { p -> extraPct = p; extraTyped = false },
                        accounts = accounts, refundAccountId = refundAccountId ?: accountId, onRefundAccount = { refundAccountId = it },
                        refundDate = refundDate ?: date, onPickRefundDate = { pickRefundDate = true },
                        refundNote = refundNote, onRefundNote = { refundNote = it },
                    )
                }
                if (!hasLinkedParent) {
                    ActionCard(Icons.Rounded.Link, stringResource(R.string.link_add_title), stringResource(R.string.link_add_hint)) { pickLink = true }
                } else {
                    LinkSection(data, existing?.id, linkedTo, link, onPick = { pickLink = true }, onClear = { linkedTo = null; link = null }) { cents ->
                        amountText = Money.toInput(cents)
                    }
                }
                if (canRepay) {
                    ActionCard(Icons.Rounded.Handshake, stringResource(R.string.debt_repay_title), stringResource(R.string.debt_repay_hint)) { pickDebt = true }
                }
            }

            // Where: the city (or online) with the country next to it, then the store (the user's design).
            if (kind != TxKind.TRANSFER && !isFeeForm) {
                FieldLabel(stringResource(R.string.place_where))
                PlaceBlock(
                    data, PlaceValue(city, country, online), place, categoryId, subcategoryId,
                    onPlace = { city = it.city; country = it.country; online = it.online },
                    onStore = { place = it },
                    onCountryChosen = { vm.setLastCountry(it) },
                )
            }

            // Description last (the user's choice). From past entries with a similar description,
            // the app suggests category, sub-category and account; one tap applies them.
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.note)) },
                placeholder = { Text(stringResource(R.string.note_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = WShape.field,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            val suggestions = remember(data, kind, note, categoryId, subcategoryId) {
                Suggest.forNote(data, kind, note).filter { !(it.categoryId == categoryId && it.subcategoryId == subcategoryId) }
            }
            AnimatedVisibility(suggestions.isNotEmpty() && !isFeeForm) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.suggestions), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        suggestions.forEach { hit ->
                            val c = data.categoryById[hit.categoryId]
                            val s = hit.subcategoryId?.let { data.subcategoryById[it] }
                            SuggestionChip(
                                onClick = {
                                    note = hit.note
                                    categoryId = hit.categoryId
                                    subcategoryId = hit.subcategoryId
                                    if (!splitting) hit.accountId?.takeIf { id -> accounts.any { it.id == id } }?.let { accountId = it }
                                },
                                label = {
                                    Text(
                                        "${hit.note} · ${c?.displayName(ctx) ?: ""}" + (s?.let { " › ${it.label(ctx)}" } ?: ""),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                icon = { Icon(CategoryIcons.get(c?.icon), null, Modifier.size(18.dp), tint = Color(c?.color ?: 0xFF9E9E9E.toInt())) },
                            )
                        }
                    }
                }
            }

            // Repays a credit/debt: shown right before "Save", with what will happen to it.
            if (kind != TxKind.TRANSFER) {
                DebtSection(data, debtId, existing?.id, amount ?: 0L, currency, onPick = { pickDebt = true }, onClear = { debtId = null })
            }

            if (showErrors && problem != null) {
                Text(stringResource(problem), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            Button(onClick = ::save, modifier = Modifier.fillMaxWidth().height(56.dp), shape = WShape.button) {
                Text(stringResource(R.string.save), style = MaterialTheme.typography.titleMedium)
            }
        }
    }

    if (pickDebt) {
        DebtPickerSheet(data, kind, onDismiss = { pickDebt = false }) { id -> pickDebt = false; applyDebt(id) }
    }

    if (pickLink) {
        LinkPickerSheet(data, exclude = existing?.id, onDismiss = { pickLink = false }) { parentId, k ->
            pickLink = false
            applyLink(parentId, k)
        }
    }

    if (pickRefundDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = (refundDate ?: date) * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { pickRefundDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { refundDate = it / 86_400_000L }
                    pickRefundDate = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { pickRefundDate = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state) }
    }

    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = it / 86_400_000L }
                    pickDate = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state) }
    }

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_entry_title)) },
            text = {
                val fees = data.linkedTo[existing.id].orEmpty().any { it.link == app.wallettracker.data.LinkKind.FEE }
                Text(stringResource(R.string.delete_entry_text) + if (fees) "\n\n" + stringResource(R.string.delete_with_fees) else "")
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteTxn(existing.id)
                    confirmDelete = false
                    onClose()
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Big centred amount, the first thing on the screen. */
@Composable
private fun AmountInput(text: String, symbol: String, autoFocus: Boolean, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(autoFocus) { if (autoFocus) runCatching { focus.requestFocus() } }
    // The field spans the whole width so every digit always fits and stays visible.
    // The currency symbol is drawn as part of the text (smaller, dimmer) and the whole thing is centred;
    // long amounts use a smaller font.
    val fontSize = when {
        text.length <= 6 -> 48.sp
        text.length <= 8 -> 42.sp
        text.length <= 10 -> 36.sp
        else -> 30.sp
    }
    val style = MaterialTheme.typography.displayMedium.copy(
        fontSize = fontSize,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
    )
    val transformation = AmountPrefixTransformation(
        prefix = "$symbol ",
        prefixStyle = SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = (fontSize.value * 0.6f).sp, fontWeight = FontWeight.Normal),
        placeholderColor = MaterialTheme.colorScheme.outline,
    )
    BasicTextField(
        value = text,
        onValueChange = { if (Money.isValidInput(it)) onChange(it) },
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).focusRequester(focus),
        textStyle = style,
        visualTransformation = transformation,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
    )
}

/**
 * Shows "€ 12,50": the symbol is added only on screen (not to the typed value),
 * and an empty field shows a dimmed "0".
 */
private class AmountPrefixTransformation(
    private val prefix: String,
    private val prefixStyle: SpanStyle,
    private val placeholderColor: Color,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val shown = buildAnnotatedString {
            withStyle(prefixStyle) { append(prefix) }
            if (text.isEmpty()) withStyle(SpanStyle(color = placeholderColor)) { append("0") } else append(text)
        }
        val offset = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = offset + prefix.length
            override fun transformedToOriginal(offset: Int): Int = (offset - prefix.length).coerceIn(0, text.length)
        }
        return TransformedText(shown, offset)
    }

    override fun equals(other: Any?): Boolean =
        other is AmountPrefixTransformation && other.prefix == prefix && other.prefixStyle == prefixStyle && other.placeholderColor == placeholderColor

    override fun hashCode(): Int = prefix.hashCode() * 31 + prefixStyle.hashCode()
}

/** Categories as a 4-column grid of round icons with names. */
@Composable
private fun CategoryGrid(categories: List<Category>, selected: Long?, onSelect: (Long) -> Unit) {
    val ctx = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        categories.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { c ->
                    val isSel = c.id == selected
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(WShape.field)
                            .clickable { onSelect(c.id) }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        IconBadge(CategoryIcons.get(c.icon), Color(c.color), size = 48.dp, filled = isSel)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            c.displayName(ctx),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun AccountChips(accounts: List<Account>, selected: Long?, onSelect: (Long) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        accounts.forEach { a ->
            FilterChip(
                selected = selected == a.id,
                onClick = { onSelect(a.id) },
                label = { Text(a.name) },
                leadingIcon = { ColorDot(Color(a.color)) },
            )
        }
    }
}

@Composable
private fun MoneyField(text: String, label: String, symbol: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = text,
        onValueChange = { if (Money.isValidInput(it)) onChange(it) },
        label = { Text(label) },
        suffix = { Text(symbol) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        shape = WShape.field,
    )
}

/** A card-like switch for "split between accounts", visually distinct from the account chips. */
@Composable
private fun SplitToggle(on: Boolean, onChange: (Boolean) -> Unit) {
    Surface(
        onClick = { onChange(!on) },
        shape = WShape.card,
        color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(if (on) 2.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Rounded.CallSplit, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.split_toggle), fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.split_toggle_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = on, onCheckedChange = onChange)
        }
    }
}

/**
 * One amount per account. The parts can never add up to more than the total,
 * and putting the whole amount on one account is flagged: that's not a split.
 */
@Composable
private fun SplitEditor(
    accounts: List<Account>,
    texts: MutableMap<Long, String>,
    total: Long,
    currency: String,
) {
    var overLimit by remember { mutableStateOf(false) }
    val assigned = texts.values.sumOf { Money.parse(it) ?: 0L }
    val filled = texts.values.count { (Money.parse(it) ?: 0L) > 0L }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        accounts.forEach { a ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                ColorDot(Color(a.color))
                Spacer(Modifier.width(10.dp))
                Text(a.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                OutlinedTextField(
                    value = texts[a.id] ?: "",
                    onValueChange = { v ->
                        if (Money.isValidInput(v)) {
                            val others = assigned - (Money.parse(texts[a.id] ?: "") ?: 0L)
                            if (others + (Money.parse(v) ?: 0L) > total) {
                                overLimit = true // refuse the input: it would exceed the expense
                            } else {
                                overLimit = false
                                texts[a.id] = v
                            }
                        }
                    },
                    enabled = total > 0,
                    placeholder = { Text("0") },
                    suffix = { Text(Money.symbol(a.currency)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.width(150.dp),
                    shape = WShape.field,
                )
            }
        }
        val left = total - assigned
        val (message, good) = when {
            total <= 0 -> stringResource(R.string.split_need_amount) to false
            overLimit -> stringResource(R.string.split_over, formatMoney(total, currency, false)) to false
            filled == 1 && left == 0L -> stringResource(R.string.split_one_account) to false
            left == 0L && filled >= 2 -> stringResource(R.string.split_ok) to true
            else -> stringResource(R.string.split_left, formatMoney(left, currency, false)) to false
        }
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (good) FontWeight.Normal else FontWeight.Medium,
            color = if (good) LocalExtraColors.current.income else MaterialTheme.colorScheme.error,
        )
    }
}

/** One more category of a bill divided into categories (the first one is the category chosen above). */
private data class PartRow(val categoryId: Long? = null, val subcategoryId: Long? = null, val text: String = "")

/** "Divide into several categories": same look as the split-across-accounts switch. */
@Composable
private fun CategorySplitToggle(on: Boolean, onChange: (Boolean) -> Unit) {
    Surface(
        onClick = { onChange(!on) },
        shape = WShape.card,
        color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(if (on) 2.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.PieChart, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.parts_toggle), fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.parts_toggle_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = on, onCheckedChange = onChange)
        }
    }
}

/**
 * The other categories of the bill, each with its amount; the first category (chosen above) gets
 * what's left, shown live, so the parts always add up to the total.
 */
@Composable
private fun PartsEditor(
    data: app.wallettracker.data.AppData,
    categories: List<app.wallettracker.data.Category>,
    rows: MutableList<PartRow>,
    firstShare: Long,
    total: Long,
    currency: String,
    firstCategory: Long?,
    firstSub: Long?,
    showErrors: Boolean,
) {
    val ctx = LocalContext.current
    val privacy = app.wallettracker.ui.theme.LocalPrivacy.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // The first category: what's left of the total.
        val c = firstCategory?.let { data.categoryById[it] }
        val s = firstSub?.let { data.subcategoryById[it] }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("1.", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(24.dp))
            Text(
                c?.let { it.displayName(ctx) + (s?.let { x -> " › " + x.label(ctx) } ?: "") } ?: stringResource(R.string.parts_first_none),
                Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (c == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                formatMoney(firstShare.coerceAtLeast(0), currency, privacy), fontWeight = FontWeight.SemiBold,
                color = if (firstShare > 0 || total <= 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
            )
        }
        rows.forEachIndexed { i, r ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 2}.", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(24.dp))
                CompactCategoryField(
                    categories, data.subcategories, r.categoryId, r.subcategoryId, isError = showErrors, data = data, modifier = Modifier.weight(1f),
                ) { cat, sub -> rows[i] = r.copy(categoryId = cat, subcategoryId = sub) }
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    value = r.text,
                    onValueChange = { v -> if (Money.isValidInput(v)) rows[i] = r.copy(text = v) },
                    placeholder = { Text("0") },
                    suffix = { Text(Money.symbol(currency)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    isError = showErrors && (Money.parse(r.text) ?: 0L) <= 0L,
                    modifier = Modifier.width(118.dp),
                    shape = WShape.field,
                )
                IconButton(onClick = { rows.removeAt(i) }) { Icon(Icons.Rounded.Close, stringResource(R.string.delete)) }
            }
        }
        TextButton(onClick = { rows.add(PartRow()) }) {
            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.parts_add))
        }
        Text(
            when {
                total <= 0 -> stringResource(R.string.split_need_amount)
                firstShare <= 0 -> stringResource(R.string.err_parts_sum)
                else -> stringResource(R.string.parts_first_gets, formatMoney(firstShare, currency, privacy))
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (total > 0 && firstShare > 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
        )
    }
}

/** The trip of an entry: "✈ Rio ✕", or a button to put it in one. */
@Composable
private fun TripField(data: app.wallettracker.data.AppData, tripId: Long?, onChange: (Long?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val trip = tripId?.let { data.tripById[it] }
    Box {
        if (trip != null) {
            InputChip(
                selected = true, onClick = { open = true },
                label = { Text(trip.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Rounded.Luggage, null, Modifier.size(18.dp)) },
                trailingIcon = { Icon(Icons.Rounded.Close, stringResource(R.string.trip_remove), Modifier.size(18.dp).clickable { onChange(null) }) },
            )
        } else {
            AssistChip(
                onClick = { open = true },
                label = { Text(stringResource(R.string.trip_add_to)) },
                leadingIcon = { Icon(Icons.Rounded.Luggage, null, Modifier.size(18.dp)) },
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            data.trips.forEach { t ->
                DropdownMenuItem(
                    text = { Text(t.name + " · " + Dates.short(t.startDate)) },
                    leadingIcon = { if (t.id == tripId) Icon(Icons.Rounded.Check, null) },
                    onClick = { onChange(t.id); open = false },
                )
            }
            if (trip != null) DropdownMenuItem(text = { Text(stringResource(R.string.trip_none)) }, onClick = { onChange(null); open = false })
        }
    }
}

// ---------------------------------------------------------------- linked fee / refund

/** Short description of an entry, for the link card and picker: "Pub · 20 nov 2026 · −7,99 €". */
@Composable
private fun shortLabel(data: app.wallettracker.data.AppData, t: app.wallettracker.data.Txn): String {
    val ctx = LocalContext.current
    val what = t.note.trim().ifEmpty {
        t.subcategoryId?.let { data.subcategoryById[it]?.label(ctx) } ?: t.categoryId?.let { data.categoryById[it]?.displayName(ctx) } ?: kindLabel(ctx, t.kind)
    }
    return "$what · ${Dates.short(t.date)} · ${formatMoney(t.amount, data.currencyOf(t), app.wallettracker.ui.theme.LocalPrivacy.current)}"
}

/**
 * "Collegato a": nothing yet -> a button to link it; linked -> the other entry, a way to unlink, and
 * (for a fee) one-tap amounts: 1%, 1.5%, 2% of that purchase.
 */
@Composable
private fun LinkSection(
    data: app.wallettracker.data.AppData, selfId: Long?, linkedTo: Long?, link: app.wallettracker.data.LinkKind?,
    onPick: () -> Unit, onClear: () -> Unit, onAmount: (Long) -> Unit,
) {
    val parent = linkedTo?.let { data.txnById[it] }?.takeIf { it.id != selfId }
    if (parent == null || link == null) {
        TextButton(onClick = onPick) {
            Icon(Icons.Rounded.Link, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.link_add))
        }
        return
    }
    androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = WShape.card, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 12.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Link, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(if (link == app.wallettracker.data.LinkKind.FEE) R.string.link_fee_of else R.string.link_refund_of),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    )
                    Text(shortLabel(data, parent), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onClear) { Icon(Icons.Rounded.Close, stringResource(R.string.link_remove)) }
            }
            if (link == app.wallettracker.data.LinkKind.FEE) {
                val privacy = app.wallettracker.ui.theme.LocalPrivacy.current
                val cur = data.currencyOf(parent)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(10, 15, 20).forEach { tenths -> // 1%, 1.5%, 2%
                        val cents = (parent.amount * tenths + 500) / 1000
                        androidx.compose.material3.AssistChip(
                            onClick = { onAmount(cents) },
                            label = { Text("${app.wallettracker.ui.percentText(tenths / 10.0)}% · ${formatMoney(cents, cur, privacy)}") },
                        )
                    }
                }
            }
        }
    }
}

/** Choose the entry this one belongs to, and whether it's its fee or its refund. Newest first, searchable. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LinkPickerSheet(
    data: app.wallettracker.data.AppData, exclude: Long?, onDismiss: () -> Unit,
    onPick: (Long, app.wallettracker.data.LinkKind) -> Unit,
) {
    val ctx = LocalContext.current
    var k by remember { mutableStateOf(app.wallettracker.data.LinkKind.FEE) }
    var query by remember { mutableStateOf("") }
    val candidates = remember(data, query) {
        val q = query.trim()
        data.transactions.asSequence()
            .filter { it.id != exclude && it.kind == TxKind.EXPENSE && it.linkedTo == null }
            .filter { t ->
                q.isEmpty() || app.wallettracker.domain.TxFilter(query = q).matches(
                    t, { id -> id?.let { data.categoryById[it]?.displayName(ctx) } ?: "" }, { id -> id?.let { data.accountById[it]?.name } ?: "" },
                    { id -> id?.let { data.subcategoryById[it]?.allNames()?.joinToString(" ") } ?: "" },
                )
            }
            .take(60).toList()
    }
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.85f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.link_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            val kinds = listOf(app.wallettracker.data.LinkKind.FEE to R.string.link_kind_fee, app.wallettracker.data.LinkKind.REFUND to R.string.link_kind_refund)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                kinds.forEachIndexed { i, (kk, label) ->
                    SegmentedButton(selected = k == kk, onClick = { k = kk }, shape = SegmentedButtonDefaults.itemShape(i, kinds.size, WShape.segment)) { Text(stringResource(label)) }
                }
            }
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true, shape = WShape.field, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.search_hint)) }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
            )
            androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth()) {
                items(candidates.size) { i ->
                    val t = candidates[i]
                    Text(
                        shortLabel(data, t),
                        Modifier.fillMaxWidth().clip(WShape.small).clickable { onPick(t.id, k) }.padding(vertical = 14.dp, horizontal = 8.dp),
                        style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- payment platforms

/**
 * "Tramite": PayPal, Wise… (only passing the money on). Tap to choose / un-choose; "+" adds one on the
 * spot; the pencil lets you delete them (entries keep their account, just without "through").
 */
@Composable
private fun PlatformChips(vm: AppViewModel, platforms: List<app.wallettracker.data.Platform>, viaId: Long?, onChange: (Long?) -> Unit) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var managing by remember { mutableStateOf(false) }
    FieldLabel(stringResource(R.string.via_optional))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        platforms.forEach { p ->
            FilterChip(
                selected = viaId == p.id,
                onClick = { onChange(if (viaId == p.id) null else p.id) },
                label = { Text(p.name) },
                leadingIcon = { Icon(Icons.Rounded.SyncAlt, null, Modifier.size(18.dp)) },
            )
        }
        androidx.compose.material3.AssistChip(
            onClick = { adding = true },
            label = { Text(if (platforms.isEmpty()) stringResource(R.string.via_add_first) else stringResource(R.string.via_add)) },
            leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)) },
        )
        if (platforms.isNotEmpty()) {
            IconButton(onClick = { managing = true }) { Icon(Icons.Rounded.Edit, stringResource(R.string.via_manage)) }
        }
    }
    if (adding) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(stringResource(R.string.via_new)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name, onValueChange = { name = it }, singleLine = true, shape = WShape.field, modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.name)) }, placeholder = { Text("PayPal, Wise, Satispay…") },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    )
                    Text(stringResource(R.string.via_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    adding = false
                    scope.launch { onChange(vm.addPlatform(name)) }
                }) { Text(stringResource(R.string.create)) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (managing) PlatformsDialog(vm, platforms) { managing = false }
}

/** Delete payment platforms (also used in Settings). Asks before deleting. */
@Composable
fun PlatformsDialog(vm: AppViewModel, platforms: List<app.wallettracker.data.Platform>, onDismiss: () -> Unit) {
    var deleting by remember { mutableStateOf<app.wallettracker.data.Platform?>(null) }
    var newName by remember { mutableStateOf("") }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.via_manage)) },
        text = {
            Column {
                platforms.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SyncAlt, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        IconButton(onClick = { deleting = p }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error) }
                    }
                }
                if (platforms.isEmpty()) Text(stringResource(R.string.via_none))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    OutlinedTextField(
                        value = newName, onValueChange = { newName = it }, singleLine = true, shape = WShape.field, modifier = Modifier.weight(1f),
                        placeholder = { Text("PayPal, Wise…") }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    )
                    IconButton(enabled = newName.isNotBlank(), onClick = { val n = newName; newName = ""; scope.launch { vm.addPlatform(n) } }) {
                        Icon(Icons.Rounded.Add, stringResource(R.string.via_add))
                    }
                }
                Text(stringResource(R.string.via_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
    )
    deleting?.let { p ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.via_delete_title, p.name)) },
            text = { Text(stringResource(R.string.via_delete_text, p.name)) },
            confirmButton = { TextButton(onClick = { vm.deletePlatform(p.id); deleting = null }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

// ---------------------------------------------------------------- repaying a credit / debt

/**
 * "Salda un credito o debito": nothing chosen -> a button; chosen -> who and what's left, and a clear
 * message of what saving will do (it leaves "Crediti e debiti", or how much will still be due).
 */
@Composable
private fun DebtSection(
    data: app.wallettracker.data.AppData, debtId: Long?, selfId: Long?, amount: Long, currency: String,
    onPick: () -> Unit, onClear: () -> Unit,
) {
    // Nothing chosen: the big "Salda un credito o debito" button is with the other links, higher up.
    val d = debtId?.let { id -> data.debts.firstOrNull { it.id == id } } ?: return
    val privacy = app.wallettracker.ui.theme.LocalPrivacy.current
    val who = data.personById[d.personId]?.name ?: "?"
    // What's still due without this entry (when editing it, its own amount is not counted twice).
    val before = (d.amount - data.transactions.filter { it.debtId == d.id && it.id != selfId }.sumOf { it.amount }).coerceAtLeast(0)
    val inDebtCurrency = if (currency == d.currency) amount else data.fx.fromMain(data.fx.toMain(amount, currency), d.currency)
    val left = (before - inDebtCurrency).coerceAtLeast(0)
    val owesMe = d.direction == app.wallettracker.data.DebtDirection.OWED_TO_ME
    androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = WShape.card, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, top = 10.dp, bottom = 14.dp, end = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Handshake, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(if (owesMe) R.string.debt_repay_from else R.string.debt_repay_to, who) + " · " + formatMoney(before, d.currency, privacy),
                    Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                IconButton(onClick = onClear) { Icon(Icons.Rounded.Close, stringResource(R.string.link_remove), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
            }
            Text(
                if (left == 0L) stringResource(R.string.debt_save_closes, who)
                else stringResource(if (owesMe) R.string.debt_save_left_owed else R.string.debt_save_left_owe, who, formatMoney(left, d.currency, privacy)),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(end = 12.dp),
            )
        }
    }
}

/** Open credits (for money coming in) or debts (for money going out), to say this entry repays one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DebtPickerSheet(data: app.wallettracker.data.AppData, kind: TxKind, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) { DebtPickerList(data, kind, onPick) }
}

/** The list inside the sheet: one line per open credit (or debt). */
@Composable
internal fun DebtPickerList(data: app.wallettracker.data.AppData, kind: TxKind, onPick: (Long) -> Unit) {
    val wanted = if (kind == TxKind.INCOME) app.wallettracker.data.DebtDirection.OWED_TO_ME else app.wallettracker.data.DebtDirection.I_OWE
    val list = data.openDebts.filter { it.direction == wanted }
    val privacy = app.wallettracker.ui.theme.LocalPrivacy.current
    val extra = LocalExtraColors.current
    run {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(if (wanted == app.wallettracker.data.DebtDirection.OWED_TO_ME) R.string.debt_pick_credit else R.string.debt_pick_debt),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp),
            )
            if (list.isEmpty()) Text(stringResource(R.string.debt_pick_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
            // Just what's needed (the user's choice): the name, what's due, and the phone or e-mail if there is one.
            list.forEach { d ->
                val person = data.personById[d.personId]
                val who = person?.name ?: "?"
                val contact = listOf(person?.phone.orEmpty(), person?.email.orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
                val owesMe = d.direction == app.wallettracker.data.DebtDirection.OWED_TO_ME
                Row(
                    Modifier.fillMaxWidth().clip(WShape.small).clickable { onPick(d.id) }.padding(vertical = 12.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val c = if (owesMe) extra.income else extra.expense
                    Box(Modifier.size(42.dp).clip(androidx.compose.foundation.shape.CircleShape).background(c.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                        Text(who.trim().take(1).uppercase(), color = c, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(who, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (contact.isNotEmpty()) Text(contact, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(formatMoney(data.debtRemaining(d), d.currency, privacy), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = c)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- big link buttons, locked fee, fee/refund here

/** A big, obviously tappable button with an icon, a title and one line saying what it does. */
@Composable
private fun ActionCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = WShape.card,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

/** A fee's category, account, platform and day: the purchase's, shown with a lock (not editable). */
@Composable
private fun FeeLockedCard(data: app.wallettracker.data.AppData, parent: Txn) {
    val accName = (parent.accountId ?: parent.splits.maxByOrNull { it.amount }?.accountId)?.let { data.accountById[it]?.name } ?: "?"
    val via = parent.viaId?.let { data.platformById[it]?.name }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = WShape.card, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.Percent, LocalExtraColors.current.expense, size = 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.fees), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.fee_sub), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Rounded.Lock, stringResource(R.string.locked), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LockedLine(stringResource(R.string.paid_with), accName)
            if (via != null) LockedLine(stringResource(R.string.via), via)
            LockedLine(stringResource(R.string.date), Dates.short(parent.date))
            Text(stringResource(R.string.fee_locked_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LockedLine(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(110.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * "Commissione o rimborso?" on a new payment: a menu (Nessuna / Commissione / Rimborso). Choosing one opens
 * its fields right below, so the fee or refund is saved with the payment (no need to save and reopen it).
 * A fee needs only its amount (one tap: 1%, 1,5%, 2%, or the card's own %): everything else is the payment's.
 */
@Composable
private fun ExtraSection(
    extra: app.wallettracker.data.LinkKind?, onChoose: (app.wallettracker.data.LinkKind?) -> Unit,
    amountText: String, onAmount: (String) -> Unit, symbol: String, purchase: Long, currency: String,
    cardPct: Double, chosenPct: Int?, onPct: (Int) -> Unit,
    accounts: List<Account>, refundAccountId: Long?, onRefundAccount: (Long) -> Unit,
    refundDate: Long, onPickRefundDate: () -> Unit, refundNote: String, onRefundNote: (String) -> Unit,
) {
    val privacy = app.wallettracker.ui.theme.LocalPrivacy.current
    var open by remember { mutableStateOf(false) }
    val options = listOf(null to R.string.extra_none, app.wallettracker.data.LinkKind.FEE to R.string.extra_fee, app.wallettracker.data.LinkKind.REFUND to R.string.extra_refund)
    val chosen = extra != null
    Surface(
        shape = WShape.card,
        color = if (chosen) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.animateContentSize()) {
            Box {
                Row(
                    Modifier.fillMaxWidth().clickable { open = true }.padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                        Icon(if (extra == app.wallettracker.data.LinkKind.REFUND) Icons.AutoMirrored.Rounded.Undo else Icons.Rounded.Percent, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.extra_title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(options.first { it.first == extra }.second), style = MaterialTheme.typography.bodyMedium, color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal)
                    }
                    Icon(Icons.Rounded.ArrowDropDown, null, tint = MaterialTheme.colorScheme.primary)
                }
                androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    options.forEach { (k, label) ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(stringResource(label), fontWeight = if (k == extra) FontWeight.SemiBold else FontWeight.Normal) },
                            leadingIcon = { androidx.compose.material3.RadioButton(selected = k == extra, onClick = null) },
                            onClick = { open = false; onChoose(k) },
                        )
                    }
                }
            }
            if (extra != null) {
                Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoneyField(amountText, stringResource(if (extra == app.wallettracker.data.LinkKind.FEE) R.string.extra_fee_amount else R.string.extra_refund_amount), symbol, onAmount)
                    if (extra == app.wallettracker.data.LinkKind.FEE) {
                        // One tap: the card's own % first (if set), then the usual ones.
                        val pcts = (listOfNotNull(cardPct.takeIf { it > 0 }?.let { kotlin.math.round(it * 10).toInt() }) + listOf(10, 15, 20)).distinct()
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pcts.forEach { p ->
                                FilterChip(
                                    selected = chosenPct == p,
                                    onClick = { onPct(p) },
                                    label = { Text("${app.wallettracker.ui.percentText(p / 10.0)}% · ${formatMoney((purchase * p + 500) / 1000, currency, privacy)}") },
                                )
                            }
                        }
                        Text(
                            stringResource(if (cardPct > 0) R.string.extra_fee_hint_card else R.string.extra_fee_hint),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(100, 50).forEach { p ->
                                AssistChip(onClick = { onAmount(Money.toInput(purchase * p / 100)) }, label = { Text("$p% · ${formatMoney(purchase * p / 100, currency, privacy)}") })
                            }
                        }
                        FieldLabel(stringResource(R.string.extra_refund_to))
                        AccountChips(accounts, refundAccountId, onRefundAccount)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            FieldLabel(stringResource(R.string.date))
                            AssistChip(onClick = onPickRefundDate, label = { Text(Dates.short(refundDate)) }, leadingIcon = { Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(18.dp)) })
                        }
                        OutlinedTextField(
                            value = refundNote, onValueChange = onRefundNote, singleLine = true, shape = WShape.field, modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.extra_refund_note)) }, placeholder = { Text(stringResource(R.string.extra_refund_note_hint)) },
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        )
                    }
                }
            }
        }
    }
}
