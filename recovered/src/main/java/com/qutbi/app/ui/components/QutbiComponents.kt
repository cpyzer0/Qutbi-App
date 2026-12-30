package com.qutbi.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.qutbi.app.ui.Bear
import com.qutbi.app.ui.Pose
import com.qutbi.app.ui.theme.CardShape
import com.qutbi.app.ui.theme.ControlShape
import com.qutbi.app.ui.theme.LocalQutbiColors
import com.qutbi.app.ui.theme.PillShape
import com.qutbi.app.ui.theme.textDirection

/** Basic calm surface: tinted canvas behind, white/slate card with a 1 dp hairline border. */
@Composable
fun QutbiCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface,
    onClick: (() -> Unit)? = null,
    padding: Dp = 16.dp,
    shape: RoundedCornerShape = CardShape,
    content: @Composable ColumnScope.() -> Unit
) {
    var area = modifier.clip(shape)
    if (onClick != null) {
        area = area.clickable(role = Role.Button, onClick = onClick)
    }
    Surface(
        modifier = area,
        shape = shape,
        color = color,
        border = BorderStroke(1.dp, LocalQutbiColors.current.surfaceBorder)
    ) {
        Column(
            Modifier.padding(padding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }
}

/** Small caption above a group of cards or a section. */
@Composable
fun QutbiSectionHeader(
    text: String,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelMedium.copy(textDirection = textDirection(text)),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Compact status / metadata tag. */
@Composable
fun QutbiPill(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primaryContainer,
    content: Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    Text(
        text,
        modifier.clip(PillShape).background(color).padding(horizontal = 12.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelMedium.copy(textDirection = textDirection(text)),
        color = content
    )
}

/** Centered mascot empty state inside a soft circular tint, with optional supporting copy and CTA. */
@Composable
fun QutbiEmptyState(
    title: String,
    subtitle: String? = null,
    pose: Pose = Pose.WAVE,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier.size(150.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Bear(Modifier.height(130.dp), pose = pose)
        }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium.copy(
                textAlign = TextAlign.Center,
                textDirection = textDirection(title)
            )
        )
        if (subtitle != null) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(
                    textAlign = TextAlign.Center,
                    textDirection = textDirection(subtitle)
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = onAction,
                modifier = Modifier.heightIn(min = 48.dp),
                shape = ControlShape
            ) { Text(actionLabel, style = TextStyle(textDirection = textDirection(actionLabel))) }
        }
    }
}

/** Rounded tonal icon badge used by quick access and list rows. */
@Composable
fun QutbiIconBadge(
    icon: ImageVector,
    size: Dp = 44.dp,
    tint: Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    val fill by animateColorAsState(
        MaterialTheme.colorScheme.primaryContainer,
        label = "iconBadge"
    )
    Box(
        Modifier.size(size).clip(RoundedCornerShape(14.dp)).background(fill),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, Modifier.size(size / 2), tint = tint)
    }
}
