package com.truefacecamera

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LightbulbCircle
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.truefacecamera.ui.theme.TrueFaceCameraTheme
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    private lateinit var cameraExecutor: ExecutorService

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        cameraExecutor = Executors.newSingleThreadExecutor()
        setContent {
            TrueFaceCameraTheme {
                TrueFaceApp(
                    cameraExecutor = cameraExecutor,
                    onSetScreenBrightness = { brightness ->
                        val lp = window.attributes
                        lp.screenBrightness = brightness
                        window.attributes = lp
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
}

@Composable
fun TrueFaceApp(
    cameraExecutor: ExecutorService,
    onSetScreenBrightness: (Float) -> Unit
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (hasCameraPermission) {
        CameraScreen(
            cameraExecutor = cameraExecutor,
            onSetScreenBrightness = onSetScreenBrightness
        )
    } else {
        PermissionScreen(onRequest = { permissionLauncher.launch(Manifest.permission.CAMERA) })
    }
}

@Composable
fun PermissionScreen(onRequest: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.PhotoCamera,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(64.dp)
            )
            Text(
                text = "TrueFace Camera",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "ต้องการสิทธิ์เข้าถึงกล้อง",
                color = Color(0xFFAAAAAA),
                fontSize = 16.sp
            )
            Button(
                onClick = onRequest,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF90CAF9))
            ) {
                Text("อนุญาตใช้กล้อง", color = Color.Black)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CameraScreen(
    cameraExecutor: ExecutorService,
    onSetScreenBrightness: (Float) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    // Camera state
    var isTrueView by remember { mutableStateOf(true) }
    var isComparing by remember { mutableStateOf(false) }
    var zoomLevel by remember { mutableFloatStateOf(1.0f) }
    var showGrid by remember { mutableStateOf(false) }
    var screenLight by remember { mutableStateOf(false) }
    var lastPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var lastPhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showFullPhoto by remember { mutableStateOf(false) }

    // Camera objects
    val imageCapture = remember { ImageCapture.Builder().build() }
    val previewView = remember { PreviewView(context) }
    var cameraControl by remember { mutableStateOf<androidx.camera.core.CameraControl?>(null) }

    // Screen brightness
    LaunchedEffect(screenLight) {
        onSetScreenBrightness(if (screenLight) 1.0f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
    }

    // Setup camera
    LaunchedEffect(Unit) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            previewView.scaleType = PreviewView.ScaleType.FILL_CENTER
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            val cameraSelector = CameraSelector.Builder()
                .requireLensFacing(CameraSelector.LENS_FACING_FRONT)
                .build()
            try {
                cameraProvider.unbindAll()
                val camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner, cameraSelector, preview, imageCapture
                )
                cameraControl = camera.cameraControl
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    // Apply zoom — map slider range 1.0x–3.0x → linear zoom 0f–1f
    LaunchedEffect(zoomLevel, cameraControl) {
        val linearZoom = ((zoomLevel - 1.0f) / (3.0f - 1.0f)).coerceIn(0f, 1f)
        cameraControl?.setLinearZoom(linearZoom)
    }

    // Mirror logic (front camera sensor output is already horizontally flipped by Android):
    // กระจก (isTrueView=false): scaleX = 1f  → keep Android's default mirror = selfie look ✓
    // หน้าจริง (isTrueView=true):  scaleX = -1f → flip back = face as others see you ✓
    // เทียบ (isComparing):          scaleX = 1f  → show natural mirror for comparison ✓
    val scaleX = if (isTrueView && !isComparing) -1f else 1f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Camera preview
        AndroidView(
            factory = { previewView },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { this.scaleX = scaleX }
        )

        // Screen fill light overlay
        if (screenLight) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.15f))
            )
        }

        // Grid overlay
        if (showGrid) {
            GridOverlay()
        }

        // Top controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // True View / Mirror View toggle
                Row(
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    ViewModeButton(
                        text = "หน้าจริง",
                        selected = isTrueView,
                        onClick = { isTrueView = true }
                    )
                    ViewModeButton(
                        text = "กระจก",
                        selected = !isTrueView,
                        onClick = { isTrueView = false }
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Grid toggle
                    IconButton(
                        onClick = { showGrid = !showGrid },
                        modifier = Modifier
                            .background(
                                if (showGrid) Color(0xFF90CAF9).copy(alpha = 0.3f) else Color.Black.copy(alpha = 0.5f),
                                CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = if (showGrid) Icons.Filled.GridOn else Icons.Filled.GridOff,
                            contentDescription = "Grid",
                            tint = if (showGrid) Color(0xFF90CAF9) else Color.White
                        )
                    }

                    // Screen light toggle
                    IconButton(
                        onClick = { screenLight = !screenLight },
                        modifier = Modifier
                            .background(
                                if (screenLight) Color(0xFFFFCC80).copy(alpha = 0.3f) else Color.Black.copy(alpha = 0.5f),
                                CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LightMode,
                            contentDescription = "Fill Light",
                            tint = if (screenLight) Color(0xFFFFCC80) else Color.White
                        )
                    }
                }
            }
        }

        // Zoom controls - middle right
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ZoomButton(
                text = "1.5x",
                selected = zoomLevel >= 1.5f,
                onClick = { zoomLevel = 1.5f }
            )
            ZoomButton(
                text = "1.3x",
                selected = zoomLevel >= 1.3f && zoomLevel < 1.5f,
                onClick = { zoomLevel = 1.3f }
            )
            ZoomButton(
                text = "1.0x",
                selected = zoomLevel < 1.3f,
                onClick = { zoomLevel = 1.0f }
            )
        }

        // Bottom controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Zoom slider
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("1x", color = Color.White, fontSize = 11.sp)
                Slider(
                    value = zoomLevel,
                    onValueChange = { zoomLevel = it },
                    valueRange = 1.0f..3.0f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF90CAF9),
                        activeTrackColor = Color(0xFF90CAF9),
                        inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                    )
                )
                Text("3x", color = Color.White, fontSize = 11.sp)
            }

            // Main bottom row: thumbnail | shutter | hold-to-compare
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Last photo thumbnail
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF333333))
                        .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                        .combinedClickable(onClick = {
                            if (lastPhotoBitmap != null) showFullPhoto = true
                        })
                ) {
                    lastPhotoBitmap?.let { bmp ->
                        androidx.compose.foundation.Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Last photo",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                }

                // Shutter button
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .combinedClickable(
                            onClick = {
                                capturePhoto(
                                    context = context,
                                    imageCapture = imageCapture,
                                    isTrueView = isTrueView,
                                    cameraExecutor = cameraExecutor,
                                    onSaved = { uri, bmp ->
                                        lastPhotoUri = uri
                                        lastPhotoBitmap = bmp
                                    }
                                )
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .border(3.dp, Color.Black, CircleShape)
                    )
                }

                // Hold to compare button
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(
                            if (isComparing) Color(0xFF80CBC4).copy(alpha = 0.4f)
                            else Color.Black.copy(alpha = 0.5f)
                        )
                        .border(
                            1.dp,
                            if (isComparing) Color(0xFF80CBC4) else Color.White.copy(alpha = 0.4f),
                            CircleShape
                        )
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    isComparing = true
                                    tryAwaitRelease()
                                    isComparing = false
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Flip,
                            contentDescription = "Compare",
                            tint = if (isComparing) Color(0xFF80CBC4) else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "เทียบ",
                            color = if (isComparing) Color(0xFF80CBC4) else Color.White,
                            fontSize = 9.sp
                        )
                    }
                }
            }

            // Compare hint
            if (isComparing) {
                Text(
                    text = "กดค้างเพื่อเทียบกับภาพกระจก",
                    color = Color(0xFF80CBC4),
                    fontSize = 11.sp
                )
            }
        }
    }

    // Full photo dialog
    if (showFullPhoto && lastPhotoBitmap != null) {
        Dialog(
            onDismissRequest = { showFullPhoto = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .combinedClickable(onClick = { showFullPhoto = false }),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.foundation.Image(
                    bitmap = lastPhotoBitmap!!.asImageBitmap(),
                    contentDescription = "Full photo",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            }
        }
    }
}

