package com.qutbi.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.qutbi.app.R
import com.qutbi.app.RecordsViewModel
import com.qutbi.app.data.FocusSettings
import com.qutbi.app.data.LONG_BREAK_EVERY
import com.qutbi.app.data.Phase
import com.qutbi.app.data.Pomodoro
import com.qutbi.app.data.Record
import com.qutbi.app.data.Run
import com.qutbi.app.data.studyItems
import com.qutbi.app.reminders.Focus
import com.qutbi.app.reminders.KIND_FOCUS
import com.qutbi.app.ui.theme.textDirection
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.delay
import org.json.JSONException
import org.json.JSONObject

/** Today's focus history: completed sessions, their minutes, and sessions cut short. */
class FocusDay(val completed: Int, val minutes: Int, val interrupted: Int)

fun focusDay(records: List<Record>, day: Long = LocalDate.now().toEpochDay()): FocusDay {
    var completed = 0
    var millis = 0L
    var interrupted = 0
    records.filter { it.kind == KIND_FOCUS }.forEach {
        try {
            val o = JSONObject(it.data)
            if (o.getLong("day") == day) {
                if (o.getBoolean("completed")) {
                    completed++
                    millis += o.getLong("millis")
                } else interrupted++
            }
        } catch (e: JSONException) {
            // A damaged entry is not counted.
        }
    }
    return FocusDay(completed, (millis / 60_000L).toInt(), interrupted)
}

private fun phaseLabel(phase: Phase): Int = when (phase) {
    Phase.FOCUS -> R.string.phase_focus
    Phase.SHORT_BREAK -> R.string.phase_short
    Phase.LONG_BREAK -> R.string.phase_long
}

private fun clockText(millis: Long): String {
    val seconds = (millis + 999) / 1000
    return String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60)
}

