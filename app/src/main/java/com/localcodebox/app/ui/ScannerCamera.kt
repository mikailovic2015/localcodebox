package com.localcodebox.app.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.localcodebox.app.scanner.ZxingAnalyzer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private tailrec fun Context.lifecycleOwner(): LifecycleOwner? = when (this) {
    is LifecycleOwner -> this
    is ContextWrapper -> baseContext.lifecycleOwner()
    else -> null
}

@Composable fun ScannerCamera(
    modifier: Modifier = Modifier,
    onResult: (String, String) -> Unit,
    enhanceContrast: () -> Boolean,
    onCameraReady: (Camera) -> Unit,
    onCameraError: (String) -> Unit,
    retryKey: Int = 0
) {
    val context = LocalContext.current
    val owner = remember(context) { context.lifecycleOwner() }
    val view = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val callback by rememberUpdatedState(onResult)
    val contrast by rememberUpdatedState(enhanceContrast)
    val cameraReady by rememberUpdatedState(onCameraReady)
    val cameraError by rememberUpdatedState(onCameraError)
    DisposableEffect(owner, view, executor, retryKey) {
        val active = AtomicBoolean(true)
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var previewUseCase: Preview? = null
        var analysisUseCase: ImageAnalysis? = null
        future.addListener({
            if (!active.get()) return@addListener
            try {
                val cameraProvider = future.get()
                val lifecycleOwner = owner ?: error("Не удалось подключить экран к жизненному циклу камеры")
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor, ZxingAnalyzer({ text, format -> callback(text, format) }, { contrast() }))
                cameraProvider.unbindAll()
                val camera = cameraProvider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                provider = cameraProvider
                previewUseCase = preview
                analysisUseCase = analysis
                cameraReady(camera)
            } catch (error: Exception) {
                cameraError(error.localizedMessage?.takeIf(String::isNotBlank) ?: "Камеру не удалось запустить")
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            active.set(false)
            runCatching {
                val preview = previewUseCase
                val analysis = analysisUseCase
                if (preview != null && analysis != null) provider?.unbind(preview, analysis)
            }
            executor.shutdownNow()
        }
    }
    AndroidView(factory = { view }, modifier = modifier)
}