@Composable
fun GridOverlay() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val paint = Color.White.copy(alpha = 0.4f)
        for (i in 1..2) {
            drawLine(
                color = paint,
                start = Offset(w * i / 3f, 0f),
                end = Offset(w * i / 3f, h),
                strokeWidth = 1f
            )
            drawLine(
                color = paint,
                start = Offset(0f, h * i / 3f),
                end = Offset(w, h * i / 3f),
                strokeWidth = 1f
            )
        }
    }
}

@Composable
fun ViewModeButton(text: String, selected: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) Color(0xFF90CAF9) else Color.Transparent,
            contentColor = if (selected) Color.Black else Color.White
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.height(32.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp)
    ) {
        Text(text = text, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
fun ZoomButton(text: String, selected: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) Color(0xFF90CAF9).copy(alpha = 0.2f) else Color.Black.copy(alpha = 0.5f),
            contentColor = if (selected) Color(0xFF90CAF9) else Color.White
        ),
        border = BorderStroke(
            1.dp,
            if (selected) Color(0xFF90CAF9) else Color.White.copy(alpha = 0.4f)
        ),
        shape = CircleShape,
        modifier = Modifier.size(44.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
    ) {
        Text(text = text, fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

fun capturePhoto(
    context: Context,
    imageCapture: ImageCapture,
    isTrueView: Boolean,
    cameraExecutor: ExecutorService,
    onSaved: (Uri, Bitmap) -> Unit
) {
    imageCapture.takePicture(
        cameraExecutor,
        object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val buffer = image.planes[0].buffer
                val bytes = ByteArray(buffer.remaining())
                buffer.get(bytes)
                var bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)

                val rotationDegrees = image.imageInfo.rotationDegrees
                val matrix = Matrix()
                matrix.postRotate(rotationDegrees.toFloat())

                // Front camera raw is mirrored; for TrueView we DON'T flip (matches preview -1f)
                // For Mirror view we flip horizontally to restore mirror look
                if (!isTrueView) {
                    matrix.postScale(-1f, 1f)
                }

                bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                image.close()

                val filename = "TrueFace_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(java.util.Date())}.jpg"
                val contentValues = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/TrueFace")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }

                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)

                uri?.let {
                    resolver.openOutputStream(it)?.use { outputStream ->
                        val compressStream = ByteArrayOutputStream()
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 95, compressStream)
                        outputStream.write(compressStream.toByteArray())
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        contentValues.clear()
                        contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
                        resolver.update(it, contentValues, null, null)
                    }
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        onSaved(it, bitmap)
                    }
                }
            }

            override fun onError(exception: ImageCaptureException) {
                exception.printStackTrace()
            }
        }
    )
}
