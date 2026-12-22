package eu.darken.capod.main.ui.overview.cards

import app.airconnect.strings.R as AirR
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.monitor.core.visibleAncModes
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import eu.darken.capod.R
import eu.darken.capod.main.ui.components.icon
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting.AncMode.Value
import kotlin.math.roundToInt

private fun Value.label() = when (this) {
    Value.ON -> R.string.device_settings_listening_mode_cycle_anc
    Value.OFF -> R.string.device_settings_listening_mode_cycle_off
    Value.ADAPTIVE -> R.string.device_settings_listening_mode_cycle_adaptive
    Value.TRANSPARENCY -> R.string.device_settings_listening_mode_cycle_transparency
}

@Composable
internal fun DeviceListeningModes(device: PodDevice, onSelect: ((Value) -> Unit)?, showRequestDetails: Boolean = true) {
    val anc = device.ancMode.takeIf { device.isAapConnected }
    val modes = if (anc != null) device.visibleAncModes else buildList {
        add(Value.OFF)
        add(Value.TRANSPARENCY)
        if (device.model.features.hasAdaptiveAnc) add(Value.ADAPTIVE)
        add(Value.ON)
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(stringResource(R.string.device_settings_noise_control_label), style = MaterialTheme.typography.titleMedium)
        ListeningModeSlider(modes, anc?.current, device.pendingAncMode,
            device.isAapReady && device.hasSelectedPairedDevice && onSelect != null, { onSelect?.invoke(it) }, device.aap?.unconfirmedAncRequest, showRequestDetails)
    }
}

@Composable
internal fun ListeningModeSlider(
    modes: List<Value>,
    current: Value?,
    pending: Value?,
    ready: Boolean,
    onSelect: (Value) -> Unit,
    unconfirmed: Value? = null,
    showRequestDetails: Boolean = true,
) {
    // A stem-cycle change can leave the confirmed mode outside the quick choices.
    val stops = if (current == null || current in modes) modes else listOf(current) + modes
    val enabled = ready && pending == null && stops.size > 1
    var preview by remember(stops, current, pending, ready) { mutableStateOf<Value?>(null) }
    val shown = preview ?: pending?.takeIf { it in stops } ?: current
    val modeName = shown?.let { stringResource(it.label()) }.orEmpty()
    val title = stringResource(R.string.device_settings_noise_control_label)

    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        BoxWithConstraints(Modifier.padding(4.dp), contentAlignment = Alignment.Center) {
            val inset = if (stops.isEmpty()) 0.dp else (maxWidth / stops.size / 2 - 22.dp).coerceAtLeast(0.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround,
            ) {
                stops.forEach { mode ->
                    if (current == null && ready) {
                        IconButton(
                            onClick = { onSelect(mode) },
                            enabled = pending == null,
                            modifier = if (mode == unconfirmed) {
                                val description = stringResource(AirR.string.airconnect_mode_sent, stringResource(mode.label()))
                                Modifier.semantics { stateDescription = description }
                            } else Modifier,
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = if (mode == unconfirmed) MaterialTheme.colorScheme.secondaryContainer
                                    else androidx.compose.ui.graphics.Color.Transparent,
                            ),
                        ) {
                            if (pending == mode) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                            else Icon(mode.icon(), stringResource(mode.label()), tint = MaterialTheme.colorScheme.primary)
                        }
                    } else Icon(mode.icon(), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (shown != null && current != null && stops.size > 1) {
                Slider(
                    value = stops.indexOf(shown).toFloat(),
                    valueRange = 0f..stops.lastIndex.toFloat(),
                    steps = stops.size - 2,
                    enabled = enabled,
                    onValueChange = { preview = stops[it.roundToInt().coerceIn(stops.indices)] },
                    onValueChangeFinished = {
                        val target = preview
                        preview = null
                        if (enabled && target != null && target != current) onSelect(target)
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = inset).semantics {
                        contentDescription = title
                        stateDescription = modeName
                    },
                    track = { Spacer(Modifier.fillMaxWidth().height(4.dp)) },
                    thumb = {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                if (pending != null) CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                Icon(shown.icon(), null, Modifier.size(20.dp))
                            }
                        }
                    },
                )
            } else Spacer(Modifier.height(48.dp))
        }
    }
    if (!showRequestDetails) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            stops.forEach { mode ->
                val label = when (mode) {
                    Value.ON -> AirR.string.airconnect_quiet
                    Value.OFF -> AirR.string.airconnect_off
                    Value.ADAPTIVE -> AirR.string.airconnect_auto
                    Value.TRANSPARENCY -> AirR.string.airconnect_ambient
                }
                Text(
                    text = stringResource(label),
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (mode == current) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (ready) return
    }
    if (ready && pending == null && unconfirmed != null) {
        if (!showRequestDetails) return
        var expanded by remember(unconfirmed) { mutableStateOf(false) }
        TextButton(onClick = { expanded = !expanded }) {
            Text(stringResource(unconfirmed.label()))
        }
        if (expanded) Text(
            stringResource(AirR.string.airconnect_mode_sent, stringResource(unconfirmed.label())),
            style = MaterialTheme.typography.bodySmall,
        )
        return
    }
    Text(
        if (current == null && ready && pending != null) stringResource(AirR.string.airconnect_confirming, stringResource(pending.label()))
        else if (current == null && ready) stringResource(AirR.string.airconnect_choose_mode)
        else if (current == null) stringResource(AirR.string.airconnect_mode_wait) else
            stringResource(R.string.device_settings_noise_control_current_mode_label) + " · " + stringResource(current.label()),
        modifier = Modifier.padding(start = 4.dp, top = 6.dp),
        style = MaterialTheme.typography.bodyMedium,
    )
}
