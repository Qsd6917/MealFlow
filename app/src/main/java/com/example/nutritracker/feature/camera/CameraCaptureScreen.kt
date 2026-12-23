package com.example.nutritracker.feature.camera

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TextSnippet
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.nutritracker.util.ImageUtils
import com.example.nutritracker.util.LocaleHelper
import com.example.nutritracker.util.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

enum class CameraCaptureMode(val routeKey: String, val labelZh: String, val labelEn: String) {
    FOOD("food", "拍餐食", "Food"),
    BARCODE("barcode", "扫条码", "Barcode"),
    NUTRITION_LABEL("label", "营养表", "Label");

    fun displayLabel(isZh: Boolean): String = if (isZh) labelZh else labelEn

    companion object {
        fun fromRouteKey(key: String?): CameraCaptureMode =
            entries.firstOrNull { it.routeKey.equals(key, ignoreCase = true) } ?: FOOD
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraCaptureScreen(
    onImageSelected: (List<Uri>, String) -> Unit,
    onBack: () -> Unit,
    initialMode: CameraCaptureMode = CameraCaptureMode.FOOD,
    onBarcodeScanned: (String) -> Unit = {},
    onNutritionLabelCaptured: (Uri) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val isZh = com.example.nutritracker.util.LocalIsChinese.current
    var captureMode by rememberSaveable(initialMode) { mutableStateOf(initialMode) }
    var barcodeDelivered by remember { mutableStateOf(false) }
    var decodingGalleryBarcode by remember { mutableStateOf(false) }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var notes by rememberSaveable { mutableStateOf("") }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    val uriListSaver = remember {
        listSaver<List<Uri>, String>(
            save = { list -> list.map { it.toString() } },
            restore = { strings -> strings.map { Uri.parse(it) } }
        )
    }
    var selectedUris by rememberSaveable(stateSaver = uriListSaver) { mutableStateOf(emptyList()) }
    val maxImages = if (captureMode == CameraCaptureMode.NUTRITION_LABEL) 1 else 4
    var croppingUri by remember { mutableStateOf<Uri?>(null) }
    val latestMode by rememberUpdatedState(captureMode)
    val latestOnBarcodeScanned by rememberUpdatedState(onBarcodeScanned)

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 4)
    ) { uris ->
        if (uris.isNotEmpty()) {
            if (captureMode == CameraCaptureMode.NUTRITION_LABEL) {
                selectedUris = listOf(uris.first())
            } else {
                val remainingSpace = 4 - selectedUris.size
                if (remainingSpace <= 0) {
                    errorMessage = LocaleHelper.tr(
                        context,
                        "最多只能选择 4 张图片",
                        "Maximum 4 photos allowed"
                    )
                } else {
                    val added = uris.take(remainingSpace)
                    selectedUris = selectedUris + added
                    if (uris.size > remainingSpace) {
                        errorMessage = LocaleHelper.tr(
                            context,
                            "已达到上限 4 张，仅保留前 $remainingSpace 张",
                            "Limit of 4 reached — kept first $remainingSpace photo(s)"
                        )
                    }
                }
            }
        }
    }

