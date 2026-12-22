package eu.darken.capod.main.ui.overview.cards

import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import eu.darken.capod.reaction.ui.popup.podOptions
import eu.darken.capod.pods.core.apple.aap.AapPodState.BatteryType
import app.airconnect.strings.R as AirR
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import eu.darken.capod.pods.core.apple.ble.devices.DualApplePods.LidState
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.res.imageResource
import eu.darken.capod.pods.core.apple.ble.DualBlePodSnapshot.Pod
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.BatteryChargingFull
import androidx.compose.material.icons.twotone.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import eu.darken.capod.R
import eu.darken.capod.main.ui.components.icon
import eu.darken.capod.main.ui.overview.cards.components.MissingPairedDeviceBanner
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.monitor.core.cachedBatteryFormatted
import eu.darken.capod.monitor.core.visibleAncModes
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting.AncMode.Value
import eu.darken.capod.pods.core.apple.ble.batteryProgress
import eu.darken.capod.pods.core.apple.ble.formatBatteryPercent
import java.time.Instant

private val mint = Color(0xFF66E59A)
internal val amoledColors = darkColorScheme(
    surface = Color.Black, background = Color.Black, surfaceContainerLow = Color(0xFF111111),
    surfaceContainer = Color(0xFF171717), surfaceContainerHighest = Color(0xFF252525),
    onSurface = Color.White, onSurfaceVariant = Color(0xFFBEBEBE), primary = Color.White,
    onPrimary = Color.Black, secondary = mint, outlineVariant = Color(0xFF343434),
    secondaryContainer = Color(0xFF21382C), onSecondaryContainer = mint,
)

@Composable
internal fun ProDashboard(
    device: PodDevice,
    now: Instant,
    collapse: (() -> Unit)?,
    selectMode: ((Value) -> Unit)?,
    autoPause: ((Boolean) -> Unit)?,
    settings: (() -> Unit)?,
    edit: (() -> Unit)?,
    details: @Composable ColumnScope.() -> Unit,
) {
    var expanded by rememberSaveable(device.profileId) { mutableStateOf(false) }
    val height = (with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp().value } * 0.31f).coerceIn(154f, 300f)
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            modifier = if (collapse == null) Modifier else Modifier.clickable(onClick = collapse),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(device.getLabel(LocalContext.current), style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 5.dp)) {
                Box(Modifier.size(8.dp).background(if (device.isSystemConnected) mint else Color.Gray, CircleShape))
                Spacer(Modifier.width(7.dp))
                Text(stringResource(when {
                    device.isSystemConnected -> AirR.string.airconnect_connected
                    device.isLive -> AirR.string.airconnect_nearby
                    else -> R.string.device_settings_not_connected_label
                }), style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (!device.hasSelectedPairedDevice && edit != null) MissingPairedDeviceBanner(onClick = edit)
        key(device.profileId, device.profileAddress) {
            ProCase(device, Modifier.fillMaxWidth().height(height.dp))
        }
        val still = LocalContext.current.podOptions().getBoolean("motion.${device.profileId}",false)
        Row(Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(AirR.string.airconnect_home_details)) {
            expanded = !expanded
        }, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Charge(stringResource(AirR.string.airconnect_home_left), device.batteryLeft, device.isLeftPodCharging.takeUnless { device.slotSaved(BatteryType.LEFT) }, slotStamp(device,BatteryType.LEFT,now), still)
            Charge(stringResource(AirR.string.airconnect_home_right), device.batteryRight, device.isRightPodCharging.takeUnless { device.slotSaved(BatteryType.RIGHT) }, slotStamp(device,BatteryType.RIGHT,now), still)
            Charge(stringResource(AirR.string.airconnect_popup_case), device.batteryCase, device.isCaseCharging.takeUnless { device.slotSaved(BatteryType.CASE) }, slotStamp(device,BatteryType.CASE,now), still)
        }
        if (device.isBatteryCached) Text(stringResource(R.string.battery_cached_label, device.cachedBatteryFormatted(now)),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AnimatedVisibility(expanded) {
            Column {
                if (device.batteryLeft in 0f..1f && device.batteryRight in 0f..1f &&
                    !device.slotSaved(BatteryType.LEFT) && !device.slotSaved(BatteryType.RIGHT)) {
                    Text(stringResource(AirR.string.airconnect_gap,
                        kotlin.math.round(kotlin.math.abs(device.batteryLeft-device.batteryRight)*100).toInt()),
                        style = MaterialTheme.typography.bodyMedium,modifier = Modifier.padding(vertical = 10.dp))
                }
                details()
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 16.dp))
        ModeStrip(device, selectMode)
        if (autoPause != null) {
            HorizontalDivider(Modifier.padding(top = 16.dp, bottom = 6.dp))
            Row(Modifier.fillMaxWidth().toggleable(device.reactions.autoPause, role = Role.Switch,
                onValueChange = autoPause), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(AirR.string.airconnect_home_pause), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(device.reactions.autoPause, onCheckedChange = null,
                    colors = SwitchDefaults.colors(checkedTrackColor = mint, checkedThumbColor = Color.White))
            }
        }
        if (settings != null) TextButton(onClick = settings, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.TwoTone.Tune, null, Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(AirR.string.airconnect_sound_controls))
        }
    }
}

