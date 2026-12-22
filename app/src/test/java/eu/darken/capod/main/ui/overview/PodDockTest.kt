package eu.darken.capod.main.ui.overview

import eu.darken.capod.common.compose.preview.MockPodDataProvider
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting.EarDetection
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting.EarDetection.PodPlacement.*
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting.PrimaryPod
import eu.darken.capod.pods.core.apple.ble.DualBlePodSnapshot.Pod
import eu.darken.capod.pods.core.apple.aap.AapPodState.Battery
import eu.darken.capod.pods.core.apple.aap.AapPodState.BatteryType
import eu.darken.capod.pods.core.apple.aap.AapPodState.ChargingState
import eu.darken.capod.pods.core.apple.ble.devices.DualApplePods
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [33], application = testhelpers.TestApplication::class)
class PodDockTest {
    private val device = MockPodDataProvider.dualPodFullyLoaded()
    private fun pose(primary: PrimaryPod.Pod, ears: EarDetection) = device.copy(
        ble = null,
        aap = checkNotNull(device.aap).copy(settings = mapOf(
            PrimaryPod::class to PrimaryPod(primary),
            EarDetection::class to ears,
        )),
    )

    @Test fun leftOutThenRightOut() {
        val ears = EarDetection(IN_EAR, IN_CASE)
        val a = pose(PrimaryPod.Pod.LEFT, ears)
        assertEquals(false, a.docked(Pod.LEFT))
        assertEquals(true, a.docked(Pod.RIGHT))
        val b = pose(PrimaryPod.Pod.RIGHT, ears)
        assertEquals(true, b.docked(Pod.LEFT))
        assertEquals(false, b.docked(Pod.RIGHT))
    }

    @Test fun bothInAndBothOut() {
        for (pod in listOf(Pod.LEFT, Pod.RIGHT)) {
            assertEquals(true, pose(PrimaryPod.Pod.LEFT, EarDetection(IN_CASE, IN_CASE)).docked(pod))
            assertEquals(false, pose(PrimaryPod.Pod.LEFT, EarDetection(IN_EAR, IN_EAR)).docked(pod))
            assertNull(device.copy(aap = null, ble = null).docked(pod))
        }
    }

    @Test fun physicalSidesSurviveEitherOrderOfMicHandoff() {
        for (out in Pod.entries) {
            val frame = listOf(BatteryType.LEFT, BatteryType.RIGHT).associateWith { type ->
                val outside = (type == BatteryType.LEFT) == (out == Pod.LEFT)
                Battery(type, 0.9f, if (outside) ChargingState.NOT_CHARGING else ChargingState.CHARGING_OPTIMIZED)
            }
            for (mic in PrimaryPod.Pod.entries) {
                val d = pose(mic, EarDetection(IN_EAR, IN_CASE))
                val current = d.copy(aap = checkNotNull(d.aap).copy(podFrame = frame))
                for (side in Pod.entries) assertEquals(side != out, current.docked(side))
            }
        }
    }

    @Test fun caseBroadcasterUsesCorrectedMicSide() {
        val radio = mockk<DualApplePods>(relaxed = true)
        every { radio.primaryPod } returns Pod.LEFT
        every { radio.isLeftPodMicrophone } returns false
        val current = device.copy(ble = radio, aap = checkNotNull(device.aap).copy(
            settings = mapOf(EarDetection::class to EarDetection(IN_EAR, IN_CASE)),
        ))
        assertEquals(true, current.docked(Pod.LEFT))
        assertEquals(false, current.docked(Pod.RIGHT))
    }

    @Test fun previousBatteryCacheCannotReverseNextExtraction() {
        val d = pose(PrimaryPod.Pod.RIGHT, EarDetection(IN_EAR, IN_CASE))
        val current = d.copy(aap = checkNotNull(d.aap).copy(batteries = mapOf(
            BatteryType.LEFT to Battery(BatteryType.LEFT, 1f, ChargingState.NOT_CHARGING),
            BatteryType.RIGHT to Battery(BatteryType.RIGHT, 1f, ChargingState.CHARGING),
        )))
        assertEquals(true, current.docked(Pod.LEFT))
        assertEquals(false, current.docked(Pod.RIGHT))
    }

