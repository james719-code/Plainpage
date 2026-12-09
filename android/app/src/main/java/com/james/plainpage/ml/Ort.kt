package com.james.plainpage.ml

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.util.Log
import com.james.plainpage.BuildConfig
import java.io.File

/**
 * The single ONNX Runtime environment shared by the corner and OCR models.
 * ONNX Runtime ships a telemetry uploader; it is switched off here. (It could not send anything
 * anyway: the manifest strips the INTERNET permission the library asks for.)
 */
object Ort {
    val env: OrtEnvironment by lazy {
        OrtEnvironment.getEnvironment().also { runCatching { it.setTelemetry(false) } }
    }

    /**
     * Opens the model at [asset]. The first time, ONNX Runtime optimises the graph (fusing layers,
     * picking the CPU's fastest layouts) and the result is saved in ORT format; later launches load
     * that file directly, skipping the protobuf parse and every optimisation pass. The kernels and
     * maths are the same either way, so the outputs are too.
     *
     * The cache lives in no-backup storage: a fully optimised graph can be specific to this CPU, so
     * it must never be restored onto another phone. Its name carries the app and runtime versions
     * and the model's size, so an update never loads a stale file. Any problem with it falls back to
     * the bundled model.
     */
    fun openSession(context: Context, asset: String, threads: Int): OrtSession {
        val name = asset.substringAfterLast('/').substringBeforeLast('.')
        val size = runCatching { context.assets.openFd(asset).use { it.length } }.getOrDefault(0L)
        val dir = File(context.noBackupFilesDir, CACHE_DIR)
        val cached = File(dir, "$name-${BuildConfig.VERSION_CODE}-${BuildConfig.ONNX_VERSION}-$size.ort")
        if (cached.isFile) {
            runCatching {
                return env.createSession(cached.path, options(threads, OrtSession.SessionOptions.OptLevel.NO_OPT).apply {
                    addConfigEntry("session.load_model_format", "ORT")
                })
            }.onFailure { Log.w(TAG, "Cached $name unusable, rebuilding", it); cached.delete() }
        }
        val bytes = context.assets.open(asset).use { it.readBytes() }
        // Clear out files from older versions of this model, then save the optimised graph.
        dir.mkdirs()
        dir.listFiles { f -> f.name.startsWith("$name-") }?.forEach { it.delete() }
        // Unique per call: two engines may open the same model at once (the app and a test).
        val tmp = File(dir, "${cached.name}.${System.nanoTime()}.tmp")
        val session = runCatching {
            env.createSession(bytes, options(threads, OrtSession.SessionOptions.OptLevel.ALL_OPT).apply {
                setOptimizedModelFilePath(tmp.path)
                addConfigEntry("session.save_model_format", "ORT")
            })
        }.getOrElse {
            Log.w(TAG, "Could not save optimised $name", it)
            tmp.delete()
            return env.createSession(bytes, options(threads, OrtSession.SessionOptions.OptLevel.ALL_OPT))
        }
        if (!tmp.renameTo(cached)) tmp.delete()
        return session
    }

    private fun options(threads: Int, level: OrtSession.SessionOptions.OptLevel) =
        OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(threads)
            setOptimizationLevel(level)
        }

    private const val TAG = "Ort"
    private const val CACHE_DIR = "ort-models"
}
