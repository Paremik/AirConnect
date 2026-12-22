package eu.darken.capod.monitor.core.receiver

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import eu.darken.capod.common.bluetooth.BluetoothManager2
import eu.darken.capod.common.bluetooth.hasFeature
import eu.darken.capod.common.debug.logging.Logging.Priority.WARN
import eu.darken.capod.common.debug.logging.log
import eu.darken.capod.common.debug.logging.logTag
import eu.darken.capod.monitor.core.worker.MonitorControl
import eu.darken.capod.pods.core.apple.ble.protocol.ContinuityProtocol
import javax.inject.Inject

@AndroidEntryPoint
class BluetoothEventReceiver : BroadcastReceiver() {

    @Inject lateinit var profiles: eu.darken.capod.profiles.core.DeviceProfilesRepo
    @Inject @eu.darken.capod.common.coroutine.AppScope lateinit var scope: kotlinx.coroutines.CoroutineScope
    @Inject lateinit var monitorControl: MonitorControl
    @Inject lateinit var bluetoothManager: BluetoothManager2

    override fun onReceive(context: Context, intent: Intent) {
        log(TAG) { "onReceive($context, $intent)" }
        if (!EXPECTED_ACTIONS.contains(intent.action)) {
            log(TAG, WARN) { "Unknown action: ${intent.action}" }
            return
        }

        val bluetoothDevice = androidx.core.content.IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        if (bluetoothDevice == null) {
            log(TAG, WARN) { "Event without Bluetooth device association." }
            return
        } else {
            log(TAG) { "Event related to $bluetoothDevice" }
        }
        val supportedFeatures = try {
            ContinuityProtocol.BLE_FEATURE_UUIDS.filter { bluetoothDevice.hasFeature(it) }
        } catch (e: SecurityException) {
            log(TAG, WARN) { "Missing BLUETOOTH_CONNECT, can't check device features: ${e.message}" }
            return
        }

        val action = intent.action
        if (action == BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED ||
            action == BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED) {
            if (intent.getIntExtra(android.bluetooth.BluetoothProfile.EXTRA_STATE,-1) !=
                android.bluetooth.BluetoothProfile.STATE_CONNECTED) return
        }
        val address = bluetoothDevice.address
        if (supportedFeatures.isNotEmpty()) {
            handle(action,address)
            return
        }
        // A selected pair can reconnect before service UUID discovery has finished.
        val pending = goAsync()
        scope.launch {
            try {
                val selected = kotlinx.coroutines.withTimeoutOrNull(3000L) {
                    profiles.profiles.first().any { it.address == address }
                }
                if (selected == true) handle(action,address)
            } catch (e: java.io.IOException) {
                log(TAG, WARN) { "Profile lookup failed" }
            } finally {
                pending.finish()
            }
        }
    }

    private fun handle(action: String?, address: String) {
        when (action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> bluetoothManager.markDeviceConnected(address)
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                bluetoothManager.markDeviceDisconnected(address)
                // A disconnect is not a reason to start monitoring.
                return
            }
        }

        log(TAG) { "Starting monitor" }
        monitorControl.startMonitor(forceStart = false)
    }

    companion object {
        private val TAG = logTag("Monitor", "EventReceiver")
        private val EXPECTED_ACTIONS = setOf(
            BluetoothDevice.ACTION_ACL_CONNECTED,
            BluetoothDevice.ACTION_ACL_DISCONNECTED,
            BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
            BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED
        )
    }
}
