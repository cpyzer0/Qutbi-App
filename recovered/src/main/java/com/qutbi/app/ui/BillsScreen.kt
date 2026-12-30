package com.qutbi.app.ui

import android.Manifest
import android.app.DatePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.qutbi.app.R
import com.qutbi.app.RecordsViewModel
import com.qutbi.app.data.Bill
import com.qutbi.app.data.BillType
import com.qutbi.app.data.KIND_BILL
import com.qutbi.app.data.Payment
import com.qutbi.app.data.bills
import com.qutbi.app.data.csvCell
import com.qutbi.app.data.monthlyTotals
import com.qutbi.app.data.typeTotals
import com.qutbi.app.reminders.amountText
import com.qutbi.app.ui.theme.LocaleNumberFormatter
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun billTypeLabel(type: BillType): Int = when (type) {
    BillType.ELECTRICITY -> R.string.type_electricity
    BillType.WATER -> R.string.type_water
    BillType.INTERNET -> R.string.type_internet
    BillType.PHONE -> R.string.type_phone
    BillType.RENT -> R.string.type_rent
    BillType.SUBSCRIPTION -> R.string.type_subscription
    BillType.GAS -> R.string.type_gas
    BillType.OTHER -> R.string.type_other
}

private fun billIcon(type: BillType): ImageVector = when (type) {
    BillType.ELECTRICITY -> QIcons.Bolt
    BillType.WATER -> QIcons.Drop
    BillType.INTERNET -> QIcons.Wifi
    BillType.PHONE -> QIcons.Phone
    BillType.RENT -> QIcons.Home
    BillType.SUBSCRIPTION -> QIcons.Repeat
    BillType.GAS -> QIcons.Flame
    BillType.OTHER -> QIcons.Receipt
}

private fun repeatLabel(months: Int): Int = when (months) {
    1 -> R.string.repeat_month
    2 -> R.string.repeat_two_months
    3 -> R.string.repeat_quarter
    12 -> R.string.repeat_year
    else -> R.string.repeat_none
}

/** "Today", "in 3 days" or "2 days late". */
@Composable
fun countdownLabel(due: Long): String {
    val days = (due - LocalDate.now().toEpochDay()).toInt()
    return when {
        days == 0 -> stringResource(R.string.due_today)
        days == 1 -> stringResource(R.string.due_tomorrow)
        days > 1 -> pluralStringResource(R.plurals.in_days, days, days)
        else -> pluralStringResource(R.plurals.late_days, -days, -days)
    }
}

fun showDatePicker(context: Context, day: Long, onPick: (Long) -> Unit) {
    val start = LocalDate.ofEpochDay(day)
    DatePickerDialog(
        context,
        { _, y, m, d -> onPick(LocalDate.of(y, m + 1, d).toEpochDay()) },
        start.year, start.monthValue - 1, start.dayOfMonth
    ).show()
}

/** A banner shown while reminders cannot appear because notifications are not allowed. */
@Composable
fun NotificationBanner() {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < 33 ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    if (granted) return
    QCard(Modifier.fillMaxWidth(), padding = 8.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(QIcons.Bell, null, Modifier.padding(horizontal = 8.dp), tint = MaterialTheme.colorScheme.tertiary)
            Text(stringResource(R.string.notify_banner), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                Text(stringResource(R.string.allow))
            }
        }
    }
}

/** One total for each currency; different currencies are never added together. */
private fun billMoney(bills: List<Bill>): String =
    bills.groupBy { it.currency }.map { (currency, group) ->
        "${amountText(group.sumOf { it.amount })} $currency"
    }.joinToString(" + ").ifEmpty { "0" }

private fun billsCsv(bills: List<Bill>, header: List<String>, typeNames: Map<BillType, String>): String {
    val lines = mutableListOf(header)
    bills.forEach {
        lines.add(
            listOf(
                it.name, typeNames.getValue(it.type), BigDecimal.valueOf(it.amount).toPlainString(), it.currency,
                LocalDate.ofEpochDay(it.due).toString(),
                it.paidDay?.let { day -> LocalDate.ofEpochDay(day).toString() } ?: "",
                it.reference, it.notes
            )
        )
    }
    // The leading mark makes spreadsheet apps read Arabic text correctly.
    return "\uFEFF" + lines.joinToString("\r\n") { row -> row.joinToString(",") { csvCell(it) } }
}

