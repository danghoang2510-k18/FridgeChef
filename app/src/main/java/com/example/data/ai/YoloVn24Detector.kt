package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.data.model.ScannedIngredientDraft
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

/**
 * On-device YOLO11n VN-24 ingredient detector backed by LiteRT.
 *
 * Contract:
 * - Input: float32 RGB [1, 640, 640, 3] normalized to [0f, 1f]
 * - Output: [1, 28, N] or [1, N, 28] (4 bbox coords + 24 class scores)
 */
class YoloVn24Detector(private val context: Context) {

    data class Detection(
        val labelKey: String,
        val confidence: Float,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    )

    private data class IngredientMeta(
        val displayName: String,
        val defaultQuantity: String,
        val category: String
    )

    companion object {
        const val MODEL_ASSET = "ingredients_vn24_yolo11n.tflite"
        const val LABELS_ASSET = "vn24_labels.txt"
        private const val INPUT_SIZE = 640
        private const val NUM_CLASSES = 24
        private const val CHANNELS = 4 + NUM_CLASSES
        private const val CONF_THRESHOLD = 0.35f
        private const val IOU_THRESHOLD = 0.45f
        private const val MAX_DETECTIONS = 30

        private val DEFAULT_LABELS = listOf(
            "egg", "tomato", "carrot", "potato", "onion", "garlic",
            "ginger", "spring_onion", "chicken", "fish", "shrimp", "pork",
            "beef", "fresh_chili", "lemongrass", "mushroom", "lemon", "tofu",
            "cucumber", "cabbage", "bell_pepper", "coriander", "squid", "water_spinach"
        )

        private val LABEL_META = mapOf(
            "egg" to IngredientMeta("Trứng", "2 quả", "Tươi sống"),
            "tomato" to IngredientMeta("Cà chua", "2 quả", "Rau củ"),
            "carrot" to IngredientMeta("Cà rốt", "1 củ", "Rau củ"),
            "potato" to IngredientMeta("Khoai tây", "2 củ", "Rau củ"),
            "onion" to IngredientMeta("Hành tây / Hành tím", "1 củ", "Rau củ"),
            "garlic" to IngredientMeta("Tỏi", "1 củ", "Gia vị"),
            "ginger" to IngredientMeta("Gừng", "1 nhánh", "Gia vị"),
            "spring_onion" to IngredientMeta("Hành lá", "1 bó nhỏ", "Rau củ"),
            "chicken" to IngredientMeta("Thịt gà", "300g", "Tươi sống"),
            "fish" to IngredientMeta("Cá", "300g", "Tươi sống"),
            "shrimp" to IngredientMeta("Tôm", "200g", "Tươi sống"),
            "pork" to IngredientMeta("Thịt heo", "300g", "Tươi sống"),
            "beef" to IngredientMeta("Thịt bò", "250g", "Tươi sống"),
            "fresh_chili" to IngredientMeta("Ớt tươi", "2 quả", "Gia vị"),
            "lemongrass" to IngredientMeta("Sả", "2 cây", "Gia vị"),
            "mushroom" to IngredientMeta("Nấm", "150g", "Rau củ"),
            "lemon" to IngredientMeta("Chanh", "1 quả", "Gia vị"),
            "tofu" to IngredientMeta("Đậu hũ", "2 bìa", "Tươi sống"),
            "cucumber" to IngredientMeta("Dưa leo", "1 quả", "Rau củ"),
            "cabbage" to IngredientMeta("Bắp cải", "1/2 bắp", "Rau củ"),
            "bell_pepper" to IngredientMeta("Ớt chuông", "1 quả", "Rau củ"),
            "coriander" to IngredientMeta("Ngò rí", "1 bó nhỏ", "Rau củ"),
            "squid" to IngredientMeta("Mực", "250g", "Tươi sống"),
            "water_spinach" to IngredientMeta("Rau muống", "1 bó", "Rau củ")
        )
    }

    private val lock = Any()
    private var interpreter: Interpreter? = null
    private val labels: List<String> by lazy { loadLabels() }

    val isReady: Boolean
        get() = try {
            context.assets.list("")?.contains(MODEL_ASSET) == true
        } catch (_: Exception) {
            false
        }

