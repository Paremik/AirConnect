package eu.darken.capod.common.flow

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import testhelpers.BaseTest

@OptIn(ExperimentalCoroutinesApi::class)
class RecoverWhileCollectedTest : BaseTest() {
    @Test
    fun `recovers after more than two consecutive errors and caps its backoff`() = runTest {
        val attempts = mutableListOf<Long>()
        val values = flow {
            attempts += currentTime
            if (attempts.size <= 9) throw IllegalStateException("temporary failure")
            emit(42)
        }.recoverWhileCollected("Test", "worker").toList()
        values shouldBe listOf(42)
        attempts.zipWithNext { a, b -> b - a } shouldBe
            listOf(500L, 1000L, 2000L, 4000L, 8000L, 16000L, 30000L, 30000L, 30000L)
    }

    @Test
    fun `normal completion does not restart the worker`() = runTest {
        var starts = 0
        flow { starts++; emit(1) }.recoverWhileCollected("Test", "worker").toList() shouldBe listOf(1)
        starts shouldBe 1
    }

    @Test
    fun `cancellation during the retry delay stops the worker`() = runTest {
        var starts = 0
        val worker = launch {
            flow<Unit> { starts++; throw IllegalStateException("temporary failure") }
                .recoverWhileCollected("Test", "worker").collect()
        }
        runCurrent()
        starts shouldBe 1
        worker.cancelAndJoin()
        advanceTimeBy(60_000)
        runCurrent()
        starts shouldBe 1
    }

    @Test
    fun `explicit cancellation never retries`() = runTest {
        var starts = 0
        val result = runCatching {
            flow<Unit> { starts++; throw CancellationException("cancelled") }
                .recoverWhileCollected("Test", "worker").collect()
        }
        (result.exceptionOrNull() is CancellationException) shouldBe true
        starts shouldBe 1
    }

    @Test
    fun `fatal errors never retry`() = runTest {
        var starts = 0
        val error = AssertionError("fatal")
        val result = runCatching {
            flow<Unit> { starts++; throw error }.recoverWhileCollected("Test", "worker").collect()
        }
        result.exceptionOrNull() shouldBe error
        starts shouldBe 1
    }

    @Test
    fun `downstream errors never replay upstream side effects`() = runTest {
        var starts = 0
        val error = IllegalStateException("downstream")
        val result = runCatching {
            flow { starts++; emit(1) }.recoverWhileCollected("Test", "worker").collect { throw error }
        }
        result.exceptionOrNull() shouldBe error
        starts shouldBe 1
    }
}