@Composable
internal fun RowScope.Charge(label: String, level: Float, charging: Boolean?, stamp: String? = null, reduced: Boolean = false) {
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(charging, reduced, level) {
        sweep.snapTo(0f)
        if (charging == true && !reduced && level in 0f..1f) repeat(3) {
            sweep.animateTo(1f, tween(1250))
            sweep.snapTo(0f)
        }
    }
    val progress by animateFloatAsState(if (level in 0f..1f) batteryProgress(level) else 0f,
        tween(if (reduced) 0 else 420), label = "battery")
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            val reading = formatBatteryPercent(LocalContext.current, level)
            androidx.compose.animation.Crossfade(reading, animationSpec = tween(if (reduced) 0 else 220), label = "battery reading") {
                Text(it, style = MaterialTheme.typography.titleLarge)
            }
            AnimatedVisibility(visible = charging == true) {
                Icon(Icons.TwoTone.BatteryChargingFull, stringResource(R.string.pods_charging_label),
                    Modifier.size(16.dp), tint = mint)
            }
        }
        Spacer(Modifier.height(6.dp))
        if (stamp != null) Text(stamp, style = MaterialTheme.typography.labelSmall,
            color = Color.LightGray, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 6.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color(0xFF292929))) {
            if (level in 0f..1f) Box(Modifier.fillMaxWidth(progress).fillMaxHeight()
                .clip(CircleShape).background(if (level <= 0.15f) Color(0xFFFF896F) else mint)) {
                if (charging == true && !reduced) Canvas(Modifier.fillMaxSize()) {
                    val center = size.width * (1.6f * sweep.value - .3f)
                    val spread = size.width * .28f
                    if (spread > 0) drawRect(Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.White, Color.Transparent), center - spread, center + spread))
                }
            }
        }
    }
}

