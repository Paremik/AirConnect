package eu.darken.capod.main.ui.devicesettings

import android.os.SystemClock
import eu.darken.capod.reaction.core.playpause.*
import app.airconnect.strings.R as AirR
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.reaction.ui.popup.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import java.util.Date

private val accent = Color(0xFF66E59A)

@Composable
internal fun SessionPreferences(device: PodDevice, id: String) = key(id) {
    val context = LocalContext.current
    val prefs = remember { context.podOptions() }
    var quiet by remember { mutableStateOf(prefs.getBoolean("quiet.$id",false)) }
    var ambient by remember { mutableStateOf(prefs.getBoolean("ambient.$id",false)) }
    var compact by remember { mutableStateOf(prefs.getBoolean("compact.$id",false)) }
    var reduced by remember { mutableStateOf(prefs.getBoolean("motion.$id",false)) }
    var enabled by remember { mutableStateOf(prefs.getBoolean("history.$id",false)) }
    var days by remember { mutableIntStateOf(prefs.getInt("days.$id",7)) }
    var revision by remember { mutableIntStateOf(0) }
    var chooseDays by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }

    @Composable fun group(title: Int, body: @Composable ColumnScope.() -> Unit) {
        Text(stringResource(title), Modifier.padding(vertical = 14.dp),style = MaterialTheme.typography.titleMedium)
        Surface(shape = RoundedCornerShape(22.dp),color = Color(0xFF19191B), contentColor = Color.White) {
            Column(Modifier.fillMaxWidth(),content = body)
        }
    }

    Option(Icons.Default.PhoneAndroid,AirR.string.airconnect_compact,compact) {
        compact = it
        prefs.edit { putBoolean("compact.$id",compact) }
    }
    Option(Icons.Default.PlayArrow,AirR.string.airconnect_motion,reduced) {
        reduced = it
        prefs.edit { putBoolean("motion.$id",reduced) }
    }
    group(AirR.string.pearl_quick) { QuickAccess() }
    group(AirR.string.fit_title) { FitPanel(device, id) }
    group(AirR.string.airconnect_rules) {
        Option(Icons.Default.Headphones,AirR.string.airconnect_quiet_both,quiet) {
            quiet = it
            prefs.edit { putBoolean("quiet.$id",quiet) }
        }
        Option(Icons.Default.Hearing,AirR.string.airconnect_one_out,ambient) {
            ambient = it
            prefs.edit { putBoolean("ambient.$id",ambient) }
        }
        Text(stringResource(AirR.string.airconnect_rules_hint),Modifier.padding(16.dp),
            color = Color.LightGray,style = MaterialTheme.typography.bodySmall)
    }
    group(AirR.string.airconnect_history) {
        Option(Icons.Default.Timeline,AirR.string.airconnect_history_toggle,enabled) {
            enabled = it
            prefs.edit { putBoolean("history.$id",enabled) }
        }
        val series by produceState<List<List<Reading>>>(emptyList(),revision,device.aap?.batteryReportTimes,enabled,days) {
            value = withContext(Dispatchers.IO) { ChargeLog.slots.map { ChargeLog.read(context,id,it) } }
        }
        if (enabled || series.any { it.isNotEmpty() }) {
            Column(Modifier.padding(horizontal = 16.dp,vertical = 8.dp)) {
                Box {
                    TextButton(onClick = { chooseDays = true }) {
                        Text(stringResource(AirR.string.airconnect_days,days)+"  ▾",color = accent)
                    }
                    DropdownMenu(expanded = chooseDays,onDismissRequest = { chooseDays = false }) {
                        for (count in listOf(1,7,30)) DropdownMenuItem(
                            text = { Text(stringResource(AirR.string.airconnect_days,count)) },
                            onClick = {
                                days = count
                                chooseDays = false
                                ChargeLog.retention(context,id,count)
                            }
                        )
                    }
                }
                if (series.all { it.isEmpty() }) Text(stringResource(AirR.string.airconnect_empty_chart))
                else {
                    HistoryChart(series,device)
                    TextButton(onClick = { confirm = true }) { Text(stringResource(AirR.string.airconnect_clear)) }
                }
            }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(AirR.string.airconnect_clear)) },
        confirmButton = { TextButton(onClick = {
            ChargeLog.clear(context,id)
            revision++
            confirm = false
        }) { Text(stringResource(AirR.string.airconnect_clear)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(AirR.string.airconnect_cancel)) } })
}

