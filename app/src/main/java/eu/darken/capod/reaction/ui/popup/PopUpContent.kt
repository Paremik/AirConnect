package eu.darken.capod.reaction.ui.popup

import eu.darken.capod.pods.core.apple.aap.AapPodState.BatteryType
import eu.darken.capod.pods.core.apple.ble.DualBlePodSnapshot.Pod
import app.airconnect.strings.R as AirR
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.platform.LocalConfiguration
import eu.darken.capod.main.ui.overview.cards.ProCase
import eu.darken.capod.main.ui.overview.cards.Charge
import eu.darken.capod.main.ui.overview.cards.slotStamp
import eu.darken.capod.main.ui.overview.cards.amoledColors
import eu.darken.capod.monitor.core.cachedBatteryFormatted
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material.icons.twotone.BatteryChargingFull
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.darken.capod.R
import eu.darken.capod.common.compose.Preview2
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.common.compose.preview.MockPodDataProvider
import eu.darken.capod.main.ui.overview.cards.components.SignalIndicator
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.ble.formatBatteryPercent
import eu.darken.capod.pods.core.apple.ble.getBatteryIcon

@Composable
fun PopUpContent(
    device: PodDevice,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    returned: Set<Pod> = emptySet(),
    extracted: Set<Pod> = emptySet(),
) {
    if (device.model == PodModel.AIRPODS_PRO3) {
        MaterialTheme(colorScheme = amoledColors) { ProPopup(device, onClose, modifier, returned, extracted) }
        return
    }
    val context = LocalContext.current

    Box(modifier = modifier.padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 16.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF191B23), contentColor = Color(0xFFF3F8F6)),
            shape = RoundedCornerShape(32.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 20.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.size(36.dp, 4.dp).background(Color(0xFF647680), RoundedCornerShape(2.dp)))
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = device.getLabel(context),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    SignalIndicator(
                        signalQuality = device.rssiQuality,
                        isLive = device.isLive,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Device-specific content
                when {
                    device.hasDualPods -> DualPodContent(device)
                    device.model != PodModel.UNKNOWN -> SinglePodContent(device)
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Close button
                Button(
                    onClick = onClose,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB8BDFF), contentColor = Color(0xFF171D50)),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                ) {
                    Text(text = stringResource(R.string.general_close_action))
                }
            }
        }
    }
}

@Composable
private fun DualPodContent(device: PodDevice) {
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f
    val entrance = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        entrance.animateTo(1f, tween(durationMillis = 620, delayMillis = 80, easing = FastOutSlowInEasing))
    }
    BoxWithConstraints(
        Modifier.fillMaxWidth().background(
            Brush.radialGradient(listOf(Color(0xFF3B4161), Color(0xFF191B23))),
            RoundedCornerShape(20.dp),
        )
    ) {
        // Start near the case and separate the buds as the sheet settles.
        val travel = maxWidth / (if (device.hasCase) 3 else 4)
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
            BatteryColumn(
                device.leftPodIcon, device.batteryLeft, isCharging = device.isLeftPodCharging == true,
                modifier = Modifier.weight(1f),
                imageModifier = Modifier.graphicsLayer {
                    val remaining = 1f - entrance.value
                    translationX = travel.toPx() * remaining * direction
                    translationY = 18.dp.toPx() * remaining
                    rotationZ = 22f * remaining
                    alpha = entrance.value
                },
                label = stringResource(R.string.pods_dual_left_label),
            )
            if (device.hasCase) BatteryColumn(
                device.caseIcon, device.batteryCase, isCharging = device.isCaseCharging == true,
                modifier = Modifier.weight(1f).zIndex(1f),
                imageModifier = Modifier.graphicsLayer {
                    scaleX = 0.8f + 0.2f * entrance.value
                    scaleY = scaleX
                },
                label = stringResource(AirR.string.airconnect_popup_case),
            )
            BatteryColumn(
                device.rightPodIcon, device.batteryRight, isCharging = device.isRightPodCharging == true,
                modifier = Modifier.weight(1f),
                imageModifier = Modifier.graphicsLayer {
                    val remaining = 1f - entrance.value
                    translationX = -travel.toPx() * remaining * direction
                    translationY = 18.dp.toPx() * remaining
                    rotationZ = -22f * remaining
                    alpha = entrance.value
                },
                label = stringResource(R.string.pods_dual_right_label),
            )
        }
    }
}

