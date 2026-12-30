package com.qutbi.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.qutbi.app.R
import com.qutbi.app.prayer.AdhanState
import com.qutbi.app.prayer.clockText
import com.qutbi.app.prayer.prayerLabel
import com.qutbi.app.ui.components.QutbiCountdownRing
import com.qutbi.app.ui.theme.LocalQutbiColors
import com.qutbi.app.ui.theme.LocaleNumberFormatter
import kotlinx.coroutines.delay

/** Covers the app while the adhan plays, from its first second to its last. */
@Composable
fun AdhanScreen(onClose: () -> Unit) {
    val prayer = AdhanState.prayer ?: return
    val start = AdhanState.startedAt
    val length = AdhanState.duration.coerceAtLeast(1)
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(start) {
        while (true) {
            now = System.currentTimeMillis()
            delay(250)
        }
    }
    BackHandler { onClose() }
    val passed = (now - start).coerceIn(0, length)
    val colors = MaterialTheme.colorScheme
    Surface(
        // Takes the touches, so nothing behind can be pressed.
        Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null) {},
        color = colors.background
    ) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(colors.primaryContainer, colors.background)))) {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(stringResource(R.string.adhan_call), style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
                Text(
                    stringResource(R.string.adhan_title, stringResource(prayerLabel(prayer))),
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center
                )
                Bear(Modifier.height(160.dp), pose = Pose.PRAY, tappable = false)
                QutbiCountdownRing(
                    progress = passed / length.toFloat(),
                    size = 190.dp,
                    timeText = LocaleNumberFormatter.countdownText(passed / 1000, withHours = false),
                    caption = LocaleNumberFormatter.countdownText(length / 1000, withHours = false),
                    ringColor = LocalQutbiColors.current.accentGold,
                    timeStyle = MaterialTheme.typography.displaySmall
                )
                QCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth()) {
                        Moment(stringResource(R.string.adhan_start), clockText(start), Modifier.weight(1f))
                        Moment(stringResource(R.string.adhan_end), clockText(start + length), Modifier.weight(1f))
                    }
                }
                PrimaryButton(stringResource(R.string.close_app), pill = true, onClick = onClose)
            }
        }
    }
}

@Composable
private fun Moment(label: String, value: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = LocaleNumberFormatter.tabular(MaterialTheme.typography.titleLarge))
    }
}