    val barcodeGalleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            decodingGalleryBarcode = true
            scope.launch {
                val code = withContext(Dispatchers.Default) {
                    val bmp = ImageUtils.loadBitmapSafe(context, uri, 1600, 1600)
                    try {
                        bmp?.let { BarcodeDecoder.decodeBitmap(it) }
                    } finally {
                        bmp?.recycle()
                    }
                }
                decodingGalleryBarcode = false
                if (code != null) {
                    barcodeDelivered = true
                    latestOnBarcodeScanned(code)
                } else {
                    errorMessage = LocaleHelper.tr(
                        context,
                        "未在图片中识别出有效的商品条形码",
                        "No valid product barcode found in image"
                    )
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val imageCapture = remember { ImageCapture.Builder().build() }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    LaunchedEffect(hasCameraPermission, captureMode, previewViewRef) {
        val pv = previewViewRef ?: return@LaunchedEffect
        if (!hasCameraPermission) return@LaunchedEffect
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            val cameraProvider = runCatching { cameraProviderFuture.get() }.getOrNull() ?: return@addListener
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = pv.surfaceProvider
            }
            try {
                cameraProvider.unbindAll()
                if (captureMode == CameraCaptureMode.BARCODE) {
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                        try {
                            if (!barcodeDelivered && latestMode == CameraCaptureMode.BARCODE) {
                                val plane = imageProxy.planes.firstOrNull()
                                if (plane != null) {
                                    val buffer = plane.buffer
                                    val bytes = ByteArray(buffer.remaining())
                                    buffer.get(bytes)
                                    val code = BarcodeDecoder.decodeYuvPlane(
                                        yBytes = bytes,
                                        width = imageProxy.width,
                                        height = imageProxy.height,
                                        rotationDegrees = imageProxy.imageInfo.rotationDegrees
                                    )
                                    if (code != null && !barcodeDelivered) {
                                        barcodeDelivered = true
                                        ContextCompat.getMainExecutor(context).execute {
                                            latestOnBarcodeScanned(code)
                                        }
                                    }
                                }
                            }
                        } catch (_: Exception) {
                        } finally {
                            imageProxy.close()
                        }
                    }
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis
                    )
                } else {
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageCapture
                    )
                }
            } catch (_: Exception) {
            }
        }, ContextCompat.getMainExecutor(context))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when (captureMode) {
                            CameraCaptureMode.FOOD -> tr("拍照识别食物", "Scan Food")
                            CameraCaptureMode.BARCODE -> tr("扫商品条形码", "Scan Barcode")
                            CameraCaptureMode.NUTRITION_LABEL -> tr("拍营养成分表", "Nutrition Label")
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        ImageUtils.cleanupTempFiles(context, selectedUris)
                        onBack()
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = tr("返回", "Back"),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (hasCameraPermission) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).also { previewView ->
                            previewViewRef = previewView
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Filled.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = tr("需要相机权限", "Camera Permission Required"),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = tr(
                                "请授予相机权限以拍照识别，也可直接点击下方相册按钮选图",
                                "Grant camera access to take food photos, or choose photos from your gallery below"
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            FilledTonalButton(onClick = {
                                permissionLauncher.launch(Manifest.permission.CAMERA)
                            }) {
                                Text(tr("授予权限", "Grant Access"))
                            }
                            OutlinedButton(onClick = {
                                val intent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                )
                                runCatching { context.startActivity(intent) }
                            }) {
                                Text(tr("系统设置", "Settings"))
                            }
                        }
                    }
                }
            }

            // Mode switcher strip
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            ) {
                CameraCaptureMode.entries.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = captureMode == mode,
                        onClick = {
                            if (captureMode != mode) {
                                errorMessage = null
                                barcodeDelivered = false
                                if (mode == CameraCaptureMode.NUTRITION_LABEL && selectedUris.size > 1) {
                                    val kept = selectedUris.first()
                                    ImageUtils.cleanupTempFiles(context, selectedUris.drop(1))
                                    selectedUris = listOf(kept)
                                }
                                captureMode = mode
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = CameraCaptureMode.entries.size)
                    ) {
                        Text(mode.displayLabel(isZh), maxLines = 1, softWrap = false)
                    }
                }
            }

            if (captureMode == CameraCaptureMode.BARCODE && hasCameraPermission) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth(0.78f)
                        .height(140.dp)
                        .border(
                            width = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(16.dp)
                        )
                )
            }

            errorMessage?.let { msg ->
                Snackbar(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(16.dp),
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    action = {
                        TextButton(onClick = { errorMessage = null }) {
                            Text(tr("关闭", "Dismiss"), color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                ) {
                    Text(text = msg, style = MaterialTheme.typography.bodyMedium)
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (captureMode == CameraCaptureMode.BARCODE) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f)
                    ) {
                        Text(
                            text = if (decodingGalleryBarcode) tr("正在识别条码...", "Decoding barcode...")
                            else tr("将商品条形码对准框内自动识别", "Align product barcode inside the frame"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    FilledTonalButton(
                        enabled = !decodingGalleryBarcode,
                        onClick = {
                            barcodeGalleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("从相册识别条码", "Scan from Gallery"))
                    }
                } else {
                    if (captureMode == CameraCaptureMode.FOOD) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .height(52.dp)
                                .clip(MaterialTheme.shapes.extraLarge)
                                .background(
                                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
                                )
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.TextSnippet,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                            Spacer(Modifier.width(12.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (notes.isEmpty()) {
                                    Text(
                                        text = tr("描述做法、分量、食材等...", "Add notes: preparation, portions, ingredients..."),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                        maxLines = 1
                                    )
                                }
                                BasicTextField(
                                    value = notes,
                                    onValueChange = { notes = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (notes.isNotEmpty()) {
                                IconButton(
                                    onClick = { notes = "" },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = tr("清除", "Clear"),
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                    )
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f)
                        ) {
                            Text(
                                text = tr("拍清包装营养成分表，支持点击缩略图裁剪", "Capture the nutrition label clearly"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (selectedUris.isNotEmpty()) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            items(selectedUris.size) { index ->
                                val uri = selectedUris[index]
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .padding(4.dp)
                                ) {
                                    AsyncImage(
                                        model = uri,
                                        contentDescription = tr(
                                            "已选图片 ${index + 1}，点击裁剪",
                                            "Photo ${index + 1}, tap to crop"
                                        ),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(MaterialTheme.shapes.small)
                                            .clickable { croppingUri = uri }
                                    )
                                    IconButton(
                                        onClick = {
                                            ImageUtils.cleanupTempFiles(context, listOf(uri))
                                            selectedUris = selectedUris.filterIndexed { i, _ -> i != index }
                                        },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(20.dp)
                                            .padding(2.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = tr("移除", "Remove"),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(32.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selectedUris.isNotEmpty()) {
                            FloatingActionButton(
                                onClick = {
                                    if (captureMode == CameraCaptureMode.NUTRITION_LABEL) {
                                        onNutritionLabelCaptured(selectedUris.first())
                                    } else {
                                        onImageSelected(selectedUris, notes.trim())
                                    }
                                },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = tr("完成", "Done"))
                                    Text(
                                        if (captureMode == CameraCaptureMode.NUTRITION_LABEL) tr("识别营养表", "Parse Label")
                                        else tr("完成 (${selectedUris.size})", "Done (${selectedUris.size})"),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        FloatingActionButton(
                            onClick = {
                                if (captureMode == CameraCaptureMode.FOOD && selectedUris.size >= maxImages) {
                                    errorMessage = LocaleHelper.tr(
                                        context,
                                        "最多只能选择 $maxImages 张图片",
                                        "Maximum $maxImages photos allowed"
                                    )
                                } else {
                                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                            },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ) {
                            Icon(
                                Icons.Filled.PhotoLibrary,
                                contentDescription = tr("从相册选择", "Choose from gallery"),
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        LargeFloatingActionButton(
                            onClick = {
                                if (!hasCameraPermission) {
                                    permissionLauncher.launch(Manifest.permission.CAMERA)
                                    return@LargeFloatingActionButton
                                }
                                if (captureMode == CameraCaptureMode.FOOD && selectedUris.size >= maxImages) {
                                    errorMessage = LocaleHelper.tr(
                                        context,
                                        "最多只能选择 $maxImages 张图片",
                                        "Maximum $maxImages photos allowed"
                                    )
                                    return@LargeFloatingActionButton
                                }
                                val photoFile = File(context.cacheDir, "food_${System.currentTimeMillis()}.jpg")
                                val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()
                                imageCapture.takePicture(
                                    outputOptions,
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                            val newUri = Uri.fromFile(photoFile)
                                            selectedUris = if (captureMode == CameraCaptureMode.NUTRITION_LABEL) {
                                                ImageUtils.cleanupTempFiles(context, selectedUris)
                                                listOf(newUri)
                                            } else {
                                                selectedUris + newUri
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            errorMessage = LocaleHelper.tr(
                                                context,
                                                "拍照失败: ${exception.message}",
                                                "Capture failed: ${exception.message}"
                                            )
                                        }
                                    }
                                )
                            },
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ) {
                            Icon(
                                Icons.Filled.CameraAlt,
                                contentDescription = tr("拍照", "Capture"),
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    var lastCroppingUri by remember { mutableStateOf<Uri?>(null) }
    LaunchedEffect(croppingUri) {
        if (croppingUri != null) lastCroppingUri = croppingUri
    }

    AnimatedVisibility(
        visible = croppingUri != null,
        enter = slideInVertically(initialOffsetY = { it }),
        exit = slideOutVertically(targetOffsetY = { it })
    ) {
        lastCroppingUri?.let { uri ->
            ImageCropScreen(
                imageUri = uri,
                onCropDone = { croppedUri ->
                    val idx = selectedUris.indexOf(uri)
                    if (idx >= 0) {
                        ImageUtils.cleanupTempFiles(context, listOf(uri))
                        selectedUris = selectedUris.toMutableList().apply { set(idx, croppedUri) }
                    }
                    croppingUri = null
                },
                onBack = { croppingUri = null }
            )
        }
    }
}
