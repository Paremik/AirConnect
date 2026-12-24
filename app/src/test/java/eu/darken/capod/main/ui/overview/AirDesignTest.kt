package eu.darken.capod.main.ui.overview

import eu.darken.capod.reaction.core.playpause.WearCalibration
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting.EarDetection
import eu.darken.capod.pods.core.apple.aap.AapPodState
import androidx.compose.ui.test.*
import eu.darken.capod.common.SystemTimeSource
import eu.darken.capod.common.compose.preview.MockPodDataProvider
import eu.darken.capod.common.theming.*
import eu.darken.capod.main.core.MonitorMode
import eu.darken.capod.main.ui.devicesettings.DeviceSettingsScreen
import eu.darken.capod.main.ui.devicesettings.previewFullState
import eu.darken.capod.pods.core.apple.PodModel
import org.junit.Test
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import eu.darken.capod.reaction.ui.popup.*
import eu.darken.capod.main.ui.devicesettings.ProPreferences
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Modifier
import org.robolectric.annotation.Config
import testhelpers.compose.BaseComposeRobolectricTest

@Config(qualifiers = "en-rUS-w390dp-h844dp-night-xhdpi")
class AirDesignTest : BaseComposeRobolectricTest() {
    @Test fun continueStaysVisibleOnSmallDisplay() {
        var next = false
        composeRule.setContent {
            androidx.compose.foundation.layout.Box(Modifier.size(320.dp,480.dp)) {
                eu.darken.capod.main.ui.onboarding.OnboardingScreen({}, { next = true })
            }
        }
        composeRule.onNodeWithText("Continue").assertIsDisplayed().performClick()
        composeRule.runOnIdle { check(next) }
    }

    @Test fun overview() {
        val device = MockPodDataProvider.dualPodFullyLoaded().copy(
            isSystemConnected = true, label = "My AirPods", profileAddress = "02:00:00:00:00:01",
        )
        composeRule.setContent {
            CapodTheme(ThemeState(mode = ThemeMode.DARK)) {
                OverviewScreen(
                    state = OverviewViewModel.State(
                        now = SystemTimeSource.now(), permissions = emptySet(), devices = listOf(device),
                        isDebug = false, isBluetoothEnabled = true, effectiveMode = MonitorMode.AUTOMATIC,
                        profiles = listOf(MockPodDataProvider.profile("My AirPods", PodModel.AIRPODS_PRO2)),
                        upgradeInfo = MockPodDataProvider.fossInfo(), showUnmatchedDevices = false,
                        showReactionsHint = false,
                    ),
                    onRequestPermission = {}, onBluetoothSettings = {}, onManageDevices = {},
                    onSettings = {}, onUpgrade = {}, onToggleUnmatched = {},
                )
            }
        }
        composeRule.onNodeWithText("My AirPods").assertIsDisplayed()
        composeRule.onNodeWithText("Hear through").assertIsDisplayed()
        composeRule.onNodeWithText("Earbud settings").performScrollTo().assertIsDisplayed()
    }

    @Test fun proThreeAutoPauseAndModes() {
        val device = MockPodDataProvider.dualPodBatteries(model = PodModel.AIRPODS_PRO3).copy(
            isSystemConnected = true, profileAddress = "02:00:00:00:00:01",
            aap = MockPodDataProvider.dualPodFullyLoaded().aap,
        )
        var paused = false
        var sent: eu.darken.capod.pods.core.apple.aap.protocol.AapSetting.AncMode.Value? = null
        composeRule.setContent {
            CapodTheme(ThemeState(mode = ThemeMode.DARK)) {
                eu.darken.capod.main.ui.overview.cards.DualPodsCard(
                    device = device, showDebug = false, now = SystemTimeSource.now(),
                    onAutoPause = { paused = it }, onAncModeChange = { sent = it },
                )
            }
        }
        composeRule.onNodeWithText("Auto-pause").performClick()
        composeRule.onNodeWithText("Hear through").performClick()
        composeRule.runOnIdle {
            org.junit.Assert.assertTrue(paused)
            org.junit.Assert.assertEquals("TRANSPARENCY", sent?.name)
        }
    }

