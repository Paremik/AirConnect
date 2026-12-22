package eu.darken.capod.monitor.core.aap

import eu.darken.capod.common.debug.logging.Logging.Priority.WARN
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import eu.darken.capod.pods.core.apple.aap.AapConnectionManager
import eu.darken.capod.pods.core.apple.aap.AapPodState
import eu.darken.capod.pods.core.apple.aap.protocol.AapCommand
import eu.darken.capod.profiles.core.AppleDeviceProfile
import eu.darken.capod.profiles.core.DeviceProfilesRepo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

class EarDetectionSync @Inject constructor(
    private val manager: AapConnectionManager,
    private val profiles: DeviceProfilesRepo,
) {
    fun monitor(): Flow<Unit> = flow {
        val applied = mutableMapOf<String, Boolean>()
        combine(manager.allStates, profiles.profiles) { states, configured ->
            configured.filterIsInstance<AppleDeviceProfile>().mapNotNull { profile ->
                val address = profile.address ?: return@mapNotNull null
                if (!profile.model.features.hasEarDetectionToggle ||
                    states[address]?.connectionState != AapPodState.ConnectionState.READY
                ) return@mapNotNull null
                address to (profile.autoPause || profile.autoPlay)
            }.toMap()
        }.distinctUntilChanged().collect { ready ->
            applied.keys.retainAll(ready.keys)
            for ((address, enabled) in ready) {
                // Leave the hardware preference alone until a reaction requests it.
                if (enabled == (applied[address] ?: false)) continue
                try {
                    manager.sendCommand(address, AapCommand.SetEarDetectionEnabled(enabled))
                    applied[address] = enabled
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log(TAG, WARN) { "Ear detection sync failed: ${e.javaClass.simpleName}" }
                }
            }
            emit(Unit)
        }
    }

    private companion object {
        val TAG = logTag("Monitor", "EarDetectionSync")
    }
}
