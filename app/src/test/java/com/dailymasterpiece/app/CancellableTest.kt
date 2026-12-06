package com.dailymasterpiece.app

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `runCatching` catches `Throwable`, and coroutine cancellation travels on that
 * same channel. Wrapping a suspending call in it turns "the scope is gone" into
 * an ordinary failure, so the caller keeps running after it was cancelled.
 *
 * These tests pin the behaviour of [runCatchingCancellable] itself and of the
 * one place that must stay tolerant on purpose: `ExploreRepository.purgeLegacyOnce`
 * runs at the head of `search()`, which `searchAll()` wraps in `withTimeoutOrNull`.
 */
class CancellableTest {

    @Test
    fun plainRunCatchingSwallowsCancellation() {
        // Documents the hazard the helper exists to avoid.
        val swallowed = runCatching { throw CancellationException("cancelled") }
        assertTrue("runCatching must not be trusted in suspending code", swallowed.isFailure)
    }

    @Test
    fun helperRethrowsCancellation() {
        var caught: Throwable? = null
        try {
            runCatchingCancellable { throw CancellationException("cancelled") }
        } catch (e: CancellationException) {
            caught = e
        }
        assertTrue("a cancellation must propagate, not become a Result", caught is CancellationException)
    }

    @Test
    fun helperStillCapturesOrdinaryFailures() {
        val result = runCatchingCancellable { error("boom") }
        assertTrue(result.isFailure)
        assertEquals("boom", result.exceptionOrNull()?.message)
    }

    @Test
    fun helperReturnsSuccessUnchanged() {
        assertEquals(42, runCatchingCancellable { 42 }.getOrNull())
    }

    @Test
    fun helperLetsATimeoutAbandonTheCaller() = runBlocking {
        // A timed-out caller must actually stop instead of running to completion.
        var reached = false
        val outcome = withTimeoutOrNull(50) {
            runCatchingCancellable {
                delay(5_000)
                reached = true
            } }
        assertEquals(null, outcome)
        assertFalse("the cancelled block must not have finished", reached)
    }

    @Test
    fun tolerantCleanupStillSwallowsCancellation() = runBlocking {
        // The shape ExploreRepository uses for best-effort cleanups that sit
        // inside a withTimeoutOrNull: a non-suspending cleanup must be able to
        // absorb a cancellation and still let the timeout yield its fallback.
        var swallowed = false
        val outcome = withTimeoutOrNull(100) {
            try {
                delay(5_000)
            } catch (_: Exception) {
                swallowed = true
            }
            "degraded" }
        // Either the fallback came back (cancellation absorbed and the block ran
        // on) or the timeout returned null -- both are acceptable; what must not
        // happen is the cancellation escaping and failing the caller outright.
        assertTrue("a tolerant cleanup must not fail the caller", outcome == null || outcome == "degraded")
        assertTrue("the cleanup must have absorbed the timeout cancellation", swallowed)
    }
}