    @Test fun settings() {
        val state = previewFullState(true)
        composeRule.setContent {
            CapodTheme(ThemeState(mode = ThemeMode.DARK)) {
                DeviceSettingsScreen(
                    state = state.copy(device = state.device!!.copy(profileAddress = "02:00:00:00:00:01")),
                    onNavigateUp = {},
                )
            }
        }
        composeRule.onNodeWithText("Auto pause").assertDoesNotExist()
        composeRule.onNodeWithText("Reactions").performClick()
        composeRule.onNodeWithText("Auto pause").performScrollTo().assertIsDisplayed()
    }

    private fun pro3() = MockPodDataProvider.dualPodBatteries(model = PodModel.AIRPODS_PRO3).copy(
        isSystemConnected = true, profileAddress = "02:00:00:00:00:01",
    )

    @Test fun popupSlidesInAndFadesOutOnCloseAndCanReopen() {
        val target = androidx.compose.runtime.mutableStateOf(PopUpTarget(true,1L))
        val state = PopUpOverlayState()
        val device = pro3()
        var finished = 0L
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            PopUpOverlay(device, target.value, {}, { finished = it }, 0.dp, state = state)
        }
        fun advance(ms: Long) {
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            composeRule.mainClock.advanceTimeBy(ms)
        }
        advance(160)
        check(state.alpha > 0f && state.alpha < 1f)
        advance(400)
        check(state.alpha == 1f && state.offsetPx == 0f)
        composeRule.runOnIdle { target.value = PopUpTarget(false,1L) }
        advance(128)
        check(state.alpha > 0f && state.alpha < 1f && state.offsetPx > 0f)
        advance(300)
        check(state.alpha == 0f && finished == 1L)
        composeRule.runOnIdle { target.value = PopUpTarget(true,2L) }
        advance(500)
        check(state.alpha == 1f && state.offsetPx == 0f)
    }

    @Test fun closeDismissesWithoutWaitingForLidAndAllowsReopening() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val window = PopUpWindow(context, io.mockk.mockk(relaxed = true))
        val d = pro3()
        window.isMainActivityVisible = true
        composeRule.setContent { MaterialTheme { window.ForegroundHost(Modifier) } }
        composeRule.runOnIdle { window.show(d) }
        composeRule.onNodeWithText("Case").assertIsDisplayed()
        composeRule.runOnIdle { window.finishCase(d) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Case").assertDoesNotExist()
        composeRule.runOnIdle { window.show(d) }
        composeRule.onNodeWithText("Case").assertIsDisplayed()
        composeRule.runOnIdle { window.close() }
    }

    @Test fun popupHasThreeReadingsAndDismisses() {
        var closed = false
        val d = pro3()
        composeRule.setContent { MaterialTheme { PopUpContent(d, { closed = true }) } }
        for (label in listOf("Left", "Right", "Case")) composeRule.onNodeWithText(label).assertExists()
        composeRule.onNode(hasClickAction()).performClick()
        composeRule.runOnIdle { check(closed) }
    }

    @Test fun animationSwitchesAndDuration() {
        val d = pro3()
        var lid: Boolean? = null
        var connection: Boolean? = null
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        savePopupSeconds(context,5)
        composeRule.setContent {
            MaterialTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
                ProPreferences(d, {lid=it}, {connection=it}, {true})
            } }
        }
        composeRule.onNodeWithText("Opening the case, removing or returning earbuds").performClick()
        composeRule.onNodeWithText("Connection popup").performClick()
        composeRule.onNodeWithText("Duration").performClick()
        composeRule.onNodeWithText("8 s").performClick()
        composeRule.runOnIdle {
            check(lid == !d.reactions.showPopUpOnCaseOpen)
            check(connection == !d.reactions.showPopUpOnConnection)
            check(popupSeconds(context) == 8)
            savePopupSeconds(context,5)
        }
    }

    @Test fun connectionAppearsInsideAppWithoutOverlayPermissionAndCanBeClosed() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val window = PopUpWindow(context, io.mockk.mockk(relaxed = true))
        window.isMainActivityVisible = true
        composeRule.setContent { MaterialTheme { window.ForegroundHost(Modifier) } }
        composeRule.runOnIdle { window.show(pro3()) }
        composeRule.onNodeWithText("Case").assertIsDisplayed()
        composeRule.onNode(hasClickAction()).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Case").assertDoesNotExist()
        composeRule.runOnIdle { window.show(pro3()) }
        composeRule.onNodeWithText("Case").assertIsDisplayed()
        composeRule.runOnIdle { window.close() }
    }

    @Test fun connectionWhileQuickSettingsOpenIsDeliveredOnResume() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val window = PopUpWindow(context, io.mockk.mockk(relaxed = true))
        composeRule.setContent { MaterialTheme { window.ForegroundHost(Modifier) } }
        composeRule.runOnIdle {
            window.resumeActivity()
            window.pauseActivity()
            window.show(pro3())
        }
        composeRule.onNodeWithText("Case").assertDoesNotExist()
        composeRule.runOnIdle { window.resumeActivity() }
        composeRule.onNodeWithText("Case").assertIsDisplayed()
        composeRule.runOnIdle { window.close() }
    }

    @Test fun fitTrainingStopsOnLeavingSettings() {
        val now = java.time.Instant.now()
        val d = pro3().copy(audioSessionStart = now, aap = AapPodState(
            connectionState = AapPodState.ConnectionState.READY, placementAt = now,
            settings = mapOf(EarDetection::class to EarDetection(
                EarDetection.PodPlacement.IN_EAR, EarDetection.PodPlacement.IN_EAR))))
        val visible = androidx.compose.runtime.mutableStateOf(true)
        composeRule.setContent { MaterialTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            if (visible.value) ProPreferences(d, {}, {}, { true })
        } } }
        composeRule.onNodeWithText("Start calibration").performScrollTo().assertIsEnabled().performClick()
        composeRule.runOnIdle {
            check(WearCalibration.active.value == checkNotNull(d.profileId))
            visible.value = false
        }
        composeRule.runOnIdle { check(WearCalibration.active.value == null) }
    }

    @Test fun optionsPersistPerPairAndHistoryIsOptIn() {
        val d = pro3()
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = context.podOptions()
        val id = checkNotNull(d.profileId)
        composeRule.setContent { MaterialTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            ProPreferences(d, {}, {}, { true })
        } } }
        composeRule.onNodeWithText("Start calibration").performScrollTo().assertIsNotEnabled()
        for ((key, text) in listOf(
            "compact" to "Compact connection popup", "motion" to "Reduce motion",
            "quiet" to "Noise cancellation with both earbuds in",
            "history" to "Save readings on this phone"
        )) {
            check(!prefs.getBoolean("$key.$id",false))
            composeRule.onNodeWithText(text).performScrollTo().performClick()
            composeRule.waitForIdle()
            check(prefs.getBoolean("$key.$id",false))
            check(!prefs.getBoolean("$key.other",false))
            composeRule.onNodeWithText(text).performScrollTo().performClick()
        }
    }

    @Test fun rc32QuickAccessOffersBothWidgetsAndNoiseControlTile() {
        val d = pro3()
        composeRule.setContent { MaterialTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            ProPreferences(d, {}, {}, { true })
        } } }
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        for (id in listOf(app.airconnect.strings.R.string.pearl_tile,
            app.airconnect.strings.R.string.pearl_battery, app.airconnect.strings.R.string.pearl_anc)) {
            val label = context.getString(id)
            composeRule.onNodeWithText(label).performScrollTo().assertIsDisplayed().assertIsEnabled()
        }
    }

    @Test fun historyAcceptsOnlyNewDirectReadingsAndCanBeCleared() = kotlinx.coroutines.runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val left = eu.darken.capod.pods.core.apple.aap.AapPodState.BatteryType.LEFT
        val now = java.time.Instant.now().minusSeconds(1)
        val state = eu.darken.capod.pods.core.apple.aap.AapPodState(
            batteries = mapOf(left to eu.darken.capod.pods.core.apple.aap.AapPodState.Battery(left,.67f,
                eu.darken.capod.pods.core.apple.aap.AapPodState.ChargingState.NOT_CHARGING)),
            batteryReportTimes = mapOf(left to now))
        val d = pro3().copy(aap=state,audioSessionStart=now.minusSeconds(30))
        val id = checkNotNull(d.profileId)
        suspend fun record() = ChargeLog.watch(context,kotlinx.coroutines.flow.flowOf(d)).collect {}
        record()
        check(ChargeLog.read(context,id,left).isEmpty())
        context.podOptions().edit().putBoolean("history.$id",true).apply()
        record()
        record()
        check(ChargeLog.read(context,id,left).single().level == 67)
        check(ChargeLog.read(context,id,ChargeLog.slots.last()).isEmpty())
        ChargeLog.clear(context,id)
        record()
        check(ChargeLog.read(context,id,left).isEmpty())
    }
}
