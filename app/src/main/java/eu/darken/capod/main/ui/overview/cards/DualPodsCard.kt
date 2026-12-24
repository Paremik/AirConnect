package eu.darken.capod.main.ui.overview.cards

import app.airconnect.strings.R as AirR
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.BatteryChargingFull
import androidx.compose.material.icons.twotone.GridView
import androidx.compose.material.icons.twotone.Tune
import androidx.compose.material3.CardDefaults
import androidx.compose.foundation.background
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.darken.capod.R
import androidx.compose.foundation.selection.toggleable
import eu.darken.capod.main.ui.overview.cards.components.BatteryCapsule
import eu.darken.capod.main.ui.overview.cards.components.CompactBatterySummary
import eu.darken.capod.main.ui.overview.cards.components.batteryTierState
import eu.darken.capod.main.ui.overview.cards.components.DebugSection
import eu.darken.capod.main.ui.overview.cards.components.MissingPairedDeviceBanner
import eu.darken.capod.main.ui.overview.cards.components.StatusChip
import eu.darken.capod.main.ui.overview.cards.components.StatusChipRow
import eu.darken.capod.common.SystemTimeSource
import eu.darken.capod.common.compose.Preview2
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.common.compose.preview.MockPodDataProvider
import eu.darken.capod.common.theming.LocalBatteryColors
import eu.darken.capod.common.theming.textColorOrNull
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.monitor.core.battery.BatteryEstimate
import eu.darken.capod.monitor.core.battery.BatteryTier
import eu.darken.capod.monitor.core.battery.CaseCharges
import eu.darken.capod.monitor.core.battery.batteryTier
import eu.darken.capod.monitor.core.battery.caseCharges
import eu.darken.capod.monitor.core.batteryCaseReading
import eu.darken.capod.monitor.core.cachedBatteryFormatted
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.aap.AapPodState
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting
import eu.darken.capod.pods.core.apple.ble.devices.DualApplePods
import eu.darken.capod.pods.core.apple.ble.devices.DualApplePods.LidState
import eu.darken.capod.pods.core.apple.ble.devices.HasPodStyle
import eu.darken.capod.pods.core.apple.ble.formatBatteryDurationShort
import eu.darken.capod.pods.core.apple.ble.formatBatteryPercent
import java.time.Instant