    private val t = java.time.Instant.EPOCH
    private fun report(type: BatteryType, inside: Boolean) = mapOf(type to Battery(type, .9f,
        if (inside) ChargingState.CHARGING else ChargingState.NOT_CHARGING))

    @Test fun alternatingSinglePodUpdatesOverrideOldBothInCase() {
        val d = pose(PrimaryPod.Pod.RIGHT, EarDetection(IN_CASE, IN_CASE))
        var state = checkNotNull(d.aap)
        repeat(4) {
            for (side in Pod.entries) {
                val type = if (side == Pod.LEFT) BatteryType.LEFT else BatteryType.RIGHT
                state = state.withPodReport(report(type, false), t)
                for (p in Pod.entries) assertEquals(p != side, d.copy(aap = state).docked(p))
                state = state.withPodReport(report(type, true), t)
                for (p in Pod.entries) assertEquals(true, d.copy(aap = state).docked(p))
            }
        }
    }

    @Test fun micChangeAloneCannotMoveLeftPod() {
        val d = pose(PrimaryPod.Pod.LEFT, EarDetection(IN_CASE, IN_CASE))
        val out = EarDetection(NOT_IN_EAR, IN_CASE)
        val a = checkNotNull(d.aap).withDockSetting(out, t).withSetting(EarDetection::class, out)
        val mic = PrimaryPod(PrimaryPod.Pod.RIGHT)
        val b = a.withDockSetting(mic, t).withSetting(PrimaryPod::class, mic)
        val flip = EarDetection(IN_CASE, NOT_IN_EAR)
        val c = b.withDockSetting(flip, t).withSetting(EarDetection::class, flip)
        for (state in listOf(a,b,c)) {
            assertEquals(false, d.copy(aap = state).docked(Pod.LEFT))
            assertEquals(true, d.copy(aap = state).docked(Pod.RIGHT))
        }
    }

    @Test fun partialFrameDoesNotDropPeerOrAcceptDisconnected() {
        val d = pose(PrimaryPod.Pod.RIGHT, EarDetection(IN_EAR, IN_EAR))
        val a = checkNotNull(d.aap).withPodReport(report(BatteryType.LEFT, true), t)
            .withPodReport(report(BatteryType.RIGHT, false), t)
            .withPodReport(mapOf(BatteryType.LEFT to Battery(BatteryType.LEFT, 0f, ChargingState.DISCONNECTED)), t)
        assertEquals(true, d.copy(aap = a).docked(Pod.LEFT))
        assertEquals(false, d.copy(aap = a).docked(Pod.RIGHT))
    }

    @Test fun leftOnlyExtractionBeforeMicSwitch() {
        val d = pose(PrimaryPod.Pod.RIGHT, EarDetection(IN_CASE, IN_CASE))
        val split = EarDetection(NOT_IN_EAR, IN_CASE)
        val a = checkNotNull(d.aap).withPodReport(report(BatteryType.LEFT, false), t)
            .withDockSetting(split, t.plusMillis(100)).withSetting(EarDetection::class, split)
        val current = d.copy(aap = a)
        assertEquals(false, current.docked(Pod.LEFT))
        assertEquals(true, current.docked(Pod.RIGHT))
    }

    @Test fun repeatPlacementCanCorrectOldCharge() {
        val split = EarDetection(IN_EAR, IN_CASE)
        val d = pose(PrimaryPod.Pod.LEFT, split)
        val a = checkNotNull(d.aap).withPodReport(report(BatteryType.LEFT, true), t)
            .withDockSetting(split, t.plusSeconds(5))
        assertEquals(false, d.copy(aap = a).docked(Pod.LEFT))
    }

