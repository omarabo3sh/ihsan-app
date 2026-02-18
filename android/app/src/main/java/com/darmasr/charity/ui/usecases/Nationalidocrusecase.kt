package com.darmasr.charity.ui.usecases

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.net.Uri
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.googlecode.tesseract.android.TessBaseAPI
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import kotlin.coroutines.resume

/**
 * OCR Use Case for extracting data from Egyptian National ID cards
 *
 * PRACTICAL APPROACH:
 * - Name extraction: Uses Tesseract (better for Arabic)
 * - ID number: OCR is unreliable due to holographic overlay - prioritize manual entry
 * - Shows confidence level so UI can prompt for manual correction
 *
 * Egyptian National ID format:
 * - 14 digits: [Century][YYMMDD][Governorate][Sequence][Gender][Check]
 * - Century: 2=1900s, 3=2000s
 */
class NationalIdOcrUseCase @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "NationalIdOCR"
        private const val TESSDATA_PATH = "tessdata"
        private const val ARABIC_LANG = "ara"
        private const val ENGLISH_LANG = "eng"

        // Egyptian National ID validation
        private val NATIONAL_ID_REGEX = Regex("[23]\\d{13}")

        // Arabic numerals to Western
        private val ARABIC_TO_WESTERN_NUMERALS = mapOf(
            '٠' to '0', '۰' to '0',
            '١' to '1', '۱' to '1',
            '٢' to '2', '۲' to '2',
            '٣' to '3', '۳' to '3',
            '٤' to '4', '۴' to '4',
            '٥' to '5', '۵' to '5',
            '٦' to '6', '۶' to '6',
            '٧' to '7', '۷' to '7',
            '٨' to '8', '۸' to '8',
            '٩' to '9', '۹' to '9'
        )

        // ID card header words
        private val ID_CARD_HEADER_WORDS = setOf(
            "بطاقة", "تحقيق", "الشخصية", "جمهورية", "مصر", "العربية"
        )

        // Non-name words to filter out
        private val NON_NAME_WORDS = setOf(
            // Card labels
            "جمهورية", "مصر", "العربية", "بطاقة", "تحقيق", "الشخصية",
            "الرقم", "القومي", "تاريخ", "الميلاد", "محافظة", "عنوان",
            "الجنس", "ذكر", "أنثى", "الديانة", "مسلم", "مسيحي",
            "الحالة", "الاجتماعية", "متزوج", "أعزب", "المهنة",
            "الاسم", "اسم", "الأب", "العائلة", "اللقب",
            // Egyptian cities/governorates
            "العرب", "بورسعيد", "بَورسعيد", "القاهرة", "الجيزة", "الإسكندرية",
            "الاسكندرية", "المنصورة", "طنطا", "الزقازيق", "دمياط", "السويس",
            "الإسماعيلية", "أسوان", "الأقصر", "سوهاج", "قنا", "المنيا",
            "بنها", "شبين", "الفيوم", "أسيوط", "البحيرة",
            // Street/address words
            "طولون", "طؤلون", "وهارون", "شارع", "ميدان", "حي", "قسم"
        )
    }

    private var tessBaseAPI: TessBaseAPI? = null
    private var isTesseractInitialized = false
    private var textRecognizer: TextRecognizer? = null

    /**
     * Main extraction method
     */
    suspend fun extractFromImage(imageUri: Uri): ExtractedIdData? {
        return withContext(Dispatchers.IO) {
            try {
                Log.d(TAG, "🔍 Starting OCR extraction from: $imageUri")

                val bitmap = loadBitmap(imageUri)
                if (bitmap == null) {
                    Log.e(TAG, "❌ Failed to load bitmap")
                    return@withContext null
                }

                val result = extractData(bitmap)
                bitmap.recycle()
                result

            } catch (e: Exception) {
                Log.e(TAG, "❌ OCR extraction failed", e)
                null
            }
        }
    }

    /**
     * Extract from Bitmap directly
     */
    suspend fun extractFromBitmap(bitmap: Bitmap): ExtractedIdData? {
        return withContext(Dispatchers.IO) {
            try {
                extractData(bitmap)
            } catch (e: Exception) {
                Log.e(TAG, "❌ OCR extraction from bitmap failed", e)
                null
            }
        }
    }

    /**
     * Main extraction logic
     *
     * SPEED: ML Kit first (~0.5s), Tesseract only if name missing (~1s)
     * ACCURACY: Name combines 2 lines, ID reverses RTL Arabic
     */
    private suspend fun extractData(bitmap: Bitmap): ExtractedIdData? {
        var bestName: String? = null
        var bestNameConfidence = 0
        var nationalId: String? = null
        var idConfidence = 0
        val rawTextBuilder = StringBuilder()

        // === STEP 1: ML Kit FIRST (fast + good for digits) ===
        Log.d(TAG, "📸 Step 1: ML Kit (fast)")
        try {
            initMLKit()
            val mlResult = recognizeWithMLKit(bitmap)
            Log.d(TAG, "📝 ML Kit:\n$mlResult")
            rawTextBuilder.append("=== ML Kit ===\n$mlResult\n\n")

            val mlId = extractNationalId(mlResult)
            if (mlId != null) {
                nationalId = mlId
                idConfidence = calculateIdConfidence(mlId, mlResult)
                Log.d(TAG, "🔢 ML Kit ID: $mlId ($idConfidence%)")
            }

            val (mlName, mlScore) = extractName(mlResult)
            if (mlName != null && mlScore > bestNameConfidence) {
                bestName = mlName
                bestNameConfidence = mlScore
                Log.d(TAG, "👤 ML Kit name: '$mlName' ($mlScore)")
            }
        } catch (e: Exception) {
            Log.e(TAG, "ML Kit failed", e)
        }

        // === STEP 2: Tesseract ONLY if name missing (better for Arabic text) ===
        if (bestName == null || bestNameConfidence < 8) {
            Log.d(TAG, "📸 Step 2: Tesseract (Arabic name)")
            if (initTesseract()) {
                try {
                    val preprocessed = preprocessForArabic(bitmap)
                    tessBaseAPI?.setImage(preprocessed)
                    val tessResult = tessBaseAPI?.utF8Text ?: ""
                    if (preprocessed != bitmap) preprocessed.recycle()

                    Log.d(TAG, "📝 Tesseract:\n$tessResult")
                    rawTextBuilder.append("=== Tesseract ===\n$tessResult\n\n")

                    val (name, nameScore) = extractName(tessResult)
                    if (name != null && nameScore > bestNameConfidence) {
                        bestName = name
                        bestNameConfidence = nameScore
                    }

                    if (nationalId == null || idConfidence < 50) {
                        val id = extractNationalId(tessResult)
                        if (id != null) {
                            val conf = calculateIdConfidence(id, tessResult)
                            if (conf > idConfidence) {
                                nationalId = id
                                idConfidence = conf
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Tesseract failed", e)
                }
            }
        }

        // === STEP 3: Focused ID region (only if ID still bad) ===
        if (nationalId == null || idConfidence < 70) {
            Log.d(TAG, "📸 Step 3: Focused ID region")
            val idResult = extractIdWithPreprocessingFast(bitmap)
            if (idResult != null) {
                val conf = calculateIdConfidence(idResult.first, idResult.second)
                if (conf > idConfidence) {
                    nationalId = idResult.first
                    idConfidence = conf
                    rawTextBuilder.append("=== ID Region ===\n${idResult.second}\n\n")
                }
            }
        }

        // Log final results
        Log.d(TAG, "═══════════════════════════════════════")
        Log.d(TAG, "📋 FINAL RESULTS:")
        Log.d(TAG, "   Name: $bestName (confidence: $bestNameConfidence)")
        Log.d(TAG, "   ID: $nationalId (confidence: $idConfidence%)")
        Log.d(TAG, "   ⚠️ ID confidence < 80% = manual entry recommended")
        Log.d(TAG, "═══════════════════════════════════════")

        return if (bestName != null || nationalId != null) {
            ExtractedIdData(
                nationalId = nationalId,
                name = bestName,
                birthDate = nationalId?.let { extractBirthDateFromNationalId(it) },
                gender = nationalId?.let { extractGenderFromNationalId(it) },
                rawText = rawTextBuilder.toString(),
                nameConfidence = bestNameConfidence,
                idConfidence = idConfidence
            )
        } else {
            null
        }
    }

    /**
     * FAST: 3 best strategies with early exit
     */
    private suspend fun extractIdWithPreprocessingFast(bitmap: Bitmap): Pair<String, String>? {
        initMLKit()

        // Strategy A: Cropped ID region + ML Kit (best success rate)
        Log.d(TAG, "   📸 Fast A: ID region + ML Kit")
        try {
            val idRegion = cropIdNumberRegion(bitmap)
            val scaled = scaleUp(idRegion, 4.0f)
            val resultA = recognizeWithMLKit(scaled)
            Log.d(TAG, "   📝 A: $resultA")
            val idA = extractNationalId(resultA)
            scaled.recycle()
            if (idRegion != bitmap) idRegion.recycle()
            if (idA != null && isValidNationalIdFormat(idA)) return idA to resultA
        } catch (e: Exception) { Log.e(TAG, "Fast A failed", e) }

        // Strategy B: ID region + Tesseract Arabic digits
        Log.d(TAG, "   📸 Fast B: ID region + Tesseract")
        try {
            if (tessBaseAPI != null) {
                val idRegion = cropIdNumberRegion(bitmap)
                val scaled = scaleUp(idRegion, 4.5f)
                tessBaseAPI?.setVariable("tessedit_char_whitelist", "٠١٢٣٤٥٦٧٨٩0123456789")
                tessBaseAPI?.setImage(scaled)
                val resultB = tessBaseAPI?.utF8Text ?: ""
                tessBaseAPI?.setVariable("tessedit_char_whitelist", "")
                Log.d(TAG, "   📝 B: $resultB")
                val idB = extractNationalId(resultB)
                scaled.recycle()
                if (idRegion != bitmap) idRegion.recycle()
                if (idB != null && isValidNationalIdFormat(idB)) return idB to resultB
            }
        } catch (e: Exception) { Log.e(TAG, "Fast B failed", e) }

        // Strategy C: Right half contrast + ML Kit
        Log.d(TAG, "   📸 Fast C: Right half contrast")
        try {
            val rightHalf = cropRightHalf(bitmap)
            val bottom = cropBottomPortion(rightHalf, 0.4f)
            val contrast = applyBinarization(bottom, 1.5f, 20f)
            val scaled = scaleUp(contrast, 3.0f)
            val resultC = recognizeWithMLKit(scaled)
            Log.d(TAG, "   📝 C: $resultC")
            val idC = extractNationalId(resultC)
            scaled.recycle()
            if (contrast != bottom) contrast.recycle()
            bottom.recycle()
            rightHalf.recycle()
            if (idC != null) return idC to resultC
        } catch (e: Exception) { Log.e(TAG, "Fast C failed", e) }

        return null
    }

    /**
     * Try multiple preprocessing strategies specifically for ID number extraction
     * Returns Pair(extractedId, rawText) or null
     */
    private suspend fun extractIdWithPreprocessing(bitmap: Bitmap): Pair<String, String>? {
        initMLKit()
        val results = mutableListOf<Pair<String?, String>>()

        // Strategy A: Specific ID number region with minimal processing (just scale)
        Log.d(TAG, "   📸 Strategy A: ID number region (right side)")
        try {
            val idRegion = cropIdNumberRegion(bitmap)
            Log.d(TAG, "   📐 Cropped ID region: ${idRegion.width}x${idRegion.height}")
            val scaled = scaleUp(idRegion, 4.0f)

            val resultA = recognizeWithMLKit(scaled)
            Log.d(TAG, "   📝 Strategy A result: $resultA")
            results.add(extractNationalId(resultA) to resultA)

            scaled.recycle()
            if (idRegion != bitmap) idRegion.recycle()
        } catch (e: Exception) {
            Log.e(TAG, "Strategy A failed", e)
        }

        // Strategy A2: ID region with grayscale only (no contrast boost)
        Log.d(TAG, "   📸 Strategy A2: ID region grayscale")
        try {
            val idRegion = cropIdNumberRegion(bitmap)
            val grayscale = toGrayscale(idRegion)
            val scaled = scaleUp(grayscale, 4.0f)

            val resultA2 = recognizeWithMLKit(scaled)
            Log.d(TAG, "   📝 Strategy A2 result: $resultA2")
            results.add(extractNationalId(resultA2) to resultA2)

            scaled.recycle()
            grayscale.recycle()
            if (idRegion != bitmap) idRegion.recycle()
        } catch (e: Exception) {
            Log.e(TAG, "Strategy A2 failed", e)
        }

        // Strategy B: ID region with Tesseract Arabic digits
        Log.d(TAG, "   📸 Strategy B: ID region Tesseract Arabic")
        try {
            if (tessBaseAPI != null) {
                val idRegion = cropIdNumberRegion(bitmap)
                val scaled = scaleUp(idRegion, 4.5f)

                tessBaseAPI?.setVariable("tessedit_char_whitelist", "٠١٢٣٤٥٦٧٨٩0123456789")
                tessBaseAPI?.setImage(scaled)
                val resultB = tessBaseAPI?.utF8Text ?: ""
                tessBaseAPI?.setVariable("tessedit_char_whitelist", "")

                Log.d(TAG, "   📝 Strategy B result: $resultB")
                results.add(extractNationalId(resultB) to resultB)

                scaled.recycle()
                if (idRegion != bitmap) idRegion.recycle()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Strategy B failed", e)
        }

        // Strategy C: Right half bottom with ML Kit
        Log.d(TAG, "   📸 Strategy C: Right half bottom")
        try {
            val rightHalf = cropRightHalf(bitmap)
            val bottomPortion = cropBottomPortion(rightHalf, 0.45f)
            val scaled = scaleUp(bottomPortion, 3.0f)

            val resultC = recognizeWithMLKit(scaled)
            Log.d(TAG, "   📝 Strategy C result: $resultC")
            results.add(extractNationalId(resultC) to resultC)

            scaled.recycle()
            bottomPortion.recycle()
            rightHalf.recycle()
        } catch (e: Exception) {
            Log.e(TAG, "Strategy C failed", e)
        }

        // Strategy D: Right half with contrast boost
        Log.d(TAG, "   📸 Strategy D: Right half contrast")
        try {
            val rightHalf = cropRightHalf(bitmap)
            val bottomPortion = cropBottomPortion(rightHalf, 0.4f)
            val contrast = applyBinarization(bottomPortion, 1.5f, 20f)
            val scaled = scaleUp(contrast, 3.0f)

            val resultD = recognizeWithMLKit(scaled)
            Log.d(TAG, "   📝 Strategy D result: $resultD")
            results.add(extractNationalId(resultD) to resultD)

            scaled.recycle()
            if (contrast != bottomPortion) contrast.recycle()
            bottomPortion.recycle()
            rightHalf.recycle()
        } catch (e: Exception) {
            Log.e(TAG, "Strategy D failed", e)
        }

        // Strategy E: Right 60% only with Tesseract Arabic digits
        Log.d(TAG, "   📸 Strategy E: Right 60% Tesseract")
        try {
            if (tessBaseAPI != null) {
                val rightPortion = cropRightPortion(bitmap, 0.6f)
                val bottomPortion = cropBottomPortion(rightPortion, 0.35f)
                val scaled = scaleUp(bottomPortion, 4.0f)

                tessBaseAPI?.setVariable("tessedit_char_whitelist", "٠١٢٣٤٥٦٧٨٩0123456789")
                tessBaseAPI?.setImage(scaled)
                val resultE = tessBaseAPI?.utF8Text ?: ""
                tessBaseAPI?.setVariable("tessedit_char_whitelist", "")

                Log.d(TAG, "   📝 Strategy E result: $resultE")
                results.add(extractNationalId(resultE) to resultE)

                scaled.recycle()
                bottomPortion.recycle()
                rightPortion.recycle()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Strategy E failed", e)
        }

        // Strategy F: Full image Tesseract with Arabic whitelist
        Log.d(TAG, "   📸 Strategy F: Full image Arabic digits")
        try {
            if (tessBaseAPI != null) {
                val scaled = scaleUp(bitmap, 2.0f)

                tessBaseAPI?.setVariable("tessedit_char_whitelist", "٠١٢٣٤٥٦٧٨٩0123456789")
                tessBaseAPI?.setImage(scaled)
                val resultF = tessBaseAPI?.utF8Text ?: ""
                tessBaseAPI?.setVariable("tessedit_char_whitelist", "")

                Log.d(TAG, "   📝 Strategy F result: $resultF")
                results.add(extractNationalId(resultF) to resultF)

                scaled.recycle()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Strategy F failed", e)
        }

        // Strategy G: Very high contrast for embossed text
        Log.d(TAG, "   📸 Strategy G: Ultra contrast")
        try {
            val bottomPortion = cropBottomPortion(bitmap, 0.35f)
            val ultraContrast = applyBinarization(bottomPortion, 3.0f, 80f)
            val scaled = scaleUp(ultraContrast, 3.0f)

            val resultG = recognizeWithMLKit(scaled)
            Log.d(TAG, "   📝 Strategy G result: $resultG")
            results.add(extractNationalId(resultG) to resultG)

            scaled.recycle()
            if (ultraContrast != bottomPortion) ultraContrast.recycle()
            bottomPortion.recycle()
        } catch (e: Exception) {
            Log.e(TAG, "Strategy G failed", e)
        }

        // Find the best valid ID from all strategies
        for ((id, rawText) in results) {
            if (id != null && isValidNationalIdFormat(id)) {
                Log.d(TAG, "   ✅ Found valid ID: $id")
                return id to rawText
            }
        }

        // Fallback: return first relaxed-valid ID
        for ((id, rawText) in results) {
            if (id != null && isRelaxedValidNationalId(id)) {
                Log.d(TAG, "   ⚠️ Found relaxed-valid ID: $id")
                return id to rawText
            }
        }

        return null
    }

    /**
     * Crop bottom portion of image
     */
    private fun cropBottomPortion(bitmap: Bitmap, portion: Float): Bitmap {
        val startY = (bitmap.height * (1 - portion)).toInt()
        val height = bitmap.height - startY
        return Bitmap.createBitmap(bitmap, 0, startY, bitmap.width, height)
    }

    /**
     * Crop right half of image
     */
    private fun cropRightHalf(bitmap: Bitmap): Bitmap {
        val startX = bitmap.width / 2
        val width = bitmap.width - startX
        return Bitmap.createBitmap(bitmap, startX, 0, width, bitmap.height)
    }

    /**
     * Crop right portion only (no vertical crop)
     */
    private fun cropRightPortion(bitmap: Bitmap, rightPortion: Float): Bitmap {
        val startX = (bitmap.width * (1 - rightPortion)).toInt()
        val width = bitmap.width - startX
        return Bitmap.createBitmap(bitmap, startX, 0, width, bitmap.height)
    }

    /**
     * Crop bottom-right region of image
     * @param bottomPortion - how much of the bottom to include (0.0-1.0)
     * @param rightPortion - how much of the right to include (0.0-1.0)
     */
    private fun cropBottomRight(bitmap: Bitmap, bottomPortion: Float, rightPortion: Float): Bitmap {
        val startX = (bitmap.width * (1 - rightPortion)).toInt()
        val startY = (bitmap.height * (1 - bottomPortion)).toInt()
        val width = bitmap.width - startX
        val height = bitmap.height - startY

        return try {
            Bitmap.createBitmap(bitmap, startX, startY, width, height)
        } catch (e: Exception) {
            Log.e(TAG, "cropBottomRight failed, returning original", e)
            bitmap
        }
    }

    /**
     * Crop the specific region where Arabic ID number appears on Egyptian ID cards
     * Based on card analysis: The Arabic numerals ٣٠٣٠٧٢٠٠٣٠٠٠٣٦ are at:
     * - Very bottom of the card
     * - Right side (avoiding serial number on left)
     */
    private fun cropIdNumberRegion(bitmap: Bitmap): Bitmap {
        // The Arabic ID number is located at the BOTTOM-RIGHT corner
        // Very precise crop to get ONLY the Arabic ID area
        // Avoiding the serial number "IA8347143" on the left

        val startX = (bitmap.width * 0.52).toInt()  // Start from just past middle
        val startY = (bitmap.height * 0.78).toInt() // Bottom 22%
        val width = minOf((bitmap.width * 0.45).toInt(), bitmap.width - startX)
        val height = minOf((bitmap.height * 0.18).toInt(), bitmap.height - startY)

        Log.d(TAG, "   📐 cropIdNumberRegion: startX=$startX, startY=$startY, width=$width, height=$height from ${bitmap.width}x${bitmap.height}")

        return try {
            if (width > 0 && height > 0 && startX + width <= bitmap.width && startY + height <= bitmap.height) {
                Bitmap.createBitmap(bitmap, startX, startY, width, height)
            } else {
                Log.e(TAG, "Invalid crop dimensions, using fallback")
                cropBottomRight(bitmap, 0.25f, 0.45f)
            }
        } catch (e: Exception) {
            Log.e(TAG, "cropIdNumberRegion failed: ${e.message}")
            cropBottomRight(bitmap, 0.25f, 0.45f)
        }
    }

    /**
     * Scale up bitmap for better OCR
     */
    private fun scaleUp(bitmap: Bitmap, factor: Float): Bitmap {
        val newWidth = (bitmap.width * factor).toInt()
        val newHeight = (bitmap.height * factor).toInt()
        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }

    /**
     * Convert to grayscale without contrast changes
     */
    private fun toGrayscale(src: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint()
        val colorMatrix = ColorMatrix()
        colorMatrix.setSaturation(0f)
        paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return result
    }

    /**
     * Apply binarization (strong black/white contrast)
     */
    private fun applyBinarization(src: Bitmap, contrast: Float, brightness: Float): Bitmap {
        val result = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint()

        // Convert to grayscale first
        val colorMatrix = ColorMatrix()
        colorMatrix.setSaturation(0f)

        // Apply strong contrast to push towards black/white
        val scale = contrast
        val translate = brightness + (-.5f * scale + .5f) * 255f

        val contrastMatrix = ColorMatrix(floatArrayOf(
            scale, 0f, 0f, 0f, translate,
            0f, scale, 0f, 0f, translate,
            0f, 0f, scale, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        ))

        colorMatrix.postConcat(contrastMatrix)
        paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
        canvas.drawBitmap(src, 0f, 0f, paint)

        return result
    }

    /**
     * Invert colors (for text that might be light on dark)
     */
    private fun invertColors(src: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint()

        val invertMatrix = ColorMatrix(floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f
        ))

        paint.colorFilter = ColorMatrixColorFilter(invertMatrix)
        canvas.drawBitmap(src, 0f, 0f, paint)

        return result
    }

    /**
     * Calculate confidence for extracted ID
     * Returns 0-100%
     */
    private fun calculateIdConfidence(id: String, rawText: String): Int {
        var confidence = 0

        // Check if ID passes strict validation
        if (isValidNationalIdFormat(id)) {
            confidence += 40
        } else if (isRelaxedValidNationalId(id)) {
            confidence += 20
        }

        // Check if ID appears as continuous string in raw text
        val normalizedText = convertArabicToWesternNumerals(rawText)
        if (normalizedText.contains(id)) {
            confidence += 30
        }

        // Check if digits are all from the same line
        val lines = normalizedText.split("\n")
        for (line in lines) {
            val lineDigits = line.filter { it.isDigit() }
            if (lineDigits.length >= 14 && lineDigits.contains(id)) {
                confidence += 20
                break
            }
        }

        // Bonus for valid date encoding
        if (id.length == 14) {
            val month = id.substring(3, 5).toIntOrNull() ?: 0
            val day = id.substring(5, 7).toIntOrNull() ?: 0
            if (month in 1..12 && day in 1..31) {
                confidence += 10
            }
        }

        return minOf(confidence, 100)
    }

    /**
     * Extract name from OCR text
     *
     * EGYPTIAN ID LAYOUT:
     *   Line after header: First name only (e.g. "محمد")
     *   Next line: Father + Grandfather + Family (e.g. "مسعد على ابوعش")
     *
     * FIX: Always combine first 2 Arabic text lines = full name
     */
    private fun extractName(text: String): Pair<String?, Int> {
        val lines = text.split("\n")
            .map { it.trim() }
            .filter { it.isNotBlank() }

        // Find header line (جمهورية مصر العربية / بطاقة تحقيق الشخصية)
        var headerEndIndex = -1
        for (i in lines.indices) {
            if (containsIdCardHeader(lines[i])) {
                headerEndIndex = i
            }
        }

        val startIndex = if (headerEndIndex >= 0) headerEndIndex + 1 else 0

        // FIX: Collect Arabic words from first 2 Arabic lines after header
        // Line 1 = first name, Line 2 = father + grandfather + family
        val allNameWords = mutableListOf<String>()
        var arabicLinesFound = 0

        for (i in startIndex until minOf(startIndex + 5, lines.size)) {
            val line = lines[i]
            val arabicWords = extractValidArabicNameWords(line)

            if (arabicWords.isNotEmpty()) {
                Log.d(TAG, "  📝 Name line $arabicLinesFound (raw $i): '${arabicWords.joinToString(" ")}'")
                allNameWords.addAll(arabicWords)
                arabicLinesFound++

                // Stop after 2 Arabic lines (first name + rest of name)
                if (arabicLinesFound >= 2) break
            }
        }

        if (allNameWords.isEmpty()) return null to 0

        // Limit to 5 words max (typical Egyptian: first + father + grandfather + family = 4)
        val nameWords = allNameWords.take(5)
        val fullName = nameWords.joinToString(" ")
        val score = scoreNameCandidate(nameWords)

        Log.d(TAG, "  📝 Full name: '$fullName' (score: $score, ${nameWords.size} parts)")
        return fullName to score
    }

    /**
     * Score name candidate
     */
    private fun scoreNameCandidate(words: List<String>): Int {
        var score = 0

        // Egyptian names typically 3-5 parts
        when (words.size) {
            5 -> score += 12
            4 -> score += 10
            3 -> score += 8
            2 -> score += 5
            1 -> score += 1
            else -> score += 2
        }

        // Word length scoring
        for (word in words) {
            if (word.length in 3..8) score += 3
            else if (word.length in 2..10) score += 2
        }

        // Penalty for very short words
        score -= words.count { it.length < 2 } * 5

        return score
    }

    /**
     * Extract valid Arabic name words from a line
     */
    private fun extractValidArabicNameWords(line: String): List<String> {
        val arabicPattern = Regex("[\\u0600-\\u06FF]+")
        return arabicPattern.findAll(line)
            .map { it.value.trim() }
            .filter { word ->
                word.length >= 2 &&
                        word.length <= 12 &&
                        !isNonNameWord(word)
            }
            .toList()
    }

    private fun isNonNameWord(word: String): Boolean {
        return NON_NAME_WORDS.any { nonName ->
            word == nonName || word.contains(nonName)
        }
    }

    private fun containsIdCardHeader(line: String): Boolean {
        return ID_CARD_HEADER_WORDS.any { header -> line.contains(header) }
    }

    /**
     * Extract National ID - handles both Arabic and Western numerals
     *
     * FIX: Arabic numerals on Egyptian ID are RTL (right-to-left)
     * OCR reads: ٦٣٠٠٠٣٠٠٢٧٠٣٠٣  (as scanned)
     * Correct:   ٣٠٣٠٧٢٠٠٣٠٠٠٣٦  (reversed) → 30307200300036
     *
     * ALWAYS try REVERSED first for Arabic numeral sequences
     */
    private fun extractNationalId(text: String): String? {
        Log.d(TAG, "🔢 Extracting ID from text: ${text.take(100)}...")

        // Step 1: Arabic numeral sequences (٠١٢٣٤٥٦٧٨٩)
        val arabicNumeralPattern = Regex("[٠-٩۰-۹]{10,}")
        val arabicMatches = arabicNumeralPattern.findAll(text)
        for (match in arabicMatches) {
            val westernized = convertArabicToWesternNumerals(match.value)
            Log.d(TAG, "🔢 Arabic: ${match.value} → $westernized")

            // FIX: Try REVERSED first (Arabic is RTL on Egyptian ID)
            val reversed = westernized.reversed()
            Log.d(TAG, "🔢 Reversed (RTL→LTR): $reversed")
            if (reversed.length >= 14) {
                for (i in 0..reversed.length - 14) {
                    val candidate = reversed.substring(i, i + 14)
                    if (isValidNationalIdFormat(candidate)) {
                        Log.d(TAG, "✅ Valid ID (reversed Arabic): $candidate")
                        return candidate
                    }
                }
            }

            // Fallback: try normal order
            if (westernized.length >= 14) {
                for (i in 0..westernized.length - 14) {
                    val candidate = westernized.substring(i, i + 14)
                    if (isValidNationalIdFormat(candidate)) {
                        Log.d(TAG, "✅ Valid ID (normal Arabic): $candidate")
                        return candidate
                    }
                }
            }

            // Relaxed on reversed
            if (reversed.length >= 14) {
                for (i in 0..reversed.length - 14) {
                    val candidate = reversed.substring(i, i + 14)
                    if (isRelaxedValidNationalId(candidate)) {
                        Log.d(TAG, "⚠️ Relaxed ID (reversed): $candidate")
                        return candidate
                    }
                }
            }
        }

        // Step 2: Western numerals - direct regex
        val normalizedText = convertArabicToWesternNumerals(text)
        val directMatch = NATIONAL_ID_REGEX.find(normalizedText)
        if (directMatch != null && isValidNationalIdFormat(directMatch.value)) {
            Log.d(TAG, "✅ Direct regex: ${directMatch.value}")
            return directMatch.value
        }

        // Step 3: All digit-like chars
        val allDigits = extractAllDigitLikeChars(normalizedText)
        Log.d(TAG, "🔢 All digits: $allDigits (${allDigits.length} chars)")

        if (allDigits.length >= 14) {
            // Normal order first (Western numerals are LTR)
            for (i in 0..allDigits.length - 14) {
                val candidate = allDigits.substring(i, i + 14)
                if (isValidNationalIdFormat(candidate)) {
                    Log.d(TAG, "✅ Valid ID (digits): $candidate")
                    return candidate
                }
            }

            // Reversed
            val reversedDigits = allDigits.reversed()
            for (i in 0..reversedDigits.length - 14) {
                val candidate = reversedDigits.substring(i, i + 14)
                if (isValidNationalIdFormat(candidate)) {
                    Log.d(TAG, "✅ Valid ID (reversed digits): $candidate")
                    return candidate
                }
            }

            // Relaxed normal
            for (i in 0..allDigits.length - 14) {
                val candidate = allDigits.substring(i, i + 14)
                if (isRelaxedValidNationalId(candidate)) {
                    Log.d(TAG, "⚠️ Relaxed ID: $candidate")
                    return candidate
                }
            }
        }

        return null
    }

    /**
     * Extract all characters that could be digits (including OCR misreads)
     */
    private fun extractAllDigitLikeChars(text: String): String {
        val result = StringBuilder()

        // Common OCR misreads for digits
        val digitLikeChars = mapOf(
            'O' to '0', 'o' to '0', 'Q' to '0',
            'I' to '1', 'l' to '1', 'i' to '1', '|' to '1',
            'Z' to '2', 'z' to '2',
            'E' to '3',
            'A' to '4', 'h' to '4',
            'S' to '5', 's' to '5',
            'G' to '6', 'b' to '6',
            'T' to '7', 't' to '7',
            'B' to '8',
            'g' to '9', 'q' to '9'
        )

        for (char in text) {
            when {
                char.isDigit() -> result.append(char)
                ARABIC_TO_WESTERN_NUMERALS.containsKey(char) ->
                    result.append(ARABIC_TO_WESTERN_NUMERALS[char])
                digitLikeChars.containsKey(char) ->
                    result.append(digitLikeChars[char])
            }
        }

        return result.toString()
    }

    private fun convertArabicToWesternNumerals(text: String): String {
        return text.map { ARABIC_TO_WESTERN_NUMERALS[it] ?: it }.joinToString("")
    }

    private fun isValidNationalIdFormat(id: String): Boolean {
        if (id.length != 14) return false
        if (!id.all { it.isDigit() }) return false

        val century = id[0]
        if (century != '2' && century != '3') return false

        val month = id.substring(3, 5).toIntOrNull() ?: return false
        val day = id.substring(5, 7).toIntOrNull() ?: return false

        if (month < 1 || month > 12) return false
        if (day < 1 || day > 31) return false

        return true
    }

    private fun isRelaxedValidNationalId(id: String): Boolean {
        if (id.length != 14) return false
        if (!id.all { it.isDigit() }) return false
        return id[0] == '2' || id[0] == '3'
    }

    private fun extractBirthDateFromNationalId(nationalId: String): String? {
        if (nationalId.length != 14) return null
        val century = if (nationalId[0] == '2') "19" else "20"
        val year = nationalId.substring(1, 3)
        val month = nationalId.substring(3, 5)
        val day = nationalId.substring(5, 7)
        return "$day/$month/$century$year"
    }

    private fun extractGenderFromNationalId(nationalId: String): String? {
        if (nationalId.length != 14) return null
        val genderDigit = nationalId[12].digitToIntOrNull() ?: return null
        return if (genderDigit % 2 == 1) "ذكر" else "أنثى"
    }

    // === Image Preprocessing ===

    private fun preprocessForArabic(bitmap: Bitmap): Bitmap {
        // Convert to grayscale with slight contrast boost
        return toGrayscaleWithContrast(bitmap, contrast = 1.3f, brightness = 10f)
    }

    private fun toGrayscaleWithContrast(src: Bitmap, contrast: Float, brightness: Float): Bitmap {
        val result = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint()

        val colorMatrix = ColorMatrix()
        colorMatrix.setSaturation(0f)

        val scale = contrast
        val translate = brightness + (-.5f * scale + .5f) * 255f

        val contrastMatrix = ColorMatrix(floatArrayOf(
            scale, 0f, 0f, 0f, translate,
            0f, scale, 0f, 0f, translate,
            0f, 0f, scale, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        ))

        colorMatrix.postConcat(contrastMatrix)
        paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
        canvas.drawBitmap(src, 0f, 0f, paint)

        return result
    }

    private fun loadBitmap(imageUri: Uri): Bitmap? {
        return try {
            context.contentResolver.openInputStream(imageUri)?.use { input ->
                BitmapFactory.decodeStream(input)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error loading bitmap", e)
            null
        }
    }

    // === Tesseract Initialization ===

    private suspend fun initTesseract(): Boolean {
        if (isTesseractInitialized && tessBaseAPI != null) return true

        return withContext(Dispatchers.IO) {
            try {
                val dataPath = File(context.filesDir, TESSDATA_PATH)
                if (!dataPath.exists()) dataPath.mkdirs()

                copyTrainedData(ARABIC_LANG)
                copyTrainedData(ENGLISH_LANG)

                tessBaseAPI = TessBaseAPI()
                val success = tessBaseAPI?.init(
                    context.filesDir.absolutePath,
                    "$ARABIC_LANG+$ENGLISH_LANG"
                ) ?: false

                if (success) {
                    isTesseractInitialized = true
                    Log.d(TAG, "✅ Tesseract initialized")
                }
                success
            } catch (e: Exception) {
                Log.e(TAG, "❌ Tesseract init failed", e)
                false
            }
        }
    }

    private fun copyTrainedData(lang: String) {
        val tessDir = File(context.filesDir, TESSDATA_PATH)
        val trainedDataFile = File(tessDir, "$lang.traineddata")

        if (!trainedDataFile.exists()) {
            try {
                context.assets.open("$TESSDATA_PATH/$lang.traineddata").use { input ->
                    FileOutputStream(trainedDataFile).use { output ->
                        input.copyTo(output)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "❌ Error copying $lang.traineddata", e)
            }
        }
    }

    // === ML Kit ===

    private fun initMLKit() {
        if (textRecognizer == null) {
            textRecognizer = TextRecognition.getClient(TextRecognizerOptions.Builder().build())
        }
    }

    private suspend fun recognizeWithMLKit(bitmap: Bitmap): String {
        return suspendCancellableCoroutine { continuation ->
            val inputImage = InputImage.fromBitmap(bitmap, 0)

            textRecognizer?.process(inputImage)
                ?.addOnSuccessListener { visionText ->
                    val result = StringBuilder()
                    for (block in visionText.textBlocks) {
                        for (line in block.lines) {
                            result.append(line.text).append("\n")
                        }
                    }
                    continuation.resume(result.toString())
                }
                ?.addOnFailureListener { e ->
                    Log.e(TAG, "ML Kit recognition failed", e)
                    continuation.resume("")
                }
        }
    }

    /**
     * Release resources
     */
    fun release() {
        tessBaseAPI?.recycle()
        tessBaseAPI = null
        isTesseractInitialized = false
        textRecognizer?.close()
        textRecognizer = null
    }
}

/**
 * Data class for extracted ID information
 * Includes confidence scores to help UI decide when to prompt for manual entry
 */
data class ExtractedIdData(
    val nationalId: String? = null,
    val name: String? = null,
    val birthDate: String? = null,
    val gender: String? = null,
    val address: String? = null,
    val rawText: String? = null,
    val nameConfidence: Int = 0,  // 0-100 score
    val idConfidence: Int = 0      // 0-100 percentage
) {
    fun hasAnyData(): Boolean = nationalId != null || name != null

    /**
     * Returns true if ID confidence is low and manual entry should be recommended
     */
    fun shouldPromptForManualIdEntry(): Boolean = idConfidence < 70

    /**
     * Returns true if name confidence is low
     */
    fun shouldPromptForManualNameEntry(): Boolean = nameConfidence < 15
}