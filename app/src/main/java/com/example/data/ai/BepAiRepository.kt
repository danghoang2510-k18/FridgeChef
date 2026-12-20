package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AiDishSuggestion
import com.example.data.model.RecipeIngredient
import com.example.data.model.RecipeStep
import com.example.data.model.ScannedIngredientDraft
import com.example.data.model.UserRecipe
import com.example.data.repository.CatalogData
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

class BepAiRepository {

    companion object {
        private const val TAG = "BepAiRepository"
        private const val MODEL_NAME = "gemini-3.8-flash"
        private const val TIMEOUT_MS = 60_000L
    }

    private val ingredientSchema = Schema.obj(
        properties = mapOf(
            "ingredients" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Tên nguyên liệu tiếng Việt ngắn gọn"),
                        "quantity" to Schema.string(description = "Ước lượng định lượng ví dụ 300g, 2 quả"),
                        "category" to Schema.enumeration(
                            values = listOf("Tươi sống", "Rau củ", "Gia vị", "Khác"),
                            description = "Nhóm nguyên liệu"
                        ),
                        "freshness" to Schema.string(description = "Trạng thái ví dụ Tươi mới hoặc Dùng sớm")
                    )
                ),
                description = "Danh sách nguyên liệu nhận diện được"
            )
        )
    )

    // Small previews only. Full instructions are requested after the user chooses a dish.
    private val suggestionsSchema = Schema.obj(properties = mapOf(
        "recipes" to Schema.array(items = Schema.obj(properties = mapOf(
            "title" to Schema.string(), "story" to Schema.string(),
            "totalMinutes" to Schema.integer(),
            "ingredients" to Schema.array(items = Schema.string())
        )))
    ))

    private val autofillSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(),
            "story" to Schema.string(),
            "category" to Schema.string(),
            "difficulty" to Schema.enumeration(values = listOf("Dễ", "Trung bình", "Khó")),
            "prepMinutes" to Schema.integer(),
            "cookMinutes" to Schema.integer(),
            "servings" to Schema.integer(),
            "calories" to Schema.integer(),
            "aiTip" to Schema.string(),
            "ingredients" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(),
                        "amount" to Schema.string(),
                        "unit" to Schema.string()
                    )
                )
            ),
            "steps" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "stepNumber" to Schema.integer(),
                        "title" to Schema.string(),
                        "instruction" to Schema.string(),
                        "durationSeconds" to Schema.integer(),
                        "heatLevel" to Schema.string(),
                        "tip" to Schema.string()
                    )
                )
            )
        )
    )

    private val ingredientModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = ingredientSchema
            }
        )
    }

    private val suggestionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = suggestionsSchema
            }
        )
    }

    private val autofillModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = autofillSchema
            }
        )
    }

    private val chatModel by lazy {
        Firebase.ai.generativeModel(modelName = MODEL_NAME)
    }

    suspend fun analyzeIngredientsFromImage(bitmap: Bitmap): Result<List<ScannedIngredientDraft>> {
        return try {
            val scaled = scaleBitmapIfNeeded(bitmap, maxDim = 1024)
            val response = withTimeout(TIMEOUT_MS) {
                ingredientModel.generateContent(
                    content {
                        image(scaled)
                        text(
                            "Bạn là chuyên gia nhận diện thực phẩm BếpAI. Hãy liệt kê tối đa 10 nguyên liệu " +
                                "nấu ăn nhìn thấy trong ảnh bằng tiếng Việt tự nhiên, kèm ước lượng định lượng và nhóm phù hợp."
                        )
                    }
                )
            }
            val raw = response.text ?: throw IllegalStateException("Trợ lý AI không trả về dữ liệu.")
            val root = JSONObject(raw)
            val arr = root.optJSONArray("ingredients") ?: JSONArray()
            val list = (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                ScannedIngredientDraft(
                    name = obj.optString("name").ifBlank { "Nguyên liệu" },
                    quantity = "Chưa nhập",
                    category = obj.optString("category").ifBlank { "Tươi sống" },
                    freshness = "Chưa đánh giá"
                )
            }
            if (list.isEmpty()) {
                Result.failure(IllegalStateException("Không nhận diện được nguyên liệu rõ ràng trong ảnh. Hãy thử góc chụp sáng hơn."))
            } else {
                Result.success(list)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Image recognition timed out", e)
            Result.failure(IllegalStateException("Phân tích ảnh quá thời gian (60s). Vui lòng thử lại."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Image recognition failed", e)
            Result.failure(e)
        }
    }

    suspend fun suggestRecipesFromIngredients(
        ingredients: List<String>,
        pantrySpices: List<String>,
        tasteFilter: String
    ): Result<List<AiDishSuggestion>> {
        return try {
            val prompt = buildString {
                appendLine("Bạn là BếpAI - Trợ lý đầu bếp Việt Nam thông minh.")
                appendLine("Nguyên liệu chính hiện có: ${ingredients.joinToString(", ")}.")
                if (pantrySpices.isNotEmpty()) {
                    appendLine("Gia vị sẵn có: ${pantrySpices.joinToString(", ")}.")
                } else {
                    appendLine("Người dùng chưa xác nhận có gia vị nào. Không mặc định có sẵn dầu ăn, muối, nước mắm hay các gia vị khác; ghi chúng vào nguyên liệu thiếu nếu cần.")
                }
                if (tasteFilter.isNotBlank()) {
                    appendLine("Ưu tiên phong cách nấu: $tasteFilter.")
                }
                appendLine("Hãy đề xuất đúng 3 món ăn Việt Nam ngon, thực tế, tận dụng tối đa nguyên liệu trên.")
                appendLine("Chỉ trả tên món, mô tả tối đa 1 câu, tổng thời gian nấu ước tính, danh sách tên nguyên liệu. Không viết bước nấu, định lượng, mẹo hay hướng dẫn chi tiết.")
            }

            val response = withTimeout(TIMEOUT_MS) {
                suggestionModel.generateContent(prompt)
            }
            val raw = response.text ?: throw IllegalStateException("Mô hình AI trả về dữ liệu trống.")
            val root = JSONObject(raw)
            val arr = root.optJSONArray("recipes") ?: JSONArray()
            val suggestions = (0 until minOf(arr.length(), 3)).map { idx ->
                val obj = arr.getJSONObject(idx)
                val names = obj.optJSONArray("ingredients") ?: JSONArray()
                val title = obj.optString("title").trim()
                require(title.isNotEmpty()) { "AI chưa trả tên món hợp lệ." }
                AiDishSuggestion(
                    recipe = UserRecipe(
                        id = "ai_${System.currentTimeMillis()}_$idx", title = title,
                        story = obj.optString("story"), prepMinutes = 0,
                        cookMinutes = obj.optInt("totalMinutes", 20).coerceIn(1, 240),
                        calories = 0, rating = 0.0, matchPercent = 0,
                        imageKey = "illustration",
                        authorName = "Trợ lý BếpAI", source = "ai", favorite = false,
                        ingredients = (0 until names.length()).map { RecipeIngredient(name = names.getString(it)) },
                        steps = emptyList(), tags = listOf("Gợi ý AI", tasteFilter)
                    ), savingsLabel = "Ý tưởng mới", missingIngredientsText = "",
                    substitutionTip = "", needsDetails = true
                )
            }
            require(suggestions.isNotEmpty()) { "AI chưa tìm được món phù hợp. Vui lòng thử lại." }
            Result.success(suggestions)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Recipe suggestion timed out", e)
            Result.failure(IllegalStateException("Gợi ý món ăn quá thời gian (60s). Vui lòng thử lại."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Recipe suggestion failed", e)
            Result.failure(e)
        }
    }

    suspend fun autofillRecipeDraft(dishTitle: String, requirements: String = ""): Result<UserRecipe> {
        return try {
            val prompt = "Hãy soạn công thức nấu món '$dishTitle' chuẩn vị Việt Nam bằng tiếng Việt, " +
                "chọn trường category thuộc đúng 1 trong 5 giá trị: ${CatalogData.recipeCategories.joinToString(", ")}, " +
                "đầy đủ nguyên liệu định lượng rõ ràng, các bước nấu chi tiết kèm thời gian (giây) và mẹo đầu bếp. " + requirements
            val response = withTimeout(TIMEOUT_MS) {
                autofillModel.generateContent(prompt)
            }
            val raw = response.text ?: throw IllegalStateException("Trợ lý AI không trả về dữ liệu.")
            val obj = JSONObject(raw)
            val ingArr = obj.optJSONArray("ingredients") ?: JSONArray()
            val ingredients = (0 until ingArr.length()).map { i ->
                val item = ingArr.getJSONObject(i)
                RecipeIngredient(
                    name = item.optString("name"),
                    amount = item.optString("amount", "1"),
                    unit = item.optString("unit", "phần"),
                    owned = true
                )
            }
            val stepArr = obj.optJSONArray("steps") ?: JSONArray()
            val steps = (0 until stepArr.length()).mapIndexed { sIdx, _ ->
                val s = stepArr.getJSONObject(sIdx)
                RecipeStep(
                    stepNumber = s.optInt("stepNumber", sIdx + 1).coerceAtLeast(1),
                    title = s.optString("title", "Bước ${sIdx + 1}"),
                    instruction = s.optString("instruction"),
                    durationSeconds = s.optInt("durationSeconds", 0).coerceIn(0, 14400),
                    heatLevel = s.optString("heatLevel", "Lửa vừa"),
                    tip = s.optString("tip")
                )
            }
            val rawCategory = obj.optString("category", "Món mặn")
            val normalizedCategory = rawCategory.takeIf { it in CatalogData.recipeCategories } ?: "Món mặn"
            Result.success(
                UserRecipe(
                    title = obj.optString("title", dishTitle),
                    story = obj.optString("story"),
                    category = normalizedCategory,
                    difficulty = obj.optString("difficulty", "Dễ"),
                    prepMinutes = obj.optInt("prepMinutes", 10).coerceIn(1, 180),
                    cookMinutes = obj.optInt("cookMinutes", 20).coerceIn(1, 240),
                    servings = obj.optInt("servings", 2).coerceIn(1, 12),
                    calories = obj.optInt("calories", 0).coerceIn(0, 2500),
                    aiTip = obj.optString("aiTip"),
                    source = "user",
                    ingredients = ingredients,
                    steps = steps,
                    tags = listOf("Tự động BếpAI")
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Autofill timed out", e)
            Result.failure(IllegalStateException("Tự động điền quá thời gian (60s)."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Autofill failed", e)
            Result.failure(e)
        }
    }

    fun streamChefChat(userMessage: String, contextSummary: String): Flow<String> = flow {
        val prompt = """
            Bạn là Trợ lý BếpAI - chuyên gia ẩm thực Việt Nam thân thiện, ngắn gọn và thực tế.
            Bối cảnh tủ lạnh / thực đơn hiện tại: $contextSummary
            Câu hỏi của người dùng: $userMessage
            Trả lời bằng tiếng Việt rõ ràng, có gạch đầu dòng dễ đọc và mẹo áp dụng ngay trong bếp.
        """.trimIndent()

        val accumulated = StringBuilder()
        withTimeout(TIMEOUT_MS) {
            chatModel.generateContentStream(prompt).collect { chunk ->
                val piece = chunk.text.orEmpty()
                if (piece.isNotEmpty()) {
                    accumulated.append(piece)
                    emit(accumulated.toString())
                }
            }
        }
    }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDim && height <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / width, maxDim.toFloat() / height)
        val newW = (width * ratio).toInt().coerceAtLeast(1)
        val newH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}