@Composable
fun BillsScreen(records: RecordsViewModel, highlight: Long = 0) {
    val context = LocalContext.current
    val today = LocalDate.now().toEpochDay()
    val bills = records.all.bills()
    var tab by rememberSaveable { mutableStateOf(0) }
    var filter by rememberSaveable { mutableStateOf(0) }
    var sort by rememberSaveable { mutableStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<Bill?>(null) }
    var cheer by remember { mutableStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()

    val order: Comparator<Bill> = when (sort) {
        1 -> compareByDescending<Bill> { it.amount }
        2 -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        else -> compareBy<Bill> { it.due }
    }
    val wanted = query.trim()
    val found = bills.filter {
        (filter == 0 || filter == 1 && !it.paid || filter == 2 && it.paid) &&
            (wanted.isEmpty() || it.name.contains(wanted, true) ||
                it.reference.contains(wanted, true) || it.notes.contains(wanted, true))
    }
    val open = found.filter { !it.paid }
    val done = found.filter { it.paid }
    // Headings are string ids (Int) and the rest are bills.
    val rows = buildList<Any> {
        listOf(
            R.string.overdue to open.filter { it.overdue(today) }.sortedWith(order),
            R.string.due_soon to open.filter { it.soon(today) }.sortedWith(order),
            R.string.bills_later to open.filter { !it.overdue(today) && !it.soon(today) }.sortedWith(order),
            R.string.filter_paid to
                if (sort == 0) done.sortedByDescending { it.paidDay ?: it.due } else done.sortedWith(order)
        ).forEach { (title, group) ->
            if (group.isNotEmpty()) {
                add(title)
                addAll(group)
            }
        }
    }

    val unpaid = bills.filter { !it.paid }
    val mood = when {
        unpaid.any { it.overdue(today) } -> BearMood.URGENT
        unpaid.any { it.soon(today) } -> BearMood.ALERT
        else -> BearMood.CALM
    }
    val deleted = stringResource(R.string.deleted_item)
    val undo = stringResource(R.string.undo)
    val copied = stringResource(R.string.reference_copied)

    LaunchedEffect(highlight) {
        if (highlight != 0L) {
            tab = 0
            filter = 0
            query = ""
        }
    }
    // Six items come above the bills: stage, banner, tabs, summary, search, chips.
    LaunchedEffect(highlight, bills.size) {
        val index = rows.indexOfFirst { it is Bill && it.id == highlight }
        if (index >= 0) list.animateScrollToItem(index + 6)
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                QCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                    BearStage(
                        ShihabSkin, Pose.TASKS, mood,
                        stringResource(
                            when (mood) {
                                BearMood.URGENT -> R.string.shihab_late
                                BearMood.ALERT -> R.string.shihab_soon
                                BearMood.CALM -> R.string.shihab_calm
                            }
                        ),
                        celebrate = cheer,
                        height = 160.dp
                    )
                }
            }
            item { NotificationBanner() }
            item {
                Segmented(
                    listOf(stringResource(R.string.bills), stringResource(R.string.bills_analysis)),
                    tab
                ) { tab = it }
            }
            if (tab == 0) {
                item { BillsSummary(bills, today) }
                item { QField(query, { query = it }, stringResource(R.string.bills_search), icon = QIcons.Search) }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(R.string.filter_all, R.string.filter_unpaid, R.string.filter_paid).forEachIndexed { index, label ->
                            FilterChip(selected = filter == index, onClick = { filter = index }, label = { Text(stringResource(label)) })
                        }
                        FilterChip(
                            selected = false,
                            onClick = { sort = (sort + 1) % 3 },
                            label = {
                                Text(
                                    stringResource(
                                        when (sort) {
                                            1 -> R.string.sort_amount
                                            2 -> R.string.sort_name
                                            else -> R.string.sort_date
                                        }
                                    )
                                )
                            }
                        )
                    }
                }
                items(rows, key = { if (it is Bill) it.id else "title$it" }) { row ->
                    if (row is Bill) {
                        BillCard(
                            row,
                            highlighted = row.id == highlight,
                            onPay = {
                                if (!row.paid) cheer++
                                records.payBill(row.id, !row.paid)
                            },
                            onCopy = {
                                val clipboard = context.getSystemService(ClipboardManager::class.java)
                                clipboard.setPrimaryClip(ClipData.newPlainText(row.name, row.reference))
                                scope.launch { snackbar.showSnackbar(copied) }
                            },
                            onEdit = { editing = row },
                            onDelete = {
                                records.delete(row.id)
                                scope.launch {
                                    val result = snackbar.showSnackbar(deleted, undo, duration = SnackbarDuration.Long)
                                    if (result == SnackbarResult.ActionPerformed) records.save(0, KIND_BILL, row.json())
                                }
                            }
                        )
                    } else {
                        SectionLabel(stringResource(row as Int))
                    }
                }
                if (rows.isEmpty()) {
                    item {
                        Column(
                            Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IconBadge(QIcons.Receipt, 56.dp)
                            Text(
                                stringResource(R.string.no_bills),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (bills.isEmpty()) {
                                PrimaryButton(stringResource(R.string.new_bill), icon = QIcons.Plus) {
                                    editing = newBill(today)
                                }
                            }
                        }
                    }
                }
            } else {
                item { BillsAnalysis(bills, today) }
            }
        }
        FloatingActionButton(
            onClick = { editing = newBill(today) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ) { Icon(QIcons.Plus, stringResource(R.string.new_bill)) }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 80.dp))
    }

    editing?.let { bill ->
        BillEditor(
            bill,
            onClose = { editing = null },
            onSave = {
                records.save(it.id, KIND_BILL, it.json())
                editing = null
                if (it.reminder && Build.VERSION.SDK_INT >= 33 &&
                    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    scope.launch { list.animateScrollToItem(0) }
                }
            }
        )
    }
}

