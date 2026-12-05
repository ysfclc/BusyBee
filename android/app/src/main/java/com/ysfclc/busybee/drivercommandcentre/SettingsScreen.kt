package com.ysfclc.busybee.drivercommandcentre

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight

internal data class BusyBeeSettingsState(
    val uberInstalled: Boolean,
    val boltInstalled: Boolean,
    val liveListenerEnabled: Boolean,
    val notificationAccessEnabled: Boolean,
    val notificationsAllowed: Boolean,
    val alertsEnabled: Boolean,
    val captureRunning: Boolean,
    val locationGranted: Boolean,
    val trackedWhatsAppGroups: Int,
    val mapLayers: Set<String>,
    val tiltedMap: Boolean
)

@Composable
internal fun SettingsScreen(
    state: BusyBeeSettingsState,
    onBack: () -> Unit,
    onOpenUber: () -> Unit,
    onOpenBolt: () -> Unit,
    onManageUber: () -> Unit,
    onManageBolt: () -> Unit,
    onManageAccessibility: () -> Unit,
    onManageNotificationAccess: () -> Unit,
    onStartCapture: (String) -> Unit,
    onStopCapture: () -> Unit,
    onToggleAlerts: (Boolean) -> Unit,
    onRequestNotifications: () -> Unit,
    onEditVehicle: () -> Unit,
    onEditOfferRules: () -> Unit,
    onToggleMapLayer: (String, Boolean) -> Unit,
    onToggleMapTilt: (Boolean) -> Unit,
    onOpenSources: () -> Unit,
    onCopyDiagnostics: () -> Unit
) {
    val colors = LocalBusyBeeColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(colors.surface),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = BusyBeeSpace.screenGutter,
            vertical = BusyBeeSpace.x4
        ),
        verticalArrangement = Arrangement.spacedBy(BusyBeeSpace.x3)
    ) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = BusyBeeLayout.contentMaxWidth)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Settings", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                        Text("Control BusyBee, connected apps and your driving setup.", style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary)
                    }
                    OutlinedButton(onClick = onBack, modifier = Modifier.defaultMinSize(minHeight = BusyBeeSpace.x8)) {
                        Text("Done")
                    }
                }
            }
        }

        item {
            SettingsSection("CONNECTED APPS", "Open your driver apps and see exactly what BusyBee can access.") {
                PlatformAppRow("Uber Driver", state.uberInstalled, onOpenUber, onManageUber)
                SettingsDivider()
                PlatformAppRow("Bolt Driver", state.boltInstalled, onOpenBolt, onManageBolt)
                Text(
                    "Provider APIs are not connected. App access below is permission-based and currently read-only.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textSecondary
                )
            }
        }

        item {
            SettingsSection("APP OBSERVATION", "Choose which Android capabilities BusyBee may use.") {
                SettingsStatusRow(
                    "Live screen text",
                    if (state.liveListenerEnabled) "Enabled in Android Accessibility" else "Off",
                    state.liveListenerEnabled
                )
                Text(
                    "Reads visible text events from the configured Uber Driver and Bolt Driver packages. It does not tap, type, accept or decline rides.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textSecondary
                )
                OutlinedButton(onClick = onManageAccessibility, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = BusyBeeSpace.x8)) {
                    Text(if (state.liveListenerEnabled) "Manage Android accessibility" else "Enable live screen text")
                }
                SettingsDivider()
                SettingsStatusRow(
                    "Ride-app notifications",
                    if (state.notificationAccessEnabled) "Permission enabled" else "Permission off",
                    state.notificationAccessEnabled
                )
                Text(
                    "Notifications are a secondary signal. Android controls this permission.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textSecondary
                )
                OutlinedButton(onClick = onManageNotificationAccess, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = BusyBeeSpace.x8)) {
                    Text("Manage notification access")
                }
                SettingsDivider()
                SettingsStatusRow(
                    "One-session screen capture",
                    if (state.captureRunning) "Capture session running" else "Not running",
                    state.captureRunning
                )
                Text(
                    "Android asks you to select the app window for each session. OCR runs on-device. Stop the session here at any time.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textSecondary
                )
                if (state.captureRunning) {
                    Button(
                        onClick = onStopCapture,
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = BusyBeeSpace.x8),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.danger, contentColor = colors.accentContrast)
                    ) { Text("Stop screen capture") }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(BusyBeeSpace.x2)) {
                        OutlinedButton(onClick = { onStartCapture("Uber") }, modifier = Modifier.weight(1f).defaultMinSize(minHeight = BusyBeeSpace.x8)) { Text("Capture Uber") }
                        OutlinedButton(onClick = { onStartCapture("Bolt") }, modifier = Modifier.weight(1f).defaultMinSize(minHeight = BusyBeeSpace.x8)) { Text("Capture Bolt") }
                    }
                }
            }
        }

        item {
            SettingsSection("BUSYBEE NOTIFICATIONS", "Local alerts generated by BusyBee.") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Driver alerts", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text(
                            when {
                                !state.notificationsAllowed -> "Android notification permission is required."
                                state.alertsEnabled -> "New detected events can notify you."
                                else -> "Alerts are muted."
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textSecondary
                        )
                    }
                    Switch(
                        checked = state.alertsEnabled && state.notificationsAllowed,
                        onCheckedChange = {
                            if (state.notificationsAllowed) onToggleAlerts(it) else onRequestNotifications()
                        }
                    )
                }
                if (!state.notificationsAllowed) {
                    OutlinedButton(onClick = onRequestNotifications, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = BusyBeeSpace.x8)) {
                        Text("Allow notifications")
                    }
                }
            }
        }

        item {
            SettingsSection("DRIVER SETUP", "The values used by offer economics and your driver records.") {
                SettingsActionRow("Vehicle & running costs", "Fuel, consumption and maintenance cost per kilometre", "Edit", onEditVehicle)
                SettingsDivider()
                SettingsActionRow("Offer decision rules", "Minimum net/hour, pickup distance and passenger rating", "Edit", onEditOfferRules)
                SettingsDivider()
                SettingsStatusRow(
                    "Location access",
                    if (state.locationGranted) "Granted" else "Not granted",
                    state.locationGranted
                )
                Text(
                    "Location is used for the map, current position and foreground route guidance.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textSecondary
                )
                SettingsStatusRow("WhatsApp group watches", "${state.trackedWhatsAppGroups} selected", state.trackedWhatsAppGroups > 0)
            }
        }

        item {
            SettingsSection("MAP", "Choose which locally rendered overlays appear on the map.") {
                listOf("Places", "Roadworks", "Hazards", "Driver reports").forEach { layer ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = layer in state.mapLayers,
                            onCheckedChange = { onToggleMapLayer(layer, it) }
                        )
                        Text(layer, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    }
                }
                SettingsDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Perspective camera", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text("Tilt the map while following your position.", style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary)
                    }
                    Switch(checked = state.tiltedMap, onCheckedChange = onToggleMapTilt)
                }
                Text(
                    "Map tiles and mapped features come from OpenFreeMap/OpenStreetMap. Roadworks are mapped objects, not verified live traffic.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textSecondary
                )
            }
        }

        item {
            SettingsSection("DATA & PRIVACY", "Your records are stored locally in BusyBee's app storage.") {
                SettingsStatusRow("WhatsApp group tracking", "${state.trackedWhatsAppGroups} group(s) enabled", state.trackedWhatsAppGroups > 0)
                Text(
                    "BusyBee does not currently provide in-app export, backup/restore or full data deletion. Do not uninstall the app if you need to preserve its local records.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textSecondary
                )
                OutlinedButton(onClick = onOpenSources, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = BusyBeeSpace.x8)) {
                    Text("View all data sources and permissions")
                }
            }
        }

        item {
            SettingsSection("SUPPORT", "Help diagnose a problem without exposing private record contents.") {
                Text(
                    "Diagnostics contain app lifecycle and capability state. Review the copied report before sharing it.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textSecondary
                )
                OutlinedButton(onClick = onCopyDiagnostics, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = BusyBeeSpace.x8)) {
                    Text("Copy diagnostics")
                }
            }
        }
        item { Spacer(Modifier.height(BusyBeeSpace.x6)) }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    subtitle: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalBusyBeeColors.current
    Card(
        modifier = Modifier.fillMaxWidth().widthIn(max = BusyBeeLayout.contentMaxWidth),
        shape = BusyBeeShape.largeCard,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceRaised),
        elevation = CardDefaults.cardElevation(defaultElevation = BusyBeeElevation.none)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(BusyBeeSpace.x4),
            verticalArrangement = Arrangement.spacedBy(BusyBeeSpace.x3)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(BusyBeeSpace.x1)) {
                Text(title, style = MaterialTheme.typography.labelMedium, color = colors.accent, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary)
            }
            content()
        }
    }
}