@Composable
private fun ModeStrip(device: PodDevice, send: ((Value) -> Unit)?) {
    val current = device.ancMode?.current.takeIf { device.isAapConnected }
    val modes = listOf(Value.OFF, Value.TRANSPARENCY, Value.ADAPTIVE, Value.ON)
        .filter { current == null || it == current || it in device.visibleAncModes }
    val ready = device.isAapReady && device.hasSelectedPairedDevice && send != null
    val enabled = ready && device.pendingAncMode == null && modes.size > 1
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val select by rememberUpdatedState<(Value) -> Unit> { if (enabled && it != current) send?.invoke(it) }
    Text(stringResource(AirR.string.airconnect_home_mode), Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(10.dp))
    val shape = RoundedCornerShape(22.dp)
    Row(Modifier.fillMaxWidth().background(Color(0xFF141414), shape).border(1.dp, Color(0xFF303030), shape)
        .padding(5.dp).height(IntrinsicSize.Min).pointerInput(modes, enabled, rtl) {
            if (!enabled) return@pointerInput
            var target: Value? = null
            detectHorizontalDragGestures(
                onDragStart = { target = null },
                onDragEnd = { target?.let(select) },
                onHorizontalDrag = { change, _ ->
                    change.consume()
                    val index = (change.position.x / size.width * modes.size).toInt().coerceIn(modes.indices)
                    target = modes[if (rtl) modes.lastIndex - index else index]
                },
            )
        }) {
        modes.forEach { mode ->
            val label = stringResource(when (mode) {
                Value.ON -> AirR.string.airconnect_quiet
                Value.OFF -> AirR.string.airconnect_off
                Value.ADAPTIVE -> AirR.string.airconnect_auto
                Value.TRANSPARENCY -> AirR.string.airconnect_ambient
            })
            val sent = device.aap?.unconfirmedAncRequest == mode
            val confirmed = ready && current == mode && !sent
            val background by animateColorAsState(if (confirmed) Color.White else Color.Transparent, label = "mode")
            val tint = if (confirmed) Color.Black else if (ready) Color.White else Color.Gray
            val tile = RoundedCornerShape(17.dp)
            val note = if (sent) stringResource(AirR.string.airconnect_mode_sent, label) else null
            Column(Modifier.weight(1f).fillMaxHeight().clip(tile).background(background)
                .then(if (sent) Modifier.border(1.dp, mint, tile) else Modifier)
                .semantics { if (note != null) stateDescription = note }
                .clickable(enabled = enabled) { select(mode) }.padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                if (device.pendingAncMode == mode) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                else Icon(mode.icon(), null, tint = tint)
                Spacer(Modifier.height(5.dp))
                Text(label, color = tint, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
            }
        }
    }
    if (!ready && device.hasSelectedPairedDevice) Text(stringResource(if (device.isSystemConnected) AirR.string.airconnect_waiting_control else AirR.string.airconnect_mode_wait),
        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
}


@Composable
private fun podLift(docked: Boolean?, returning: Boolean, extracting: Boolean, reduced: Boolean): State<Float> {
    if (reduced) return rememberUpdatedState(if (docked == true) 0f else 1f)
    var last by remember { mutableStateOf<Boolean?>(if (returning) false else if (extracting) true else docked) }
    // A missing report must not cancel an already observed extraction.
    var target by remember { mutableStateOf(docked) }
    SideEffect { if (docked != null) target = docked }
    LaunchedEffect(target) {
        kotlinx.coroutines.delay(if ((returning || extracting) && last != target) 400L else 120L)
        last = target
    }
    return animateFloatAsState(
        targetValue = if (last == true) 0f else 1f,
        animationSpec = spring(dampingRatio = 0.79f, stiffness = 185f),
        label = "Pod lift",
    )
}

@Composable
internal fun ProCase(device: PodDevice, modifier: Modifier, popup: Boolean = false, returned: Set<Pod> = emptySet(), extracted: Set<Pod> = emptySet()) {
    key(device.profileId, device.isSystemConnected, device.audioSessionStart) {
        CaseSession(device, modifier, popup, returned, extracted)
    }
}

@Composable
private fun CaseSession(device: PodDevice, modifier: Modifier, popup: Boolean, returned: Set<Pod>, extracted: Set<Pod>) {
    val reduced = LocalContext.current.podOptions().getBoolean("motion.${device.profileId}",false)
    val lid = device.caseLidState
    val leftDock = device.docked(Pod.LEFT)
    val rightDock = device.docked(Pod.RIGHT)
    val closed = lid == LidState.CLOSED
    val reveal = remember { Animatable(if (returned.isNotEmpty()) 1f else if ((popup && lid == LidState.OPEN) || closed) 0f else 1f) }
    LaunchedEffect(closed,reduced) {
        if (reduced) {
            reveal.snapTo(if (closed) 0f else 1f)
            return@LaunchedEffect
        }
        if (closed && returned.isNotEmpty()) kotlinx.coroutines.delay(850)
        else if (closed && reveal.value > 0f) kotlinx.coroutines.delay(370)
        reveal.animateTo(if (closed) 0f else 1f, tween(610))
    }
    val body = ImageBitmap.imageResource(R.drawable.pearl_body)
    val cover = ImageBitmap.imageResource(R.drawable.pearl_lid)
    val ear = ImageBitmap.imageResource(R.drawable.pearl_bud)
    val powered = device.isCaseCharging == true && !device.slotSaved(BatteryType.CASE)
    val light = remember { Animatable(.45f) }
    LaunchedEffect(powered, reduced) {
        if (powered && !reduced) repeat(3) {
            light.animateTo(1f, tween(620))
            light.animateTo(.45f, tween(780))
        } else light.snapTo(.45f)
    }
    val left = podLift(leftDock ?: if ((popup || closed) && !device.isSystemConnected) true else null, Pod.LEFT in returned, Pod.LEFT in extracted, reduced)
    val right = podLift(rightDock ?: if ((popup || closed) && !device.isSystemConnected) true else null, Pod.RIGHT in returned, Pod.RIGHT in extracted, reduced)
    Canvas(modifier) {
        val l = left.value
        val r = right.value
        val open = reveal.value
        val zoom = if (popup && extracted.isEmpty() && returned.isEmpty()) 1f - maxOf(l,r).coerceIn(0f,1f) else 0f
        val ratio = minOf(size.width / 438f, size.height / (605f - zoom * 219f))
        translate(size.width / 2f, size.height / 2f + (118f - 109f * zoom) * ratio) {
            scale(ratio, ratio, Offset.Zero) {
                fun frame(sheet: ImageBitmap, cols: Int, rows: Int, fraction: Float, x: Int, y: Int) {
                    val i = ((cols * rows - 1) * fraction.coerceIn(0f,1f)).roundToInt()
                    val dim = IntSize(sheet.width / cols, sheet.height / rows)
                    drawImage(sheet, IntOffset(i % cols * dim.width, i / cols * dim.height),
                        dim, IntOffset(x,y), dim)
                }
                drawOval(Brush.radialGradient(listOf(Color(0x405A637E),Color.Transparent),
                    Offset(0f,159f),190f), Offset(-186f,141f),androidx.compose.ui.geometry.Size(372f,40f))
                fun DrawScope.bud(lift: Float) {
                    val depth = 1f - lift
                    val arc = 4f * depth * lift
                    translate(-106f + 20f * depth - 13f * arc, -321f * lift - 28f * depth) {
                        scale(1f - .16f * depth, Offset.Zero) {
                            rotate(9f * arc, Offset.Zero) { frame(ear,5,3,lift,-88,-76) }
                        }
                    }
                }
                fun lidFrame() = frame(cover,6,5,open,-200,-223)
                if (open >= .42f) lidFrame()
                clipRect(-230f,-431f,230f,0f) {
                    if (open > .05f || l > .05f) bud(l)
                    if (open > .05f || r > .05f) scale(-1f,1f,Offset.Zero) { bud(r) }
                }
                if (open < .42f) lidFrame()
                frame(body,1,1,0f,-200,-4)
                val center = Offset(0f,44f)
                drawCircle(Color(0xFF93949B),4f,center)
                if (powered) {
                    val amber = Color(0xFFFF992E)
                    drawCircle(Brush.radialGradient(listOf(amber.copy(alpha=light.value), Color.Transparent),
                        center,19f),19f,center)
                    drawCircle(amber,4f,center)
                }
            }
        }
    }
}

// Keep the most recent 64 transitions per active profile in memory.
private object DockEvents {
    private val byProfile = linkedMapOf<String, androidx.compose.runtime.snapshots.SnapshotStateList<String>>()
    fun forDevice(id: String): androidx.compose.runtime.snapshots.SnapshotStateList<String> =
        byProfile.getOrPut(id) {
            if (byProfile.size >= 8) byProfile.remove(byProfile.keys.first())
            mutableStateListOf()
        }
}

internal fun recordDockHistory(device: PodDevice) {
    if (device.model != eu.darken.capod.pods.core.apple.PodModel.AIRPODS_PRO3) return
    val history = DockEvents.forDevice(device.profileId ?: return)
    val a = device.aap
    val ears = a?.aapEarDetection
    fun mark(v: Boolean?) = when (v) { true -> "+"; false -> "-"; null -> "?" }
    fun code(v: eu.darken.capod.pods.core.apple.aap.protocol.AapSetting.EarDetection.PodPlacement?) =
        v?.name?.let { if (it == "IN_CASE") "C" else it.take(1) } ?: "?"
    val radio = device.ble as? eu.darken.capod.pods.core.apple.ble.devices.DualApplePods
    val report = a?.podFrame
    val line = "E" + code(ears?.primaryPod) + code(ears?.secondaryPod) +
        " M" + (a?.aapPrimaryPod?.pod?.name?.firstOrNull() ?: '?') +
        (a?.placementPrimary?.name?.firstOrNull() ?: '?') +
        " P" + mark(report?.get(eu.darken.capod.pods.core.apple.aap.AapPodState.BatteryType.LEFT)?.docked) +
        mark(report?.get(eu.darken.capod.pods.core.apple.aap.AapPodState.BatteryType.RIGHT)?.docked) +
        " B" + mark(radio?.isLeftPodCharging) + mark(radio?.isRightPodCharging) +
        " >" + mark(device.docked(Pod.LEFT)) + mark(device.docked(Pod.RIGHT))
    val row = (if (device.isSystemConnected) "BT+ " else "BT- ") + line
    if (history.lastOrNull()?.endsWith(row) == true) return
    if (history.size >= 64) history.removeAt(0)
    history.add(java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")) + " " + row)
}

@Composable
internal fun DockHistory(device: PodDevice) {
    val history = DockEvents.forDevice(device.profileId ?: return)
    androidx.compose.foundation.text.selection.SelectionContainer {
        Text(history.joinToString("\n"), fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(12.dp))
    }
}

@Composable
private fun slotStamp(device: PodDevice, slot: BatteryType, now: Instant): String? {
    val at = device.slotTime(slot) ?: return null
    val date = java.util.Date.from(at)
    val context = LocalContext.current
    val label = if (java.time.Duration.between(at,now).toHours() >= 24)
        android.text.format.DateFormat.getDateFormat(context).format(date)
    else android.text.format.DateFormat.getTimeFormat(context).format(date)
    return when {
        device.slotSaved(slot) -> stringResource(AirR.string.airconnect_last,label)
        device.slotFromRadio(slot) -> stringResource(AirR.string.airconnect_near,label)
        else -> label
    }
}
