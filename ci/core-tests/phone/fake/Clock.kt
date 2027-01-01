@file:OptIn(kotlinx.coroutines.InternalCoroutinesApi::class)
package fake

import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Delay
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.Runnable
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.PriorityQueue
import java.util.TimeZone
import kotlin.coroutines.CoroutineContext

/**
 * The time of the pretended phone. Bamboo's own code is copied before it is compiled, and every System.currentTimeMillis(),
 * LocalDate.now() … in the copy asks this clock instead of the computer's. So a whole night passes in a moment.
 */
object Clock {
    @Volatile var ms = 0L
    fun now(): Long = ms
    fun instant(): Instant = Instant.ofEpochMilli(ms)
    fun zoned(z: ZoneId = ZoneId.systemDefault()): ZonedDateTime = instant().atZone(z)
    fun date(z: ZoneId = ZoneId.systemDefault()): LocalDate = zoned(z).toLocalDate()
    fun time(z: ZoneId = ZoneId.systemDefault()): LocalTime = zoned(z).toLocalTime()
    fun dateTime(z: ZoneId = ZoneId.systemDefault()): LocalDateTime = zoned(z).toLocalDateTime()
}

/** Everything that waits for its time: alarms, delayed messages, sleeping coroutines. */
object Queue {
    class Job(val at: Long, val seq: Long, val what: () -> Unit) { @Volatile var off = false }
    private var seq = 0L
    private val q = PriorityQueue<Job>(compareBy<Job> { it.at }.thenBy { it.seq })
    fun post(at: Long, what: () -> Unit): Job = Job(maxOf(at, Clock.ms), seq++, what).also { q.add(it) }
    fun soon(what: () -> Unit) = post(Clock.ms, what)
    fun clear() { q.clear() }

    /** Runs all that is due up to [until], in the order of time; then the clock shows [until]. */
    fun runTo(until: Long) {
        var guard = 0
        while (true) {
            val j = q.peek() ?: break
            if (j.at > until) break
            q.poll()
            if (j.off) continue
            if (j.at > Clock.ms) { Clock.ms = j.at; guard = 0 }
            check(guard++ < 200_000) { "endless loop at ${Clock.dateTime()}" }
            j.what()
        }
        Clock.ms = maxOf(Clock.ms, until)
    }
    fun idle() = runTo(Clock.ms)
}

/** All coroutines of the app run here, one after the other, on the pretended time. */
object PhoneDispatcher : CoroutineDispatcher(), Delay {
    override fun dispatch(context: CoroutineContext, block: Runnable) { Queue.soon { block.run() } }
    override fun scheduleResumeAfterDelay(timeMillis: Long, continuation: CancellableContinuation<Unit>) {
        val j = Queue.post(Clock.ms + timeMillis) { with(continuation) { resumeUndispatched(Unit) } }
        continuation.invokeOnCancellation { j.off = true }
    }
    override fun invokeOnTimeout(timeMillis: Long, block: Runnable, context: CoroutineContext): DisposableHandle {
        val j = Queue.post(Clock.ms + timeMillis) { block.run() }
        return DisposableHandle { j.off = true }
    }
}

fun zone(id: String) { TimeZone.setDefault(TimeZone.getTimeZone(id)) }