@Composable
private fun HistoryChart(series: List<List<Reading>>,device: PodDevice) {
    val labels = listOf(AirR.string.airconnect_home_left, AirR.string.airconnect_home_right, AirR.string.airconnect_popup_case)
    val colors = listOf(accent, Color(0xFF82BBFF), Color(0xFFFFCE86))
    val all = series.flatten()
    val start = all.minOf { it.at }
    val end = all.maxOf { it.at }
    val format = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT)
    Canvas(Modifier.fillMaxWidth().height(116.dp).padding(5.dp)) {
        for (i in 0..4) drawLine(Color.DarkGray,Offset(0f,size.height*i/4),Offset(size.width,size.height*i/4))
        fun xy(r: Reading) = Offset(size.width*(r.at-start)/(end-start).coerceAtLeast(1L),size.height*(1f-r.level/100f))
        series.forEachIndexed { index, rows ->
            for ((a,b) in rows.zipWithNext()) if (a.session == b.session && b.at-a.at <= 1200000L)
                drawLine(colors[index],xy(a),xy(b),2.dp.toPx())
            for (p in rows) drawCircle(colors[index],1.6.dp.toPx(),xy(p))
        }
    }
    Text(format.format(Date(start))+" – "+format.format(Date(end)), style = MaterialTheme.typography.labelSmall)
    Text(stringResource(AirR.string.airconnect_chart_hint),style = MaterialTheme.typography.bodySmall)
    val trends = series.map { trend(it) }
    series.forEachIndexed { i, rows ->
        val recent = rows.lastOrNull() ?: return@forEachIndexed
        val stats = trends[i]
        Text(stringResource(labels[i])+"  "+recent.level+"%",color = colors[i],modifier = Modifier.padding(top = 12.dp))
        Text(stringResource(AirR.string.airconnect_charges,stats.charges),style = MaterialTheme.typography.bodySmall)
        if (i < 2 && stats.runtime != null) {
            Text(stringResource(AirR.string.airconnect_runtime, stats.runtime))
            if (!recent.charging && stats.hours != null && device.audioSessionStart?.toEpochMilli() == recent.session &&
                System.currentTimeMillis()-recent.at in 0..600000L) Text(stringResource(AirR.string.airconnect_remaining,stats.hours))
        }
    }
    val l = trends[0].runtime
    val r = trends[1].runtime
    if (l == null || r == null) Text(stringResource(AirR.string.airconnect_learn),Modifier.padding(top = 12.dp))
    else if (abs(l-r) > maxOf(l,r)*.25f) Text(stringResource(AirR.string.airconnect_imbalance,
        stringResource(labels[if (l < r) 0 else 1])),color = colors[2])
}

@Composable
private fun FitPanel(device: PodDevice, id: String) {
    val context = LocalContext.current
    val prefs = remember { context.podOptions() }
    var threshold by remember { mutableLongStateOf(WearCalibration.delayMs(context, id)) }
    var custom by remember { mutableStateOf(prefs.contains("wearDelay.$id")) }
    var trial by remember { mutableStateOf<FitTrial?>(null) }
    var seconds by remember { mutableIntStateOf(12) }
    var message by remember { mutableIntStateOf(0) }
    val session = device.audioSessionStart.takeIf { device.isSystemConnected && device.isAapReady }
    val both = device.reliableWear?.let { it.first && it.second }
    val latestSession by rememberUpdatedState(session)
    val latestBoth by rememberUpdatedState(both)
    val latestDevice by rememberUpdatedState(device)
    var step by remember { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(id) {
        onPauseOrDispose {
            if (trial != null) {
                trial = null
                message = AirR.string.fit_retry
                WearCalibration.active.compareAndSet(id, null)
            }
        }
    }
    val run = trial
    if (run != null) {
        SideEffect { if (step == 0) run.sample(SystemClock.elapsedRealtime(), session, both) }
        LaunchedEffect(run) {
            while (true) {
                val now = SystemClock.elapsedRealtime()
                if (!run.sample(now, latestSession, latestBoth) || now - run.start >= 12000) {
                    val measured = run.result(now)
                    var result: Long? = null
                    if (measured != null) {
                        val check = WearCheck(run.session, latestDevice.aap?.placementAt)
                        step = 1
                        while (SystemClock.elapsedRealtime() - now < 20000L && latestSession == run.session) {
                            val d = latestDevice
                            if (d.reliableWear == null) break
                            if (check.verified(latestSession, d.aap?.placementAt, d.reliableWear)) {
                                result = measured
                                break
                            }
                            if (check.needsReturn) step = 2
                            kotlinx.coroutines.delay(80)
                        }
                    }
                    if (result != null) {
                        prefs.edit { putLong("wearDelay.$id", result) }
                        threshold = result
                        custom = true
                    }
                    message = when {
                        result == null -> AirR.string.fit_retry
                        run.longest == 0L -> AirR.string.fit_stable
                        else -> AirR.string.fit_saved
                    }
                    trial = null
                    WearCalibration.active.compareAndSet(id, null)
                    break
                }
                seconds = 12 - ((now - run.start) / 1000).toInt()
                kotlinx.coroutines.delay(100)
            }
        }
    }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(AirR.string.fit_delay, threshold), color = accent)
        if (step == 0 || run == null) Text(stringResource(AirR.string.fit_help), style = MaterialTheme.typography.bodyMedium)
        if (run != null) {
            LinearProgressIndicator(progress = { if (step > 0) 1f else (12 - seconds) / 12f }, modifier = Modifier.fillMaxWidth())
            when (step) {
                1 -> Text(stringResource(AirR.string.ac_remove), color = accent)
                2 -> Text(stringResource(AirR.string.ac_return), color = accent)
                else -> Text(stringResource(AirR.string.fit_timer, seconds))
            }
            TextButton(onClick = {
                trial = null
                WearCalibration.active.compareAndSet(id, null)
            }) { Text(stringResource(android.R.string.cancel)) }
        } else {
            if (message != 0) Text(stringResource(message))
            if (session == null || both != true) Text(stringResource(AirR.string.fit_wait))
            Button(enabled = session != null && both == true, onClick = {
                if (session != null && both == true && WearCalibration.active.compareAndSet(null, id)) {
                    step = 0
                    seconds = 12
                    message = 0
                    trial = FitTrial(session, SystemClock.elapsedRealtime())
                }
            }) { Text(stringResource(AirR.string.fit_start)) }
            if (custom) TextButton(onClick = {
                prefs.edit { remove("wearDelay.$id") }
                threshold = WearCalibration.DEFAULT
                custom = false
                message = 0
            }) { Text(stringResource(AirR.string.fit_reset)) }
        }
    }
}