@Composable
fun DualPodsCard(
    device: PodDevice,
    isPro: Boolean = true,
    showDebug: Boolean,
    now: Instant,
    isCollapsed: Boolean = false,
    batteryEstimate: BatteryEstimate? = null,
    onToggleCollapse: (() -> Unit)? = null,
    onAutoPause: ((Boolean) -> Unit)? = null,
    onConversationChange: ((Boolean) -> Unit)? = null,
    onAncModeChange: ((AapSetting.AncMode.Value) -> Unit)? = null,
    onUpgrade: (() -> Unit)? = null,
    onDeviceSettings: (() -> Unit)? = null,
    onEditProfile: (() -> Unit)? = null,
) {
    val context = LocalContext.current

    if (!isCollapsed && device.model == PodModel.AIRPODS_PRO3) {
        androidx.compose.material3.MaterialTheme(colorScheme = amoledColors) {
            androidx.compose.material3.Surface(color = androidx.compose.ui.graphics.Color.Black,
                shape = RoundedCornerShape(28.dp)) {
        ProDashboard(
            device, now, onToggleCollapse, onAncModeChange,
            onAutoPause?.takeIf { device.hasSelectedPairedDevice && isPro },
            onDeviceSettings?.takeIf { device.profileId != null }, onEditProfile,
        ) {
            DualPodsCardExpanded(
                device, showDebug, now, batteryEstimate, onAncModeChange,
                onDeviceSettings = null, onConversationChange = null, detailsOnly = true,
            )
        }
            }
        }
        return
    }

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(30.dp),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .animateContentSize(),
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (onToggleCollapse != null) {
                            Modifier.clickable(onClick = onToggleCollapse)
                        } else {
                            Modifier
                        }
                    ),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = device.label ?: "?",
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )

                    }
                    val deviceLabel = buildString {
                        append(device.getLabel(context))
                        val podStyle = device.ble as? HasPodStyle
                        if (podStyle != null && showDebug) {
                            append(" (${podStyle.podStyle.getColor(context)})")
                        }
                        val dualApple = device.ble as? DualApplePods
                        if (dualApple != null && showDebug) {
                            append(" [${dualApple.primaryPod.name}]")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = deviceLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Text(
                            text = stringResource(when {
                                device.isSystemConnected -> AirR.string.airconnect_connected
                                device.isLive -> AirR.string.airconnect_nearby
                                else -> R.string.device_settings_not_connected_label
                            }),
                            modifier = Modifier.padding(start = 8.dp),
                            color = if (device.isSystemConnected) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }

                if (isCollapsed && device.profileId != null && onDeviceSettings != null) {
                    OutlinedIconButton(onClick = onDeviceSettings) {
                        Icon(
                            imageVector = Icons.TwoTone.Tune,
                            contentDescription = stringResource(R.string.device_settings_open_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (!isCollapsed
                && device.profileId != null
                && !device.hasSelectedPairedDevice
                && onEditProfile != null
            ) {
                Spacer(modifier = Modifier.height(12.dp))
                MissingPairedDeviceBanner(onClick = onEditProfile)
            }

            if (isCollapsed) {
                CompactBatterySummary(device = device)
                if (device.hasAncControl) DeviceListeningModes(device, onAncModeChange, showRequestDetails = false)
            } else {
                DualPodsCardExpanded(
                    device = device,
                    showDebug = showDebug,
                    now = now,
                    batteryEstimate = batteryEstimate,
                    onAncModeChange = onAncModeChange,
                    onConversationChange = onConversationChange,
                    onDeviceSettings = onDeviceSettings.takeIf { device.profileId != null },
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.DualPodsCardExpanded(
    device: PodDevice,
    showDebug: Boolean,
    now: Instant,
    batteryEstimate: BatteryEstimate?,
    onAncModeChange: ((AapSetting.AncMode.Value) -> Unit)?,
    onDeviceSettings: (() -> Unit)?,
    onConversationChange: ((Boolean) -> Unit)?,
    detailsOnly: Boolean = false,
) {
    val context = LocalContext.current
    Spacer(modifier = Modifier.height(16.dp))

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (!device.isLive) Modifier.alpha(0.7f) else Modifier),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.verticalGradient(listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.19f),
                        MaterialTheme.colorScheme.surfaceContainer,
                    )))
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PodGauge(
                    label = stringResource(R.string.pods_dual_left_label),
                    angle = -12f,
                    iconRes = device.leftPodIcon,
                    batteryPercent = device.batteryLeft,
                    chargingState = device.leftPodChargingState
                        ?: device.isLeftPodCharging?.let { if (it) AapPodState.ChargingState.CHARGING else null },
                    isInEar = device.isLeftInEar ?: false,
                    showEarDetection = device.hasEarDetection && device.hasDualPods,
                    isMicrophone = device.isLeftPodMicrophone ?: false,
                    showMicrophone = device.hasDualMicrophone,
                    modifier = Modifier.weight(1f),
                    timeRemaining = batteryEstimate?.left?.let { formatBatteryDurationShort(context, it.minutesRemaining) },
                    untilCharged = batteryEstimate?.left?.minutesUntilCharged?.let { formatBatteryDurationShort(context, it) },
                )

                PodGauge(
                    label = stringResource(R.string.pods_dual_right_label),
                    angle = 12f,
                    iconRes = device.rightPodIcon,
                    batteryPercent = device.batteryRight,
                    chargingState = device.rightPodChargingState
                        ?: device.isRightPodCharging?.let { if (it) AapPodState.ChargingState.CHARGING else null },
                    isInEar = device.isRightInEar ?: false,
                    showEarDetection = device.hasEarDetection && device.hasDualPods,
                    isMicrophone = device.isRightPodMicrophone ?: false,
                    showMicrophone = device.hasDualMicrophone,
                    modifier = Modifier.weight(1f),
                    timeRemaining = batteryEstimate?.right?.let { formatBatteryDurationShort(context, it.minutesRemaining) },
                    untilCharged = batteryEstimate?.right?.minutesUntilCharged?.let { formatBatteryDurationShort(context, it) },
                )
            }

            // Case row
            if (device.hasCase) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                )

                CaseRow(device = device)
            }
        }
    }

    if (detailsOnly) {
        if (showDebug) DebugSection(rawDataHex = device.rawDataHex)
        return
    }

    // Cached battery indicator
    if (device.isBatteryCached && !device.isLive) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.battery_cached_label, device.cachedBatteryFormatted(now)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.End),
        )
    }

    if (device.hasAncControl) DeviceListeningModes(device, onAncModeChange, showRequestDetails = false)
    val conversation = device.conversationalAwareness
    if (device.isAapConnected && device.model.features.hasConversationAwareness &&
        conversation != null && onConversationChange != null) {
        val enabled = device.isAapReady && device.hasPendingSettings != true
        Row(
            modifier = Modifier.fillMaxWidth().toggleable(
                value = conversation.enabled,
                enabled = enabled,
                role = androidx.compose.ui.semantics.Role.Switch,
                onValueChange = onConversationChange,
            ).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.conversation_awareness_label), modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(checked = conversation.enabled, enabled = enabled, onCheckedChange = null)
        }
    }
    if (onDeviceSettings != null) {
        Spacer(Modifier.height(10.dp))
        androidx.compose.material3.Button(onClick = onDeviceSettings, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.TwoTone.Tune, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(AirR.string.airconnect_sound_controls))
        }
    }

    // Debug info
    if (showDebug) {
        DebugSection(rawDataHex = device.rawDataHex)
    }
}

