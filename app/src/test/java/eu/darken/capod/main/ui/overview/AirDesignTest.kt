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
import eu.darken.capod.reaction.ui.popup.*
import eu.darken.capod.main.ui.devicesettings.ProPreferences
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Modifier
import org.robolectric.annotation.Config
import testhelpers.compose.BaseComposeRobolectricTest

@Config(qualifiers = "pl-rPL-w390dp-h844dp-night-xhdpi")
class AirDesignTest : BaseComposeRobolectricTest() {
    @Test fun overview() {
        val device = MockPodDataProvider.dualPodFullyLoaded().copy(
            isSystemConnected = true, label = "Moje AirPods", profileAddress = "02:00:00:00:00:01",
        )
        composeRule.setContent {
            CapodTheme(ThemeState(mode = ThemeMode.DARK)) {
                OverviewScreen(
                    state = OverviewViewModel.State(
                        now = SystemTimeSource.now(), permissions = emptySet(), devices = listOf(device),
                        isDebug = false, isBluetoothEnabled = true, effectiveMode = MonitorMode.AUTOMATIC,
                        profiles = listOf(MockPodDataProvider.profile("Moje AirPods", PodModel.AIRPODS_PRO2)),
                        upgradeInfo = MockPodDataProvider.fossInfo(), showUnmatchedDevices = false,
                        showReactionsHint = false,
                    ),
                    onRequestPermission = {}, onBluetoothSettings = {}, onManageDevices = {},
                    onSettings = {}, onUpgrade = {}, onToggleUnmatched = {},
                )
            }
        }
        composeRule.onNodeWithText("Moje AirPods").assertIsDisplayed()
        composeRule.onNodeWithText("Otoczenie").assertIsDisplayed()
        composeRule.onNodeWithText("Ustawienia słuchawek").performScrollTo().assertIsDisplayed()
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
        composeRule.onNodeWithText("Autopauza").performClick()
        composeRule.onNodeWithText("Otoczenie").performClick()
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
        composeRule.onNodeWithText("Automatyczne wstrzymywanie").assertDoesNotExist()
        composeRule.onNodeWithText("Reakcje").performClick()
        composeRule.onNodeWithText("Automatyczne wstrzymywanie").performScrollTo().assertIsDisplayed()
    }

    private fun pro3() = MockPodDataProvider.dualPodBatteries(model = PodModel.AIRPODS_PRO3).copy(
        isSystemConnected = true, profileAddress = "02:00:00:00:00:01",
    )

    @Test fun popupHasThreeReadingsAndDismisses() {
        var closed = false
        val d = pro3()
        composeRule.setContent { MaterialTheme { PopUpContent(d, { closed = true }) } }
        for (label in listOf("Lewa", "Prawa", "Etui")) composeRule.onNodeWithText(label).assertExists()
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
        composeRule.onNodeWithText("Otwarcie etui, wyjmowanie i wkładanie słuchawek").performClick()
        composeRule.onNodeWithText("Okno połączenia").performClick()
        composeRule.onNodeWithText("Czas wyświetlania").performClick()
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
        composeRule.onNodeWithText("Etui").assertIsDisplayed()
        composeRule.onNode(hasClickAction()).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Etui").assertDoesNotExist()
        composeRule.runOnIdle { window.show(pro3()) }
        composeRule.onNodeWithText("Etui").assertIsDisplayed()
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
        composeRule.onNodeWithText("Etui").assertDoesNotExist()
        composeRule.runOnIdle { window.resumeActivity() }
        composeRule.onNodeWithText("Etui").assertIsDisplayed()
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
        composeRule.onNodeWithText("Rozpocznij kalibrację").performScrollTo().assertIsEnabled().performClick()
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
        composeRule.onNodeWithText("Rozpocznij kalibrację").performScrollTo().assertIsNotEnabled()
        for ((key, text) in listOf(
            "compact" to "Małe okno połączenia", "motion" to "Ogranicz ruch",
            "quiet" to "Redukcja hałasu po założeniu obu słuchawek",
            "history" to "Zapisuj odczyty na telefonie"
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
