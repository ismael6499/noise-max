package com.nitsutech.noisemax.ui

import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nitsutech.noisemax.R
import com.nitsutech.noisemax.shared.TvSettings
import com.nitsutech.noisemax.viewmodel.MainUiState

@Composable
fun SettingsScreen(
    uiState: MainUiState,
    onOpenConnectDialog: () -> Unit,
    onSaveSettings: (TvSettings, String) -> Unit,
) {
    val context = LocalContext.current
    val remoteSettings = uiState.settings ?: TvSettings()
    var serviceEnabled by remember(remoteSettings) { mutableStateOf(remoteSettings.serviceEnabled) }
    var bypassBt by remember(remoteSettings) { mutableStateOf(remoteSettings.bypassOnBluetooth) }
    var pin by remember(remoteSettings) { mutableStateOf(remoteSettings.pin) }
    var deviceName by remember(remoteSettings) { mutableStateOf(remoteSettings.deviceName) }
    var dailyResetEnabled by remember(remoteSettings) { mutableStateOf(remoteSettings.dailyResetEnabled) }
    var dailyResetMinute by remember(remoteSettings) { mutableIntStateOf(remoteSettings.dailyResetMinute) }
    var dailyResetInstant by remember(remoteSettings) { mutableStateOf(remoteSettings.dailyResetInstant) }

    LaunchedEffect(uiState.settings) {
        uiState.settings?.let {
            serviceEnabled = it.serviceEnabled
            bypassBt = it.bypassOnBluetooth
            pin = it.pin
            deviceName = it.deviceName
            dailyResetEnabled = it.dailyResetEnabled
            dailyResetMinute = it.dailyResetMinute
            dailyResetInstant = it.dailyResetInstant
        }
    }

    val savedMessage = stringResource(R.string.settings_saved_msg)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_connection_section),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                val targetText = uiState.activeTv?.let { "${it.name} (${it.host}:${it.port})" }
                    ?: stringResource(R.string.conn_not_connected)
                Text(
                    text = targetText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.settings_saved_count, uiState.savedTvs.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = onOpenConnectDialog,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.settings_manage_tvs))
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_behavior_section),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )

                ToggleSettingRow(
                    title = stringResource(R.string.settings_service_enabled),
                    subtitle = stringResource(R.string.settings_service_enabled_desc),
                    checked = serviceEnabled,
                    enabled = uiState.activeTv != null,
                    onCheckedChange = { serviceEnabled = it },
                )

                ToggleSettingRow(
                    title = stringResource(R.string.settings_bt_bypass),
                    subtitle = stringResource(R.string.settings_bt_bypass_desc),
                    checked = bypassBt,
                    enabled = uiState.activeTv != null,
                    onCheckedChange = { bypassBt = it },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

                Text(
                    text = stringResource(R.string.settings_daily_reset_section),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )

                ToggleSettingRow(
                    title = stringResource(R.string.settings_daily_reset_enabled),
                    subtitle = stringResource(R.string.settings_daily_reset_enabled_desc),
                    checked = dailyResetEnabled,
                    enabled = uiState.activeTv != null,
                    onCheckedChange = { dailyResetEnabled = it },
                )

                if (dailyResetEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_daily_reset_time),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        OutlinedButton(
                            enabled = uiState.activeTv != null,
                            onClick = {
                                TimePickerDialog(
                                    context,
                                    { _, h, m -> dailyResetMinute = h * 60 + m },
                                    dailyResetMinute / 60,
                                    dailyResetMinute % 60,
                                    true,
                                ).show()
                            },
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(formatTime(dailyResetMinute), fontWeight = FontWeight.Bold)
                        }
                    }

                    ToggleSettingRow(
                        title = stringResource(R.string.settings_daily_reset_instant),
                        subtitle = stringResource(R.string.settings_daily_reset_instant_desc),
                        checked = dailyResetInstant,
                        enabled = uiState.activeTv != null,
                        onCheckedChange = { dailyResetInstant = it },
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

                OutlinedTextField(
                    value = deviceName,
                    onValueChange = { deviceName = it },
                    label = { Text(stringResource(R.string.settings_device_name_label)) },
                    singleLine = true,
                    enabled = uiState.activeTv != null,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter { ch -> ch.isDigit() }.take(8) },
                    label = { Text(stringResource(R.string.settings_pin_label)) },
                    placeholder = { Text(stringResource(R.string.settings_pin_hint)) },
                    singleLine = true,
                    enabled = uiState.activeTv != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )

                Button(
                    onClick = {
                        onSaveSettings(
                            remoteSettings.copy(
                                serviceEnabled = serviceEnabled,
                                bypassOnBluetooth = bypassBt,
                                pin = pin,
                                deviceName = deviceName,
                                dailyResetEnabled = dailyResetEnabled,
                                dailyResetMinute = dailyResetMinute,
                                dailyResetInstant = dailyResetInstant,
                            ),
                            savedMessage,
                        )
                    },
                    enabled = uiState.activeTv != null,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.settings_save))
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.guide_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.guide_step_1),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.guide_step_2),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.guide_step_3),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

private fun formatTime(totalMinutes: Int): String {
    val safe = totalMinutes.coerceIn(0, 1439)
    return "%02d:%02d".format(safe / 60, safe % 60)
}
