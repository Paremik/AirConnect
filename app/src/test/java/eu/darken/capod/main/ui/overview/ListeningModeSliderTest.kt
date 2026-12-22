package eu.darken.capod.main.ui.overview

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import eu.darken.capod.main.ui.overview.cards.ListeningModeSlider
import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting.AncMode.Value
import org.junit.Assert.assertEquals
import org.junit.Test
import testhelpers.compose.BaseComposeRobolectricTest

class ListeningModeSliderTest : BaseComposeRobolectricTest() {
    private val stops = listOf(Value.ON, Value.TRANSPARENCY, Value.ADAPTIVE)
    private val slider get() = composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))

    @Test fun dragSendsOnlyFinalMode() {
        val sent = mutableListOf<Value>()
        composeRule.setContent { ListeningModeSlider(stops, Value.ON, null, true, sent::add) }
        slider.performTouchInput { swipe(Offset(left + 24f, centerY), Offset(right - 10f, centerY)) }
        composeRule.runOnIdle { assertEquals(listOf(Value.ADAPTIVE), sent) }
    }

    @Test fun noConfirmedModeShowsExplanationAndDoesNotAcceptGestures() {
        val sent = mutableListOf<Value>()
        composeRule.setContent { ListeningModeSlider(stops, null, null, false, sent::add) }
        slider.assertDoesNotExist()
        composeRule.onNode(hasText("Waiting for the AirPods", substring = true)).assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(emptyList<Value>(), sent) }
    }

    @Test fun readyConnectionAcceptsFirstModeBeforeInitialReport() {
        val sent = mutableListOf<Value>()
        composeRule.setContent { ListeningModeSlider(stops, null, null, true, sent::add) }
        composeRule.onNodeWithContentDescription("Noise Cancellation").performClick()
        composeRule.runOnIdle { assertEquals(listOf(Value.ON), sent) }
        slider.assertDoesNotExist()
    }

    @Test fun dashboardKeepsLastRequestAccessibleWithoutPersistentWarning() {
        composeRule.setContent {
            ListeningModeSlider(stops, null, null, true, {}, Value.ON, showRequestDetails = false)
        }
        composeRule.onNode(hasText("Current mode unknown", substring = true)).assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Noise Cancellation").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Requested: Noise Cancellation · Current mode unknown")
        )
    }

    @Test fun tapSelectsMiddleMode() {
        val sent = mutableListOf<Value>()
        composeRule.setContent { ListeningModeSlider(stops, Value.ON, null, true, sent::add) }
        slider.performTouchInput { click(center) }
        composeRule.runOnIdle { assertEquals(listOf(Value.TRANSPARENCY), sent) }
    }
}