@Composable
private fun SinglePodContent(device: PodDevice) {
    BatteryColumn(
        iconRes = device.iconRes,
        batteryPercent = device.batteryHeadset,
        isCharging = device.isHeadsetBeingCharged ?: false,
    )
}

@Composable
private fun BatteryColumn(
    iconRes: Int,
    batteryPercent: Float,
    modifier: Modifier = Modifier,
    isCharging: Boolean = false,
    imageModifier: Modifier = Modifier,
    label: String? = null,
) {
    val context = LocalContext.current

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = imageModifier.size(72.dp),
            contentScale = ContentScale.Fit,
        )

        if (label != null) Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(4.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (isCharging) {
                Icon(
                    imageVector = Icons.TwoTone.BatteryChargingFull,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            } else {
                Icon(
                    imageVector = getBatteryIcon(batteryPercent),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(modifier = Modifier.width(2.dp))
            Text(
                text = formatBatteryPercent(context, batteryPercent),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Preview2
@Composable
private fun PopUpContentDualPodPreview() = PreviewWrapper {
    PopUpContent(device = MockPodDataProvider.dualPodMonitoredMixed(), onClose = {})
}

@Preview2
@Composable
private fun PopUpContentSinglePodPreview() = PreviewWrapper {
    PopUpContent(device = MockPodDataProvider.singlePodMonitored(), onClose = {})
}


@Composable
private fun ProPopup(device: PodDevice, close: () -> Unit, modifier: Modifier, returned: Set<Pod>, extracted: Set<Pod>) {
    val height = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp().value }
    val prefs = LocalContext.current.podOptions()
    val compact = prefs.getBoolean("compact.${device.profileId}",false) &&
        returned.isEmpty() && extracted.isEmpty()
    val still = prefs.getBoolean("motion.${device.profileId}",false)
    Surface(modifier.padding(horizontal = 10.dp, vertical = 8.dp).fillMaxWidth(),
        shape = RoundedCornerShape(32.dp), color = Color.Black, contentColor = Color.White,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF363638))) {
        Box {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = if (compact) 9.dp else 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.size(38.dp, 4.dp).background(Color.Gray, RoundedCornerShape(4.dp)))
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().padding(end = 34.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    if (compact) ProCase(device,Modifier.size(58.dp))
                    Column(horizontalAlignment = if (compact) Alignment.Start else Alignment.CenterHorizontally) {
                Text(device.getLabel(LocalContext.current), Modifier.padding(horizontal = if (compact) 8.dp else 16.dp),
                    style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(when {
                    device.isSystemConnected -> AirR.string.airconnect_connected
                    device.isLive -> AirR.string.airconnect_nearby
                    else -> R.string.device_settings_not_connected_label
                }), color = if (device.isSystemConnected) Color(0xFF66E59A) else Color.LightGray)
                    }
                }
                if (!compact) ProCase(device, Modifier.fillMaxWidth().height((height * .26f).coerceIn(80f, 222f).dp), returned = returned, extracted = extracted)
                val now = java.time.Instant.now()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Charge(stringResource(AirR.string.airconnect_home_left),device.batteryLeft,device.isLeftPodCharging.takeUnless { device.slotSaved(BatteryType.LEFT) }, slotStamp(device,BatteryType.LEFT,now), reduced = still)
                    Charge(stringResource(AirR.string.airconnect_home_right),device.batteryRight,device.isRightPodCharging.takeUnless { device.slotSaved(BatteryType.RIGHT) }, slotStamp(device,BatteryType.RIGHT,now), reduced = still)
                    Charge(stringResource(AirR.string.airconnect_popup_case),device.batteryCase,device.isCaseCharging.takeUnless { device.slotSaved(BatteryType.CASE) }, slotStamp(device,BatteryType.CASE,now), reduced = still)
                }
                if (device.isBatteryCached) Text(stringResource(R.string.battery_cached_label,
                    device.cachedBatteryFormatted(java.time.Instant.now())), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
            }
            IconButton(onClick = close, modifier = Modifier.align(Alignment.TopEnd).padding(5.dp)) {
                Icon(Icons.Default.Close, stringResource(R.string.general_close_action))
            }
        }
    }
}
