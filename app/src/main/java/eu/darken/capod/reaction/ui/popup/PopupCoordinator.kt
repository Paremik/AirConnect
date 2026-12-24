package eu.darken.capod.reaction.ui.popup

import eu.darken.capod.common.coroutine.AppScope
import eu.darken.capod.common.flow.recoverWhileCollected
import eu.darken.capod.main.core.PermissionTool
import eu.darken.capod.main.ui.overview.cards.recordDockHistory
import eu.darken.capod.monitor.core.DeviceMonitor
import eu.darken.capod.reaction.core.popup.PopUpReaction
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import javax.inject.Inject
import javax.inject.Singleton

// A failure in an optional feature must not tear down other workers or stop them forever.
internal fun mergePopupWorkers(
    chargeHistory: Flow<Unit>,
    listeningRules: Flow<Unit>,
    transitions: Flow<Unit>,
    visiblePopup: Flow<Unit>,
    dockHistory: Flow<Unit>,
): Flow<Unit> = merge(
    chargeHistory.recoverWhileCollected("PopupCoordinator", "chargeHistory"),
    listeningRules.recoverWhileCollected("PopupCoordinator", "listeningRules"),
    transitions.recoverWhileCollected("PopupCoordinator", "popupTransitions"),
    visiblePopup.recoverWhileCollected("PopupCoordinator", "visiblePopup"),
    dockHistory.recoverWhileCollected("PopupCoordinator", "dockHistory"),
)

// Activity and service hold independent subscriptions, but consume each transition only once.
@Singleton
class PopupCoordinator @Inject constructor(
    @AppScope scope: CoroutineScope,
    reaction: PopUpReaction,
    monitor: DeviceMonitor,
    permission: PermissionTool,
    window: PopUpWindow,
    listening: ListeningRules,
    @dagger.hilt.android.qualifiers.ApplicationContext context: android.content.Context,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    val active = permission.missingScanPermissions.map { it.isEmpty() }.distinctUntilChanged()
        .flatMapLatest { allowed ->
            if (!allowed) return@flatMapLatest emptyFlow<Unit>()
            mergePopupWorkers(
                chargeHistory = ChargeLog.watch(context, monitor.primaryDeviceByTier),
                listeningRules = listening.watch(monitor.primaryDeviceByTier),
                transitions = reaction.monitor().map { event ->
                    withContext(Dispatchers.Main.immediate) {
                        when (event) {
                            is PopUpReaction.Event.PopupShow -> window.show(event.device, event.returned, event.extracted)
                            is PopUpReaction.Event.PopupHide -> {
                                val closing = event.closingCase
                                if (closing != null) window.finishCase(closing) else window.close()
                            }
                        }
                    }
                },
                visiblePopup = monitor.primaryDeviceByTier.filterNotNull().map { device ->
                    withContext(Dispatchers.Main.immediate) { window.refreshVisible(device) }
                },
                dockHistory = monitor.primaryDeviceByTier.filterNotNull().map { device ->
                    withContext(Dispatchers.Main.immediate) { recordDockHistory(device) }
                },
            )
        }
        .shareIn(scope, SharingStarted.WhileSubscribed(), replay = 0)
}
