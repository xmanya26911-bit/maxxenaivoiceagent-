package com.example.core.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.camera.core.ImageProxy
import com.example.core.security.SensitiveDataFilter
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

data class VisionCapturePayload(
    val previewBitmap: Bitmap,
    val base64Jpeg: String,
    val ocrText: String,
)

class VisionAndOcrProcessor(private val context: Context) {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun processUri(uri: Uri): Result<VisionCapturePayload> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = decodeUriBitmap(uri)
            processBitmap(bitmap).getOrThrow()
        }
    }

    suspend fun processImageProxy(imageProxy: ImageProxy): Result<VisionCapturePayload> = withContext(Dispatchers.IO) {
        try {
            val raw = imageProxy.toBitmap()
            val rotation = imageProxy.imageInfo.rotationDegrees
            val oriented = if (rotation != 0) {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            } else {
                raw
            }
            processBitmap(oriented)
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            imageProxy.close()
        }
    }

    suspend fun processBitmap(source: Bitmap): Result<VisionCapturePayload> = withContext(Dispatchers.IO) {
        runCatching {
            val scaled = scaleDown(source, maxDim = 1024)
            val ocrRaw = runMlKitOcr(scaled)
            val ocrSafe = SensitiveDataFilter.redact(ocrRaw.trim())
            val jpegB64 = encodeJpegBase64(scaled, quality = 82)
            VisionCapturePayload(
                previewBitmap = scaled,
                base64Jpeg = jpegB64,
                ocrText = ocrSafe,
            )
        }
    }

    private fun decodeUriBitmap(uri: Uri): Bitmap {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val src = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val maxSide = maxOf(w, h)
                if (maxSide > 1280) {
                    val ratio = 1280f / maxSide.toFloat()
                    decoder.setTargetSize((w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1))
                }
            }
        } else {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: throw IllegalStateException("Unable to decode selected image.")
        }
    }

    private fun scaleDown(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun encodeJpegBase64(bitmap: Bitmap, quality: Int): String {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(50, 95), baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }

    private suspend fun runMlKitOcr(bitmap: Bitmap): String = suspendCancellableCoroutine { cont ->
        runCatching {
            val image = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result.text.orEmpty())
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume("")
                }
        }.onFailure {
            if (cont.isActive) cont.resume("")
        }
    }
}
