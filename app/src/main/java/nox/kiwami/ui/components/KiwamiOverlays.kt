package nox.kiwami.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import nox.kiwami.ui.theme.Kiwami

@Composable
fun KiwamiConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    cancelLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onCancel: () -> Unit = onDismiss
) {
    val colors = Kiwami.colors
    AlertDialog(
        onDismissRequest = onCancel,
        shape = Kiwami.shapes.card,
        containerColor = colors.surface,
        tonalElevation = Kiwami.elevation.flat,
        title = { Text(title, color = colors.onSurface, style = Kiwami.typography.sectionTitle) },
        text = { Text(message, color = colors.onSurfaceVariant, style = Kiwami.typography.body) },
        confirmButton = { KiwamiButton(confirmLabel, onConfirm) },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(cancelLabel, color = colors.primary, style = Kiwami.typography.rowTitle)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KiwamiBottomSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = Kiwami.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.imePadding(),
        shape = Kiwami.shapes.sheet,
        containerColor = colors.surface,
        contentColor = colors.onSurface,
        tonalElevation = Kiwami.elevation.flat,
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outline) },
        content = content
    )
}

@Composable
fun KiwamiDropdown(
    labels: List<String>,
    selectedIndex: Int,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    anchor: @Composable (open: () -> Unit) -> Unit
) {
    val colors = Kiwami.colors
    Box(modifier) {
        anchor { onExpandedChange(labels.isNotEmpty()) }
        DropdownMenu(
            expanded = expanded && labels.isNotEmpty(),
            onDismissRequest = { onExpandedChange(false) },
            shape = Kiwami.shapes.card,
            containerColor = colors.surface,
            tonalElevation = Kiwami.elevation.flat,
            shadowElevation = Kiwami.elevation.floating
        ) {
            labels.forEachIndexed { index, label ->
                val current = index == selectedIndex
                DropdownMenuItem(
                    modifier = Modifier.semantics { selected = current },
                    text = {
                        Text(
                            label,
                            modifier = Modifier.padding(vertical = Kiwami.spacing.tiny),
                            color = if (current) colors.primary else colors.onSurface,
                            style = if (current) Kiwami.typography.rowTitle else Kiwami.typography.body
                        )
                    },
                    onClick = {
                        onExpandedChange(false)
                        onSelect(index)
                    }
                )
            }
        }
    }
}