@Composable
private fun PodGauge(
    angle: Float,
    label: String,
    iconRes: Int,
    batteryPercent: Float,
    chargingState: AapPodState.ChargingState?,
    isInEar: Boolean,
    showEarDetection: Boolean,
    isMicrophone: Boolean,
    showMicrophone: Boolean,
    modifier: Modifier = Modifier,
    timeRemaining: String? = null,
    untilCharged: String? = null,
) {
    val context = LocalContext.current
    val tier = batteryTier(batteryPercent)
    Column(
        modifier = modifier.batteryTierState(tier)
            .padding(horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(94.dp).rotate(angle),
        )
        Text(
            text = formatBatteryPercent(context, batteryPercent),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            color = tier.textColorOrNull() ?: MaterialTheme.colorScheme.onSurface,
        )
        BatteryCapsule(percent = batteryPercent, modifier = Modifier.fillMaxWidth(0.75f).padding(vertical = 6.dp).height(5.dp))
        if (timeRemaining != null) {
            Text(timeRemaining, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // Status chips
        StatusChipRow(
            chargingState = chargingState,
            isInEar = isInEar,
            showEarDetection = showEarDetection,
            isMicrophone = isMicrophone,
            showMicrophone = showMicrophone,
            chargingLabel = stringResource(R.string.pods_charging_label),
            chargingOptimizedLabel = stringResource(R.string.pods_charging_optimized_label),
            inEarLabel = stringResource(R.string.pods_inear_label),
            microphoneLabel = stringResource(R.string.pods_microphone_label),
            chargingDetail = untilCharged,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CaseRow(
    device: PodDevice,
) {
    val context = LocalContext.current
    val tier = batteryTier(device.batteryCase)
    val charges = caseCharges(device.model.caseSpec, device.batteryCaseReading)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .batteryTierState(tier),
        ) {
            Image(
                painter = painterResource(device.caseIcon),
                contentDescription = stringResource(AirR.string.airconnect_popup_case),
                modifier = Modifier.size(42.dp),
            )

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = formatBatteryPercent(context, device.batteryCase),
                style = MaterialTheme.typography.bodyMedium,
                color = tier.textColorOrNull() ?: LocalContentColor.current,
                modifier = Modifier.padding(end = 8.dp),
            )

            BatteryCapsule(
                percent = device.batteryCase,
                modifier = Modifier
                    .weight(1f)
                    .height(8.dp),
            )

            Spacer(modifier = Modifier.width(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                when (val caseState = device.caseChargingState
                    ?: device.isCaseCharging?.let { if (it) AapPodState.ChargingState.CHARGING else null }) {
                    AapPodState.ChargingState.CHARGING_OPTIMIZED -> StatusChip(
                        icon = Icons.TwoTone.BatteryChargingFull,
                        label = stringResource(R.string.pods_charging_optimized_label),
                    )
                    AapPodState.ChargingState.CHARGING -> StatusChip(
                        icon = Icons.TwoTone.BatteryChargingFull,
                        label = stringResource(R.string.pods_charging_label),
                    )
                    else -> Unit
                }

                val lidState = device.caseLidState
                if (lidState == LidState.OPEN || lidState == LidState.CLOSED) {
                    StatusChip(
                        icon = Icons.TwoTone.GridView,
                        label = when (lidState) {
                            LidState.OPEN -> stringResource(R.string.pods_case_status_open_label)
                            LidState.CLOSED -> stringResource(R.string.pods_case_status_closed_label)
                            else -> ""
                        },
                    )
                }
            }
        }

        if (charges != null) {
            CaseChargesLine(
                charges = charges,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/**
 * Stacked below the case row rather than inline: that row already carries four children of which
 * only the capsule is weighted, so an unbounded plural in front of it squeezes the capsule away at
 * large font scales and in locales with long plural forms.
 */
@Composable
private fun CaseChargesLine(
    charges: CaseCharges,
    modifier: Modifier = Modifier,
) {
    val text = when (charges.display) {
        CaseCharges.Display.EMPTY -> stringResource(R.string.battery_case_charges_empty)
        CaseCharges.Display.LESS_THAN_ONE -> stringResource(R.string.battery_case_charges_less_than_one)
        CaseCharges.Display.UNCERTAIN -> stringResource(R.string.battery_case_charges_uncertain)
        CaseCharges.Display.AT_LEAST -> pluralStringResource(
            R.plurals.battery_case_charges_at_least,
            charges.count,
            charges.count,
        )
        CaseCharges.Display.APPROXIMATE -> pluralStringResource(
            R.plurals.battery_case_charges_approx,
            charges.count,
            charges.count,
        )
    }
    // The same visible count can be adequate or not depending on how coarse the reading was, so
    // the adequacy needs its own announcement rather than riding on the case battery's state.
    val state = when (charges.adequacy) {
        CaseCharges.Adequacy.ENOUGH -> stringResource(R.string.battery_case_charges_state_enough_cd)
        CaseCharges.Adequacy.NOT_ENOUGH -> stringResource(R.string.battery_case_charges_state_not_enough_cd)
        CaseCharges.Adequacy.UNCERTAIN -> stringResource(R.string.battery_case_charges_state_uncertain_cd)
    }
    val color = when (charges.adequacy) {
        CaseCharges.Adequacy.ENOUGH -> LocalBatteryColors.current.positiveText
        CaseCharges.Adequacy.NOT_ENOUGH -> LocalBatteryColors.current.warnText
        CaseCharges.Adequacy.UNCERTAIN -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .semantics { stateDescription = state },
    )
}

@Preview2
@Composable
private fun DualPodsCardFullPreview() = PreviewWrapper {
    DualPodsCard(
        device = MockPodDataProvider.dualPodFullyLoaded(),
        showDebug = false,
        now = SystemTimeSource.now(),
        isPro = false,
        batteryEstimate = BatteryEstimate(
            left = BatteryEstimate.Pod(minutesRemaining = 135, fractionPerHour = 0.18f, source = BatteryEstimate.Source.LIVE),
            right = BatteryEstimate.Pod(minutesRemaining = 122, fractionPerHour = 0.20f, source = BatteryEstimate.Source.LIVE),
        ),
        onDeviceSettings = {},
    )
}

@Preview2
@Composable
private fun DualPodsCardEstimateLearnedPreview() = PreviewWrapper {
    // LEARNED: rate seeded from persisted history on reconnect, before this session has gathered
    // enough live samples.
    DualPodsCard(
        device = MockPodDataProvider.dualPodFullyLoaded(),
        showDebug = false,
        now = SystemTimeSource.now(),
        isPro = false,
        batteryEstimate = BatteryEstimate(
            left = BatteryEstimate.Pod(minutesRemaining = 92, fractionPerHour = 0.27f, source = BatteryEstimate.Source.LEARNED),
            right = BatteryEstimate.Pod(minutesRemaining = 100, fractionPerHour = 0.25f, source = BatteryEstimate.Source.LEARNED),
        ),
        onDeviceSettings = {},
    )
}

@Preview2
@Composable
private fun DualPodsCardEstimateProvisionalPreview() = PreviewWrapper {
    // SPEC: rated estimate shown immediately on connect, before any drain has been measured.
    DualPodsCard(
        device = MockPodDataProvider.dualPodFullyLoaded(),
        showDebug = false,
        now = SystemTimeSource.now(),
        isPro = false,
        batteryEstimate = BatteryEstimate(
            left = BatteryEstimate.Pod(minutesRemaining = 360, fractionPerHour = 0.167f, source = BatteryEstimate.Source.SPEC),
            right = BatteryEstimate.Pod(minutesRemaining = 360, fractionPerHour = 0.167f, source = BatteryEstimate.Source.SPEC),
        ),
        onDeviceSettings = {},
    )
}

@Preview2
@Composable
private fun DualPodsCardWarnPreview() = PreviewWrapper {
    // Case at 30% of a 4.0-charge spec: even the bottom of the decile band clears a full charge.
    DualPodsCard(
        device = MockPodDataProvider.dualPodBatteries(left = 0.22f, right = 0.18f, case = 0.30f),
        showDebug = false,
        now = SystemTimeSource.now(),
    )
}

@Preview2
@Composable
private fun DualPodsCardCriticalPreview() = PreviewWrapper {
    // Case at 10%: the whole band stays under a full charge.
    DualPodsCard(
        device = MockPodDataProvider.dualPodBatteries(left = 0.10f, right = 0.05f, case = 0.10f),
        showDebug = false,
        now = SystemTimeSource.now(),
    )
}

@Preview2
@Composable
private fun DualPodsCardCaseChargesUncertainPreview() = PreviewWrapper {
    // Case at 20%: the decile band straddles a full charge, so the line makes no claim.
    DualPodsCard(
        device = MockPodDataProvider.dualPodBatteries(case = 0.20f),
        showDebug = false,
        now = SystemTimeSource.now(),
    )
}

@Preview2
@Composable
private fun DualPodsCardCaseWithoutSpecPreview() = PreviewWrapper {
    // PowerBeats Pro has a case, but Apple publishes no figures for it, so there is no line.
    DualPodsCard(
        device = MockPodDataProvider.dualPodBatteries(
            case = 0.60f,
            model = PodModel.POWERBEATS_PRO,
            label = "PowerBeats Pro",
        ),
        showDebug = false,
        now = SystemTimeSource.now(),
    )
}

@Preview2
@Composable
private fun DualPodsCardMinimalPreview() = PreviewWrapper {
    DualPodsCard(
        device = MockPodDataProvider.dualPodMonitored(),
        showDebug = false,
        now = SystemTimeSource.now(),
    )
}

@Preview2
@Composable
private fun DualPodsCardCachedPreview() = PreviewWrapper {
    DualPodsCard(
        device = MockPodDataProvider.dualPodCachedOnly(),
        showDebug = false,
        now = SystemTimeSource.now(),
    )
}

@Preview2
@Composable
private fun DualPodsCardCollapsedPreview() = PreviewWrapper {
    DualPodsCard(
        device = MockPodDataProvider.dualPodMonitored(),
        showDebug = false,
        now = SystemTimeSource.now(),
        isCollapsed = true,
        onToggleCollapse = {},
    )
}

@Preview2
@Composable
private fun DualPodsCardMissingAddressPreview() = PreviewWrapper {
    DualPodsCard(
        device = MockPodDataProvider.dualPodMissingPairedDevice(),
        showDebug = false,
        now = SystemTimeSource.now(),
        onEditProfile = {},
    )
}
