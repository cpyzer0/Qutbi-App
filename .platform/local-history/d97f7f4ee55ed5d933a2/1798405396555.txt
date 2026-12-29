package com.qutbi.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.qutbi.app.R
import com.qutbi.app.prayer.PrayerRepo
import com.qutbi.app.prayer.prayerLabel
import com.qutbi.app.ui.components.QutbiCountdownRing
import com.qutbi.app.ui.theme.LocalQutbiColors
import com.qutbi.app.ui.theme.LocaleNumberFormatter
import java.time.ZonedDateTime
import kotlinx.coroutines.delay

/** A still picture of Qutbi for notifications. */
fun bearIcon(): Bitmap {
    val image = ImageBitmap(240, 240)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(240f, 240f)) {
        drawRig(QutbiRig(Pose.PRAY), 1f, Offset(20f, 0f))
    }
    return image.asAndroidBitmap()
}

/** While the app is open, Qutbi warns the user five minutes before a prayer. */
@Composable
fun PrayerSoon(name: String, onCloseApp: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { PrayerRepo(context.applicationContext) }
    var coming by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var left by remember { mutableStateOf(0L) }
    var dismissed by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            val now = ZonedDateTime.now()
            val next = repo.next(now)
            val seconds = if (next == null) 0L else next.second.toEpochSecond() - now.toEpochSecond()
            coming = if (next != null && next.first != "Sunrise" && repo.settings.reminders &&
                repo.settings.enabled(next.first) && seconds in 1L..300L
            ) next.first to next.second.toEpochSecond() else null
            left = seconds
            delay(1000)
        }
    }
    val prayer = coming ?: return
    val key = prayer.first + prayer.second
    if (key == dismissed) return
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = { dismissed = key }) {
        Surface(shape = RoundedCornerShape(28.dp), color = colors.surface) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    stringResource(R.string.soon_title, stringResource(prayerLabel(prayer.first))),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center
                )
                Bear(Modifier.height(130.dp), pose = Pose.PRAY)
                QutbiCountdownRing(
                    progress = left / 300f,
                    size = 140.dp,
                    timeText = LocaleNumberFormatter.countdownText(left, withHours = false),
                    caption = stringResource(R.string.remaining_time),
                    ringColor = LocalQutbiColors.current.accentGold,
                    timeStyle = MaterialTheme.typography.headlineMedium
                )
                Text(
                    stringResource(R.string.soon_message, name),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                PrimaryButton(stringResource(R.string.close_app), pill = true) {
                    dismissed = key
                    onCloseApp()
                }
                SecondaryButton(stringResource(R.string.keep_using)) { dismissed = key }
            }
        }
    }
}
