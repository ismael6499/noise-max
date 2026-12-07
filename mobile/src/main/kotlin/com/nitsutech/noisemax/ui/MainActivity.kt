package com.nitsutech.noisemax.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nitsutech.noisemax.R
import com.nitsutech.noisemax.network.DiscoveredTv
import com.nitsutech.noisemax.shared.Constants
import com.nitsutech.noisemax.shared.SavedTvProfile
import com.nitsutech.noisemax.viewmodel.MainViewModel

enum class MainTab {
    CONTROL,
    SCHEDULES,
    SETTINGS,
}

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val colors = darkColorScheme(
                primary = Color(0xFF4E8CFF),
                secondary = Color(0xFF3FB950),
                background = Color(0xFF0D1117),
                surface = Color(0xFF161B22),
                surfaceVariant = Color(0xFF21262D),
                onBackground = Color(0xFFF0F6FC),
                onSurface = Color(0xFFF0F6FC),
                onSurfaceVariant = Color(0xFF8B949E),
            )
            MaterialTheme(colorScheme = colors) {
                NoiseMaxApp(
                    viewModel = viewModel,
                    onExitApp = { finish() },
                )
            }
        }
    }
}

@Composable
private fun NoiseMaxApp(
    viewModel: MainViewModel,
    onExitApp: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onForeground()
                Lifecycle.Event.ON_PAUSE -> viewModel.onBackground()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var currentTab by remember { mutableStateOf(MainTab.CONTROL) }
    val tabBackStack = remember { mutableStateListOf<MainTab>() }
    var showConnectDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    BackHandler {
        when {
            showConnectDialog -> showConnectDialog = false
            uiState.pinRequiredPrompt -> viewModel.dismissPinPrompt()
            tabBackStack.isNotEmpty() -> {
                currentTab = tabBackStack.removeAt(tabBackStack.lastIndex)
            }
            currentTab != MainTab.CONTROL -> {
                currentTab = MainTab.CONTROL
            }
            else -> onExitApp()
        }
    }

    fun navigateTo(tab: MainTab) {
        if (tab == currentTab) return
        tabBackStack.remove(tab)
        tabBackStack.add(currentTab)
        currentTab = tab
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(
                    selected = currentTab == MainTab.CONTROL,
                    onClick = { navigateTo(MainTab.CONTROL) },
                    icon = { Icon(Icons.Rounded.Tune, contentDescription = stringResource(R.string.tab_control)) },
                    label = { Text(stringResource(R.string.tab_control)) },
                )
                NavigationBarItem(
                    selected = currentTab == MainTab.SCHEDULES,
                    onClick = { navigateTo(MainTab.SCHEDULES) },
                    icon = { Icon(Icons.Rounded.Schedule, contentDescription = stringResource(R.string.tab_schedules)) },
                    label = { Text(stringResource(R.string.tab_schedules)) },
                )
                NavigationBarItem(
                    selected = currentTab == MainTab.SETTINGS,
                    onClick = { navigateTo(MainTab.SETTINGS) },
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.tab_settings)) },
                    label = { Text(stringResource(R.string.tab_settings)) },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (currentTab) {
                MainTab.CONTROL -> ControlScreen(
                    uiState = uiState,
                    onOpenConnectDialog = { showConnectDialog = true },
                    onSelectProfile = viewModel::selectProfile,
                    onSelectRamp = viewModel::setRampSeconds,
                    onSliderChange = viewModel::setSliderDb,
                    onApplyAttenuation = viewModel::applyStealthAttenuation,
                    onReturnToSchedule = viewModel::returnToSchedule,
                )
                MainTab.SCHEDULES -> SchedulesScreen(
                    uiState = uiState,
                    onSaveSchedules = viewModel::saveSchedules,
                )
                MainTab.SETTINGS -> SettingsScreen(
                    uiState = uiState,
                    onOpenConnectDialog = { showConnectDialog = true },
                    onSaveSettings = viewModel::saveSettings,
                )
            }
        }
    }

    if (showConnectDialog) {
        ConnectTvDialog(
            savedTvs = uiState.savedTvs,
            activeTvId = uiState.activeTvId,
            discovered = uiState.discoveredTvs,
            onRescan = viewModel::rescan,
            onSelectSaved = { tv ->
                viewModel.selectProfile(tv.id)
                showConnectDialog = false
            },
            onRemoveSaved = viewModel::removeProfile,
            onSelectDiscovered = { tv ->
                viewModel.addOrSelectDiscovered(tv)
                showConnectDialog = false
            },
            onConnectManual = { host, port, alias ->
                viewModel.addOrSelectManual(host, port, alias)
                showConnectDialog = false
            },
            onDismiss = { showConnectDialog = false },
        )
    }

    if (uiState.pinRequiredPrompt) {
        PinEntryDialog(
            onSubmit = viewModel::submitPin,
            onDismiss = viewModel::dismissPinPrompt,
        )
    }
}

