package nox.kiwami.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import nox.kiwami.ui.theme.Kiwami

@Composable
fun KiwamiCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = Kiwami.shapes.card,
        color = Kiwami.colors.card,
        contentColor = Kiwami.colors.onSurface,
        shadowElevation = Kiwami.elevation.flat
    ) {
        Column(content = content)
    }
}

@Composable
fun KiwamiButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = Kiwami.colors
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        shape = Kiwami.shapes.pill,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
            disabledContainerColor = colors.card,
            disabledContentColor = colors.onSurface.copy(alpha = 0.38f)
        )
    ) {
        Text(label, style = Kiwami.typography.rowTitle)
    }
}

@Composable
private fun ControlLabel(title: String, description: String?, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Kiwami.spacing.tiny)) {
        Text(title, color = Kiwami.colors.onSurface, style = Kiwami.typography.rowTitle)
        if (!description.isNullOrBlank()) {
            Text(description, color = Kiwami.colors.onSurfaceVariant, style = Kiwami.typography.description)
        }
    }
}

@Composable
private fun ControlRow(
    title: String,
    description: String?,
    modifier: Modifier,
    enabled: Boolean,
    control: @Composable () -> Unit
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .padding(horizontal = Kiwami.spacing.large, vertical = Kiwami.spacing.medium),
        horizontalArrangement = Arrangement.spacedBy(Kiwami.spacing.medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ControlLabel(title, description, Modifier.weight(1f))
        control()
    }
}

@Composable
fun KiwamiSwitch(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true
) {
    val colors = Kiwami.colors
    val row = modifier.toggleable(
        value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange
    )
    ControlRow(title, description, row, enabled) {
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onPrimary,
                checkedTrackColor = colors.primary,
                uncheckedThumbColor = colors.onSurfaceVariant,
                uncheckedTrackColor = colors.card,
                uncheckedBorderColor = colors.outline
            )
        )
    }
}

@Composable
fun KiwamiSlider(
    title: String,
    value: Float,
    valueLabel: String,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val colors = Kiwami.colors
    Column(modifier.fillMaxWidth().padding(Kiwami.spacing.large)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ControlLabel(title, description, Modifier.weight(1f))
            Text(valueLabel, Modifier.padding(start = Kiwami.spacing.small),
                color = colors.primary, style = Kiwami.typography.description)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = title
                stateDescription = valueLabel
            },
            enabled = enabled,
            valueRange = valueRange,
            steps = steps,
            onValueChangeFinished = onValueChangeFinished,
            colors = SliderDefaults.colors(
                thumbColor = colors.primary,
                activeTrackColor = colors.primary,
                inactiveTrackColor = colors.iconTile,
                activeTickColor = colors.onPrimary,
                inactiveTickColor = colors.primary,
                disabledThumbColor = colors.outline,
                disabledActiveTrackColor = colors.divider,
                disabledInactiveTrackColor = colors.card
            )
        )
    }
}

@Composable
fun KiwamiChoices(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = Kiwami.colors
    Column(modifier.selectableGroup()) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val row = Modifier.selectable(selected, enabled, Role.RadioButton) { onSelect(index) }
            ControlRow(label, null, row, enabled) {
                RadioButton(
                    selected = selected,
                    onClick = null,
                    colors = RadioButtonDefaults.colors(
                        selectedColor = colors.primary,
                        unselectedColor = colors.outline
                    )
                )
            }
        }
    }
}
