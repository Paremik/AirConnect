package eu.darken.capod.pods.core.apple.aap

import eu.darken.capod.pods.core.apple.aap.protocol.AapCaseInfo
import eu.darken.capod.pods.core.apple.aap.protocol.AapDeviceInfo
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting
import java.time.Instant
import kotlin.reflect.KClass

/**
 * Pure data representing the current state of an AAP connection. No connection handle.
 */
data class AapPodState(
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val deviceInfo: AapDeviceInfo? = null,
    val settings: Map<KClass<out AapSetting>, AapSetting> = emptyMap(),
    val batteries: Map<BatteryType, Battery> = emptyMap(),
    val lastMessageAt: Instant? = null,
    val pendingAncMode: AapSetting.AncMode.Value? = null,
    val ancReportCount: Long = 0,
    val unconfirmedAncRequest: AapSetting.AncMode.Value? = null,
    val pendingSettingsCount: Int = 0,
    /**
     * 64-bit features bitmask from the Connect Response (packet type 0x0001).
     * Opaque — we don't yet know the bit-to-feature mapping. Logged for future
     * correlation work. Null until a Connect Response is seen.
     */
    val negotiatedFeatures: ULong? = null,
    /** Status field from the Connect Response. 0 = success. Null before Connect Response. */
    val connectResponseStatus: Int? = null,
    /** Parsed Case Info (message type 0x23), if the device responded to a 0x22 probe. */
    val caseInfo: AapCaseInfo? = null,
    // Per-side evidence since the last placement transition, separate from display cache.
    val batteryReportTimes: Map<BatteryType, Instant> = emptyMap(),
    val podFrame: Map<BatteryType, Battery>? = null,
    val placementPrimary: AapSetting.PrimaryPod.Pod? = null,
    val podReportTimes: Map<BatteryType, Instant> = emptyMap(),
    val placementAt: Instant? = null,
) {
    internal fun withPodReport(report: Map<BatteryType, Battery>, now: Instant): AapPodState {
        val known = report.filter { (side, b) ->
            (side == BatteryType.LEFT || side == BatteryType.RIGHT) && b.docked != null
        }
        if (known.isEmpty()) return this
        // Some updates only contain the left or the right pod. Keep its peer unchanged.
        val updated = copy(podFrame = podFrame.orEmpty() + known,
            podReportTimes = podReportTimes + known.keys.associateWith { now })
        // A partial battery report can arrive AFTER the relative placement message.
        // Resolve the missing side only within this transition, never on a later insertion.
        val ears = aapEarDetection ?: return updated
        val at = placementAt ?: return updated
        if (java.time.Duration.between(at, now).toMillis() !in 0L..1500L) return updated
        return updated.copy(placementPrimary = physicalPrimary(ears, known) ?: placementPrimary)
    }

    private fun physicalPrimary(
        value: AapSetting.EarDetection,
        recent: Map<BatteryType, Battery>,
    ): AapSetting.PrimaryPod.Pod? {
        val inside = AapSetting.EarDetection.PodPlacement.IN_CASE
        val disconnected = AapSetting.EarDetection.PodPlacement.DISCONNECTED
        if (value.primaryPod == disconnected || value.secondaryPod == disconnected) return null
        if ((value.primaryPod == inside) == (value.secondaryPod == inside)) return null
        val l = recent[BatteryType.LEFT]?.docked
        val r = recent[BatteryType.RIGHT]?.docked
        if (l == r) return null
        val leftInside = l ?: r?.not() ?: return null
        return if ((value.primaryPod == inside) == leftInside) AapSetting.PrimaryPod.Pod.LEFT
            else AapSetting.PrimaryPod.Pod.RIGHT
    }

    internal fun withDockSetting(value: AapSetting, now: Instant): AapPodState {
        if (value is AapSetting.PrimaryPod && placementPrimary == null && aapEarDetection != null) {
            return copy(placementPrimary = value.pod)
        }
        if (value !is AapSetting.EarDetection) return this
        val prev = aapEarDetection
        val mirrored = prev != null && prev != value && prev.primaryPod == value.secondaryPod &&
            prev.secondaryPod == value.primaryPod
        val left = AapSetting.PrimaryPod.Pod.LEFT
        val right = AapSetting.PrimaryPod.Pod.RIGHT
        val anchor = when {
            prev == value -> placementPrimary ?: aapPrimaryPod?.pod
            mirrored && placementPrimary != null -> if (placementPrimary == left) right else left
            else -> aapPrimaryPod?.pod
        }
        val disconnected = AapSetting.EarDetection.PodPlacement.DISCONNECTED
        // Do not infer the opposite placement for a disconnected peer.
        if (value.primaryPod == disconnected || value.secondaryPod == disconnected) {
            return copy(placementPrimary = anchor)
        }
        // Correlate each side independently. An update from the peer cannot refresh an old sample.
        val recent = podFrame.orEmpty().filterKeys { side ->
            podReportTimes[side]?.let { java.time.Duration.between(it, now).toMillis() in 0L..1500L } == true
        }
        val physical = physicalPrimary(value, recent)
        return copy(placementPrimary = physical ?: anchor, placementAt = now,
            podFrame = recent.takeIf { physical != null },
            podReportTimes = if (physical == null) emptyMap() else podReportTimes.filterKeys { it in recent })
    }

    inline fun <reified T : AapSetting> setting(): T? = settings[T::class] as? T

    fun withSetting(key: KClass<out AapSetting>, value: AapSetting): AapPodState =
        copy(settings = settings + (key to value))

    // Ear detection — from AAP command 0x06
    val aapEarDetection: AapSetting.EarDetection?
        get() = setting<AapSetting.EarDetection>()

    // Primary pod identity — from AAP command 0x08
    val aapPrimaryPod: AapSetting.PrimaryPod?
        get() = setting<AapSetting.PrimaryPod>()

    val isEitherPodInEar: Boolean?
        get() = aapEarDetection?.isEitherPodInEar

    val hasPendingSettings: Boolean
        get() = pendingSettingsCount > 0

    // Battery — from AAP command 0x04, 1% granularity
    val batteryLeft: Float? get() = batteries[BatteryType.LEFT]?.percent
    val batteryRight: Float? get() = batteries[BatteryType.RIGHT]?.percent
    val batteryCase: Float? get() = batteries[BatteryType.CASE]?.percent
    val batteryHeadset: Float? get() = batteries[BatteryType.SINGLE]?.percent

    // Raw charging state per slot — the full enum, not collapsed to a Boolean. Lets the UI
    // distinguish CHARGING_OPTIMIZED ("Optimized Charge Limit in effect") from plain CHARGING.
    val leftChargingState: ChargingState? get() = batteries[BatteryType.LEFT]?.charging
    val rightChargingState: ChargingState? get() = batteries[BatteryType.RIGHT]?.charging
    val caseChargingState: ChargingState? get() = batteries[BatteryType.CASE]?.charging
    val headsetChargingState: ChargingState? get() = batteries[BatteryType.SINGLE]?.charging

    // Charging state from AAP battery
    val isLeftCharging: Boolean?
        get() = batteries[BatteryType.LEFT]?.let { it.charging == ChargingState.CHARGING || it.charging == ChargingState.CHARGING_OPTIMIZED }
    val isRightCharging: Boolean?
        get() = batteries[BatteryType.RIGHT]?.let { it.charging == ChargingState.CHARGING || it.charging == ChargingState.CHARGING_OPTIMIZED }
    val isCaseCharging: Boolean?
        get() = batteries[BatteryType.CASE]?.let { it.charging == ChargingState.CHARGING || it.charging == ChargingState.CHARGING_OPTIMIZED }
    val isHeadsetCharging: Boolean?
        get() = batteries[BatteryType.SINGLE]?.let { it.charging == ChargingState.CHARGING || it.charging == ChargingState.CHARGING_OPTIMIZED }

    enum class ConnectionState {
        DISCONNECTED,
        CONNECTING,
        HANDSHAKING,
        READY,
    }

    /** Battery entry from an AAP battery notification (command 0x04). */
    data class Battery(
        val type: BatteryType,
        val percent: Float,
        val charging: ChargingState,
    ) {
        val docked: Boolean? get() = when (charging) {
            ChargingState.CHARGING, ChargingState.CHARGING_OPTIMIZED -> true
            ChargingState.NOT_CHARGING -> false
            else -> null
        }
    }

    enum class BatteryType(val wireValue: Int) {
        SINGLE(0x01),
        RIGHT(0x02),
        LEFT(0x04),
        CASE(0x08),
        ;

        companion object {
            fun fromWire(value: Int): BatteryType? = entries.firstOrNull { it.wireValue == value }
        }
    }

    enum class ChargingState(val wireValue: Int) {
        // Pro 1 sends 0x00 transiently when a pod is first removed from the case (reverts to NOT_CHARGING within seconds).
        // Pro 2 USB-C skips this and reports NOT_CHARGING immediately. Likely a firmware timing difference.
        UNDEFINED(0x00),
        CHARGING(0x01),
        NOT_CHARGING(0x02),
        DISCONNECTED(0x04),
        // Observed on Pro 3 and Pro 2 USB-C in charging case. Apple's "Optimized Battery Charging" feature.
        // Not observed on Pro 1 (firmware 51.9.6) — may require newer firmware or hardware.
        CHARGING_OPTIMIZED(0x05),
        ;

        companion object {
            fun fromWire(value: Int): ChargingState = entries.firstOrNull { it.wireValue == value } ?: UNDEFINED
        }
    }
}
