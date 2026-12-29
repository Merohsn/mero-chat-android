package com.wa.beastclient.core.service

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps outgoing messages at a rate a person could plausibly type.
 *
 * WhatsApp looks at how a linked device behaves. A device that suddenly sends hundreds of
 * messages, or that sends in a tight machine-like rhythm, is the shape of an automated account
 * and is what gets a number restricted. The queue already spaces a backlog and a forward
 * fan-out; this is the ceiling on top of that.
 *
 * It never drops a message: a send that would go over the limit waits its turn and goes.
 * A burst of [BURST] is allowed, because people do send a handful of messages quickly, and
 * after that one more message is allowed every [REFILL_MS].
 */
internal object SendRateGuard {

    /** How many messages may go back to back before pacing starts. */
    internal const val BURST = 20

    /** One more message is allowed per this many milliseconds once the burst is spent. */
    internal const val REFILL_MS = 3_000L

    /** Longest single wait, so a very large backlog still drains steadily. */
    internal const val MAX_WAIT_MS = 60_000L

    /** How often the person is told about pacing, at most. */
    private const val NOTICE_GAP_MS = 5L * 60L * 1000L

    private val lock = Mutex()
    private var tokens = BURST.toDouble()
    private var lastRefillAt = 0L
    private var lastNoticeAt = 0L

    /**
     * Books one send and says how long it has to wait first. Pure enough to test: [nowMs] is
     * passed in, and the only state it touches is the bucket.
     */
    internal fun book(nowMs: Long): Long {
        if (lastRefillAt == 0L) {
            lastRefillAt = nowMs
            tokens = BURST.toDouble()
        }
        val elapsed = nowMs - lastRefillAt
        if (elapsed > 0L) {
            tokens = (tokens + elapsed.toDouble() / REFILL_MS.toDouble()).coerceAtMost(BURST.toDouble())
            lastRefillAt = nowMs
        }
        if (tokens >= 1.0) {
            tokens -= 1.0
            return 0L
        }
        val needed = ((1.0 - tokens) * REFILL_MS.toDouble()).toLong() + 1L
        return needed.coerceAtMost(MAX_WAIT_MS)
    }

    /** Waits for this send's turn. Returns after the wait, having counted the send. */
    internal suspend fun awaitTurn(context: Context?) {
        while (true) {
            val wait = lock.withLock { book(System.currentTimeMillis()) }
            if (wait <= 0L) return
            notice(context)
            delay(wait)
        }
    }

    private fun notice(context: Context?) {
        val ctx = context?.applicationContext ?: return
        val now = System.currentTimeMillis()
        if (now - lastNoticeAt < NOTICE_GAP_MS) return
        lastNoticeAt = now
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(ctx, appString(R.string.mero_send_pace_notice), Toast.LENGTH_LONG).show()
        }
    }

    internal fun resetForTest() {
        tokens = BURST.toDouble()
        lastRefillAt = 0L
        lastNoticeAt = 0L
    }
}
