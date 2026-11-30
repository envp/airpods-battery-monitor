package dev.podcharge.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import dev.podcharge.R
import dev.podcharge.model.PodChargeState

@Composable
fun PodChargeApp(
    state: PodChargeState,
    onRequestNearby: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onPinWidget: (() -> Unit)?,
    artwork: AccessoryArtwork = { part, _, modifier -> PlaceholderArtwork(part, modifier) },
    colorScheme: ColorScheme? = null,
    onDiagnosticsReport: () -> String = { "" },
    onShareDiagnostics: (String) -> Unit = {},
) {
    val expanded = currentWindowAdaptiveInfo().windowSizeClass
        .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
    PodChargeTheme(colorScheme = colorScheme) {
        PodChargeScreen(state, expanded, onRequestNearby, onOpenBluetoothSettings, onPinWidget, artwork,
            onDiagnosticsReport, onShareDiagnostics)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PodChargeScreen(
    state: PodChargeState,
    expanded: Boolean,
    onRequestNearby: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onPinWidget: (() -> Unit)?,
    artwork: AccessoryArtwork,
    onDiagnosticsReport: () -> String = { "" },
    onShareDiagnostics: (String) -> Unit = {},
) {
    var menuOpen by remember { mutableStateOf(false) }
    var report by rememberSaveable { mutableStateOf<String?>(null) }
    var detailsOpen by rememberSaveable { mutableStateOf(false) }
    val snapshot = state.snapshot
    val showDetails = detailsOpen && snapshot != null
    val dashboardScroll = rememberScrollState()
    val detailsScroll = rememberScrollState()

    if (!LocalInspectionMode.current) {
        BackHandler(showDetails) { detailsOpen = false }
    }
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (showDetails) R.string.ui_device_details else R.string.app_name))
                },
                navigationIcon = {
                    if (showDetails) {
                        BackButton(onClick = { detailsOpen = false })
                    }
                },
                actions = {
                    if (!showDetails && snapshot != null) {
                        FilledTonalButton(
                            onClick = { detailsOpen = true },
                            modifier = Modifier.padding(end = 12.dp),
                        ) {
                            Text(stringResource(R.string.ui_details))
                        }
                    }
                    Box {
                        TextButton(onClick = { menuOpen = true }) { Text(stringResource(R.string.ui_more)) }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.ui_diagnostics)) }, onClick = {
                                menuOpen = false
                                report = onDiagnosticsReport()
                            })
                        }
                    }
                },
            )
        },
    ) { insets ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .verticalScroll(if (showDetails) detailsScroll else dashboardScroll),
            contentAlignment = Alignment.TopCenter,
        ) {
            val contentModifier = Modifier
                .widthIn(max = if (expanded && !showDetails) 1080.dp else 600.dp)
                .fillMaxWidth()
                .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 24.dp)
            if (showDetails) {
                DeviceDetails(snapshot, onOpenBluetoothSettings, contentModifier)
            } else {
                Dashboard(state, expanded, onRequestNearby, onOpenBluetoothSettings, onPinWidget, artwork, contentModifier)
            }
        }
    }
    report?.let { currentReport ->
        AlertDialog(
            onDismissRequest = { report = null },
            title = { Text(stringResource(R.string.ui_diagnostics)) },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.ui_diagnostics_explanation))
                    SelectionContainer {
                        Text(currentReport, style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 12.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { onShareDiagnostics(currentReport); report = null }) {
                    Text(stringResource(R.string.ui_share_attachment))
                }
            },
            dismissButton = { TextButton(onClick = { report = null }) { Text(stringResource(R.string.ui_cancel)) } },
        )
    }
}
