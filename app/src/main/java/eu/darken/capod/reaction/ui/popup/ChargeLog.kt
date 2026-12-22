package eu.darken.capod.reaction.ui.popup

import android.content.Context
import androidx.core.content.edit
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.pods.core.apple.aap.AapPodState.BatteryType
import eu.darken.capod.pods.core.apple.PodModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlin.math.roundToInt

internal data class Reading(val at: Long, val level: Int, val charging: Boolean, val session: Long)

internal data class Trend(val hours: Float?, val charges: Int, val runtime: Float?)

internal fun trend(rows: List<Reading>): Trend {
    var minutes = 0f
    var drop = 0
    var charges = 0
    for ((a,b) in rows.zipWithNext()) {
        val elapsed = (b.at - a.at) / 60000f
        if (a.session != b.session || elapsed <= 0f || elapsed > 20f) continue
        if (!a.charging && b.charging) charges++
        if (a.charging || b.charging || b.level > a.level) continue
        minutes += elapsed
        drop += a.level - b.level
    }
    val rate = if (minutes >= 30 && drop >= 5) minutes / (60f * drop) else null
    return Trend(rate?.let { it * rows.last().level }, charges, rate?.times(100))
}

// Store only opted-in, direct slot samples. No addresses, raw packets or interpolated readings.
internal object ChargeLog {
    val slots = listOf(BatteryType.LEFT, BatteryType.RIGHT, BatteryType.CASE)
    private const val DAY = 86400000L
    private fun key(id: String, slot: BatteryType) = "samples.$slot.$id"

    fun read(context: Context, id: String, slot: BatteryType, now: Long = System.currentTimeMillis()): List<Reading> {
        val prefs = context.podOptions()
        val cutoff = now - prefs.getInt("days.$id", 7).coerceIn(1,30) * DAY
        return prefs.getString(key(id,slot),null).orEmpty().lineSequence().mapNotNull { line ->
            val fields = line.split(',')
            if (fields.size != 4) return@mapNotNull null
            val at = fields[0].toLongOrNull() ?: return@mapNotNull null
            val level = fields[1].toIntOrNull() ?: return@mapNotNull null
            val session = fields[3].toLongOrNull() ?: return@mapNotNull null
            if (at !in cutoff..now || level !in 0..100) return@mapNotNull null
            Reading(at,level,fields[2] == "1",session)
        }.toList()
    }

    @Synchronized fun clear(context: Context, id: String) {
        context.podOptions().edit {
            slots.forEach { remove(key(id,it)) }
            putLong("since.$id",System.currentTimeMillis())
        }
    }

    private fun encode(rows: List<Reading>) = rows.takeLast(2500).joinToString("\n") {
        "${it.at},${it.level},${if (it.charging) 1 else 0},${it.session}"
    }

    @Synchronized fun retention(context: Context, id: String, days: Int) {
        val prefs = context.podOptions()
        prefs.edit { putInt("days.$id",days) }
        prefs.edit { slots.forEach { putString(key(id,it),encode(read(context,id,it))) } }
    }

    @Synchronized private fun record(context: Context, device: PodDevice) {
        val id = device.profileId ?: return
        val prefs = context.podOptions()
        if (!prefs.getBoolean("history.$id",false)) return
        val state = device.aap ?: return
        val start = device.audioSessionStart?.toEpochMilli() ?: return
        val now = System.currentTimeMillis()
        for (slot in slots) {
            val at = state.batteryReportTimes[slot]?.toEpochMilli() ?: continue
            if (at < start || at <= prefs.getLong("since.$id",0) || now-at !in 0..120000L) continue
            val data = state.batteries[slot] ?: continue
            val charging = data.docked ?: continue
            if (data.percent !in 0f..1f) continue
            val point = Reading(at,(data.percent*100).roundToInt(),charging,start)
            val rows = read(context,id,slot,now)
            val last = rows.lastOrNull()
            if (last != null && (last.at >= at || (last.session == start && last.charging == charging &&
                last.level == point.level && at-last.at < 300000L))) continue
            prefs.edit { putString(key(id,slot),encode(rows + point)) }
        }
    }

    fun watch(context: Context, source: Flow<PodDevice?>) = source.filterNotNull()
        .filter { it.model == PodModel.AIRPODS_PRO3 && it.isSystemConnected }
        .distinctUntilChangedBy { it.profileId to it.aap?.batteryReportTimes }
        .map { record(context,it) }.flowOn(Dispatchers.IO)
}