@Composable
private fun ConnectTvDialog(
    savedTvs: List<SavedTvProfile>,
    activeTvId: String?,
    discovered: List<DiscoveredTv>,
    onRescan: () -> Unit,
    onSelectSaved: (SavedTvProfile) -> Unit,
    onRemoveSaved: (String) -> Unit,
    onSelectDiscovered: (DiscoveredTv) -> Unit,
    onConnectManual: (String, Int, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var aliasInput by remember { mutableStateOf("") }
    var hostInput by remember { mutableStateOf("") }
    var portInput by remember { mutableStateOf(Constants.DEFAULT_PORT.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.conn_manual_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (savedTvs.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.conn_saved_section),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    savedTvs.forEach { tv ->
                        val isActive = tv.id == activeTvId
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectSaved(tv) },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isActive) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                            ),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Rounded.Tv, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(tv.name, fontWeight = FontWeight.Medium)
                                        if (isActive) {
                                            Surface(
                                                color = Color(0xFF3FB950).copy(alpha = 0.2f),
                                                shape = RoundedCornerShape(999.dp),
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.conn_active_badge),
                                                    color = Color(0xFF3FB950),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        "${tv.host}:${tv.port}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { onRemoveSaved(tv.id) }) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = stringResource(R.string.conn_remove_tv),
                                        tint = Color(0xFFF85149),
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.conn_discovered_section),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    TextButton(onClick = onRescan) {
                        Text(stringResource(R.string.conn_rescan))
                    }
                }

                if (discovered.isEmpty()) {
                    Text(
                        text = stringResource(R.string.conn_none_found),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    discovered.forEach { tv ->
                        val alreadySaved = savedTvs.any {
                            it.mdnsServiceName == tv.serviceName || (it.host == tv.host && it.port == tv.port)
                        }
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectDiscovered(tv) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Rounded.Tv, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tv.serviceName.removePrefix("NoiseMax-"), fontWeight = FontWeight.Medium)
                                    Text(
                                        "${tv.host}:${tv.port}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (alreadySaved) {
                                    Text(
                                        text = stringResource(R.string.conn_saved_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.conn_manual_section),
                    style = MaterialTheme.typography.labelLarge,
                )
                OutlinedTextField(
                    value = aliasInput,
                    onValueChange = { aliasInput = it },
                    label = { Text(stringResource(R.string.conn_alias_label)) },
                    placeholder = { Text(stringResource(R.string.conn_alias_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = hostInput,
                    onValueChange = { hostInput = it },
                    label = { Text(stringResource(R.string.conn_host_label)) },
                    placeholder = { Text(stringResource(R.string.conn_host_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = portInput,
                    onValueChange = { portInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text(stringResource(R.string.conn_port_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = hostInput.isNotBlank(),
                onClick = {
                    val port = portInput.toIntOrNull() ?: Constants.DEFAULT_PORT
                    onConnectManual(hostInput.trim(), port, aliasInput.trim())
                },
            ) {
                Text(stringResource(R.string.conn_connect_btn))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun PinEntryDialog(
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var pinInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.conn_pin_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.conn_pin_desc),
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it.take(8) },
                    label = { Text(stringResource(R.string.conn_pin_label)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(enabled = pinInput.isNotBlank(), onClick = { onSubmit(pinInput) }) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
