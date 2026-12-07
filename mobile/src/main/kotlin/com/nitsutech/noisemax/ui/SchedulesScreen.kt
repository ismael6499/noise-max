package com.nitsutech.noisemax.ui

import android.app.TimePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nitsutech.noisemax.R
import com.nitsutech.noisemax.shared.Constants
import com.nitsutech.noisemax.shared.ScheduleRule
import com.nitsutech.noisemax.shared.VolumeMath
import com.nitsutech.noisemax.viewmodel.MainUiState
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun SchedulesScreen(
    uiState: MainUiState,
    onSaveSchedules: (List<ScheduleRule>) -> Unit,
) {
    var editingRule by remember { mutableStateOf<ScheduleRule?>(null) }
    var isNewRule by remember { mutableStateOf(false) }
    val defaultName = stringResource(R.string.schedule_default_name)

    Box(modifier = Modifier.fillMaxSize()) {
        if (uiState.schedules.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.schedules_empty_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.schedules_empty_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(uiState.schedules, key = { it.id }) { rule ->
                    val isActiveNow = uiState.status?.activeScheduleId == rule.id
                    ScheduleRuleCard(
                        rule = rule,
                        isActiveNow = isActiveNow,
                        onToggle = { enabled ->
                            val updated = uiState.schedules.map {
                                if (it.id == rule.id) it.copy(enabled = enabled) else it
                            }
                            onSaveSchedules(updated)
                        },
                        onClick = {
                            isNewRule = false
                            editingRule = rule
                        },
                    )
                }
                item { Spacer(modifier = Modifier.height(72.dp)) }
            }
        }

        FloatingActionButton(
            onClick = {
                isNewRule = true
                editingRule = ScheduleRule(
                    id = UUID.randomUUID().toString(),
                    name = defaultName,
                    enabled = true,
                    startMinute = 23 * 60,
                    endMinute = 8 * 60,
                    daysOfWeek = setOf(1, 2, 3, 4, 5, 6, 7),
                    targetDb = -8.0f,
                    transitionSeconds = 60,
                )
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.schedules_add))
        }
    }

    val activeEdit = editingRule
    if (activeEdit != null) {
        ScheduleEditorDialog(
            initial = activeEdit,
            isNew = isNewRule,
            onSave = { savedRule ->
                val next = if (isNewRule) {
                    uiState.schedules + savedRule
                } else {
                    uiState.schedules.map { if (it.id == savedRule.id) savedRule else it }
                }
                onSaveSchedules(next)
                editingRule = null
            },
            onDelete = {
                onSaveSchedules(uiState.schedules.filterNot { it.id == activeEdit.id })
                editingRule = null
            },
            onDismiss = { editingRule = null },
        )
    }
}

@Composable
private fun ScheduleRuleCard(
    rule: ScheduleRule,
    isActiveNow: Boolean,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = rule.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (isActiveNow) {
                        Surface(
                            color = Color(0xFF3FB950).copy(alpha = 0.18f),
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.schedule_active_badge),
                                color = Color(0xFF3FB950),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(
                        R.string.schedule_summary_format,
                        formatMinute(rule.startMinute),
                        formatMinute(rule.endMinute),
                        rule.targetDb,
                        formatDurationLabel(rule.transitionSeconds),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DaysRowSummary(rule.daysOfWeek)
            }
            Switch(checked = rule.enabled, onCheckedChange = onToggle)
        }
    }
}

