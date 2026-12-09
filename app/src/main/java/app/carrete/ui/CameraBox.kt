package app.carrete.ui

import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Vista previa de la cámara trasera con CameraX.
 * [configure] permite añadir opciones Camera2 al Preview (p. ej. el callback del fotómetro).
 */
@Composable
fun CameraBox(
    modifier: Modifier = Modifier,
    extraUseCase: UseCase? = null,
    configure: (Preview.Builder) -> Unit = {},
    onReady: (Camera, PreviewView) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val ready by rememberUpdatedState(onReady)
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    DisposableEffect(owner, extraUseCase) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var cases: Array<UseCase> = emptyArray()
        future.addListener({
            runCatching {
                val p = future.get()
                provider = p
                val b = Preview.Builder()
                configure(b)
                val preview = b.build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                cases = listOfNotNull(preview, extraUseCase).toTypedArray()
                val cam = p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, *cases)
                ready(cam, previewView)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose { runCatching { provider?.unbind(*cases) } }
    }
    // recortar: con FILL_CENTER la imagen es mayor que la vista y se salía del visor
    AndroidView(factory = { previewView.apply { clipToOutline = true; clipChildren = true } }, modifier = modifier.clipToBounds())
}
