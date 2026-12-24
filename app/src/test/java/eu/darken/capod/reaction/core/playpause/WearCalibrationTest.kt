package eu.darken.capod.reaction.core.playpause

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant

class WearCalibrationTest {
    private val session = Instant.EPOCH
    @Test fun firstWearNeverOverridesObservedPlaybackOrRepeats() {
        val gate = FirstWear()
        val now = session.plusSeconds(10)
        check(gate.allowed(session, null, now))
        check(!gate.allowed(session, session, now))
        check(!gate.allowed(session, null, session.plusSeconds(46)))
        gate.consume(session)
        check(!gate.allowed(session, null, now))
        check(gate.allowed(now, session, now))
    }
    @Test fun staleOrUnrelatedReportsCannotFinishTraining() {
        val a = session.plusSeconds(10)
        val b = a.plusSeconds(1)
        val gate = WearCheck(session, a)
        check(!gate.verified(session,a,true to false))
        check(!gate.verified(session,b,true to true))
        check(!gate.verified(session,b,false to true))
        check(!gate.verified(session,b,true to true))
        check(!gate.verified(a,b.plusSeconds(1),true to true))
        check(gate.verified(session,b.plusSeconds(1),true to true))
    }

    @Test fun stable() {
        check(FitTrial(session,0).apply { sample(12000,session,true) }.result(12000) == 1100L)
    }
    @Test fun longestGlitchPlusMargin() {
        val t = FitTrial(session,0)
        t.sample(100,session,false)
        t.sample(1600,session,true)
        t.sample(2000,session,false)
        t.sample(2200,session,true)
        check(t.result(12000) == 2000L)
    }
    @Test fun brokenSessionCannotSave() {
        check(FitTrial(session,0).apply { sample(1,session,null) }.result(12000) == null)
        check(FitTrial(session,0).apply { sample(1,session.plusSeconds(1),true) }.result(12000) == null)
        check(FitTrial(session,0).apply { sample(1,session,false); sample(3000,session,true) }.result(12000) == null)
        check(FitTrial(session,0).apply { sample(11999,session,false) }.result(12000) == null)
    }
    @Test fun noStrayResume() {
        val token = ResumePermit()
        check(!token.valid(0))
        token.arm(10)
        check(token.valid(3000))
        check(!token.valid(60010))
        token.arm(70000)
        token.clear()
        check(!token.valid(70001))
    }
    @Test fun motionDoesNotPauseOrResume() = runTest {
        val events = flow {
            emit(2); delay(1300); emit(1); delay(800); emit(2); delay(1300)
            emit(1); delay(700); emit(1); delay(500)
            emit(2); delay(300); emit(1); delay(1200)
            emit(2); delay(100); emit(0)
        }.settledWear({ testScheduler.currentTime }, { it.takeIf { it > 0 } }, { 1100L })
            .distinctUntilChanged().toList()
        check(events == listOf(2,1,0)) { events }
    }
}
