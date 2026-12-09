package com.james.plainpage

import android.os.Process
import java.util.concurrent.ForkJoinPool
import java.util.concurrent.ForkJoinWorkerThread
import java.util.concurrent.ThreadFactory

/**
 * Threads for heavy work nobody is watching frame by frame: the page clean-up and the text
 * recognition that run behind the camera, crop and document screens. They run a step below normal
 * priority, so the screen's own threads get a core first when they have a frame to draw; when the
 * screen is idle the work still has every core, so it finishes as fast as before.
 *
 * Android's THREAD_PRIORITY_BACKGROUND (10) was tried for text recognition and measured on a
 * phone: it changed neither which cores the work ran on nor how smoothly the screen drew.
 */
object BackgroundWork {
    const val NICE = 5

    /** Daemon threads named [name] that start at [NICE]. */
    fun threads(name: String) = ThreadFactory { r ->
        Thread({ Process.setThreadPriority(NICE); r.run() }, name).apply { isDaemon = true }
    }

    /** A fork-join pool of [parallelism] worker threads at [NICE]. */
    fun forkJoinPool(parallelism: Int) = ForkJoinPool(
        parallelism,
        { pool ->
            object : ForkJoinWorkerThread(pool) {
                override fun onStart() { super.onStart(); Process.setThreadPriority(NICE) }
            }
        },
        null, false,
    )

    /**
     * Runs [block] with the calling thread at [NICE], then puts its priority back. Threads that
     * ONNX Runtime starts inside [block] (a session's worker threads) keep [NICE].
     */
    inline fun <T> lowered(block: () -> T): T {
        val tid = Process.myTid()
        val before = Process.getThreadPriority(tid)
        Process.setThreadPriority(NICE)
        try { return block() } finally { Process.setThreadPriority(before) }
    }
}
