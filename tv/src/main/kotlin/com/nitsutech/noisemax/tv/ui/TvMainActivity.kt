package com.nitsutech.noisemax.tv.ui

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import com.nitsutech.noisemax.shared.ControlMode
import com.nitsutech.noisemax.shared.DpadDirection
import com.nitsutech.noisemax.shared.OutputMode
import com.nitsutech.noisemax.shared.SecretSequenceDetector
import com.nitsutech.noisemax.shared.TvStatus
import com.nitsutech.noisemax.shared.VolumeMath
import com.nitsutech.noisemax.tv.R
import com.nitsutech.noisemax.tv.service.NoiseMaxService
import com.nitsutech.noisemax.tv.storage.TvPreferencesStore

class TvMainActivity : ComponentActivity() {
    private val sequenceDetector = SecretSequenceDetector()
    private val secretUnlockedState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = TvPreferencesStore(this)
        val settings = store.loadSettings()
        if (settings.serviceEnabled && !NoiseMaxService.isRunning.value) {
            NoiseMaxService.start(this)
        }

        setContent {
            val colors = darkColorScheme(
                primary = Color(0xFF4E8CFF),
                onPrimary = Color(0xFFF0F6FC),
                background = Color(0xFF0E1116),
                surface = Color(0xFF161B22),
                onBackground = Color(0xFFF0F6FC),
                onSurface = Color(0xFFF0F6FC),
            )
            MaterialTheme(colorScheme = colors) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val status by NoiseMaxService.status.collectAsState()
                    val isRunning by NoiseMaxService.isRunning.collectAsState()
                    val lanEndpoint by NoiseMaxService.lanEndpoint.collectAsState()
                    val secretRevealed by secretUnlockedState
                    val requiredPin = remember { store.loadSettings().pin }
                    var pinUnlocked by remember { mutableStateOf(requiredPin.isBlank()) }

                    if (!secretRevealed) {
                        BackHandler { finish() }
                        DecoyDialogScreen(onClose = { finish() })
                    } else if (!pinUnlocked) {
                        BackHandler {
                            secretUnlockedState.value = false
                            sequenceDetector.reset()
                        }
                        PinGateScreen(
                            expectedPin = requiredPin,
                            onUnlocked = { pinUnlocked = true },
                        )
                    } else {
                        BackHandler {
                            secretUnlockedState.value = false
                            sequenceDetector.reset()
                        }
                        TvStatusScreen(
                            status = status,
                            isRunning = isRunning,
                            lanEndpoint = lanEndpoint,
                            onToggleService = {
                                if (isRunning) {
                                    NoiseMaxService.stop(this@TvMainActivity)
                                } else {
                                    NoiseMaxService.start(this@TvMainActivity)
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!secretUnlockedState.value && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            val dir = when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> DpadDirection.UP
                KeyEvent.KEYCODE_DPAD_DOWN -> DpadDirection.DOWN
                KeyEvent.KEYCODE_DPAD_LEFT -> DpadDirection.LEFT
                KeyEvent.KEYCODE_DPAD_RIGHT -> DpadDirection.RIGHT
                else -> null
            }
            if (dir != null) {
                if (sequenceDetector.onInput(dir)) {
                    secretUnlockedState.value = true
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }
}

@Composable
private fun DecoyDialogScreen(onClose: () -> Unit) {
    val okFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        okFocus.requestFocus()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xCC0A0D12))
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier.widthIn(max = 460.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1F242D)),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = stringResource(R.string.decoy_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFF0F6FC),
                )
                Text(
                    text = stringResource(R.string.decoy_message),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color(0xFFB1BAC4),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Button(
                        onClick = onClose,
                        modifier = Modifier.focusRequester(okFocus),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF30363D),
                            contentColor = Color(0xFFF0F6FC),
                        ),
                    ) {
                        Text(stringResource(R.string.decoy_ok))
                    }
                }
            }
        }
    }
}

