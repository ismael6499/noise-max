package com.nitsutech.noisemax.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nitsutech.noisemax.R
import com.nitsutech.noisemax.shared.Constants
import com.nitsutech.noisemax.shared.ControlMode
import com.nitsutech.noisemax.shared.OutputMode
import com.nitsutech.noisemax.shared.VolumeMath
import com.nitsutech.noisemax.viewmodel.ConnectionState
import com.nitsutech.noisemax.viewmodel.MainUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ControlScreen(
    uiState: MainUiState,
    onOpenConnectDialog: () -> Unit,
    onSelectProfile: (String) -> Unit,
    onSelectRamp: (Int) -> Unit,
    onSliderChange: (Float) -> Unit,
    onApplyAttenuation: (Float) -> Unit,
    onReturnToSchedule: () -> Unit,
) {
    val status = uiState.status

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ConnectionHeaderPill(
            uiState = uiState,
            onClick = onOpenConnectDialog,
        )

        if (uiState.savedTvs.isNotEmpty()) {
            val switcherState = rememberLazyListState()
            LaunchedEffect(uiState.activeTvId) {
                if (uiState.savedTvs.isNotEmpty()) {
                    switcherState.animateScrollToItem(0)
                }
            }
            LazyRow(
                state = switcherState,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(uiState.savedTvs, key = { it.id }) { tv ->
                    FilterChip(
                        selected = tv.id == uiState.activeTvId,
                        onClick = { onSelectProfile(tv.id) },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Tv,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text(tv.name, maxLines = 1) },
                    )
                }
                item {
                    AssistChip(
                        onClick = onOpenConnectDialog,
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text(stringResource(R.string.tv_switcher_add)) },
                    )
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.status_effective_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutputBadge(outputMode = status?.outputMode ?: OutputMode.TV_HDMI)
                }

                val shownPercent = if (status != null) {
                    VolumeMath.shownVolumePercent(status.tvVolumeStep, status.tvMaxVolumeStep)
                } else {
                    100
                }
                val effectiveDb = status?.effectiveDb ?: 0.0f
                val targetDb = status?.targetDb ?: 0.0f
                val realPercent = VolumeMath.realVolumePercent(shownPercent, effectiveDb)
                val targetPercent = VolumeMath.realVolumePercent(shownPercent, targetDb)

                // Shown on TV bar (what people see on the TV)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.volume_shown_tv_label),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = if (status != null) {
                                stringResource(
                                    R.string.volume_percent_steps,
                                    shownPercent,
                                    status.tvVolumeStep,
                                    status.tvMaxVolumeStep,
                                )
                            } else {
                                "—"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (shownPercent / 100f).coerceIn(0f, 1f) },
                        color = Color(0xFF8B949E),
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                    )
                }

                // Real sound level bar (what actually plays out of speakers)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.volume_real_label),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (status != null) {
                                stringResource(R.string.volume_real_detail, realPercent, effectiveDb)
                            } else {
                                "—"
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (effectiveDb < -0.5f) MaterialTheme.colorScheme.primary else Color(0xFF3FB950),
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (realPercent / 100f).coerceIn(0f, 1f) },
                        color = if (effectiveDb < -0.5f) MaterialTheme.colorScheme.primary else Color(0xFF3FB950),
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp)),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val modeText = when {
                        status == null -> stringResource(R.string.conn_not_connected)
                        !status.serviceEnabled -> stringResource(R.string.status_service_paused)
                        status.controlMode == ControlMode.MANUAL_OVERRIDE -> stringResource(R.string.status_mode_manual)
                        status.activeScheduleName != null -> stringResource(
                            R.string.status_mode_schedule,
                            status.activeScheduleName ?: "",
                        )
                        else -> stringResource(R.string.status_mode_auto_idle)
                    }
                    Text(
                        text = modeText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (status != null) {
                        val rightText = if (status.isRamping && status.rampRemainingSec > 0) {
                            stringResource(R.string.status_ramping_format, status.rampRemainingSec)
                        } else {
                            stringResource(R.string.status_target_format, targetPercent, targetDb)
                        }
                        Text(
                            text = rightText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                if (!status?.dspError.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.status_dsp_warning, status?.dspError ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFD29922),
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.ramp_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            val rampOptions = listOf(
                0 to stringResource(R.string.ramp_instant),
                30 to stringResource(R.string.ramp_30s),
                60 to stringResource(R.string.ramp_60s),
                120 to stringResource(R.string.ramp_2m),
                300 to stringResource(R.string.ramp_5m),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                rampOptions.forEach { (seconds, label) ->
                    FilterChip(
                        selected = uiState.selectedRampSeconds == seconds,
                        onClick = { onSelectRamp(seconds) },
                        label = { Text(label) },
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.presets_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            val presets = listOf(
                -3.0f to stringResource(R.string.preset_soft),
                -6.0f to stringResource(R.string.preset_medium),
                -10.0f to stringResource(R.string.preset_quiet),
                -15.0f to stringResource(R.string.preset_whisper),
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowItems.forEach { (db, label) ->
                            OutlinedButton(
                                onClick = { onApplyAttenuation(db) },
                                enabled = uiState.activeTv != null,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.VolumeDown,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.size(4.dp))
                                Text(label, maxLines = 1, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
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
                    text = stringResource(R.string.slider_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Slider(
                    value = uiState.sliderDb.coerceIn(Constants.MIN_ATTENUATION_DB, Constants.MAX_ATTENUATION_DB),
                    onValueChange = { db ->
                        onSliderChange(db.roundToInt().toFloat())
                    },
                    valueRange = Constants.MIN_ATTENUATION_DB..Constants.MAX_ATTENUATION_DB,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.slider_min_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.slider_max_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val sliderPercent = VolumeMath.attenuationPercentLabel(uiState.sliderDb)
                Button(
                    onClick = { onApplyAttenuation(uiState.sliderDb) },
                    enabled = uiState.activeTv != null,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.slider_apply, sliderPercent, uiState.sliderDb))
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = { onApplyAttenuation(0.0f) },
                enabled = uiState.activeTv != null,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text(stringResource(R.string.restore_soft_btn))
            }

            if (status?.controlMode == ControlMode.MANUAL_OVERRIDE) {
                Button(
                    onClick = onReturnToSchedule,
                    enabled = uiState.activeTv != null,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(stringResource(R.string.restore_schedule_btn))
                }
            }
        }
    }
}

@Composable
private fun ConnectionHeaderPill(
    uiState: MainUiState,
    onClick: () -> Unit,
) {
    val active = uiState.activeTv
    val dotColor = when (uiState.connectionState) {
        ConnectionState.CONNECTED -> Color(0xFF3FB950)
        ConnectionState.RECONNECTING -> Color(0xFFD29922)
        ConnectionState.OFFLINE -> Color(0xFFF85149)
    }
    val text = when {
        active != null && uiState.connectionState == ConnectionState.CONNECTED -> stringResource(
            R.string.conn_connected_to,
            uiState.status?.deviceName ?: active.name,
            active.host,
        )
        active != null && uiState.connectionState == ConnectionState.RECONNECTING -> stringResource(
            R.string.conn_syncing,
            uiState.status?.deviceName ?: active.name,
        )
        active != null && uiState.connectionState == ConnectionState.OFFLINE -> stringResource(R.string.error_unreachable)
        uiState.isScanning -> stringResource(R.string.conn_searching)
        else -> stringResource(R.string.conn_not_connected)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            val actionLabel = if (active != null && uiState.connectionState != ConnectionState.OFFLINE) {
                stringResource(R.string.conn_switch_btn)
            } else {
                stringResource(R.string.conn_connect_btn)
            }
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun OutputBadge(outputMode: OutputMode) {
    val (icon, label, color) = when (outputMode) {
        OutputMode.TV_HDMI -> Triple(Icons.Rounded.Tv, stringResource(R.string.status_output_tv), Color(0xFF4E8CFF))
        OutputMode.BLUETOOTH_BYPASS -> Triple(Icons.Rounded.BluetoothAudio, stringResource(R.string.status_output_bt), Color(0xFF3FB950))
        OutputMode.HEADPHONES_BYPASS -> Triple(Icons.Rounded.Headphones, stringResource(R.string.status_output_wired), Color(0xFF3FB950))
    }
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(999.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(15.dp))
            Text(label, color = color, style = MaterialTheme.typography.labelMedium)
        }
    }
}
