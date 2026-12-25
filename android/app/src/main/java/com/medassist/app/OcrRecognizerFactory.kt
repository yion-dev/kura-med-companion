package com.medassist.app

import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/**
 * Factory for on-device ML Kit label recognizers.
 * Defaults to Latin-only recognition; optionally switches to Chinese + Latin recognition
 * when the user enables Chinese label OCR in Settings -> Display & Accessibility.
 */
object OcrRecognizerFactory {
    fun create(chineseEnabled: Boolean): TextRecognizer = if (chineseEnabled) {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    } else {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
}
