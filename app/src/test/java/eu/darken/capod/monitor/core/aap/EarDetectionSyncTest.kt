package eu.darken.capod.monitor.core.aap

import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.aap.AapConnectionManager
import eu.darken.capod.pods.core.apple.aap.AapPodState
import eu.darken.capod.pods.core.apple.aap.protocol.AapCommand
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import testhelpers.BaseTest

class EarDetectionSyncTest : BaseTest() {
    @Test
    fun `offline preference applies on ready and reconnect and clears when disabled`() = runTest(UnconfinedTestDispatcher()) {
        val address = "02:00:00:00:00:01"
        val profile = AppleDeviceProfile(label = "Pods", model = PodModel.AIRPODS_PRO3, address = address, autoPause = true)
        val configured = MutableStateFlow<List<DeviceProfile>>(listOf(profile))
        val states = MutableStateFlow<Map<String, AapPodState>>(emptyMap())
        val manager = mockk<AapConnectionManager>(relaxed = true) { every { allStates } returns states }
        val repo = mockk<DeviceProfilesRepo> { every { profiles } returns configured }
        val job = launch { EarDetectionSync(manager, repo).monitor().collect {} }
        advanceUntilIdle()
        coVerify(exactly = 0) { manager.sendCommand(any(), any()) }
        val ready = mapOf(address to AapPodState(connectionState = AapPodState.ConnectionState.READY))
        states.value = ready
        advanceUntilIdle()
        states.value = emptyMap()
        advanceUntilIdle()
        states.value = ready
        advanceUntilIdle()
        configured.value = listOf(profile.copy(autoPause = false))
        advanceUntilIdle()
        coVerify(exactly = 2) { manager.sendCommand(address, AapCommand.SetEarDetectionEnabled(true)) }
        coVerify(exactly = 1) { manager.sendCommand(address, AapCommand.SetEarDetectionEnabled(false)) }
        job.cancel()
    }
}