private fun newBill(today: Long) =
    Bill(name = "", type = BillType.ELECTRICITY, amount = 0.0, due = today + 10, repeat = 1)

/** What is left to pay, and how far this month has got. */
@Composable
private fun BillsSummary(bills: List<Bill>, today: Long) {
    val colors = MaterialTheme.colorScheme
    val month = YearMonth.from(LocalDate.ofEpochDay(today))
    val unpaid = bills.filter { !it.paid }
    // This month: what was paid in it, plus what is still unpaid and due by its end.
    val paidNow = bills.count { bill -> bill.paid && bill.paidDay?.let { YearMonth.from(LocalDate.ofEpochDay(it)) } == month }
    val leftNow = unpaid.count { it.due <= month.atEndOfMonth().toEpochDay() }
    val share = if (paidNow + leftNow == 0) 0f else paidNow.toFloat() / (paidNow + leftNow)
    val late = unpaid.count { it.overdue(today) }

    QCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(stringResource(R.string.total_unpaid), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Text(
                    billMoney(unpaid),
                    style = LocaleNumberFormatter.tabular(MaterialTheme.typography.headlineSmall)
                        .copy(textDirection = TextDirection.Ltr),
                    color = colors.primary
                )
            }
            ProgressRing(share, 64.dp, stroke = 7.dp) {
                Text(
                    LocaleNumberFormatter.number(paidNow) + "/" + LocaleNumberFormatter.number(paidNow + leftNow),
                    style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Ltr)
                )
            }
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(
                stringResource(R.string.overdue) + " " + LocaleNumberFormatter.number(late),
                color = if (late > 0) colors.errorContainer else colors.primaryContainer,
                content = if (late > 0) colors.onErrorContainer else colors.onPrimaryContainer
            )
            Pill(stringResource(R.string.due_soon) + " " + LocaleNumberFormatter.number(unpaid.count { it.soon(today) }))
            Pill(stringResource(R.string.paid_count) + " " + LocaleNumberFormatter.number(bills.count { it.paid }))
        }
    }
}

