package eu.darken.capod.reaction.ui.popup

import eu.darken.capod.reaction.core.playpause.WearCalibration
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.monitor.core.visibleAncModes
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.aap.AapConnectionManager
import eu.darken.capod.pods.core.apple.aap.protocol.AapCommand
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting.AncMode.Value
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*

internal fun Context.podOptions() = getSharedPreferences("airconnect_options", Context.MODE_PRIVATE)

internal data class WearSample(
    val profile: String,
    val session: Instant,
    val count: Int,
    val mode: Value?,
    val quiet: Boolean,
    val ambient: Boolean,
)

internal class WearRules {
    private var previous: WearSample? = null
    private var restore: Value? = null

    fun step(next: WearSample?): Value? {
        val old = previous
        previous = next
        if (next == null || old?.profile != next.profile || old.session != next.session || next.count == 0) {
            restore = null
        }
        if (next == null) return null
        val before = old?.takeIf { it.profile == next.profile && it.session == next.session }?.count
        if (before == next.count) return null
        if (before == 2 && next.count == 1 && next.ambient && next.mode != null &&
            next.mode != Value.TRANSPARENCY) {
            restore = next.mode
            return Value.TRANSPARENCY
        }
        if (next.count == 2) {
            val saved = restore
            restore = null
            // A manual change while one bud was out takes precedence.
            if (saved != null && next.ambient) return saved.takeIf { next.mode == Value.TRANSPARENCY }
            if (next.quiet && next.mode != Value.ON) return Value.ON
        }
        return null
    }
}

class ListeningRules @Inject constructor(
    @ApplicationContext private val context: Context,
    private val manager: AapConnectionManager,
) {
    private fun sample(d: PodDevice?): WearSample? {
        if (d == null || d.model != PodModel.AIRPODS_PRO3 || !d.isAapReady || !d.isSystemConnected) return null
        val id = d.profileId ?: return null
        val mode = d.ancMode?.current ?: return null
        val start = d.audioSessionStart ?: return null
        val wear = d.reliableWear ?: return null
        val prefs = context.podOptions()
        val quiet = prefs.getBoolean("quiet."+id, false)
        val ambient = prefs.getBoolean("ambient."+id, false)
        if (!quiet && !ambient) return null
        return WearSample(id, start, listOf(wear.first, wear.second).count { it }, mode, quiet, ambient)
    }

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    fun watch(source: Flow<PodDevice?>): Flow<Unit> = flow {
        val rules = WearRules()
        source.combine(WearCalibration.active) { d, active -> sample(d.takeIf { active == null }) to d }.distinctUntilChangedBy { it.first }
            .debounce { it.first?.let { s -> WearCalibration.delayMs(context, s.profile) } ?: 0L }.collect { (input, d) ->
                val request = rules.step(input) ?: return@collect
                val address = d?.address ?: return@collect
                if (d.pendingAncMode != null || request !in d.visibleAncModes) return@collect
                val prefs = context.podOptions()
                val id = input?.profile ?: return@collect
                if (prefs.getBoolean("quiet."+id,false) != input.quiet ||
                    prefs.getBoolean("ambient."+id,false) != input.ambient) return@collect
                try {
                    manager.sendCommand(address, AapCommand.SetAncMode(request))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    rules.step(null)
                }
                emit(Unit)
            }
    }
}
