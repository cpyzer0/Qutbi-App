package com.qutbi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.qutbi.app.AI_CANCELLED
import com.qutbi.app.AI_DONE
import com.qutbi.app.AI_FAILED
import com.qutbi.app.AI_PENDING
import com.qutbi.app.AiMessage
import com.qutbi.app.AiProposal
import com.qutbi.app.AiViewModel
import com.qutbi.app.R
import com.qutbi.app.RecordsViewModel
import com.qutbi.app.data.AiChange
import com.qutbi.app.data.Bill
import com.qutbi.app.data.KIND_BILL
import com.qutbi.app.data.KIND_STUDY
import com.qutbi.app.data.StudyItem
import com.qutbi.app.data.Task
import com.qutbi.app.data.aiContext
import com.qutbi.app.data.bills
import com.qutbi.app.data.studyItems
import com.qutbi.app.ui.theme.textDirection
import java.time.LocalDate
import org.json.JSONObject

private val YES = setOf("نعم", "اي", "إي", "ايه", "إيه", "واه", "أكد", "اكد", "موافق", "اوكي", "ok", "oui")
private val NO = setOf("لا", "الغ", "الغي", "ألغ", "ألغي", "إلغاء", "الغاء", "non")

/** Where each page name of the server leads: tab to More page. The vault is deliberately absent. */
private val PLACES = mapOf(
    "home" to (0 to 0), "tasks" to (1 to 0), "converter" to (3 to 0),
    "notes" to (4 to 1), "quran" to (4 to 2), "prayer" to (4 to 3), "backup" to (4 to 5),
    "settings" to (4 to 6), "bills" to (4 to 7), "study" to (4 to 8), "library" to (4 to 9)
)

/** Qutbi AI: a chat with the Python assistant. Nothing changes until the user confirms. */
@Composable
fun AssistantsScreen(
    ai: AiViewModel,
    tasks: List<Task>,
    records: RecordsViewModel,
    onToggle: (Task) -> Unit,
    onAdd: (Task) -> Unit,
    onOpen: (Int, Int) -> Unit
) {
    val context = LocalContext.current
    var input by rememberSaveable { mutableStateOf("") }
    var setup by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()

    fun apply(proposal: AiProposal) {
        if (proposal.status != AI_PENDING) return
        val today = LocalDate.now().toEpochDay()
        var done = true
        when (val change = proposal.change) {
            is AiChange.AddTask ->
                onAdd(Task(title = change.title, dueDay = change.due, priority = change.priority))
            is AiChange.AddNote -> records.save(
                0, "note",
                JSONObject().put("title", change.title).put("body", change.body)
                    .put("category", "").put("favorite", false).put("day", today)
            )
            is AiChange.AddBill -> records.save(
                0, KIND_BILL,
                Bill(
                    name = change.name, type = change.type, amount = change.amount,
                    currency = change.currency, due = change.due
                ).json()
            )
            is AiChange.AddStudy -> records.save(
                0, KIND_STUDY,
                StudyItem(title = change.title, subject = change.subject, type = change.type, due = change.due).json()
            )
            is AiChange.CompleteTask -> {
                val task = tasks.firstOrNull { it.id == change.id && !it.done }
                if (task != null) onToggle(task) else done = false
            }
            is AiChange.CompleteStudy -> {
                val item = records.all.studyItems().firstOrNull { it.id == change.id && !it.done }
                if (item != null) records.save(item.id, KIND_STUDY, item.copy(done = true).json()) else done = false
            }
            is AiChange.PayBill -> {
                val bill = records.all.bills().firstOrNull { it.id == change.id && !it.paid }
                if (bill != null) records.save(bill.id, KIND_BILL, bill.copy(paid = true, paidDay = today).json())
                else done = false
            }
        }
        proposal.status = if (done) AI_DONE else AI_FAILED
    }

    fun send(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || ai.busy) return
        if (!ai.settings.ready) {
            setup = true
            return
        }
        input = ""
        val waiting = ai.pending
        val word = text.lowercase()
        when {
            waiting.isNotEmpty() && word in YES -> {
                ai.addMine(text)
                waiting.forEach { apply(it) }
            }
            waiting.isNotEmpty() && word in NO -> {
                ai.addMine(text)
                waiting.forEach { it.status = AI_CANCELLED }
            }
            else -> ai.send(text, aiContext(context, tasks, records.all))
        }
    }

    LaunchedEffect(ai.page) {
        val name = ai.page
        if (name != null) {
            ai.page = null
            val place = PLACES[name]
            if (place != null) onOpen(place.first, place.second)
        }
    }
    LaunchedEffect(ai.messages.lastOrNull()?.id) {
        if (ai.messages.isNotEmpty()) list.animateScrollToItem(ai.messages.size)
    }

    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Bear(Modifier.height(48.dp), pose = if (ai.busy) Pose.READ else Pose.WAVE)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Qutbi AI", style = MaterialTheme.typography.titleMedium)
                Line(stringResource(if (ai.busy) R.string.ai_thinking else R.string.ai_tagline))
            }
            if (ai.messages.isNotEmpty()) {
                IconButton(onClick = { ai.clear() }) { Icon(QIcons.Trash, stringResource(R.string.ai_clear)) }
            }
            IconButton(onClick = { setup = true }) { Icon(QIcons.Settings, stringResource(R.string.ai_setup)) }
        }

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp),
            state = list,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "hello") {
                Bubble(false) {
                    Said(stringResource(R.string.ai_hello))
                    if (!ai.settings.ready) {
                        TextButton(onClick = { setup = true }) { Text(stringResource(R.string.ai_setup)) }
                    }
                }
            }
            items(ai.messages, key = { it.id }) { message -> Message(message) { apply(it) } }
        }

        if (ai.busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        val chips = listOf(R.string.ai_chip_today, R.string.ai_chip_plan, R.string.ai_chip_bills, R.string.ai_chip_add)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(chips) { chip ->
                val text = stringResource(chip)
                AssistChip(
                    onClick = { send(text) },
                    enabled = !ai.busy,
                    label = { Text(text, style = TextStyle(textDirection = textDirection(text))) }
                )
            }
        }

        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.take(500) },
                placeholder = { Text(stringResource(R.string.ai_hint)) },
                maxLines = 4,
                shape = RoundedCornerShape(24.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send(input) }),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            FilledIconButton(
                onClick = { send(input) },
                enabled = input.isNotBlank() && !ai.busy,
                modifier = Modifier.size(52.dp)
            ) {
                Icon(QIcons.Back, stringResource(R.string.ai_send), Modifier.rotate(180f))
            }
        }
    }

    if (setup) Setup(ai) { setup = false }
}