/** Six months of payments and where the money went, one currency at a time. */
@Composable
private fun BillsAnalysis(bills: List<Bill>, today: Long) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val locale = context.resources.configuration.locales[0]
    val payments = bills.mapNotNull { bill ->
        val day = bill.paidDay
        if (bill.paid && day != null) Payment(day, bill.amount, bill.currency, bill.type.name) else null
    }
    val currencies = payments.map { it.currency }.distinct()
    var chosen by rememberSaveable { mutableStateOf("") }
    val currency = if (chosen in currencies) chosen else currencies.firstOrNull() ?: "DZD"
    val months = monthlyTotals(payments, currency, today)
    val highest = months.maxOf { it.second }
    val types = typeTotals(payments, currency)
    val all = types.sumOf { it.second }
    val typeNames = BillType.values().associateWith { stringResource(billTypeLabel(it)) }
    val header = listOf(
        stringResource(R.string.bill_name), stringResource(R.string.bill_type), stringResource(R.string.amount),
        stringResource(R.string.currency), stringResource(R.string.bill_due), stringResource(R.string.bill_paid_on),
        stringResource(R.string.bill_reference), stringResource(R.string.notes_optional)
    )
    var message by remember { mutableStateOf(0) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            val text = billsCsv(bills.sortedBy { it.due }, header, typeNames)
            scope.launch {
                val written = withContext(Dispatchers.IO) {
                    try {
                        val stream = context.contentResolver.openOutputStream(uri, "wt")
                        stream?.use { it.write(text.toByteArray()) }
                        stream != null
                    } catch (e: Exception) {
                        false
                    }
                }
                message = if (written) R.string.export_done else R.string.export_failed
            }
        }
    }
    val unpaid = bills.filter { !it.paid }.sortedBy { it.due }
    val summaryTitle = stringResource(R.string.total_unpaid)
    val shareLabel = stringResource(R.string.bills_share)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (currencies.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                currencies.forEach {
                    FilterChip(selected = currency == it, onClick = { chosen = it }, label = { Text(it) })
                }
            }
        }
        QCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.bills_six_months, currency), style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                months.forEach { (month, total) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (total == 0.0) "" else amountText(total),
                            style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Box(Modifier.height(100.dp).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                            val part = if (highest <= 0) 0f else (total / highest).toFloat()
                            Box(
                                Modifier.fillMaxWidth(0.7f).fillMaxHeight(part.coerceAtLeast(0.03f))
                                    .background(
                                        if (total == 0.0) colors.outlineVariant else colors.primary,
                                        RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)
                                    )
                            )
                        }
                        Text(
                            month.month.getDisplayName(TextStyle.SHORT, locale),
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        QCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.bills_by_type), style = MaterialTheme.typography.titleMedium)
            if (types.isEmpty()) {
                Text(
                    stringResource(R.string.bills_no_payments),
                    Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            types.forEach { (name, total) ->
                val type = BillType.valueOf(name)
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(billIcon(type), 32.dp)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Row {
                            Text(typeNames.getValue(type), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${amountText(total)} $currency",
                                style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr)
                            )
                        }
                        LinearProgressIndicator(
                            progress = { if (all <= 0) 0f else (total / all).toFloat() },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                        )
                    }
                }
            }
        }
        SecondaryButton(shareLabel, icon = QIcons.Share, enabled = unpaid.isNotEmpty()) {
            val text = unpaid.joinToString("\n") {
                "• ${it.name}: ${amountText(it.amount)} ${it.currency} (${LocalDate.ofEpochDay(it.due)})"
            } + "\n\n$summaryTitle: ${billMoney(unpaid)}"
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            context.startActivity(Intent.createChooser(send, shareLabel))
        }
        SecondaryButton(stringResource(R.string.bills_export), icon = QIcons.Export, enabled = bills.isNotEmpty()) {
            message = 0
            export.launch("qutbi-bills-${LocalDate.ofEpochDay(today)}.csv")
        }
        if (message != 0) {
            Text(stringResource(message), style = MaterialTheme.typography.bodySmall, color = colors.primary)
        }
    }
}