    @Test fun rightUpdateDoesNotRefreshStaleLeftEvidence() {
        val d = pose(PrimaryPod.Pod.LEFT, EarDetection(IN_CASE, IN_CASE))
        val split = EarDetection(IN_EAR, IN_CASE)
        val a = checkNotNull(d.aap).withPodReport(report(BatteryType.LEFT, true), t)
            .withPodReport(report(BatteryType.RIGHT, true), t.plusSeconds(10))
            .withDockSetting(split, t.plusSeconds(10)).withSetting(EarDetection::class, split)
        assertEquals(false, d.copy(aap = a).docked(Pod.LEFT))
    }

    @Test fun freshSplitBleOverridesFrozenBothInsideButOldBleDoesNot() {
        val d = pose(PrimaryPod.Pod.LEFT, EarDetection(IN_CASE, IN_CASE))
        val radio = mockk<DualApplePods>(relaxed = true)
        every { radio.isLeftPodCharging } returns false
        every { radio.isRightPodCharging } returns true
        val current = d.copy(ble = radio, aap = checkNotNull(d.aap).withPodReport(
            report(BatteryType.LEFT,true) + report(BatteryType.RIGHT,true), t))
        every { radio.seenLastAt } returns t.minusSeconds(4)
        assertEquals(true, current.docked(Pod.LEFT))
        every { radio.seenLastAt } returns t.plusSeconds(4)
        assertEquals(false, current.docked(Pod.LEFT))
        assertEquals(true, current.docked(Pod.RIGHT))
    }

    // Replay the contradictory B-+ broadcasts in the user's 20:08 case history.
    private fun constantBroadcast() = mockk<DualApplePods>(relaxed = true) {
        every { isLeftPodCharging } returns false
        every { isRightPodCharging } returns true
        every { seenLastAt } returns t.plusSeconds(46)
    }

    @Test fun caseHistory2043DoesNotLiftLeftAfterTimeout() {
        val ears = EarDetection(IN_CASE, IN_CASE)
        val a = checkNotNull(device.aap).copy(settings = emptyMap())
            .withDockSetting(ears, t.plusSeconds(43)).withSetting(EarDetection::class, ears)
        val current = device.copy(ble = constantBroadcast(), aap = a.withPodReport(
            report(BatteryType.LEFT, true) + report(BatteryType.RIGHT, true), t.plusSeconds(44)))
        assertEquals(true, current.docked(Pod.LEFT))
        assertEquals(true, current.docked(Pod.RIGHT))
    }

    @Test fun caseHistory2012BothWornStayOutDespiteRepeatedBle() {
        val ears = EarDetection(IN_EAR, IN_EAR)
        val a = checkNotNull(device.aap).copy(settings = emptyMap())
            .withDockSetting(ears, t.plusSeconds(12)).withSetting(EarDetection::class, ears)
        val current = device.copy(ble = constantBroadcast(), aap = a)
        assertEquals(false, current.docked(Pod.LEFT))
        assertEquals(false, current.docked(Pod.RIGHT))
    }

    @Test fun caseHistory2015SingleChargeAfterPlacementResolvesOtherSide() {
        val ears = EarDetection(IN_CASE, IN_EAR)
        val a = checkNotNull(device.aap).copy(settings = emptyMap())
            .withDockSetting(ears, t.plusSeconds(15)).withSetting(EarDetection::class, ears)
            .withPodReport(report(BatteryType.LEFT, true), t.plusSeconds(15))
        val current = device.copy(ble = constantBroadcast(), aap = a)
        assertEquals(false, current.docked(Pod.RIGHT))
        assertEquals(true, current.docked(Pod.LEFT))
    }

