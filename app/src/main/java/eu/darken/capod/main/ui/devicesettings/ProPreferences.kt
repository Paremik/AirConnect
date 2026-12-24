package eu.darken.capod.main.ui.devicesettings

import app.airconnect.strings.R as AirR
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import eu.darken.capod.R
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.main.ui.overview.cards.*
import eu.darken.capod.reaction.ui.popup.*

private val green = Color(0xFF66E59A)

@Composable
internal fun ProPreferences(device: PodDevice, caseChange: (Boolean) -> Unit, connectChange: (Boolean) -> Unit,
                            preview: (PodDevice) -> Boolean) {
    val context = LocalContext.current
    var seconds by remember { mutableIntStateOf(popupSeconds(context)) }
    var menu by remember { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var failed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        allowed = Settings.canDrawOverlays(context)
        onPauseOrDispose {}
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProCase(device, Modifier.size(88.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(device.getLabel(context), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(when {
                    device.isSystemConnected -> AirR.string.airconnect_connected
                    device.isLive -> AirR.string.airconnect_nearby
                    else -> R.string.device_settings_not_connected_label
                }), color = if (device.isSystemConnected) green else Color.LightGray)
            }
        }
        Text(stringResource(AirR.string.airconnect_animations), Modifier.padding(vertical = 12.dp),
            style = MaterialTheme.typography.titleMedium)
        Surface(shape = RoundedCornerShape(22.dp), color = Color(0xFF19191B), contentColor = Color.White) {
            Column {
                Option(Icons.Default.Inventory2, AirR.string.airconnect_lid, device.reactions.showPopUpOnCaseOpen, caseChange)
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                Option(Icons.Default.PhoneAndroid, AirR.string.airconnect_connection, device.reactions.showPopUpOnConnection, connectChange)
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                Box {
                    ListItem(headlineContent = { Text(stringResource(AirR.string.airconnect_duration)) },
                        leadingContent = { Icon(Icons.Default.Timer, null) },
                        trailingContent = { Text(stringResource(AirR.string.airconnect_seconds, seconds) + "  ▾") },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { menu = true })
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        popupDurations.forEach { n ->
                            DropdownMenuItem(text = { Text(stringResource(AirR.string.airconnect_seconds, n)) }, onClick = {
                                savePopupSeconds(context, n)
                                seconds = n
                                menu = false
                            })
                        }
                    }
                }
            }
        }
        OutlinedButton(onClick = {
            failed = !preview(device)
        }, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, green),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = green)) {
            Icon(Icons.Default.PlayArrow, null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(AirR.string.airconnect_popup_test))
        }
        if (!allowed && (device.reactions.showPopUpOnConnection || device.reactions.showPopUpOnCaseOpen)) {
            TextButton(onClick = {
                failed = runCatching {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}".toUri()))
                }.isFailure
            }) { Text(stringResource(AirR.string.airconnect_popup_allow)) }
        }
        if (failed) Text(stringResource(AirR.string.airconnect_popup_failed))
        device.profileId?.let { SessionPreferences(device, it) }
    }
}

@Composable
internal fun Option(icon: ImageVector, label: Int, checked: Boolean, change: (Boolean) -> Unit) {
    ListItem(headlineContent = { Text(stringResource(label)) },
        leadingContent = { Icon(icon, null) },
        trailingContent = { Switch(checked, null, colors = SwitchDefaults.colors(checkedTrackColor = green,
            checkedThumbColor = Color.White)) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.toggleable(checked, role = Role.Switch, onValueChange = change))
}

@Composable
internal fun MorePreferences(device: PodDevice, appearance: () -> Unit, appSettings: () -> Unit) {
    val context = LocalContext.current
    var history by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Surface(shape = RoundedCornerShape(22.dp), color = Color(0xFF19191B), contentColor = Color.White) {
            Column {
                Link(Icons.Default.Notifications, AirR.string.airconnect_notifications) {
                    runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }.onFailure { appSettings() }
                }
                Link(Icons.Default.Palette, R.string.settings_category_appearance_label, appearance)
                Link(Icons.Default.Settings, AirR.string.airconnect_app_settings, appSettings)
            }
        }
        Text(stringResource(AirR.string.airconnect_advanced), Modifier.padding(vertical = 12.dp),
            style = MaterialTheme.typography.titleMedium)
        Surface(shape = RoundedCornerShape(22.dp), color = Color(0xFF19191B), contentColor = Color.White) {
            Column {
                Link(Icons.Default.History, AirR.string.airconnect_dock_history) { history = !history }
                if (history) DockHistory(device)
            }
        }
    }
}

@Composable
private fun Link(icon: ImageVector, label: Int, action: () -> Unit) {
    ListItem(headlineContent = { Text(stringResource(label)) }, leadingContent = { Icon(icon, null) },
        trailingContent = { Icon(Icons.Default.ChevronRight, null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = action))
}
