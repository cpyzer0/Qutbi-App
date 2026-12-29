package com.qutbi.app.ui

import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.qutbi.app.R
import com.qutbi.app.RecordsViewModel
import com.qutbi.app.data.KIND_RESOURCE
import com.qutbi.app.data.KIND_STUDY
import com.qutbi.app.data.Resource
import com.qutbi.app.data.StudyItem
import com.qutbi.app.data.StudyType
import com.qutbi.app.data.resources
import com.qutbi.app.data.studyItems
import com.qutbi.app.data.webAddress
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.launch

private fun studyLabel(type: StudyType): Int = when (type) {
    StudyType.HOMEWORK -> R.string.study_homework
    StudyType.MEMORIZATION -> R.string.study_memorization
    StudyType.EXAM -> R.string.study_exam
    StudyType.TASK -> R.string.study_task
}

@Composable
fun StudyScreen(records: RecordsViewModel, highlight: Long = 0) {
    val today = LocalDate.now().toEpochDay()
    val all = records.all.studyItems()
    val resources = records.all.resources()
    var tab by rememberSaveable { mutableStateOf(0) }
    var subject by rememberSaveable { mutableStateOf("") }
    var item by remember { mutableStateOf<StudyItem?>(null) }
    var resource by remember { mutableStateOf<Resource?>(null) }
    var cheer by remember { mutableStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val deleted = stringResource(R.string.deleted_item)
    val undo = stringResource(R.string.undo)

    // A reminder opens the tab that holds its item.
    LaunchedEffect(highlight, all.size) {
        val found = all.firstOrNull { it.id == highlight }
        if (found != null) tab = if (found.type == StudyType.EXAM || found.type == StudyType.MEMORIZATION) 1 else 0
    }

    val inTab = all.filter {
        val exams = it.type == StudyType.EXAM || it.type == StudyType.MEMORIZATION
        exams == (tab == 1)
    }
    val subjects = (if (tab == 2) resources.map { it.subject } else inTab.map { it.subject })
        .filter { it.isNotEmpty() }.distinct()
    val chosen = if (subject in subjects) subject else ""
    val items = inTab.filter { chosen.isEmpty() || it.subject == chosen }.sortedBy { it.due }
    val groups = listOf(
        R.string.group_late to items.filter { it.overdue(today) },
        R.string.group_next to items.filter { !it.done && it.due >= today },
        R.string.group_done to items.filter { it.done }
    )
    val mood = if (all.any { it.pressing(today) }) BearMood.ALERT else BearMood.CALM

    fun <T> remove(id: Long, kind: String, json: T, data: (T) -> org.json.JSONObject) {
        records.delete(id)
        scope.launch {
            val result = snackbar.showSnackbar(deleted, undo, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) records.save(0, kind, data(json))
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                QCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                    BearStage(
                        PandaSkin, Pose.READ, mood,
                        stringResource(if (mood == BearMood.ALERT) R.string.panda_alert else R.string.panda_calm),
                        celebrate = cheer
                    )
                }
            }
            item { NotificationBanner() }
            item {
                Segmented(
                    listOf(
                        stringResource(R.string.tab_homework),
                        stringResource(R.string.tab_exams),
                        stringResource(R.string.tab_resources)
                    ),
                    tab
                ) { tab = it }
            }
            if (subjects.isNotEmpty()) {
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(chosen.isEmpty(), { subject = "" }, { Text(stringResource(R.string.filter_all)) })
                        subjects.forEach { name ->
                            FilterChip(chosen == name, { subject = name }, { Text(name) })
                        }
                    }
                }
            }
            if (tab == 2) {
                items(resources.filter { chosen.isEmpty() || it.subject == chosen }, key = { "r${it.id}" }) { r ->
                    ResourceCard(r, onEdit = { resource = r }, onDelete = {
                        remove(r.id, KIND_RESOURCE, r) { it.json() }
                    })
                }
                if (resources.isEmpty()) item { Nothing() }
            } else {
                groups.forEach { (title, group) ->
                    if (group.isNotEmpty()) {
                        item(key = "g$title") { SectionLabel(stringResource(title)) }
                        items(group, key = { "s${it.id}" }) { study ->
                            StudyCard(
                                study,
                                onToggle = {
                                    if (!study.done) cheer++
                                    records.save(study.id, KIND_STUDY, study.copy(done = !study.done).json())
                                },
                                onEdit = { item = study },
                                onDelete = { remove(study.id, KIND_STUDY, study) { it.json() } }
                            )
                        }
                    }
                }
                if (items.isEmpty()) item { Nothing() }
            }
        }
        FloatingActionButton(
            onClick = {
                when (tab) {
                    2 -> resource = Resource(title = "", url = "")
                    else -> item = StudyItem(
                        title = "", subject = chosen,
                        type = if (tab == 1) StudyType.EXAM else StudyType.HOMEWORK, due = today + 1
                    )
                }
            },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ) { Icon(QIcons.Plus, stringResource(if (tab == 2) R.string.new_resource else R.string.new_study)) }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 80.dp))
    }

    item?.let { edited ->
        StudyEditor(edited, onClose = { item = null }) {
            records.save(it.id, KIND_STUDY, it.json())
            item = null
        }
    }
    resource?.let { edited ->
        ResourceEditor(edited, onClose = { resource = null }) {
            records.save(it.id, KIND_RESOURCE, it.json())
            resource = null
        }
    }
}

