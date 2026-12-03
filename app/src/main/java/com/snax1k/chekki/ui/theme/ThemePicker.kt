package com.snax1k.chekki.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.snax1k.chekki.R

@Composable
internal fun ThemePicker(selected: AppTheme, onSelect: (AppTheme) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.menu_theme)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (theme in AppTheme.entries) {
                    val shape = MaterialTheme.shapes.medium
                    val palette = theme.palette
                    val active = theme == selected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .clip(shape)
                            .background(palette.material.surfaceContainer)
                            .border(
                                width = if (active) 2.dp else 1.dp,
                                color = if (active) palette.material.primary else palette.material.outlineVariant,
                                shape = shape
                            )
                            .selectable(selected = active, role = Role.RadioButton, onClick = { onSelect(theme) })
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                stringResource(theme.title),
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.material.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                for (color in listOf(
                                    palette.colors.fabGradientStart,
                                    palette.colors.today.gradientStart,
                                    palette.colors.overdue.gradientEnd
                                )) {
                                    Box(Modifier.size(12.dp).background(color, CircleShape))
                                }
                            }
                        }
                        MaterialTheme(colorScheme = palette.material) {
                            RadioButton(selected = active, onClick = null)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_done)) } }
    )
}
