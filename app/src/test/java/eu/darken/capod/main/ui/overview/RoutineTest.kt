package eu.darken.capod.main.ui.overview

import eu.darken.capod.pods.core.apple.aap.protocol.AapSetting.AncMode.Value
import eu.darken.capod.reaction.ui.popup.*
import java.time.Instant
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class RoutineTest {
    private val both = WearSample("one",Instant.EPOCH,2,Value.ADAPTIVE,true,true)
    @Test fun initialAndRepeatedWear() {
        val rule = WearRules()
        assertEquals(Value.ON,rule.step(both))
        assertNull(rule.step(both))
        assertNull(rule.step(both.copy(mode=Value.ON)))
    }
    @Test fun transparencyAndRestore() {
        val rule = WearRules()
        rule.step(both.copy(quiet=false))
        assertEquals(Value.TRANSPARENCY,rule.step(both.copy(count=1)))
        assertNull(rule.step(both.copy(count=1,mode=Value.TRANSPARENCY)))
        assertEquals(Value.ADAPTIVE,rule.step(both.copy(mode=Value.TRANSPARENCY)))
    }
    @Test fun manualChangeWins() {
        val rule = WearRules()
        rule.step(both)
        rule.step(both.copy(count=1))
        assertNull(rule.step(both.copy(mode=Value.OFF)))
    }
    @Test fun noCrossSessionOrUnrequestedChanges() {
        val rule = WearRules()
        rule.step(both)
        assertNull(rule.step(both.copy(count=1,session=Instant.ofEpochSecond(2))))
        assertNull(rule.step(null))
        assertNull(rule.step(both.copy(quiet=false,ambient=false)))
        assertNull(rule.step(both.copy(count=1,quiet=false,ambient=false)))
    }
    @Test fun forecastExcludesGapsAndCountsOnlyRealStarts() {
        val rows = listOf(Reading(0,100,false,1), Reading(900000,95,false,1),Reading(1800000,90,false,1))
        assertNull(trend(rows.take(2)).hours)
        assertEquals(4.5f,trend(rows).hours)
        assertEquals(1,trend(rows + Reading(1810000,90,true,1)).charges)
        assertEquals(0,trend(rows + Reading(1810000,90,true,2)).charges)
        assertNull(trend(rows.take(2) + Reading(7000000,10,false,1)).hours)
    }
}
