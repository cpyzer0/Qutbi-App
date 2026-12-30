package com.qutbi.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.qutbi.app.R
import com.qutbi.app.RecordsViewModel
import com.qutbi.app.data.Quran
import com.qutbi.app.ui.theme.LocalQutbiColors
import com.qutbi.app.ui.theme.LocaleNumberFormatter
import java.time.LocalDate
import org.json.JSONObject

private const val HIFZ = "hifz"

/** Days until the next revision, growing with each successful one. */
private val INTERVALS = longArrayOf(1, 3, 7, 14, 30)

/** The memorisation journal: where the user is, what comes next, and revisions. */
@Composable
fun HifzTab(quran: Quran, model: RecordsViewModel, open: (Int, Int) -> Unit) {
    val today = LocalDate.now().toEpochDay()
    val record = model.all.firstOrNull { it.kind == HIFZ }
    val data = record?.let { JSONObject(it.data) } ?: JSONObject()
    // Older portions, saved ayah by ayah, keep their revision schedule.
    val portions = model.all.filter { it.kind == "quran" }.map { it to JSONObject(it.data) }
        .sortedBy { it.second.optLong("next") }

    fun save(key: String, place: Place) {
        val next = JSONObject(data.toString())
            .put(key, JSONObject().put("hizb", place.hizb).put("unit", place.unit).put("part", place.part))
        model.save(record?.id ?: 0, HIFZ, next)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val current = Place.from(data.optJSONObject("current"))
        val target = Place.from(data.optJSONObject("target"))
        QCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProgressRing(current.hizb / 60f, 96.dp, color = LocalQutbiColors.current.accentGold) {
                    Text(LocaleNumberFormatter.number(current.hizb), style = MaterialTheme.typography.titleLarge)
                }
                Text(
                    stringResource(R.string.hifz_intro),
                    Modifier.weight(1f).padding(horizontal = 12.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
                Bear(Modifier.height(96.dp), pose = Pose.READ)
            }
        }
        PlaceCard(quran, stringResource(R.string.hifz_current), current, { save("current", it) }, open)
        PlaceCard(quran, stringResource(R.string.hifz_target), target, { save("target", it) }, open)

        if (portions.isNotEmpty()) SectionHeader(QIcons.Check, stringResource(R.string.hifz_revisions))
        portions.forEach { (item, p) ->
            val due = p.optLong("next") <= today
            QCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(
                                R.string.portion,
                                SURAHS.getOrElse(p.optInt("surah") - 1) { "" },
                                LocaleNumberFormatter.number(p.optInt("from")),
                                LocaleNumberFormatter.number(p.optInt("to"))
                            ),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            stringResource(
                                R.string.revision_info,
                                LocaleNumberFormatter.number(p.optInt("count")),
                                dayText(p.optLong("next"))
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (due) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(enabled = due, onClick = {
                        val count = p.optInt("count") + 1
                        p.put("count", count).put("next", today + INTERVALS[minOf(count, INTERVALS.size - 1)])
                        model.save(item.id, "quran", p)
                    }) { Icon(QIcons.Check, stringResource(R.string.revised)) }
                    IconButton(onClick = { model.delete(item.id) }) {
                        Icon(QIcons.Trash, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

/** A hizb, or one of its 4 quarters (unit 1) or 8 eighths (unit 2). */
private class Place(val hizb: Int, val unit: Int, val part: Int) {
    val parts get() = when (unit) { 1 -> 4; 2 -> 8; else -> 1 }

    companion object {
        fun from(json: JSONObject?) = Place(
            (json?.optInt("hizb", 1) ?: 1).coerceIn(1, 60),
            (json?.optInt("unit", 0) ?: 0).coerceIn(0, 2),
            (json?.optInt("part", 1) ?: 1).coerceIn(1, 8)
        )
    }
}

@Composable
private fun PlaceCard(
    quran: Quran, title: String, place: Place, change: (Place) -> Unit, open: (Int, Int) -> Unit
) {
    val part = place.part.coerceAtMost(place.parts)
    val start = when (place.unit) {
        2 -> quran.eighths[(place.hizb - 1) * 8 + part - 1]
        1 -> quran.quarters[(place.hizb - 1) * 4 + part - 1]
        else -> quran.quarters[(place.hizb - 1) * 4]
    }
    QCard(Modifier.fillMaxWidth()) {
        SectionHeader(QIcons.Quran, title)
        Stepper(stringResource(R.string.hifz_hizb), place.hizb, 60) { change(Place(it, place.unit, part)) }
        Segmented(
            listOf(
                stringResource(R.string.hifz_whole), stringResource(R.string.hifz_quarter),
                stringResource(R.string.hifz_eighth)
            ),
            place.unit
        ) { change(Place(place.hizb, it, 1)) }
        if (place.unit != 0) {
            val label = stringResource(if (place.unit == 1) R.string.hifz_quarter else R.string.hifz_eighth)
            Stepper(label, part, place.parts) { change(Place(place.hizb, place.unit, it)) }
        }
        TextButton(onClick = { open(start.surah, start.ayah) }) {
            Text(
                stringResource(
                    R.string.hifz_starts,
                    SURAHS[start.surah - 1],
                    LocaleNumberFormatter.number(start.ayah)
                )
            )
        }
        if (place.unit == 2) Text(
            stringResource(R.string.hifz_eighth_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun Stepper(label: String, value: Int, max: Int, change: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        TextButton(enabled = value > 1, onClick = { change(value - 1) }) { Text("−") }
        Text(LocaleNumberFormatter.number(value), style = MaterialTheme.typography.titleLarge)
        TextButton(enabled = value < max, onClick = { change(value + 1) }) { Text("+") }
    }
}
