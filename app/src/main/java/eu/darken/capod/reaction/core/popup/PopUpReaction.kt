package eu.darken.capod.reaction.core.popup

import eu.darken.capod.pods.core.apple.ble.DualBlePodSnapshot.Pod
import eu.darken.capod.common.TimeSource
import eu.darken.capod.common.bluetooth.BluetoothAddress
import eu.darken.capod.common.bluetooth.BluetoothDevice2
import eu.darken.capod.common.bluetooth.BluetoothManager2
import eu.darken.capod.common.debug.logging.Logging.Priority.VERBOSE
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import eu.darken.capod.common.flow.setupCommonEventHandlers
import eu.darken.capod.common.flow.withPrevious
import eu.darken.capod.monitor.core.DeviceMonitor
import eu.darken.capod.monitor.core.PodDevice
import eu.darken.capod.pods.core.apple.ble.devices.DualApplePods
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PopUpReaction @Inject constructor(
    private val deviceMonitor: DeviceMonitor,
    private val bluetoothManager: BluetoothManager2,
    private val timeSource: TimeSource,
) {

    private val caseCoolDowns = java.util.concurrent.ConcurrentHashMap<String, Instant>()

    internal fun monitorCase(ticks: Flow<Unit> = staleCheckTicker()): Flow<Event> = flow {
        var previousProfile: String? = null
        var previousLid: DualApplePods.LidState? = null
        var shown = false
        var lastOpenAt: Instant? = null
        combine(deviceMonitor.primaryDeviceByTier, ticks) { device, _ -> device }.collect { device ->
            val profile = device?.profileId
            val lid = device?.caseLidState?.takeIf {
                device.reactions.showPopUpOnCaseOpen &&
                    (it != DualApplePods.LidState.OPEN || isCaseOpenBroadcastFresh(device))
            }
            // An out-of-case earbud can briefly replace a valid case broadcast.
            // Only a real close, loss of eligibility or expiry should dismiss this card.
            if (lid == DualApplePods.LidState.OPEN) lastOpenAt = device?.ble?.seenLastAt
            val hold = shown && profile != null && profile == previousProfile &&
                device.reactions.showPopUpOnCaseOpen && lid != DualApplePods.LidState.CLOSED &&
                lastOpenAt?.let { Duration.between(it, timeSource.now()) <= CASE_OPEN_STALE_TIMEOUT } == true
            if (previousProfile != profile || (lid != DualApplePods.LidState.OPEN && !hold)) {
                if (shown) {
                    val closing = device?.takeIf {
                        previousProfile == profile && lid == DualApplePods.LidState.CLOSED &&
                            it.model == eu.darken.capod.pods.core.apple.PodModel.AIRPODS_PRO3
                    }
                    emit(Event.PopupHide(timeSource.now(), closing))
                }
                shown = false
            }
            if (device != null && lid == DualApplePods.LidState.CLOSED &&
                (previousProfile != profile || previousLid != lid)
            ) {
                (profile ?: device.identifier?.toString())?.let { caseCoolDowns.remove(it) }
            }
            if (device != null && lid == DualApplePods.LidState.OPEN && !shown) {
                val event = throttleCasePopUps(device)
                if (event is Event.PopupShow) {
                    shown = true
                    emit(event)
                }
            }
            previousProfile = profile
            previousLid = lid
        }
    }

    internal fun throttleCasePopUps(current: PodDevice): Event? {
        val cooldownKey = current.profileId ?: current.identifier?.toString() ?: return null
        val now = timeSource.now()
        val lastShown = caseCoolDowns[cooldownKey]

        val decision = evaluateCasePopUp(
            currentLidState = current.caseLidState,
            lastShownTime = lastShown,
            now = now,
        )

        log(TAG) { "Case popup decision: ${decision.reason}" }

        if (decision.shouldResetCooldown) {
            caseCoolDowns.remove(cooldownKey)
        }

        return when {
            decision.shouldShow -> {
                caseCoolDowns[cooldownKey] = now
                Event.PopupShow(eventAt = now, device = current)
            }

            decision.shouldHide -> {
                // Don't stamp the cooldown on a non-CLOSED hide (UNKNOWN/NOT_IN_CASE). Refreshing it
                // here would let a transient UNKNOWN (e.g. a brief out-of-case frame) suppress a
                // genuine OPEN for the whole cooldown window. CLOSED still resets it above.
                Event.PopupHide(now)
            }

            else -> null
        }
    }

    private val shownConnectionStarts = java.util.concurrent.ConcurrentHashMap<BluetoothAddress, Instant>()

    private data class ConnectionWindow(
        val direct: BluetoothDevice2?,
        val broadcast: PodDevice?,
        val eligible: Boolean,
    )

    internal fun monitorConnection(): Flow<Event> = combine(
        bluetoothManager.audioDevices,
        deviceMonitor.primaryDeviceByTier,
    ) { devices, broadcast ->
        shownConnectionStarts.keys.retainAll(devices.map { it.address }.toSet())
        val eligible = broadcast?.reactions?.showPopUpOnConnection == true && broadcast.hasSelectedPairedDevice
        if (!eligible) {
            ConnectionWindow(direct = null, broadcast = null, eligible = false)
        } else {
            val primaryAddr = broadcast.address
                ?: return@combine ConnectionWindow(direct = null, broadcast = null, eligible = false)
            val direct = devices.singleOrNull { it.address == primaryAddr }.also {
                log(TAG, VERBOSE) { "Connected main device is $it" }
            }
            if (direct == null) {
                shownConnectionStarts.remove(primaryAddr).also {
                    if (it != null) log(TAG) { "Cleared connection cooldown for $primaryAddr due to disconnect" }
                }
            }
            ConnectionWindow(direct = direct, broadcast = broadcast, eligible = true)
        }
    }
        .withPrevious()
        .mapNotNull { (previous, current) ->
            val wasEligible = previous?.eligible == true
            val isEligible = current.eligible

            // Eligibility transition: dismiss any visible overlay immediately.
            if (wasEligible && !isEligible) {
                log(TAG) { "Connection popup eligibility lost, emitting Hide" }
                return@mapNotNull Event.PopupHide(timeSource.now())
            }

            if (!isEligible) return@mapNotNull null

            val previousConnected = previous?.direct
            log(TAG, VERBOSE) { "previousConnected: $previousConnected" }
            val previousBroadcasted = previous?.broadcast
            log(TAG, VERBOSE) { "previousBroadcasted: $previousBroadcasted" }
            val currentConnected = current.direct
            log(TAG, VERBOSE) { "currentConnected: $currentConnected" }
            val currentBroadcasted = current.broadcast
            log(TAG, VERBOSE) { "currentBroadcasted: $currentBroadcasted" }

            if (previousConnected != null && previousBroadcasted != null && currentConnected == null) {
                return@mapNotNull Event.PopupHide(timeSource.now())
            }

            if (currentConnected == null || currentBroadcasted == null) {
                return@mapNotNull null
            }

            // A new system audio connection for the selected bonded address is itself
            // evidence of connection. Battery messages may arrive several seconds later.
            val lastReport = listOfNotNull(
                currentBroadcasted.ble?.seenLastAt,
                currentBroadcasted.aap?.lastMessageAt,
                currentConnected.seenFirstAt.takeIf { currentBroadcasted.isSystemConnected },
            ).maxOrNull() ?: return@mapNotNull null
            val now = timeSource.now()
            val broadcastAge = Duration.between(lastReport, now)
            val connectionAge = Duration.between(currentConnected.seenFirstAt, now)

            val decision = evaluateConnectionPopUp(
                hasConnectedDevice = true,
                hasPodDevice = true,
                hasAlreadyShown = shownConnectionStarts[currentConnected.address] == currentConnected.seenFirstAt,
                broadcastAge = broadcastAge,
                connectionAge = connectionAge,
            )

            log(TAG) { "Connection popup decision: ${decision.reason}" }

            if (decision.shouldShow) {
                shownConnectionStarts[currentConnected.address] = currentConnected.seenFirstAt
                Event.PopupShow(eventAt = now, device = currentBroadcasted)
            } else {
                null
            }
        }
        .setupCommonEventHandlers(TAG) { "popUpConnection" }

    /** True while the primary device is eligible and currently advertising a fresh OPEN lid. */
    internal fun isCaseOpenBroadcastFresh(device: PodDevice?): Boolean {
        if (device?.reactions?.showPopUpOnCaseOpen != true) return false
        if (device.caseLidState != DualApplePods.LidState.OPEN) return false
        // Track BLE freshness specifically, not PodDevice.seenLastAt (which also counts AAP/cache):
        // the lid is a BLE-only signal, so a live AAP socket must not keep a stale OPEN on screen.
        val bleSeenLastAt = device.ble?.seenLastAt ?: return false
        return Duration.between(bleSeenLastAt, timeSource.now()) <= CASE_OPEN_STALE_TIMEOUT
    }

    private fun staleCheckTicker(): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(STALE_CHECK_INTERVAL.toMillis())
        }
    }

    internal fun monitorReturns(): Flow<Event> = flow {
        var profile: String? = null
        var session: Instant? = null
        val known = mutableMapOf<Pod,Boolean>()
        deviceMonitor.primaryDeviceByTier.collect { device ->
            if (device == null || device.profileId == null || !device.reactions.showPopUpOnCaseOpen ||
                device.model != eu.darken.capod.pods.core.apple.PodModel.AIRPODS_PRO3 || !device.isLive
            ) {
                profile = null
                known.clear()
                return@collect
            }
            if (profile != device.profileId || session != device.audioSessionStart) known.clear()
            session = device.audioSessionStart
            profile = device.profileId
            val returned = mutableSetOf<Pod>()
            val extracted = mutableSetOf<Pod>()
            for (side in listOf(Pod.LEFT, Pod.RIGHT)) {
                val inside = device.docked(side) ?: continue
                val old = known.put(side, inside) ?: continue
                if (old != inside) {
                    if (inside) returned.add(side) else extracted.add(side)
                }
            }
            if (device.caseLidState == DualApplePods.LidState.CLOSED) return@collect
            if (returned.isNotEmpty() || extracted.isNotEmpty())
                emit(Event.PopupShow(timeSource.now(), device, returned, extracted))
        }
    }

    private enum class Trigger { CASE, CONNECTION, RETURN }

    fun monitor(): Flow<Event> = flow {
        var owner: Trigger? = null
        var ownerProfile: String? = null
        merge(
            monitorCase().map { Trigger.CASE to it },
            monitorConnection().map { Trigger.CONNECTION to it },
            monitorReturns().map { Trigger.RETURN to it },
        ).collect { (source, event) ->
            // A fading case signal must not dismiss a newer connection popup.
            val closedProfile = (event as? Event.PopupHide)?.closingCase?.profileId
            if (event is Event.PopupShow || source == owner ||
                (closedProfile != null && closedProfile == ownerProfile)) {
                ownerProfile = (event as? Event.PopupShow)?.device?.profileId
                owner = if (event is Event.PopupShow) source else null
                emit(event)
            }
        }
    }

    sealed class Event {
        data class PopupShow(
            val eventAt: Instant,
            val device: PodDevice,
            val returned: Set<Pod> = emptySet(),
            val extracted: Set<Pod> = emptySet(),
        ) : Event()

        data class PopupHide(
            val eventAt: Instant,
            val closingCase: PodDevice? = null,
        ) : Event()
    }

    internal fun evaluateCasePopUp(
        currentLidState: DualApplePods.LidState?,
        lastShownTime: Instant?,
        now: Instant,
        cooldownDuration: Duration = Duration.ofSeconds(10),
    ): CasePopUpDecision {
        if (currentLidState == null) {
            return CasePopUpDecision(
                shouldShow = false,
                shouldHide = false,
                shouldResetCooldown = false,
                reason = "Non-DualApplePods device",
            )
        }
        return when (currentLidState) {
            DualApplePods.LidState.OPEN -> {
                val sinceLastPop = lastShownTime?.let { Duration.between(it, now) }
                if (sinceLastPop == null || sinceLastPop >= cooldownDuration) {
                    CasePopUpDecision(
                        shouldShow = true,
                        shouldHide = false,
                        shouldResetCooldown = false,
                        reason = "Lid OPEN, cooldown expired or first show",
                    )
                } else {
                    CasePopUpDecision(
                        shouldShow = false,
                        shouldHide = false,
                        shouldResetCooldown = false,
                        reason = "Lid OPEN, still on cooldown ($sinceLastPop)",
                    )
                }
            }

            DualApplePods.LidState.CLOSED -> CasePopUpDecision(
                shouldShow = false,
                shouldHide = true,
                shouldResetCooldown = true,
                reason = "Lid CLOSED, resetting cooldown",
            )

            else -> CasePopUpDecision(
                shouldShow = false,
                shouldHide = true,
                shouldResetCooldown = false,
                reason = "Lid $currentLidState, refreshing cooldown",
            )
        }
    }

    data class CasePopUpDecision(
        val shouldShow: Boolean,
        val shouldHide: Boolean,
        val shouldResetCooldown: Boolean,
        val reason: String,
    )

    internal fun evaluateConnectionPopUp(
        hasConnectedDevice: Boolean,
        hasPodDevice: Boolean,
        hasAlreadyShown: Boolean,
        broadcastAge: Duration,
        connectionAge: Duration,
        maxConnectionAge: Duration = Duration.ofSeconds(30),
        maxAgeDiff: Duration = Duration.ofSeconds(30),
    ): ConnectionPopUpDecision {
        if (!hasConnectedDevice) {
            return ConnectionPopUpDecision(false, "No connected device")
        }
        if (!hasPodDevice) {
            return ConnectionPopUpDecision(false, "No pod device found")
        }
        if (connectionAge.abs() > maxConnectionAge) {
            return ConnectionPopUpDecision(false, "Connection is no longer new")
        }
        if (broadcastAge.abs() > (connectionAge.abs() + maxAgeDiff)) {
            return ConnectionPopUpDecision(false, "Broadcast too old, likely false positive")
        }
        if (hasAlreadyShown) {
            return ConnectionPopUpDecision(false, "Already shown for this connection")
        }
        return ConnectionPopUpDecision(true, "New connection detected")
    }

    data class ConnectionPopUpDecision(
        val shouldShow: Boolean,
        val reason: String,
    )

    companion object {
        private val TAG = logTag("Reaction", "PopUp")

        /** A case-open popup is force-dismissed once its OPEN broadcast hasn't refreshed for this long. */
        private val CASE_OPEN_STALE_TIMEOUT: Duration = Duration.ofSeconds(4)

        /** How often the stale-close backstop re-evaluates freshness. */
        private val STALE_CHECK_INTERVAL: Duration = Duration.ofSeconds(2)
    }
}