@Composable
private fun Line(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall.copy(textDirection = textDirection(text)),
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun Said(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium.copy(textDirection = textDirection(text)))
}

@Composable
private fun Bubble(mine: Boolean, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) { content() }
        }
    }
}

@Composable
private fun Message(message: AiMessage, onConfirm: (AiProposal) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Bubble(message.mine) { Said(message.text) }
        message.proposals.forEach { proposal ->
            Proposal(proposal) { onConfirm(proposal) }
        }
        val waiting = message.proposals.filter { it.status == AI_PENDING }
        if (waiting.size > 1) {
            PrimaryButton(stringResource(R.string.ai_confirm_all), icon = QIcons.Check) {
                waiting.forEach { onConfirm(it) }
            }
        }
    }
}

/** The card is written from the checked values, so it shows exactly what will be saved. */
@Composable
private fun Proposal(proposal: AiProposal, onConfirm: () -> Unit) {
    val title: Int
    val detail: String
    when (val change = proposal.change) {
        is AiChange.AddTask -> {
            title = R.string.ai_add_task
            detail = change.title + "\n" + dayText(change.due)
        }
        is AiChange.AddNote -> {
            title = R.string.ai_add_note
            detail = change.title + "\n" + change.body
        }
        is AiChange.AddBill -> {
            title = R.string.ai_add_bill
            detail = change.name + " · " + change.amount + " " + change.currency + "\n" + dayText(change.due)
        }
        is AiChange.AddStudy -> {
            title = R.string.ai_add_study
            detail = change.title + "\n" + dayText(change.due)
        }
        is AiChange.CompleteTask -> {
            title = R.string.ai_complete
            detail = change.title
        }
        is AiChange.CompleteStudy -> {
            title = R.string.ai_complete
            detail = change.title
        }
        is AiChange.PayBill -> {
            title = R.string.ai_pay
            detail = change.name
        }
    }
    QCard(Modifier.fillMaxWidth(), padding = 12.dp) {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
        Said(detail)
        if (proposal.status == AI_PENDING) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onConfirm) { Text(stringResource(R.string.ai_confirm)) }
                TextButton(onClick = { proposal.status = AI_CANCELLED }) { Text(stringResource(R.string.cancel)) }
            }
        } else {
            Line(
                stringResource(
                    when (proposal.status) {
                        AI_DONE -> R.string.done
                        AI_FAILED -> R.string.ai_failed
                        else -> R.string.ai_cancelled
                    }
                )
            )
        }
    }
}

@Composable
private fun Setup(ai: AiViewModel, onClose: () -> Unit) {
    var url by rememberSaveable { mutableStateOf(ai.settings.url) }
    var key by rememberSaveable { mutableStateOf(ai.settings.key) }
    val valid = url.trim().startsWith("https://") && key.trim().length >= 16
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.ai_setup)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                QField(url, { url = it }, stringResource(R.string.ai_url))
                QField(key, { key = it }, stringResource(R.string.ai_key), secret = true)
                Line(stringResource(R.string.ai_privacy))
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                ai.settings.url = url
                ai.settings.key = key
                onClose()
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } }
    )
}
