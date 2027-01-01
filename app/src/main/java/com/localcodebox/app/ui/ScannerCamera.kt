package com.localcodebox.app.ui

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

@Composable fun ScannerCamera(modifier: Modifier = Modifier, onResult: (String, String) -> Unit, enhanceContrast: () -> Boolean, onCameraReady: (Camera) -> Unit) {
    val context = LocalContext.current
    val owner = context as? LifecycleOwner
    val view = remember { PreviewView(context) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val callback by rememberUpdatedState(onResult)
    val contrast by rememberUpdatedState(enhanceContrast)
    val cameraReady by rememberUpdatedState(onCameraReady)
    DisposableEffect(owner) {
        val future = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            runCatching {
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                analysis.setAnalyzer(executor, ZxingAnalyzer({ text, format -> callback(text, format) }, { contrast() }))
                if (owner != null) { provider.unbindAll(); val camera = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis); cameraReady(camera) }
            }
        }
        future.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose { runCatching { future.get().unbindAll() }; executor.shutdown() }
    }
    AndroidView(factory = { view }, modifier = modifier)
}
