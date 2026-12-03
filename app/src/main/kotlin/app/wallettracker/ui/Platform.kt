package app.wallettracker.ui

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.wallettracker.R
import kotlinx.coroutines.launch
import java.time.LocalDate

/** In-app language switch. Android 13+ only; older phones simply follow the phone language. */
object AppLanguage {
    val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** "" = follow the phone, otherwise "it" or "en". */
    fun current(ctx: Context): String {
        if (!supported) return ""
        val tags = ctx.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags()
        return tags.substringBefore(',').substringBefore('-')
    }

    fun set(ctx: Context, tag: String) {
        if (!supported) return
        ctx.getSystemService(LocaleManager::class.java).applicationLocales =
            if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
    }
}

/** Readable name of a folder picked with Android's folder picker ("primary:Documents/Backup" -> "Documents/Backup"). */
fun folderLabel(uri: String): String = runCatching {
    android.provider.DocumentsContract.getTreeDocumentId(android.net.Uri.parse(uri)).substringAfter(':').ifBlank { "/" }
}.getOrDefault(uri)

/** Spreadsheet texts in the app's language. */
fun xlsxLabels(ctx: Context, data: app.wallettracker.data.AppData): app.wallettracker.data.XlsxLabels {
    val main = data.mainCurrency
    return app.wallettracker.data.XlsxLabels(
        sheetEntries = ctx.getString(R.string.entries),
        sheetAccounts = ctx.getString(R.string.accounts),
        sheetMonths = ctx.getString(R.string.xlsx_sheet_months),
        entryHeaders = listOf(
            ctx.getString(R.string.date), ctx.getString(R.string.type), ctx.getString(R.string.category),
            ctx.getString(R.string.subcategory), ctx.getString(R.string.note), ctx.getString(R.string.place_store),
            ctx.getString(R.string.place_city), ctx.getString(R.string.place_country), ctx.getString(R.string.trip_label),
            ctx.getString(R.string.xlsx_account), ctx.getString(R.string.via), ctx.getString(R.string.xlsx_to_account), ctx.getString(R.string.amount),
            ctx.getString(R.string.currency), ctx.getString(R.string.xlsx_amount_main, main), ctx.getString(R.string.fee),
            ctx.getString(R.string.split), ctx.getString(R.string.parts_title), ctx.getString(R.string.xlsx_recurring),
        ),
        accountHeaders = listOf(
            ctx.getString(R.string.name), ctx.getString(R.string.type), ctx.getString(R.string.currency),
            ctx.getString(R.string.starting_balance), ctx.getString(R.string.current_balance),
            ctx.getString(R.string.xlsx_balance_main, main), ctx.getString(R.string.archived),
        ),
        monthHeaders = listOf(ctx.getString(R.string.xlsx_month), ctx.getString(R.string.income), ctx.getString(R.string.spent), ctx.getString(R.string.net)),
        kind = { kindLabel(ctx, it) },
        accountType = { accountTypeLabel(ctx, it) },
        category = { id -> id?.let { data.categoryById[it]?.displayName(ctx) } ?: ctx.getString(R.string.uncategorized) },
        subcategory = { id -> id?.let { data.subcategoryById[it]?.label(ctx) } ?: "" },
        yes = ctx.getString(R.string.xlsx_yes),
        no = ctx.getString(R.string.xlsx_no),
        online = ctx.getString(R.string.place_online),
    )
}

/**
 * Returns a function that asks where to save, then writes an Excel file with the given
 * entries (null = all entries), plus accounts and monthly totals.
 */
@Composable
fun rememberExcelExport(vm: AppViewModel, onMessage: (String) -> Unit): (List<app.wallettracker.data.Txn>?) -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val message by rememberUpdatedState(onMessage)
    val holder = remember { arrayOfNulls<List<app.wallettracker.data.Txn>>(1) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) {
            val data = vm.data.value
            val list = holder[0] ?: data.transactions
            scope.launch {
                val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        ctx.contentResolver.openOutputStream(uri)!!.use {
                            app.wallettracker.data.ExcelExport.write(it, data, list, xlsxLabels(ctx, data))
                        }
                    }.isSuccess
                }
                message(ctx.getString(if (ok) R.string.excel_saved else R.string.excel_failed))
            }
        }
    }
    return remember {
        { list ->
            holder[0] = list
            vm.allowExternalActivity()
            launcher.launch("wallet-tracker-${LocalDate.now()}.xlsx")
        }
    }
}

class BackupActions(val export: () -> Unit, val import: () -> Unit)

/**
 * Export / import of the backup file through Android's own file picker
 * (no storage permission needed). With [confirmImport] the user must confirm
 * before their current data is replaced.
 */
@Composable
fun rememberBackupActions(
    vm: AppViewModel,
    confirmImport: Boolean,
    onMessage: (String) -> Unit,
    onImported: () -> Unit = {},
): BackupActions {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val message by rememberUpdatedState(onMessage)
    val imported by rememberUpdatedState(onImported)
    var pending by remember { mutableStateOf<String?>(null) }

    fun runImport(text: String) {
        scope.launch {
            val error = vm.importBackup(text)
            if (error == null) {
                // No message here: the "everything is in order" screen with the tick says it.
                imported()
            } else {
                message(ctx.getString(R.string.backup_import_failed, error))
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val ok = runCatching {
                ctx.contentResolver.openOutputStream(uri)!!.use { it.write(vm.exportBackup().toByteArray()) }
            }.isSuccess
            message(ctx.getString(if (ok) R.string.backup_exported else R.string.backup_export_failed))
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching {
                ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
            }.getOrNull()
            when {
                text == null -> message(ctx.getString(R.string.backup_import_failed, "?"))
                confirmImport -> pending = text
                else -> runImport(text)
            }
        }
    }

    pending?.let { text ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.import_confirm_title)) },
            text = { Text(stringResource(R.string.import_confirm_text)) },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    runImport(text)
                }) { Text(stringResource(R.string.replace), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    return remember {
        BackupActions(
            export = { vm.allowExternalActivity(); exportLauncher.launch("wallet-tracker-${LocalDate.now()}.json") },
            import = { vm.allowExternalActivity(); importLauncher.launch(arrayOf("*/*")) },
        )
    }
}