    fun detectIngredients(bitmap: Bitmap): Result<List<ScannedIngredientDraft>> {
        return try {
            val detections = detect(bitmap)
            if (detections.isEmpty()) {
                Result.success(emptyList())
            } else {
                val grouped = detections.groupBy { it.labelKey }
                    .entries
                    .sortedByDescending { (_, items) -> items.maxOf { it.confidence } }
                    .map { (key, items) ->
                        val meta = LABEL_META[key] ?: IngredientMeta(key, "1 phần", "Khác")
                        val maxConf = items.maxOf { it.confidence }
                        val qty = if (items.size > 1) "${items.size} phần" else meta.defaultQuantity
                        ScannedIngredientDraft(
                            name = meta.displayName,
                            quantity = qty,
                            category = meta.category,
                            freshness = "YOLO11n (${(maxConf * 100).toInt()}%)"
                        )
                    }
                Result.success(grouped)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun detect(bitmap: Bitmap): List<Detection> {
        require(isReady) { "Không tìm thấy mô hình $MODEL_ASSET trong assets." }
        val activeLabels = labels
        require(activeLabels.size == NUM_CLASSES) {
            "Danh sách nhãn cần đủ $NUM_CLASSES lớp, hiện có ${activeLabels.size}."
        }

        val interp = getOrCreateInterpreter()
        val inputShape = interp.getInputTensor(0).shape()
        require(inputShape.contentEquals(intArrayOf(1, INPUT_SIZE, INPUT_SIZE, 3))) {
            "Đầu vào mô hình phải là [1, $INPUT_SIZE, $INPUT_SIZE, 3]."
        }
        val outShape = interp.getOutputTensor(0).shape()
        require(outShape.size == 3 && outShape[0] == 1 && (outShape[1] == CHANNELS || outShape[2] == CHANNELS)) {
            "Đầu ra YOLO phải là [1, $CHANNELS, N] hoặc [1, N, $CHANNELS]."
        }

        val scale = min(INPUT_SIZE / bitmap.width.toFloat(), INPUT_SIZE / bitmap.height.toFloat())
        val scaledWidth = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val scaledHeight = (bitmap.height * scale).toInt().coerceAtLeast(1)
        val padX = (INPUT_SIZE - scaledWidth) / 2f
        val padY = (INPUT_SIZE - scaledHeight) / 2f

        val scaled = Bitmap.createScaledBitmap(bitmap, scaledWidth, scaledHeight, true)
        val letterboxed = Bitmap.createBitmap(INPUT_SIZE, INPUT_SIZE, Bitmap.Config.ARGB_8888)
        Canvas(letterboxed).apply {
            drawColor(Color.rgb(114, 114, 114))
            drawBitmap(scaled, padX, padY, Paint(Paint.FILTER_BITMAP_FLAG))
        }

        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        letterboxed.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        val inputBuffer = ByteBuffer.allocateDirect(INPUT_SIZE * INPUT_SIZE * 3 * 4)
            .order(ByteOrder.nativeOrder())
        for (pixel in pixels) {
            inputBuffer.putFloat(((pixel shr 16) and 0xFF) / 255f)
            inputBuffer.putFloat(((pixel shr 8) and 0xFF) / 255f)
            inputBuffer.putFloat((pixel and 0xFF) / 255f)
        }
        inputBuffer.rewind()

        val channelFirst = outShape[1] == CHANNELS
        val candidateCount = if (channelFirst) outShape[2] else outShape[1]
        val raw = if (channelFirst) {
            Array(1) { Array(CHANNELS) { FloatArray(candidateCount) } }
        } else {
            Array(1) { Array(candidateCount) { FloatArray(CHANNELS) } }
        }

        synchronized(lock) {
            interp.run(inputBuffer, raw)
        }

        fun value(candidate: Int, channel: Int): Float =
            if (channelFirst) raw[0][channel][candidate] else raw[0][candidate][channel]

        val candidates = buildList {
            for (i in 0 until candidateCount) {
                var bestIdx = 0
                var bestScore = value(i, 4)
                for (c in 1 until NUM_CLASSES) {
                    val s = value(i, 4 + c)
                    if (s > bestScore) {
                        bestScore = s
                        bestIdx = c
                    }
                }
                if (!bestScore.isFinite() || bestScore < CONF_THRESHOLD) continue

                var x = value(i, 0)
                var y = value(i, 1)
                var w = value(i, 2)
                var h = value(i, 3)
                if (!x.isFinite() || !y.isFinite() || !w.isFinite() || !h.isFinite() || w <= 0f || h <= 0f) {
                    continue
                }
                // LiteRT YOLO exports may output normalized [0..1] coords instead of pixel [0..640]
                if (max(max(x, y), max(w, h)) <= 2f) {
                    x *= INPUT_SIZE
                    y *= INPUT_SIZE
                    w *= INPUT_SIZE
                    h *= INPUT_SIZE
                }

                val left = ((x - w / 2f - padX) / scaledWidth).coerceIn(0f, 1f)
                val top = ((y - h / 2f - padY) / scaledHeight).coerceIn(0f, 1f)
                val right = ((x + w / 2f - padX) / scaledWidth).coerceIn(0f, 1f)
                val bottom = ((y + h / 2f - padY) / scaledHeight).coerceIn(0f, 1f)
                if (right <= left || bottom <= top) continue

                add(Detection(activeLabels[bestIdx], bestScore, left, top, right, bottom))
            }
        }
        return nonMaximumSuppression(candidates)
    }

    fun close() {
        synchronized(lock) {
            interpreter?.close()
            interpreter = null
        }
    }

    private fun getOrCreateInterpreter(): Interpreter {
        synchronized(lock) {
            interpreter?.let { return it }
            val bytes = context.assets.open(MODEL_ASSET).use { it.readBytes() }
            val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).apply {
                put(bytes)
                rewind()
            }
            val options = Interpreter.Options().setNumThreads(2)
            return Interpreter(buffer, options).also { interpreter = it }
        }
    }

    private fun loadLabels(): List<String> {
        return try {
            val loaded = context.assets.open(LABELS_ASSET).bufferedReader().useLines { lines ->
                lines.map { it.trim() }.filter { it.isNotEmpty() }.toList()
            }
            if (loaded.size == NUM_CLASSES) loaded else DEFAULT_LABELS
        } catch (_: Exception) {
            DEFAULT_LABELS
        }
    }

    private fun nonMaximumSuppression(items: List<Detection>): List<Detection> {
        val kept = mutableListOf<Detection>()
        for (item in items.sortedByDescending { it.confidence }) {
            if (kept.size >= MAX_DETECTIONS) break
            if (kept.none { it.labelKey == item.labelKey && iou(it, item) > IOU_THRESHOLD }) {
                kept += item
            }
        }
        return kept
    }

    private fun iou(a: Detection, b: Detection): Float {
        val inter = max(0f, min(a.right, b.right) - max(a.left, b.left)) *
            max(0f, min(a.bottom, b.bottom) - max(a.top, b.top))
        val areaA = (a.right - a.left) * (a.bottom - a.top)
        val areaB = (b.right - b.left) * (b.bottom - b.top)
        val union = areaA + areaB - inter
        return if (union > 0f) inter / union else 0f
    }
}