    @Test fun caseHistory202315HoldBothUntilRightExtractionConfirmed() {
        val both = EarDetection(IN_CASE, IN_CASE)
        val split = EarDetection(IN_CASE, IN_EAR)
        val radio = constantBroadcast()
        val a = checkNotNull(device.aap).copy(settings = emptyMap())
            .withDockSetting(both, t.plusSeconds(13)).withSetting(EarDetection::class, both)
            .withPodReport(report(BatteryType.LEFT,true) + report(BatteryType.RIGHT,true), t.plusSeconds(13))
        val pending = a.withDockSetting(split, t.plusSeconds(15)).withSetting(EarDetection::class, split)
        val resolved = pending.withPodReport(report(BatteryType.LEFT,true), t.plusSeconds(16))
        val sequence = listOf(a, pending, resolved).map { state ->
            val d = device.copy(ble = radio, aap = state)
            d.docked(Pod.LEFT) to d.docked(Pod.RIGHT)
        }
        assertEquals(listOf(true to true, null to null, true to false), sequence)
    }

    @Test fun unknownPrimaryCannotPreviewRightWhenLeftRemoved() {
        val split = EarDetection(IN_EAR, IN_CASE)
        val a = checkNotNull(device.aap).copy(settings = emptyMap())
            .withDockSetting(split, t).withSetting(EarDetection::class, split)
        val radio = constantBroadcast()
        every { radio.isLeftPodCharging } returns true
        every { radio.isRightPodCharging } returns false
        val d = device.copy(ble = radio, aap = a)
        for (pod in Pod.entries) assertNull(d.docked(pod))
        val resolved = d.copy(aap = a.withPodReport(report(BatteryType.RIGHT,true), t.plusMillis(950)))
        assertEquals(false, resolved.docked(Pod.LEFT))
        assertEquals(true, resolved.docked(Pod.RIGHT))
    }

    @Test fun reconnectPartialReportCannotPutPeerInCaseFromFrozenAdvertising() {
        val radio = constantBroadcast()
        every { radio.model } returns eu.darken.capod.pods.core.apple.PodModel.AIRPODS_PRO3
        val fresh = eu.darken.capod.pods.core.apple.aap.AapPodState()
            .withPodReport(report(BatteryType.LEFT, false), t.plusSeconds(45))
        val current = device.copy(ble = radio, isSystemConnected = true, aap = fresh)
        assertEquals(false, current.docked(Pod.LEFT))
        assertNull(current.docked(Pod.RIGHT))
        assertNull(current.isRightPodCharging)
    }

    @Test fun reconnectBothOutStayOutWhenSplitBeaconRepeats() {
        val radio = constantBroadcast()
        every { radio.model } returns eu.darken.capod.pods.core.apple.PodModel.AIRPODS_PRO3
        val fresh = eu.darken.capod.pods.core.apple.aap.AapPodState()
            .withPodReport(report(BatteryType.LEFT, false) + report(BatteryType.RIGHT, false), t)
        val current = device.copy(ble = radio, isSystemConnected = true, aap = fresh)
        assertEquals(false, current.docked(Pod.LEFT))
        assertEquals(false, current.docked(Pod.RIGHT))
    }

    @Test fun previousSessionCannotDockRightButNewInsertionStillCan() {
        val radio = constantBroadcast()
        every { radio.model } returns eu.darken.capod.pods.core.apple.PodModel.AIRPODS_PRO3
        val old = eu.darken.capod.pods.core.apple.aap.AapPodState().withPodReport(report(BatteryType.RIGHT,true), t)
        val current = device.copy(ble = radio, isSystemConnected = true, aap = old, audioSessionStart = t.plusSeconds(5))
        assertNull(current.docked(Pod.RIGHT))
        assertNull(current.isRightPodCharging)
        val both = EarDetection(IN_EAR, IN_EAR)
        val worn = old.withDockSetting(both, t.plusSeconds(6)).withSetting(EarDetection::class, both)
        val out = current.copy(aap = worn)
        assertEquals(false, out.docked(Pod.LEFT))
        assertEquals(false, out.docked(Pod.RIGHT))
        val returned = out.copy(aap = worn.withPodReport(report(BatteryType.RIGHT,true), t.plusSeconds(7)))
        assertEquals(true, returned.docked(Pod.RIGHT))
        assertEquals(true, returned.isRightPodCharging)
        assertEquals(false, returned.docked(Pod.LEFT))
    }
}