@Composable
private fun Nothing() {
    Text(
        stringResource(R.string.no_study),
        Modifier.fillMaxWidth().padding(24.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium
    )
}

@Composable
private fun StudyCard(study: StudyItem, onToggle: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val late = study.overdue(LocalDate.now().toEpochDay())
    QCard(Modifier.fillMaxWidth(), onClick = onEdit, padding = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(study.done, { onToggle() })
            Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                Text(
                    study.title,
                    style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (study.done) TextDecoration.LineThrough else null
                )
                val time = if (study.minute < 0) "" else
                    " " + String.format(Locale.US, "%02d:%02d", study.minute / 60, study.minute % 60)
                Text(
                    listOf(stringResource(studyLabel(study.type)), study.subject, dayText(study.due) + time)
                        .filter { it.isNotEmpty() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (late) colors.error else colors.onSurfaceVariant
                )
                if (!study.done) {
                    Text(
                        countdownLabel(study.due),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (late) colors.error else colors.primary
                    )
                }
                if (study.notes.isNotEmpty()) Text(study.notes, style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = onDelete) {
                Icon(QIcons.Trash, stringResource(R.string.delete), tint = colors.error)
            }
        }
    }
}

@Composable
private fun ResourceCard(resource: Resource, onEdit: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val noApp = stringResource(R.string.no_app)
    val video = resource.videoId != null
    QCard(Modifier.fillMaxWidth(), onClick = onEdit, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(if (video) QIcons.Video else QIcons.Globe, 40.dp)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(resource.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    resource.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (video) Pill(stringResource(R.string.youtube))
        }
        if (resource.subject.isNotEmpty()) Text(resource.subject, style = MaterialTheme.typography.labelSmall)
        if (resource.notes.isNotEmpty()) Text(resource.notes, style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(resource.url)))
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(context, noApp, Toast.LENGTH_SHORT).show()
                }
            }) { Text(stringResource(R.string.open_link)) }
            TextButton(onClick = {
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText(resource.title, resource.url))
            }) { Text(stringResource(R.string.copy_link)) }
            Box(Modifier.weight(1f))
            IconButton(onClick = onDelete) {
                Icon(QIcons.Trash, stringResource(R.string.delete), tint = colors.error)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudyEditor(study: StudyItem, onClose: () -> Unit, onSave: (StudyItem) -> Unit) {
    val context = LocalContext.current
    var title by rememberSaveable { mutableStateOf(study.title) }
    var subject by rememberSaveable { mutableStateOf(study.subject) }
    var type by rememberSaveable { mutableStateOf(study.type) }
    var due by rememberSaveable { mutableStateOf(study.due) }
    var minute by rememberSaveable { mutableStateOf(study.minute) }
    var notes by rememberSaveable { mutableStateOf(study.notes) }
    var reminder by rememberSaveable { mutableStateOf(study.reminder) }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding()
                .padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionHeader(QIcons.Study, stringResource(if (study.id == 0L) R.string.new_study else R.string.edit_study))
            QField(title, { title = it }, stringResource(R.string.title), icon = QIcons.Edit)
            QField(subject, { subject = it }, stringResource(R.string.subject), icon = QIcons.Tag)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StudyType.values().forEach {
                    FilterChip(type == it, { type = it }, { Text(stringResource(studyLabel(it))) })
                }
            }
            SecondaryButton(dayText(due), icon = QIcons.Calendar) { showDatePicker(context, due) { due = it } }
            SecondaryButton(
                if (minute < 0) stringResource(R.string.pick_time)
                else String.format(Locale.US, "%02d:%02d", minute / 60, minute % 60),
                icon = QIcons.Clock
            ) {
                val start = if (minute < 0) 8 * 60 else minute
                TimePickerDialog(context, { _, h, m -> minute = h * 60 + m }, start / 60, start % 60, true).show()
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.remind_me), Modifier.weight(1f))
                Switch(reminder, { reminder = it })
            }
            QField(notes, { notes = it }, stringResource(R.string.notes_optional), singleLine = false, minLines = 2)
            PrimaryButton(stringResource(R.string.save), enabled = title.isNotBlank()) {
                onSave(
                    study.copy(
                        title = title.trim(), subject = subject.trim(), type = type, due = due,
                        minute = minute, notes = notes.trim(), reminder = reminder
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResourceEditor(resource: Resource, onClose: () -> Unit, onSave: (Resource) -> Unit) {
    var title by rememberSaveable { mutableStateOf(resource.title) }
    var url by rememberSaveable { mutableStateOf(resource.url) }
    var subject by rememberSaveable { mutableStateOf(resource.subject) }
    var notes by rememberSaveable { mutableStateOf(resource.notes) }
    val address = webAddress(url)

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding()
                .padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionHeader(QIcons.Video, stringResource(R.string.new_resource))
            QField(title, { title = it }, stringResource(R.string.title), icon = QIcons.Edit)
            QField(url, { url = it }, stringResource(R.string.link), icon = QIcons.Globe)
            if (url.isNotBlank() && address == null) {
                Text(stringResource(R.string.bad_link), color = MaterialTheme.colorScheme.error)
            }
            QField(subject, { subject = it }, stringResource(R.string.subject), icon = QIcons.Tag)
            QField(notes, { notes = it }, stringResource(R.string.notes_optional), singleLine = false, minLines = 2)
            PrimaryButton(stringResource(R.string.save), enabled = title.isNotBlank() && address != null) {
                onSave(
                    resource.copy(
                        title = title.trim(), url = address.orEmpty(), subject = subject.trim(), notes = notes.trim()
                    )
                )
            }
        }
    }
}
