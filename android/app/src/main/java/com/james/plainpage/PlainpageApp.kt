package com.james.plainpage

import android.app.Application
import androidx.camera.lifecycle.ProcessCameraProvider
import com.james.plainpage.data.DocumentRepository
import com.james.plainpage.data.SettingsStore
import com.james.plainpage.export.Exporter
import com.james.plainpage.ocr.OcrEngine
import com.james.plainpage.scan.DocumentDetector
import com.james.plainpage.ui.components.Messages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/** App-wide singletons. Small enough that a DI framework would cost more than it saves. */
class AppContainer(private val app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings = SettingsStore(app)
    val detector = DocumentDetector(app)
    val ocr = OcrEngine(app)
    val repository = DocumentRepository(app, scope, ocr) { settings.state.value.autoStraighten }
    val exporter = Exporter(app, repository)
    /** App-wide message bar (replaces Toasts); outlives screens so results still show. */
    val messages = Messages()

    private val warmed = AtomicBoolean(false)

    /**
     * Gets everything a scan needs ready in the background, all at once: the camera service
     * (so the camera screen opens without CameraX's start-up pause), the corner model and both
     * text models (the text models decide which way up a page goes, so the first scan needs them
     * as much as the corner model). Called once the first screen has been drawn, so it never
     * delays launch. Safe to call again.
     */
    fun warmUp() {
        if (!warmed.compareAndSet(false, true)) return
        scope.launch { runCatching { ProcessCameraProvider.getInstance(app) } }
        scope.launch { detector.warmUp() }
        scope.launch { ocr.warmUp() }
    }
}

class PlainpageApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.scope.launch { container.repository.load() }
    }
}