@Composable
private fun PlatformAppRow(name: String, installed: Boolean, onOpen: () -> Unit, onManage: () -> Unit) {
    val colors = LocalBusyBeeColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Text(if (installed) "Installed" else "Not detected", style = MaterialTheme.typography.bodyLarge, color = if (installed) colors.success else colors.warning)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(BusyBeeSpace.x1)) {
            OutlinedButton(
                onClick = onOpen,
                enabled = installed,
                modifier = Modifier.defaultMinSize(minHeight = BusyBeeSpace.x8)
            ) { Text("Open") }
            OutlinedButton(
                onClick = onManage,
                enabled = installed,
                modifier = Modifier.defaultMinSize(minHeight = BusyBeeSpace.x8)
            ) { Text("Manage") }
        }
    }
}

@Composable
private fun SettingsStatusRow(label: String, status: String, enabled: Boolean) {
    val colors = LocalBusyBeeColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Text(status, style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary)
        }
        Surface(color = if (enabled) colors.success.copy(alpha = 0.12f) else colors.surfaceSunken, shape = CircleShape) {
            Text(
                if (enabled) "ON" else "OFF",
                modifier = Modifier.padding(horizontal = BusyBeeSpace.x3, vertical = BusyBeeSpace.x1),
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) colors.success else colors.textSecondary
            )
        }
    }
}

@Composable
private fun SettingsActionRow(title: String, description: String, action: String, onClick: () -> Unit) {
    val colors = LocalBusyBeeColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Text(description, style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary)
        }
        Spacer(Modifier.width(BusyBeeSpace.x2))
        OutlinedButton(onClick = onClick, modifier = Modifier.defaultMinSize(minHeight = BusyBeeSpace.x8)) {
            Text(action)
        }
    }
}

@Composable
private fun SettingsDivider() {
    val colors = LocalBusyBeeColors.current
    androidx.compose.material3.HorizontalDivider(color = colors.border)
}