@Composable
private fun PinGateScreen(
    expectedPin: String,
    onUnlocked: () -> Unit,
) {
    var entered by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier.widthIn(max = 420.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.pin_prompt_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.pin_prompt_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF8B949E),
                )
                Text(
                    text = "•".repeat(entered.length).padEnd(expectedPin.length.coerceAtLeast(4), '◦'),
                    style = MaterialTheme.typography.headlineMedium,
                    letterSpacing = TextUnit(8f, TextUnitType.Sp),
                )
                if (showError) {
                    Text(
                        text = stringResource(R.string.pin_error),
                        color = Color(0xFFF85149),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                )
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { digit ->
                            OutlinedButton(
                                onClick = {
                                    showError = false
                                    val next = entered + digit
                                    if (next.length >= expectedPin.length) {
                                        if (next == expectedPin) {
                                            onUnlocked()
                                        } else {
                                            entered = ""
                                            showError = true
                                        }
                                    } else {
                                        entered = next
                                    }
                                },
                            ) {
                                Text(digit)
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { entered = ""; showError = false }) {
                        Text(stringResource(R.string.pin_clear))
                    }
                    OutlinedButton(
                        onClick = {
                            showError = false
                            val next = entered + "0"
                            if (next.length >= expectedPin.length) {
                                if (next == expectedPin) {
                                    onUnlocked()
                                } else {
                                    entered = ""
                                    showError = true
                                }
                            } else {
                                entered = next
                            }
                        },
                    ) {
                        Text("0")
                    }
                    OutlinedButton(onClick = { if (entered.isNotEmpty()) entered = entered.dropLast(1) }) {
                        Text(stringResource(R.string.pin_backspace))
                    }
                }
            }
        }
    }
}

@Composable
private fun TvStatusScreen(
    status: TvStatus,
    isRunning: Boolean,
    lanEndpoint: String?,
    onToggleService: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(36.dp),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier.widthIn(max = 680.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp),
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = stringResource(R.string.status_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.status_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF8B949E),
                )

                Spacer(modifier = Modifier.height(4.dp))

                StatusRow(
                    label = stringResource(R.string.status_service_label),
                    value = if (isRunning) {
                        stringResource(R.string.status_service_active)
                    } else {
                        stringResource(R.string.status_service_stopped)
                    },
                    valueColor = if (isRunning) Color(0xFF3FB950) else Color(0xFFF85149),
                )

                val outputText = when (status.outputMode) {
                    OutputMode.TV_HDMI -> stringResource(R.string.status_output_tv)
                    OutputMode.BLUETOOTH_BYPASS -> stringResource(R.string.status_output_bt)
                    OutputMode.HEADPHONES_BYPASS -> stringResource(R.string.status_output_wired)
                }
                StatusRow(label = stringResource(R.string.status_output_label), value = outputText)

                val shownPercent = VolumeMath.shownVolumePercent(status.tvVolumeStep, status.tvMaxVolumeStep)
                val realPercent = VolumeMath.realVolumePercent(shownPercent, status.effectiveDb)

                StatusRow(
                    label = stringResource(R.string.status_shown_volume_label),
                    value = stringResource(
                        R.string.status_shown_volume_value,
                        shownPercent,
                        status.tvVolumeStep,
                        status.tvMaxVolumeStep,
                    ),
                )

                StatusRow(
                    label = stringResource(R.string.status_real_volume_label),
                    value = stringResource(
                        R.string.status_real_volume_value,
                        realPercent,
                        status.effectiveDb,
                    ),
                    valueColor = if (status.effectiveDb < -0.5f) Color(0xFF4E8CFF) else Color(0xFFF0F6FC),
                )

                val modeText = when {
                    status.controlMode == ControlMode.MANUAL_OVERRIDE -> stringResource(R.string.status_mode_manual)
                    status.activeScheduleName != null -> stringResource(
                        R.string.status_mode_schedule,
                        status.activeScheduleName ?: "",
                    )
                    else -> stringResource(R.string.status_mode_auto)
                }
                StatusRow(label = stringResource(R.string.status_mode_label), value = modeText)

                StatusRow(
                    label = stringResource(R.string.status_lan_label),
                    value = lanEndpoint ?: stringResource(R.string.status_lan_unavailable),
                )

                if (!status.dspError.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.status_dsp_error_prefix, status.dspError ?: ""),
                        color = Color(0xFFD29922),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = onToggleService,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRunning) Color(0xFF30363D) else MaterialTheme.colorScheme.primary,
                        contentColor = Color(0xFFF0F6FC),
                    ),
                ) {
                    Text(
                        text = if (isRunning) {
                            stringResource(R.string.btn_stop_service)
                        } else {
                            stringResource(R.string.btn_start_service)
                        },
                    )
                }

                Text(
                    text = stringResource(R.string.tip_pcm_audio),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8B949E),
                )
            }
        }
    }
}

@Composable
private fun StatusRow(
    label: String,
    value: String,
    valueColor: Color = Color(0xFFF0F6FC),
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, color = Color(0xFF8B949E), style = MaterialTheme.typography.bodyLarge)
        Text(text = value, color = valueColor, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyLarge)
    }
}
