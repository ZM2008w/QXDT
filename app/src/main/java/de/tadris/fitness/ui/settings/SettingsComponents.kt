/*
 * Copyright (c) 2026 Jannis Scheibe <jannis@tadris.de>
 *
 * This file is part of FitoTrack
 *
 * FitoTrack is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     FitoTrack is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package de.tadris.fitness.ui.settings

import kotlin.math.exp
import kotlin.math.ln
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import de.tadris.fitness.R

val SettingsGreen = Color(0xFF12A67C)
val SettingsTeal = Color(0xFF1F91A4)
val SettingsBlue = Color(0xFF447FD8)
val SettingsGrey = Color(0xFF73847C)

/** Applies the clean card-style palette to settings pages only (does not affect the whole app). */
@Composable
fun SettingsTheme(content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val dark = base.background.luminance() < 0.5f
    val scheme = if (dark) {
        base.copy(
            primary = Color(0xFF4ED6AD),
            onPrimary = Color(0xFF003829),
            primaryContainer = Color(0xFF0B5A47),
            onPrimaryContainer = Color(0xFFB8F5E1),
            secondary = Color(0xFF67C9B0),
            background = Color(0xFF101714),
            surface = Color(0xFF101714),
            surfaceVariant = Color(0xFF1D2A25),
            onSurfaceVariant = Color(0xFFB8C9C1),
            outlineVariant = Color(0xFF34453D),
            surfaceContainerLow = Color(0xFF17211D),
            surfaceContainer = Color(0xFF1C2924),
            surfaceContainerHigh = Color(0xFF22322B),
            surfaceContainerHighest = Color(0xFF2A3B33),
        )
    } else {
        base.copy(
            primary = SettingsGreen,
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD3F3E8),
            onPrimaryContainer = Color(0xFF064E3B),
            secondary = SettingsTeal,
            background = Color(0xFFF3F6F4),
            surface = Color(0xFFF3F6F4),
            surfaceVariant = Color(0xFFEAF1ED),
            onSurfaceVariant = Color(0xFF56655E),
            outlineVariant = Color(0xFFDEE8E3),
            surfaceContainerLow = Color.White,
            surfaceContainer = Color(0xFFF1F5F2),
            surfaceContainerHigh = Color(0xFFEAF1ED),
            surfaceContainerHighest = Color(0xFFE3ECE7),
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

/** A white rounded card that groups related settings. */
@Composable
fun SettingsGroup(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank()) {
            Row(
                modifier = Modifier.padding(start = 8.dp, top = 18.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(16.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
            tonalElevation = 0.dp,
        ) {
            Column(content = content)
        }
    }
}

/** Small colored icon badge used inside settings cards. */
@Composable
fun SettingsIcon(painter: Painter, tint: Color = SettingsGreen) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painter,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = tint,
        )
    }
}

@Composable
fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        thickness = 0.8.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
    )
}

@Composable
fun ClickableSettingsItem(
    title: String,
    supporting: String? = null,
    icon: @Composable (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(title, style = MaterialTheme.typography.titleMedium) },
        supportingContent = supporting?.let {
            { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        },
        leadingContent = icon,
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.38f),
    )
}

@Composable
fun SwitchSettingsItem(
    title: String,
    supporting: String? = null,
    icon: @Composable (() -> Unit)? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    ListItem(
        headlineContent = { Text(title, style = MaterialTheme.typography.titleMedium) },
        supportingContent = supporting?.let {
            { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        },
        leadingContent = icon,
        trailingContent = {
            Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .alpha(if (enabled) 1f else 0.38f),
    )
}

@Composable
fun ListPreferenceItem(
    title: String,
    entries: Array<String>,
    entryValues: Array<String>,
    selectedValue: String,
    onValueChange: (String) -> Unit,
    icon: @Composable (() -> Unit)? = null,
    itemSupportingContent: (@Composable (index: Int) -> Unit)? = null,
) {
    var showDialog by remember { mutableStateOf(false) }

    val selectedIndex = entryValues.indexOf(selectedValue)
    val currentLabel = if (selectedIndex >= 0) entries[selectedIndex] else ""

    ClickableSettingsItem(
        title = title,
        supporting = currentLabel,
        icon = icon,
        onClick = { showDialog = true },
    )

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(title) },
            text = {
                Column(
                    modifier = Modifier
                        .selectableGroup()
                        .verticalScroll(rememberScrollState())
                ) {
                    entries.forEachIndexed { index, entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = entryValues[index] == selectedValue,
                                    onClick = {
                                        onValueChange(entryValues[index])
                                        showDialog = false
                                    },
                                    role = Role.RadioButton,
                                )
                                .padding(vertical = 8.dp),
                            verticalAlignment = if (itemSupportingContent != null) Alignment.Top else Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = entryValues[index] == selectedValue,
                                onClick = null,
                            )
                            Column(modifier = Modifier.padding(start = 16.dp)) {
                                Text(
                                    text = entry,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                if (itemSupportingContent != null) {
                                    itemSupportingContent(index)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

/**
 * A dialog with a logarithmic slider and an editable text field that stay in sync.
 * [initialValue], [valueRange], and the [onConfirm] callback all work in display units —
 * callers are responsible for converting to/from stored units.
 *
 * The slider position is mapped logarithmically so that low values have finer control.
 */
@Composable
fun SliderPickerDialog(
    title: String,
    initialValue: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    unit: String,
    onDismiss: () -> Unit,
    onConfirm: (Float) -> Unit,
) {
    val lnMin = ln(valueRange.start)
    val lnMax = ln(valueRange.endInclusive)

    fun toDisplay(pos: Float): Float = exp(lnMin + pos * (lnMax - lnMin))
    fun toPos(value: Float): Float = ((ln(value) - lnMin) / (lnMax - lnMin)).coerceIn(0f, 1f)

    var sliderPos by remember { mutableFloatStateOf(toPos(initialValue)) }
    var textValue by remember {
        mutableStateOf(TextFieldValue(text = Math.round(initialValue).toString()))
    }

    fun syncTextFromSlider(pos: Float) {
        val rounded = Math.round(toDisplay(pos)).toString()
        textValue = TextFieldValue(text = rounded, selection = TextRange(rounded.length))
    }

    fun syncSliderFromText(text: String) {
        text.toFloatOrNull()?.coerceIn(valueRange)?.let { sliderPos = toPos(it) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                OutlinedTextField(
                    value = textValue,
                    onValueChange = { new ->
                        textValue = new
                        syncSliderFromText(new.text)
                    },
                    modifier = Modifier.onFocusChanged { focus ->
                        if (focus.isFocused) {
                            textValue = textValue.copy(
                                selection = TextRange(0, textValue.text.length)
                            )
                        }
                    },
                    suffix = { Text(unit) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Slider(
                    value = sliderPos,
                    onValueChange = { new ->
                        sliderPos = new
                        syncTextFromSlider(new)
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(toDisplay(sliderPos)) }) {
                Text(stringResource(R.string.okay))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
fun SettingsCategory(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, top = 18.dp, end = 16.dp, bottom = 8.dp),
    )
}