@Composable
fun FocusScreen(records: RecordsViewModel) {
    val context = LocalContext.current.applicationContext
    var session by remember { mutableStateOf(Focus.session(context)) }
    var settings by remember { mutableStateOf(Focus.settings(context)) }
    var now by remember { mutableStateOf(Focus.clock(context)) }
    var confirm by rememberSaveable { mutableStateOf("") }
    var setup by rememberSaveable { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }

    fun refresh() {
        now = Focus.clock(context)
        session = Focus.session(context)
    }

    fun act(block: () -> Unit) {
        block()
        refresh()
        records.reload()
    }

    // The loop only redraws; the time left always comes from the stored end time.
    LaunchedEffect(Unit) {
        records.reload()
        while (true) {
            val finished = Focus.settle(context)
            val before = session.run
            refresh()
            if (finished || before != session.run) records.reload()
            delay(500)
        }
    }

    val items = records.all.studyItems()
    val task = items.firstOrNull { it.id == session.taskId }
    val upcoming = Pomodoro.upcoming(session)
    val shown = if (session.active) session.phase else upcoming
    val left = if (session.active) Pomodoro.remaining(session, now) else settings.millis(upcoming)
    val progress = if (session.active && session.total > 0) 1f - left.toFloat() / session.total else 0f
    val cycle = Pomodoro.cycleOn(session, LocalDate.now().toEpochDay())
    val stats = focusDay(records.all)
    val colors = MaterialTheme.colorScheme

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        NotificationBanner()
        Centered(stringResource(phaseLabel(shown)), MaterialTheme.typography.titleLarge)
        ProgressRing(progress, 240.dp, color = if (shown == Phase.FOCUS) colors.primary else colors.tertiary) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    clockText(left),
                    style = MaterialTheme.typography.displayMedium.copy(textDirection = TextDirection.Ltr)
                )
                Centered(
                    stringResource(
                        when (session.run) {
                            Run.RUNNING -> R.string.focus_running
                            Run.PAUSED -> R.string.focus_paused
                            Run.FINISHED -> R.string.focus_finished
                            Run.IDLE -> R.string.focus_ready
                        }
                    ),
                    MaterialTheme.typography.bodyMedium
                )
            }
        }
        Centered(
            stringResource(R.string.focus_round, cycle % LONG_BREAK_EVERY, LONG_BREAK_EVERY),
            MaterialTheme.typography.bodySmall
        )

        QCard(Modifier.fillMaxWidth(), padding = 12.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val panda = remember { bearAvatar(PandaSkin).asImageBitmap() }
                Image(panda, null, Modifier.size(44.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    val title = task?.title ?: stringResource(R.string.focus_general)
                    Text(title, style = MaterialTheme.typography.titleMedium.copy(textDirection = textDirection(title)))
                    if (task != null && task.subject.isNotEmpty()) {
                        Text(task.subject, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (!session.active) {
                    Box {
                        TextButton(onClick = { picking = true }) { Text(stringResource(R.string.focus_change)) }
                        DropdownMenu(picking, { picking = false }) {
                            DropdownMenuItem(
                                { Text(stringResource(R.string.focus_general)) },
                                { picking = false; act { Focus.choose(context, 0) } }
                            )
                            items.filter { !it.done }.sortedBy { it.due }.forEach { item ->
                                DropdownMenuItem(
                                    { Text(item.title) },
                                    { picking = false; act { Focus.choose(context, item.id) } }
                                )
                            }
                        }
                    }
                }
            }
        }

        when (session.run) {
            Run.IDLE -> PrimaryButton(stringResource(R.string.focus_start), icon = QIcons.Play) {
                act { Focus.start(context) }
            }
            Run.RUNNING -> PrimaryButton(stringResource(R.string.focus_pause)) { act { Focus.pause(context) } }
            Run.PAUSED -> PrimaryButton(stringResource(R.string.focus_resume)) { act { Focus.resume(context) } }
            Run.FINISHED -> {
                PrimaryButton(
                    stringResource(
                        when (upcoming) {
                            Phase.FOCUS -> R.string.focus_next
                            Phase.SHORT_BREAK -> R.string.start_short
                            Phase.LONG_BREAK -> R.string.start_long
                        }
                    )
                ) { act { Focus.start(context) } }
                if (upcoming != Phase.FOCUS) {
                    SecondaryButton(stringResource(R.string.skip_break)) { act { Focus.skip(context) } }
                }
            }
        }
        if (session.active) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(stringResource(R.string.focus_skip), Modifier.weight(1f)) {
                    if (session.phase == Phase.FOCUS) confirm = "skip" else act { Focus.skip(context) }
                }
                SecondaryButton(stringResource(R.string.focus_end), Modifier.weight(1f)) { confirm = "end" }
            }
        }

        QCard(Modifier.fillMaxWidth(), padding = 12.dp) {
            Text(stringResource(R.string.focus_today), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.stat_sessions, stats.completed))
            Text(stringResource(R.string.stat_minutes, stats.minutes))
            if (stats.interrupted > 0) Text(stringResource(R.string.stat_interrupted, stats.interrupted))
        }
        TextButton(onClick = { setup = true }) { Text(stringResource(R.string.focus_settings)) }
    }

    if (confirm.isNotEmpty()) {
        val ending = confirm == "end"
        AlertDialog(
            onDismissRequest = { confirm = "" },
            title = { Text(stringResource(if (ending) R.string.focus_end else R.string.focus_skip)) },
            text = { Text(stringResource(R.string.focus_not_counted)) },
            confirmButton = {
                TextButton(onClick = {
                    act { if (ending) Focus.end(context) else Focus.skip(context) }
                    confirm = ""
                }) { Text(stringResource(if (ending) R.string.focus_end else R.string.focus_skip)) }
            },
            dismissButton = { TextButton(onClick = { confirm = "" }) { Text(stringResource(R.string.cancel)) } }
        )
    }
    if (setup) {
        Durations(settings, { setup = false }) {
            Focus.saveSettings(context, it)
            settings = Focus.settings(context)
            setup = false
        }
    }
}

@Composable
private fun Centered(text: String, style: TextStyle) {
    Text(text, style = style.copy(textAlign = TextAlign.Center, textDirection = textDirection(text)))
}

@Composable
private fun Durations(current: FocusSettings, onClose: () -> Unit, onSave: (FocusSettings) -> Unit) {
    var focus by rememberSaveable { mutableStateOf(current.focus.toString()) }
    var short by rememberSaveable { mutableStateOf(current.short.toString()) }
    var long by rememberSaveable { mutableStateOf(current.long.toString()) }
    var sound by rememberSaveable { mutableStateOf(current.sound) }
    val value = FocusSettings(focus.toIntOrNull() ?: 0, short.toIntOrNull() ?: 0, long.toIntOrNull() ?: 0, sound)

    @Composable
    fun Minutes(text: String, label: Int, onChange: (String) -> Unit) {
        OutlinedTextField(
            text, { onChange(it.filter { c -> c.isDigit() }.take(3)) },
            label = { Text(stringResource(label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.focus_settings)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Minutes(focus, R.string.minutes_focus) { focus = it }
                Minutes(short, R.string.minutes_short) { short = it }
                Minutes(long, R.string.minutes_long) { long = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.focus_sound), Modifier.weight(1f))
                    Switch(sound, { sound = it })
                }
                Text(stringResource(R.string.focus_settings_note), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(enabled = value.valid, onClick = { onSave(value) }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } }
    )
}
