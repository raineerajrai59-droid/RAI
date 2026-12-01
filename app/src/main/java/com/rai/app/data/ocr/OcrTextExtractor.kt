package com.rai.app.data.ocr

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * On-device OCR powered by Google ML Kit Text Recognition.
 * Images and sampled video frames stay strictly on-device and are never transmitted automatically.
 */
class OcrTextExtractor(private val context: Context) {

    suspend fun extractText(imageUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        val inputImage = runCatching {
            InputImage.fromFilePath(context, imageUri)
        }.getOrElse { err ->
            return@withContext Result.failure(
                IllegalStateException("Could not load selected image: ${err.message ?: "unsupported format"}")
            )
        }
        processInputImage(inputImage)
    }

    suspend fun extractTextFromBitmap(bitmap: Bitmap): Result<String> = withContext(Dispatchers.IO) {
        val inputImage = runCatching {
            InputImage.fromBitmap(bitmap, 0)
        }.getOrElse { err ->
            return@withContext Result.failure(
                IllegalStateException("Could not prepare frame for OCR: ${err.message ?: "invalid bitmap"}")
            )
        }
        processInputImage(inputImage)
    }

    private suspend fun processInputImage(inputImage: InputImage): Result<String> {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation {
                runCatching { recognizer.close() }
            }
            recognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    val text = visionText.text.trim()
                    runCatching { recognizer.close() }
                    if (text.isEmpty()) {
                        continuation.resume(
                            Result.failure(IllegalStateException("No readable text was found in this image."))
                        )
                    } else {
                        continuation.resume(Result.success(text))
                    }
                }
                .addOnFailureListener { exception ->
                    runCatching { recognizer.close() }
                    continuation.resume(
                        Result.failure(
                            IllegalStateException(
                                "On-device OCR failed: ${exception.message ?: "unable to recognize text"}"
                            )
                        )
                    )
                }
        }
    }
}