@Composable
private fun DaysRowSummary(days: Set<Int>) {
    val labels = listOf(
        1 to stringResource(R.string.day_mon),
        2 to stringResource(R.string.day_tue),
        3 to stringResource(R.string.day_wed),
        4 to stringResource(R.string.day_thu),
        5 to stringResource(R.string.day_fri),
        6 to stringResource(R.string.day_sat),
        7 to stringResource(R.string.day_sun),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEach { (day, label) ->
            val selected = day in days
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleEditorDialog(
    initial: ScheduleRule,
    isNew: Boolean,
    onSave: (ScheduleRule) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initial.name) }
    var startMin by remember { mutableIntStateOf(initial.startMinute) }
    var endMin by remember { mutableIntStateOf(initial.endMinute) }
    var days by remember { mutableStateOf(initial.daysOfWeek) }
    var targetDb by remember { mutableFloatStateOf(initial.targetDb) }
    var transitionSec by remember { mutableIntStateOf(initial.transitionSeconds) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isNew) stringResource(R.string.schedule_new_title) else stringResource(R.string.schedule_edit_title),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.schedule_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m -> startMin = h * 60 + m },
                                startMin / 60,
                                startMin % 60,
                                true,
                            ).show()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.schedule_start_label), style = MaterialTheme.typography.labelSmall)
                            Text(formatMinute(startMin), fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m -> endMin = h * 60 + m },
                                endMin / 60,
                                endMin % 60,
                                true,
                            ).show()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.schedule_end_label), style = MaterialTheme.typography.labelSmall)
                            Text(formatMinute(endMin), fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Text(stringResource(R.string.schedule_days_label), style = MaterialTheme.typography.labelLarge)
                val dayLabels = listOf(
                    1 to stringResource(R.string.day_mon),
                    2 to stringResource(R.string.day_tue),
                    3 to stringResource(R.string.day_wed),
                    4 to stringResource(R.string.day_thu),
                    5 to stringResource(R.string.day_fri),
                    6 to stringResource(R.string.day_sat),
                    7 to stringResource(R.string.day_sun),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    dayLabels.forEach { (day, label) ->
                        FilterChip(
                            selected = day in days,
                            onClick = {
                                days = if (day in days) days - day else days + day
                            },
                            label = { Text(label) },
                        )
                    }
                }

                Text(
                    text = stringResource(
                        R.string.schedule_level_label,
                        VolumeMath.attenuationPercentLabel(targetDb),
                        targetDb,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
                Slider(
                    value = targetDb.coerceIn(Constants.MIN_ATTENUATION_DB, -1f),
                    onValueChange = { db -> targetDb = db.roundToInt().toFloat().coerceIn(Constants.MIN_ATTENUATION_DB, -1f) },
                    valueRange = Constants.MIN_ATTENUATION_DB..-1f,
                )

                Text(stringResource(R.string.schedule_transition_label), style = MaterialTheme.typography.labelLarge)
                val fadeOptions = listOf(
                    0 to stringResource(R.string.ramp_instant),
                    30 to stringResource(R.string.ramp_30s),
                    60 to stringResource(R.string.ramp_60s),
                    120 to stringResource(R.string.ramp_2m),
                    300 to stringResource(R.string.ramp_5m),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    fadeOptions.forEach { (sec, label) ->
                        FilterChip(
                            selected = transitionSec == sec,
                            onClick = { transitionSec = sec },
                            label = { Text(label) },
                        )
                    }
                }

                if (!isNew) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.schedule_delete), color = Color(0xFFF85149))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && days.isNotEmpty(),
                onClick = {
                    onSave(
                        initial.copy(
                            name = name.trim(),
                            startMinute = startMin,
                            endMinute = endMin,
                            daysOfWeek = days,
                            targetDb = targetDb,
                            transitionSeconds = transitionSec,
                        ),
                    )
                },
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

private fun formatMinute(totalMinutes: Int): String {
    val safe = totalMinutes.coerceIn(0, 1439)
    val h = safe / 60
    val m = safe % 60
    return "%02d:%02d".format(h, m)
}

@Composable
private fun formatDurationLabel(seconds: Int): String {
    return when (seconds) {
        0 -> stringResource(R.string.ramp_instant)
        30 -> stringResource(R.string.ramp_30s)
        60 -> stringResource(R.string.ramp_60s)
        120 -> stringResource(R.string.ramp_2m)
        300 -> stringResource(R.string.ramp_5m)
        else -> "${seconds}s"
    }
}
