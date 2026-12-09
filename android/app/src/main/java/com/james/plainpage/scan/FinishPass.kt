package com.james.plainpage.scan

import android.graphics.Bitmap
import android.util.Log
import com.james.plainpage.BackgroundWork
import com.james.plainpage.scan.core.FilterType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.ForkJoinPool
import kotlin.math.max

/**
 * The one step between "Keep" and a finished page: filter the flattened page and, for a new or
 * re-cropped page, decide how to straighten it. The two don't depend on each other, so they run
 * side by side and the wait is the longer of the two rather than their sum. The filter is
 * applied before the quarter turns; the filters treat every direction alike, so the order
 * doesn't matter.
 */
object FinishPass {

    /**
     * [page] is the finished image. [flat] is [ScanPipeline.flatten]'s result turned to the final
     * rotation: the input itself when no turn was needed, else a new bitmap (the caller still owns
     * the input). [decision] is null when no straightening was asked for or it failed.
     */
    class Result(val page: Bitmap, val flat: Bitmap, val decision: AutoStraightener.Decision?)

    suspend fun run(
        flat: Bitmap, type: FilterType, skew: Float, bend: List<Float>,
        straightener: AutoStraightener?,
    ): Result {
        if (straightener == null) return Result(ScanPipeline.finish(flat, type, skew, bend), flat, null)
        return coroutineScope {
            val decided = async(Dispatchers.Default) {
                runCatching { straightener.decide(flat) }.onFailure { Log.w(TAG, "Auto-straighten failed", it) }.getOrNull()
            }
            // The filter's row bands go to a pool of their own with a thread per core. On a phone
            // the filter is the longer of the two; once the straighten decision is done, it gets
            // the whole CPU (measured on an 8-core phone: 8 threads beat 3, 4 and 6). Its threads
            // run below normal priority, so the crop screen still draws smoothly meanwhile.
            val filtered = async(Dispatchers.Default) { filterPool.submit<Bitmap> { ScanPipeline.filterCopy(flat, type) }.get() }
            val d = decided.await()
            val f = filtered.await()
            val turns = 90 * (d?.extraTurns ?: 0)
            val turnedFilter = ImageIO.rotate(f, turns)
            if (turnedFilter !== f) f.recycle()
            val page = ScanPipeline.level(turnedFilter, d?.skew ?: skew, d?.bend ?: bend)
            Result(page, ImageIO.rotate(flat, turns), d)
        }
    }

    private const val TAG = "FinishPass"
    @androidx.annotation.VisibleForTesting
    internal var filterPool: ForkJoinPool = BackgroundWork.forkJoinPool(max(1, Runtime.getRuntime().availableProcessors()))
}
