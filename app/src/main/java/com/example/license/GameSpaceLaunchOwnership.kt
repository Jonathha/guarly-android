package com.example.license

import java.util.concurrent.atomic.AtomicReference

/** Holds one launch until its request, graphics cleanup and settlement have all stopped. */
internal class GameSpaceLaunchOwnership {
    private val current = AtomicReference<Attempt?>()

    fun acquire(): Attempt? {
        val attempt = Attempt(this)
        return attempt.takeIf { current.compareAndSet(null, attempt) }
    }

    internal class Attempt(private val owner: GameSpaceLaunchOwnership) {
        private var prepared = false
        private var finished = false
        private var graphics = false
        private var settlement = false
        private var dispatch = false
        private var cancelled = false

        @Synchronized fun markPrepared(): Boolean {
            if (cancelled || finished) return false
            prepared = true
            return true
        }

        @Synchronized fun beginGraphics(): Boolean {
            if (!prepared || finished || cancelled || graphics) return false
            graphics = true
            return true
        }

        @Synchronized fun canPrepareGraphics() = graphics && !cancelled && !finished

        @Synchronized fun beginDispatch(): Boolean {
            if (!prepared || finished || cancelled || dispatch) return false
            dispatch = true
            return true
        }

        @Synchronized fun beginSettlement() {
            check(dispatch && !finished && !settlement)
            settlement = true
        }

        @Synchronized fun cancelBeforeDispatch(): Boolean {
            if (dispatch || finished || cancelled) return false
            cancelled = true
            if (prepared) finished = true
            releaseIfIdle()
            return true
        }

        @Synchronized fun finishIfUnprepared() {
            if (!prepared) finished = true
            releaseIfIdle()
        }

        @Synchronized fun finishPreparation() {
            finished = true
            releaseIfIdle()
        }

        @Synchronized fun finishGraphics() {
            graphics = false
            releaseIfIdle()
        }

        @Synchronized fun finishSettlement() {
            settlement = false
            releaseIfIdle()
        }

        private fun releaseIfIdle() {
            if (finished && !graphics && !settlement) owner.current.compareAndSet(this, null)
        }
    }
}
