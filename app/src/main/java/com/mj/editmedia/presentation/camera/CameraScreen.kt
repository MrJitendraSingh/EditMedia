package com.mj.editmedia.presentation.camera

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresPermission
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mj.editmedia.R
import com.mj.editmedia.core.Const
import com.mj.editmedia.core.theme.CapTextButton
import com.mj.editmedia.core.theme.TransBlack
import com.mj.editmedia.core.theme.White
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

@Composable
fun CameraScreen(
    modifier: Modifier = Modifier,
    onImageSaved: (uriString: String) -> Unit = {},
    onError: (Throwable) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO
        )
    } else {
        arrayOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
        )
    }

    // permission launcher
    var hasCameraPermission by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.all { it.value }
        if (allGranted) {
            // All permissions granted ✅
            hasCameraPermission = true
        } else {
            // Show rationale or error ❌
        }
    }

    LaunchedEffect(Unit) {
        launcher.launch(permissions)
    }

    if (!hasCameraPermission) {
        // brief UI to request permission
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Button(onClick = {  launcher.launch(permissions) }) {
                Text("Grant Camera Permission")
            }
        }
        return
    }

    // CameraX state
    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }
    var previewView: PreviewView? by remember { mutableStateOf(null) }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    var imageCapture: ImageCapture? by remember { mutableStateOf(null) }

    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var isFlashAvailable by remember { mutableStateOf(false) }

    // Compose UI
    Box(modifier = modifier.fillMaxSize()) {
        // PreviewView (CameraX)
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }.also { pv -> previewView = pv }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Overlays: top controls and bottom shutter
        Column(
            modifier = Modifier
                .fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top row: flash + switch camera
            Row(
                modifier = Modifier
                    .background(TransBlack)
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        // toggle flash
                        flashMode = when (flashMode) {
                            ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_ON
                            ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_AUTO
                            else -> ImageCapture.FLASH_MODE_OFF
                        }
                        imageCapture?.flashMode = flashMode
                    },
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = White
                    ),
                    enabled = isFlashAvailable
                ) {
                    when (flashMode) {
                        ImageCapture.FLASH_MODE_ON -> Icon(painter = painterResource(R.drawable.ic_flash_on_icon), contentDescription = "Flash On")
                        ImageCapture.FLASH_MODE_AUTO -> Icon(painter = painterResource(R.drawable.ic_flash_auto_icon), contentDescription = "Flash Auto")
                        else -> Icon(painter = painterResource(R.drawable.ic_flash_off_icon), contentDescription = "Flash Off")
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(
                    onClick = {
                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                            CameraSelector.LENS_FACING_FRONT
                        else
                            CameraSelector.LENS_FACING_BACK
                    },
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = White
                    ),
                ) {
                    Icon(painter = painterResource(R.drawable.ic_flip_camera_icon), contentDescription = "Switch Camera")
                }
            }

            // Bottom row: shutter
            Column(
                modifier = Modifier
                    .background(TransBlack)
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {

                Row(
                    modifier = Modifier
                        .padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CapTextButton(
                        text = Const.IMAGE
                    ){

                    }
                    CapTextButton(
                        text = Const.VIDEO
                    ){

                    }
                }

                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                        .clickable {
                            takePhoto(
                                context = context,
                                imageCapture = imageCapture,
                                executor = cameraExecutor,
                                onImageSaved = onImageSaved,
                                onError = onError
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(MaterialTheme.colorScheme.background, CircleShape)
                    )
                }
            }
        }
    }

    // Bind CameraX when PreviewView available or lensFacing/flash change
    LaunchedEffect(previewView, lensFacing, flashMode) {
        val provider = cameraProviderFuture.get()
        provider.unbindAll()

        val cameraSelector = CameraSelector.Builder()
            .requireLensFacing(lensFacing)
            .build()

        // Preview
        val preview = Preview.Builder().build()
        preview.surfaceProvider = previewView?.surfaceProvider

        // ImageCapture
        val ic = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setFlashMode(flashMode)
            .build()
        imageCapture = ic

        try {
            val camera = provider.bindToLifecycle(
                lifecycleOwner,
                cameraSelector,
                preview,
                ic
            )
            // flash availability depends on actual camera
            isFlashAvailable = camera.cameraInfo.hasFlashUnit()
        } catch (exc: Exception) {
            Log.e("CameraScreen", "Failed to bind camera use cases", exc)
            onError(exc)
            Toast.makeText(context, "Camera initialization failed: ${exc.message}", Toast.LENGTH_SHORT).show()
        }
    }

    // Clean up executor when composable leaves
    DisposableEffect(Unit) {
        onDispose {
            cameraExecutor.shutdown()
        }
    }
}




/**
 * Starts a video recording and saves it in MediaStore.
 */
@RequiresPermission(Manifest.permission.RECORD_AUDIO)
private fun startVideoRecording(
    context: Context,
    videoCapture: VideoCapture<Recorder>?,
    executor: ExecutorService
): Recording? {
    val vc = videoCapture ?: return null

    val name = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
        .format(System.currentTimeMillis())
    val contentValues = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, "VID_$name.mp4")
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/CameraX-Compose")
    }

    val mediaStoreOutput = MediaStoreOutputOptions.Builder(
        context.contentResolver,
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    ).setContentValues(contentValues).build()

    val currentRecording = vc.output
        .prepareRecording(context, mediaStoreOutput)
        .withAudioEnabled()
        .start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    Toast.makeText(context, "Recording started", Toast.LENGTH_SHORT).show()
                }

                is VideoRecordEvent.Finalize -> {
                    if (!event.hasError()) {
                        Toast.makeText(context, "Video saved!", Toast.LENGTH_SHORT).show()
                    } else {
                        Log.e("CameraScreen", "Video capture failed: ${event.error}")
                    }
                }
            }
        }
    return currentRecording
}


/**
 * Helper to take a photo and save to MediaStore (returns uri string)
 */
private fun takePhoto(
    context: Context,
    imageCapture: ImageCapture?,
    executor: ExecutorService,
    onImageSaved: (uriString: String) -> Unit,
    onError: (Throwable) -> Unit
) {
    val ic = imageCapture ?: run {
        onError(IllegalStateException("ImageCapture not initialized"))
        return
    }

    val filename = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
        .format(System.currentTimeMillis()) + ".jpg"

    val contentValues = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, filename)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/CameraX-Compose")
    }

    val resolver = context.contentResolver
    val outputOptions = ImageCapture.OutputFileOptions
        .Builder(resolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
        .build()

    ic.takePicture(outputOptions, executor, object : ImageCapture.OnImageSavedCallback {
        override fun onImageSaved(output: ImageCapture.OutputFileResults) {
            val savedUri = output.savedUri?.toString() ?: ""
            // Switch to main thread to call Compose callbacks / Toast
            withContextMain {
                onImageSaved(savedUri)
                Toast.makeText(context, "Photo saved", Toast.LENGTH_SHORT).show()
            }
        }

        override fun onError(exception: ImageCaptureException) {
            withContextMain {
                onError(exception)
                Toast.makeText(context, "Save failed: ${exception.message}", Toast.LENGTH_SHORT).show()
            }
        }
    })
}

// small helper to post to main thread from non-suspend code
@OptIn(DelicateCoroutinesApi::class)
private fun withContextMain(block: suspend () -> Unit) {
    // Use a single Main dispatcher via CoroutineScope — keep simple, no return value
    kotlinx.coroutines.GlobalScope.launch(Dispatchers.Main) {
        block()
    }
}
