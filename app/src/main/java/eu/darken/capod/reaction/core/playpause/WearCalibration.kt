package eu.darken.capod.reaction.core.playpause

import android.content.Context
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.reaction.ui.popup.podOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import java.time.Instant

internal object WearCalibration {
    const val DEFAULT = 1100L
    val active = MutableStateFlow<String?>(null)
    fun delayMs(context: Context, id: String) =
        context.podOptions().getLong("wearDelay.$id", DEFAULT).coerceIn(DEFAULT, 3000L)
}

// Do not accept a stationary cached reading as evidence that the sensors are live.
internal class WearCheck(private val session: Instant, private val initial: Instant?) {
    private var removedAt: Instant? = null
    val needsReturn get() = removedAt != null
    fun verified(link: Instant?, report: Instant?, wear: Pair<Boolean, Boolean>?): Boolean {
        if (link != session || report == null || report < session ||
            (initial != null && report <= initial) || wear == null) return false
        if (wear.first != wear.second) removedAt = report
        return wear.first && wear.second && removedAt?.let { report > it } == true
    }
}

internal class FitTrial(val session: Instant, val start: Long) {
    private var outSince: Long? = null
    var longest = 0L
        private set
    private var valid = true

    fun sample(now: Long, link: Instant?, both: Boolean?): Boolean {
        if (link != session || both == null || now < start) valid = false
        if (both == false && outSince == null) outSince = now
        outSince?.let {
            if (now - it > 2500) valid = false
            if (both == true) {
                longest = maxOf(longest, now - it)
                outSince = null
            }
        }
        return valid
    }

    fun result(now: Long): Long? =
        if (valid && now - start in 12000L..13500L && outSince == null)
            maxOf(WearCalibration.DEFAULT, longest + 500L) else null
}

internal class FirstWear {
    private var used: Instant? = null
    fun allowed(session: Instant?, lastMusic: Instant?, now: Instant): Boolean =
        session != null && used != session && (lastMusic == null || lastMusic < session) &&
            !now.isBefore(session) && now <= session.plusSeconds(45)
    fun consume(session: Instant?) { used = session }
}

internal class ResumePermit {
    private var until = Long.MIN_VALUE
    fun clear() { until = Long.MIN_VALUE }
    fun arm(now: Long) { until = now + 60000L }
    fun valid(now: Long) = now < until
}

// AAP reports edges. A steady placement need not generate another packet.
// Keep the original deadline when battery updates repeat a pending state.
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
internal fun <T> Flow<T>.settledWear(clock: () -> Long = { System.nanoTime() / 1000000 }, key: (T) -> Any?, wait: (T) -> Long): Flow<T> = flow {
    var candidate: Any? = null
    var since = 0L
    transformLatest { item ->
        val next = key(item)
        val now = clock()
        if (candidate != next) {
            candidate = next
            since = now
        }
        if (next != null) delay(wait(item) - (now - since))
        emit(item)
    }.buffer(0).collect { emit(it) }
}

internal fun Flow<PodDevice?>.protectWear(context: Context): Flow<PodDevice?> =
    combine(WearCalibration.active) { d, training ->
        when {
            d == null || d.model != PodModel.AIRPODS_PRO3 -> d
            training != null || !d.isSystemConnected || d.profileId == null -> null
            d.hasAapEarDetection && d.reliableWear == null -> null
            !d.hasAapEarDetection && context.podOptions().contains("wearDelay.${d.profileId}") -> null
            else -> d
        }
    }.settledWear(
        key = { d -> if (d?.model != PodModel.AIRPODS_PRO3) null else
            listOf(d.profileId, d.audioSessionStart, d.hasAapEarDetection, d.isBeingWorn, d.isEitherPodInEar) },
        wait = { WearCalibration.delayMs(context, checkNotNull(it?.profileId)) },
    )
