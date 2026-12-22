package eu.darken.capod.reaction.ui.popup

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import testhelpers.BaseTest

@OptIn(ExperimentalCoroutinesApi::class)
class PopupWorkerRecoveryTest : BaseTest() {
    @Test
    fun `repeated history failure does not restart or interrupt popup and automation collectors`() = runTest {
        val events = mutableListOf<Pair<String, Long>>()
        var historyStarts = 0
        var popupStarts = 0
        var listeningStarts = 0
        var visibleStarts = 0
        var dockStarts = 0
        mergePopupWorkers(
            chargeHistory = flow {
                historyStarts++
                if (historyStarts <= 3) throw IllegalStateException("history store temporarily unavailable")
                events += "history-recovered" to currentTime
                emit(Unit)
            },
            listeningRules = flow {
                listeningStarts++
                delay(1100)
                events += "listening" to currentTime
                emit(Unit)
            },
            transitions = flow {
                popupStarts++
                delay(100)
                events += "popup-1" to currentTime
                emit(Unit)
                delay(1500)
                events += "popup-2" to currentTime
                emit(Unit)
            },
            visiblePopup = flow {
                visibleStarts++
                delay(700)
                events += "visible" to currentTime
                emit(Unit)
            },
            dockHistory = flow {
                dockStarts++
                delay(1800)
                events += "dock" to currentTime
                emit(Unit)
            },
        ).toList().size shouldBe 6
        historyStarts shouldBe 4
        listOf(popupStarts, listeningStarts, visibleStarts, dockStarts) shouldBe listOf(1, 1, 1, 1)
        events shouldBe listOf("popup-1" to 100L, "visible" to 700L, "listening" to 1100L,
            "popup-2" to 1600L, "dock" to 1800L, "history-recovered" to 3500L)
    }

    @Test
    fun `dock diagnostics failure cannot interrupt a visible popup refresh`() = runTest {
        var attempts = 0
        val refresh = mutableListOf<Long>()
        mergePopupWorkers(
            chargeHistory = emptyFlow(),
            listeningRules = emptyFlow(),
            transitions = emptyFlow(),
            visiblePopup = flow {
                delay(100)
                refresh += currentTime
                emit(Unit)
            },
            dockHistory = flow {
                attempts++
                if (attempts == 1) throw IllegalStateException("diagnostic failure")
                emit(Unit)
            },
        ).toList().size shouldBe 2
        refresh shouldBe listOf(100L)
        attempts shouldBe 2
    }
}