@Composable
private fun BillCard(
    bill: Bill, highlighted: Boolean,
    onPay: () -> Unit, onCopy: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val today = LocalDate.now().toEpochDay()
    val late = bill.overdue(today)
    Surface(
        shape = MaterialTheme.shapes.large,
        border = when {
            highlighted -> BorderStroke(2.dp, colors.tertiary)
            late -> BorderStroke(1.dp, colors.error)
            else -> null
        },
        color = colors.surface
    ) {
        QCard(Modifier.fillMaxWidth(), onClick = onEdit, padding = 12.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(billIcon(bill.type), 40.dp)
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(bill.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        stringResource(billTypeLabel(bill.type)) + " · " + dayText(bill.due),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                Text(
                    "${amountText(bill.amount)} ${bill.currency}",
                    style = LocaleNumberFormatter.tabular(MaterialTheme.typography.titleMedium)
                        .copy(textDirection = TextDirection.Ltr)
                )
            }
            if (bill.reference.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.bill_reference) + ": " + bill.reference,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall
                    )
                    IconButton(onClick = onCopy) { Icon(QIcons.Copy, stringResource(R.string.reference_copy)) }
                }
            }
            if (bill.notes.isNotEmpty()) Text(bill.notes, style = MaterialTheme.typography.bodySmall)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!bill.paid) {
                    Pill(
                        countdownLabel(bill.due),
                        color = if (late) colors.errorContainer else colors.primaryContainer,
                        content = if (late) colors.onErrorContainer else colors.onPrimaryContainer
                    )
                }
                if (bill.repeat > 0) Pill(stringResource(repeatLabel(bill.repeat)))
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onPay) {
                    Text(stringResource(if (bill.paid) R.string.paid_label else R.string.pay))
                }
                IconButton(onClick = onDelete) {
                    Icon(QIcons.Trash, stringResource(R.string.delete), tint = colors.error)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BillEditor(bill: Bill, onClose: () -> Unit, onSave: (Bill) -> Unit) {
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf(bill.name) }
    var type by rememberSaveable { mutableStateOf(bill.type) }
    var amount by rememberSaveable { mutableStateOf(if (bill.amount == 0.0) "" else amountText(bill.amount)) }
    var currency by rememberSaveable { mutableStateOf(bill.currency) }
    var due by rememberSaveable { mutableStateOf(bill.due) }
    var notes by rememberSaveable { mutableStateOf(bill.notes) }
    var reference by rememberSaveable { mutableStateOf(bill.reference) }
    var reminder by rememberSaveable { mutableStateOf(bill.reminder) }
    var remindDays by rememberSaveable { mutableStateOf(bill.remindDays) }
    var repeat by rememberSaveable { mutableStateOf(bill.repeat) }
    val value = LocaleNumberFormatter.westernDigits(amount).replace(',', '.').replace('٫', '.').toDoubleOrNull()
    val typeName = stringResource(billTypeLabel(type))

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding()
                .padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionHeader(QIcons.Receipt, stringResource(if (bill.id == 0L) R.string.new_bill else R.string.edit_bill))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BillType.values().forEach {
                    FilterChip(
                        selected = type == it,
                        onClick = { type = it },
                        label = { Text(stringResource(billTypeLabel(it))) },
                        leadingIcon = { Icon(billIcon(it), null, Modifier.height(16.dp)) }
                    )
                }
            }
            QField(name, { name = it }, stringResource(R.string.bill_name_optional), icon = QIcons.Edit)
            QField(amount, { amount = it }, stringResource(R.string.amount), keyboard = KeyboardType.Decimal)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOf("DZD", "MAD", "EUR", "USD") + bill.currency).distinct().forEach {
                    FilterChip(selected = currency == it, onClick = { currency = it }, label = { Text(it) })
                }
            }
            SecondaryButton(stringResource(R.string.bill_due) + ": " + dayText(due), icon = QIcons.Calendar) {
                showDatePicker(context, due) { due = it }
            }
            SectionLabel(stringResource(R.string.bill_repeat))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOf(0, 1, 2, 3, 12) + bill.repeat).distinct().forEach {
                    FilterChip(selected = repeat == it, onClick = { repeat = it }, label = { Text(stringResource(repeatLabel(it))) })
                }
            }
            if (repeat > 0) {
                Text(
                    stringResource(R.string.repeat_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.remind_before), Modifier.weight(1f))
                Switch(reminder, { reminder = it })
            }
            if (reminder) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (listOf(1, 3, 5, 7) + bill.remindDays).distinct().sorted().forEach {
                        FilterChip(
                            selected = remindDays == it,
                            onClick = { remindDays = it },
                            label = { Text(pluralStringResource(R.plurals.bill_days, it, it)) }
                        )
                    }
                }
            }
            QField(reference, { reference = it.take(40) }, stringResource(R.string.bill_reference_optional))
            QField(notes, { notes = it }, stringResource(R.string.notes_optional), singleLine = false, minLines = 2)
            PrimaryButton(stringResource(R.string.save), enabled = value != null && value >= 0 && value.isFinite()) {
                val anchor = if (due != bill.due || bill.anchor == 0) LocalDate.ofEpochDay(due).dayOfMonth else bill.anchor
                onSave(
                    bill.copy(
                        name = name.trim().ifEmpty { typeName }, type = type, amount = value ?: 0.0,
                        currency = currency, due = due, notes = notes.trim(), reminder = reminder,
                        remindDays = remindDays, repeat = repeat, reference = reference.trim(), anchor = anchor
                    )
                )
            }
        }
    }
}
