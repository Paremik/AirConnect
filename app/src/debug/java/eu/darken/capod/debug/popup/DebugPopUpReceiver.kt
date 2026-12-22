package eu.darken.capod.debug.popup

import eu.darken.capod.pods.core.apple.aap.AapPodState.ChargingState
import eu.darken.capod.pods.core.apple.aap.AapPodState.BatteryType
import eu.darken.capod.pods.core.apple.aap.AapPodState.Battery
import eu.darken.capod.pods.core.apple.ble.DualBlePodSnapshot.Pod
import eu.darken.capod.pods.core.apple.PodModel
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import eu.darken.capod.common.compose.preview.MockPodDataProvider
import eu.darken.capod.common.debug.logging.Logging.Priority.WARN
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import eu.darken.capod.reaction.ui.popup.PopUpWindow
import javax.inject.Inject

@AndroidEntryPoint
class DebugPopUpReceiver : BroadcastReceiver() {

    @Inject lateinit var popUpWindow: PopUpWindow

    override fun onReceive(context: Context, intent: Intent) {
        log(TAG) { "onReceive(${intent.action})" }
        when (intent.action) {
            ACTION_SHOW -> when (val sample = intent.getStringExtra("sample")) {
                "connect", "left", "right", "outLeft", "outRight" -> {
                    val sides = when (sample) {
                        "left" -> setOf(Pod.LEFT)
                        "right" -> setOf(Pod.RIGHT)
                        else -> emptySet()
                    }
                    val testDevice = MockPodDataProvider.dualPodBatteries(
                        model = PodModel.AIRPODS_PRO3, label = "TEST · AirPods Pro 3",
                        leftCharging = sample == "left", rightCharging = sample == "right",
                    ).copy(isSystemConnected = true, aap = eu.darken.capod.pods.core.apple.aap.AapPodState().withPodReport(
                        listOf(Pod.LEFT, Pod.RIGHT).associate { side ->
                            val slot = if (side == Pod.LEFT) BatteryType.LEFT else BatteryType.RIGHT
                            val docked = side in sides
                            slot to Battery(slot, if (side == Pod.LEFT) .8f else .45f,
                                if (docked) ChargingState.CHARGING else ChargingState.NOT_CHARGING)
                        }, java.time.Instant.now()
                    ))
                    val lifted = when (sample) {
                        "outLeft" -> setOf(Pod.LEFT)
                        "outRight" -> setOf(Pod.RIGHT)
                        else -> emptySet()
                    }
                    popUpWindow.show(testDevice, sides, lifted)
                }
                else -> popUpWindow.show(MockPodDataProvider.dualPodMonitoredMixed())
            }
            ACTION_HIDE -> popUpWindow.close()
            ACTION_RESHOW -> {
                popUpWindow.close()
                popUpWindow.show(MockPodDataProvider.dualPodMonitoredMixed())
            }

            ACTION_FLASH -> {
                popUpWindow.show(MockPodDataProvider.dualPodMonitoredMixed())
                popUpWindow.close()
            }

            else -> {
                log(TAG, WARN) { "Unknown action: ${intent.action}" }
                return
            }
        }
    }

    companion object {
        const val ACTION_SHOW = "eu.darken.capod.DEBUG_POPUP_SHOW"
        const val ACTION_HIDE = "eu.darken.capod.DEBUG_POPUP_HIDE"
        const val ACTION_RESHOW = "eu.darken.capod.DEBUG_POPUP_RESHOW"
        const val ACTION_FLASH = "eu.darken.capod.DEBUG_POPUP_FLASH"
        private val TAG = logTag("Debug", "PopUp", "Receiver")
    }
}
