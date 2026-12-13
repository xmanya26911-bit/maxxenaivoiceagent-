package com.example.features.vision

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.vision.VisionAndOcrProcessor
import com.example.core.vision.VisionCapturePayload
import com.example.features.common.HudCard
import com.example.features.common.HudSectionHeader
import com.example.features.common.HudStatusChip
import com.example.features.common.HudTopBar
import com.example.ui.theme.HudBorder
import com.example.ui.theme.HudBorderBright
import com.example.ui.theme.PureBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SilverAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

@Composable
fun VisionScreen(
    visionEnabled: Boolean,
    onBack: () -> Unit,
    onSubmitVisionQuery: (base64Jpeg: String, ocrText: String, question: String) -> Unit,
    onReadOcrAloud: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val processor = remember(context) { VisionAndOcrProcessor(context.applicationContext) }

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var isProcessing by remember { mutableStateOf(false) }
    var captureError by remember { mutableStateOf<String?>(null) }
    var capturedPayload by remember { mutableStateOf<VisionCapturePayload?>(null) }
    var questionText by remember { mutableStateOf("") }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose {
            cameraExecutor.shutdown()
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPerm = granted
        if (!granted) {
            captureError = "Camera permission denied. You can still pick any photo via Android Photo Picker below."
        } else {
            captureError = null
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            isProcessing = true
            captureError = null
            scope.launch {
                processor.processUri(uri).fold(
                    onSuccess = { payload ->
                        capturedPayload = payload
                        isProcessing = false
                    },
                    onFailure = { err ->
                        captureError = err.message ?: "Unable to read picked image."
                        isProcessing = false
                    },
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .navigationBarsPadding()
            .imePadding(),
    ) {
        HudTopBar(
            title = "Vision & OCR",
            subtitle = if (visionEnabled) "CameraX + Photo Picker + ML Kit OCR" else "ML Kit OCR Active (Enable Vision in AI Config for pixels)",
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .widthIn(max = 660.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!captureError.isNullOrBlank()) {
                HudCard(borderColor = PureWhite) {
                    Text(
                        text = captureError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = PureWhite,
                    )
                }
            }

            if (capturedPayload == null) {
                HudCard(borderColor = HudBorderBright) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HudSectionHeader("Live Camera Capture", modifier = Modifier.weight(1f))
                        if (hasCameraPerm) {
                            IconButton(
                                onClick = {
                                    lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                        CameraSelector.LENS_FACING_FRONT
                                    } else {
                                        CameraSelector.LENS_FACING_BACK
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("vision_flip_camera_button"),
                            ) {
                                Icon(Icons.Default.FlipCameraAndroid, contentDescription = "Flip camera", tint = PureWhite)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    if (hasCameraPerm) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(PureBlack),
                            contentAlignment = Alignment.Center,
                        ) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    PreviewView(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                        )
                                        scaleType = PreviewView.ScaleType.FILL_CENTER
                                    }
                                },
                                update = { previewView ->
                                    val future = ProcessCameraProvider.getInstance(context)
                                    future.addListener(
                                        {
                                            runCatching {
                                                val provider = future.get()
                                                val preview = Preview.Builder().build().also {
                                                    it.surfaceProvider = previewView.surfaceProvider
                                                }
                                                val selector = CameraSelector.Builder()
                                                    .requireLensFacing(lensFacing)
                                                    .build()
                                                provider.unbindAll()
                                                provider.bindToLifecycle(
                                                    lifecycleOwner,
                                                    selector,
                                                    preview,
                                                    imageCapture,
                                                )
                                            }.onFailure { err ->
                                                captureError = "Camera preview unavailable: ${err.message}"
                                            }
                                        },
                                        ContextCompat.getMainExecutor(context),
                                    )
                                },
                            )
                            if (isProcessing) {
                                CircularProgressIndicator(color = PureWhite)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                isProcessing = true
                                captureError = null
                                imageCapture.takePicture(
                                    cameraExecutor,
                                    object : ImageCapture.OnImageCapturedCallback() {
                                        override fun onCaptureSuccess(image: ImageProxy) {
                                            scope.launch {
                                                processor.processImageProxy(image).fold(
                                                    onSuccess = { payload ->
                                                        capturedPayload = payload
                                                        isProcessing = false
                                                    },
                                                    onFailure = { err ->
                                                        captureError = err.message ?: "Failed to process frame."
                                                        isProcessing = false
                                                    },
                                                )
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            captureError = exception.message ?: "Camera capture failed."
                                            isProcessing = false
                                        }
                                    },
                                )
                            },
                            enabled = !isProcessing,
                            colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = PureBlack),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("vision_snap_button"),
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isProcessing) "Processing Frame..." else "Snap & Scan OCR", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Text(
                            text = "Grant Camera permission to snap photos and extract on-device OCR text in real time.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { cameraPermLauncher.launch(Manifest.permission.CAMERA) },
                            colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = PureBlack),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("vision_grant_camera_button"),
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Enable Camera Vision", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                HudCard(borderColor = HudBorder) {
                    HudSectionHeader("Zero-Permission Photo Picker")
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Analyze any screenshot, receipt, note, or photo safely via Android Photo Picker — no storage permission needed.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        border = BorderStroke(1.dp, HudBorderBright),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("vision_pick_photo_button"),
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = PureWhite)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Pick Photo / Screenshot", color = PureWhite, fontWeight = FontWeight.SemiBold)
                    }
                }
            } else {
                val payload = capturedPayload!!
                HudCard(borderColor = HudBorderBright) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HudSectionHeader("Captured Frame", modifier = Modifier.weight(1f))
                        OutlinedButton(
                            onClick = {
                                capturedPayload = null
                                statusNotice = null
                            },
                            border = BorderStroke(1.dp, HudBorderBright),
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retake", color = PureWhite)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Image(
                        bitmap = payload.previewBitmap.asImageBitmap(),
                        contentDescription = "Captured preview frame",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(PureBlack),
                    )
                }

                HudCard(borderColor = HudBorderBright) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HudSectionHeader("On-Device ML Kit OCR", modifier = Modifier.weight(1f))
                        HudStatusChip(
                            label = if (payload.ocrText.isNotBlank()) "TEXT DETECTED" else "NO TEXT",
                            accent = if (payload.ocrText.isNotBlank()) PureWhite else TextMuted,
                            inverted = payload.ocrText.isNotBlank(),
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = payload.ocrText.ifBlank { "No printed text detected in frame. You can still ask MAXXEN Vision AI about the image." },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (payload.ocrText.isNotBlank()) TextPrimary else TextSecondary,
                    )
                    if (payload.ocrText.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("MAXXEN OCR", payload.ocrText))
                                    statusNotice = "OCR text copied to clipboard."
                                },
                                border = BorderStroke(1.dp, HudBorderBright),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy", color = PureWhite)
                            }
                            OutlinedButton(
                                onClick = { onReadOcrAloud(payload.ocrText) },
                                border = BorderStroke(1.dp, HudBorderBright),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Read Aloud", color = PureWhite)
                            }
                        }
                        if (!statusNotice.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(statusNotice.orEmpty(), style = MaterialTheme.typography.labelMedium, color = SilverAccent)
                        }
                    }
                }

                HudCard(borderColor = HudBorderBright) {
                    HudSectionHeader("Ask MAXXEN About This Image")
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = questionText,
                        onValueChange = { questionText = it },
                        placeholder = { Text("e.g., Summarize this receipt or translate this sign...", color = TextMuted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PureWhite,
                            unfocusedBorderColor = HudBorderBright,
                            focusedTextColor = PureWhite,
                            unfocusedTextColor = PureWhite,
                            cursorColor = PureWhite,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vision_question_input"),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            val prompt = questionText.trim().ifBlank {
                                "Explain what is visible in this photo and summarize any extracted text concisely."
                            }
                            onSubmitVisionQuery(payload.base64Jpeg, payload.ocrText, prompt)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = PureBlack),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("vision_ask_ai_button"),
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Analyze with MAXXEN AI", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
