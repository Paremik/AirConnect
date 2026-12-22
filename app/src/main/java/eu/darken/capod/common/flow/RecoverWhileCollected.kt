package eu.darken.capod.common.flow

import eu.darken.capod.common.debug.logging.Logging.Priority.WARN
import eu.darken.capod.common.debug.logging.log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.retryWhen

/**
 * Restore a long-lived, restartable worker after ordinary exceptions. Retry each worker
 * separately, only while collected, with a bounded delay; never replay downstream failures,
 * intercept cancellation, or try to recover from fatal JVM errors. Do not use for one-shot commands.
 */
internal fun <T> Flow<T>.recoverWhileCollected(tag: String, worker: String): Flow<T> =
    retryWhen { cause, attempt ->
        if (cause is CancellationException || cause !is Exception) return@retryWhen false
        val waitMs = (500L shl attempt.coerceAtMost(6L).toInt()).coerceAtMost(30_000L)
        log(tag, WARN) { "$worker stopped (${cause.javaClass.simpleName}); retrying in ${waitMs}ms" }
        delay(waitMs)
        true
    }
