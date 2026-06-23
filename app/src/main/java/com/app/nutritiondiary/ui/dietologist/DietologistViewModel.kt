package com.app.nutritiondiary.ui.dietologist

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.nutritiondiary.data.local.dao.AiMealPlanDao
import com.app.nutritiondiary.data.local.dao.ChatDao
import com.app.nutritiondiary.data.local.dao.DishDao
import com.app.nutritiondiary.data.local.dao.DiaryDao
import com.app.nutritiondiary.data.local.entity.AiMealPlanEntity
import com.app.nutritiondiary.data.local.entity.ChatMessageEntity
import com.app.nutritiondiary.data.local.entity.DishEntity
import com.app.nutritiondiary.data.local.entity.DiaryEntryEntity
import com.app.nutritiondiary.data.remote.GigaChatApi
import com.app.nutritiondiary.data.remote.GigaChatAuth
import com.app.nutritiondiary.data.remote.dto.GigaChatMessage
import com.app.nutritiondiary.data.remote.dto.GigaChatRequest
import com.app.nutritiondiary.domain.model.MealItem
import com.app.nutritiondiary.domain.model.MealPlan
import com.app.nutritiondiary.domain.model.UserProfile
import com.app.nutritiondiary.domain.model.Goal
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Calendar
import kotlin.math.roundToInt

class DietologistViewModel(
    private val userId: Long,
    private val chatDao: ChatDao,
    private val aiMealPlanDao: AiMealPlanDao,
    private val dishDao: DishDao,
    private val diaryDao: DiaryDao,
    private val api: GigaChatApi
) : ViewModel() {

    val messages = chatDao.getAllMessages(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    var inputText by mutableStateOf("")
        private set

    var currentMealPlan by mutableStateOf<MealPlan?>(null)
        private set

    var isLoading by mutableStateOf(false)
        private set

    private var lastPortionLimit: Int = 400
    private var lastUserAllergens: List<String> = emptyList()
    private var lastGeneratedTargetCalories: Int = 2000

    private var cachedDishes: List<DishEntity> = emptyList()

    private suspend fun getDishes(): List<DishEntity> {
        if (cachedDishes.isEmpty()) {
            cachedDishes = dishDao.getAiGenerationDishes()
        }
        return cachedDishes
    }

    data class AiProductSelection(
        @SerializedName("breakfast") val breakfast: List<String>,
        @SerializedName("lunch") val lunch: List<String>,
        @SerializedName("dinner") val dinner: List<String>,
        @SerializedName("snacks") val snacks: List<String>
    )

    fun onInputChange(text: String) { inputText = text }

    fun sendMessage() {
        val text = inputText.trim()
        if (text.isEmpty()) return
        inputText = ""

        viewModelScope.launch {
            chatDao.insert(
                ChatMessageEntity(
                    userId = userId,
                    role = "user",
                    content = text
                )
            )

            if (currentMealPlan != null && isMealPlanEditRequest(text)) {
                refineMealPlan(text)
            } else {
                getAiResponse(text)
            }
        }
    }

    private fun isMealPlanEditRequest(text: String): Boolean {
        val t = text
            .lowercase()
            .replace('ё', 'е')
            .replace(Regex("\\s+"), " ")
            .trim()

        val questionStarters = listOf(
            "сколько",
            "что",
            "почему",
            "зачем",
            "как",
            "какой",
            "какая",
            "какие",
            "можно ли",
            "нужно ли",
            "стоит ли",
            "расскажи",
            "объясни",
            "подскажи"
        )

        val startsAsQuestion = questionStarters.any { starter ->
            t == starter || t.startsWith("$starter ")
        }

        val editCommands = listOf(
            "измени",
            "изменить",
            "поменяй",
            "поменять",
            "замени",
            "заменить",
            "убери",
            "убрать",
            "исключи",
            "исключить",
            "удали",
            "удалить",
            "добавь",
            "добавить",
            "включи",
            "включить",
            "уменьши",
            "уменьшить",
            "увеличь",
            "увеличить",
            "снизь",
            "снизить",
            "повысь",
            "повысить",
            "убавь",
            "убавить",
            "сделай меньше",
            "сделай больше",
            "сделай рацион",
            "пересчитай",
            "пересчитать",
            "скорректируй",
            "скорректировать",
            "отредактируй",
            "отредактировать",
            "переделай",
            "переделать",
            "перегенерируй",
            "перегенерировать",
            "составь заново",
            "другой рацион",
            "другой вариант",
            "новый рацион",
            "новый вариант",
            "хочу без",
            "сделай без",
            "давай без"
        )

        val hasEditCommand = editCommands.any { command ->
            t.contains(command)
        }

        if (!hasEditCommand) return false

        if (startsAsQuestion) return false

        return true
    }

    // ==================== ГЛАВНАЯ ГЕНЕРАЦИЯ ====================

    fun generateMealPlan(profile: UserProfile, targetCalories: Double) {
        viewModelScope.launch {
            isLoading = true
            lastUserAllergens = profile.allergies
            val target = targetCalories.toInt()
            lastGeneratedTargetCalories = target

            chatDao.insert(ChatMessageEntity(userId = userId, role = "user",
                content = "Составь мне рацион на $target ккал"))

            try {
                val token = "Bearer ${GigaChatAuth.getAccessToken()}"
                if (target !in 500..6000) {
                    chatDao.insert(ChatMessageEntity(userId = userId, role = "assistant",
                        content = "⚠️ Некорректная дневная норма калорий ($target ккал)."))
                    isLoading = false
                    return@launch
                }

                val portionLimit = when (profile.goal) {
                    Goal.GAIN_MUSCLE -> 600
                    Goal.LOSE_WEIGHT -> 400
                    Goal.MAINTAIN -> 500
                }
                lastPortionLimit = portionLimit

                val dishes = getDishes()
                    .filter { !hasForbiddenAllergen(it, profile.allergies) }
                val prompt = buildSelectionPrompt(profile, target, dishes)
                val request = GigaChatRequest(
                    model = "GigaChat",
                    messages = listOf(
                        GigaChatMessage(role = "system",
                            content = "Ты — диетолог. Выбирай продукты только из предоставленного списка. " +
                                    "Не придумывай новых названий. Отвечай строго JSON."),
                        GigaChatMessage(role = "user", content = prompt)
                    ),
                    temperature = 0.3,
                    max_tokens = 1000
                )
                val response = api.generateMealPlan(token, request)
                val json = response.choices.first().message.content
                    .replace("```json", "").replace("```", "").trim()

                Log.d("Dietologist", "ИИ выбрал: $json")

                var selection = try {
                    Gson().fromJson(json, AiProductSelection::class.java)
                } catch (e: Exception) {
                    Log.e("Dietologist", "Ошибка парсинга: ${e.message}")
                    val bf = dishes.filter { it.category == "breakfast" }.shuffled().take(2).map { it.name }
                    val lu = dishes.filter { it.category == "lunch" }.shuffled().take(3).map { it.name }
                    val dn = dishes.filter { it.category == "dinner" }.shuffled().take(2).map { it.name }
                    val sn = dishes.filter { it.category == "snack" }.shuffled().take(2).map { it.name }
                    AiProductSelection(bf, lu, dn, sn)
                }

                selection = filterExistingProducts(selection, dishes)
                selection = removeAllergenProducts(selection, dishes, profile.allergies)
                selection = enforceMinimumRealProducts(selection, dishes, profile.allergies)

                val bfCal = (target * 0.28).toInt()
                val luCal = (target * 0.38).toInt()
                val dnCal = (target * 0.27).toInt()
                val snCal = target - bfCal - luCal - dnCal

                val breakfastItems = calculateWeights(selection.breakfast, bfCal, portionLimit)
                val lunchItems = calculateWeights(selection.lunch, luCal, portionLimit)
                val dinnerItems = calculateWeights(selection.dinner, dnCal, portionLimit)
                val snackItems = calculateWeights(selection.snacks, snCal, portionLimit)

                val namedPlan = MealPlan(breakfastItems, lunchItems, dinnerItems, snackItems)

                currentMealPlan = namedPlan

                val totalCal = namedPlan.totalCalories()
                val prot = namedPlan.totalProtein().toInt()
                val fat = namedPlan.totalFat().toInt()
                val carb = namedPlan.totalCarbs().toInt()

                chatDao.insert(ChatMessageEntity(
                    userId = userId, role = "assistant",
                    content = "Рацион готов! Всего $totalCal ккал. Б: ${prot}г, Ж: ${fat}г, У: ${carb}г"
                ))
            } catch (e: Exception) {
                Log.e("Dietologist", "ОШИБКА ГЕНЕРАЦИИ", e)

                chatDao.insert(
                    ChatMessageEntity(
                        userId = userId,
                        role = "assistant",
                        content = "Ошибка генерации: ${e.message ?: e::class.java.simpleName}"
                    )
                )
            } finally {
                isLoading = false
            }
        }
    }

    // ==================== ГАРАНТИРОВАННОЕ ДОПОЛНЕНИЕ ====================

    private fun normalizeAllergen(value: String): String {
        val v = value.trim().lowercase()

        return when {
            v.contains("молок") || v.contains("молоч") -> "молоко"
            v.contains("орех") -> "орехи"
            v.contains("глют") -> "глютен"
            v.contains("яйц") -> "яйца"
            v.contains("рыб") -> "рыба"
            v.contains("соев") || v.contains("соя") -> "соевые"
            else -> v
        }
    }

    private fun hasForbiddenAllergen(dish: DishEntity, allergens: List<String>): Boolean {
        val forbidden = allergens
            .map(::normalizeAllergen)
            .filter { it.isNotBlank() }
            .toSet()

        if (forbidden.isEmpty()) return false

        return dish.allergens
            .split(",")
            .map(::normalizeAllergen)
            .filter { it.isNotBlank() }
            .any { it in forbidden }
    }

    private fun enforceMinimumRealProducts(
        sel: AiProductSelection,
        dishes: List<DishEntity>,
        allergens: List<String>
    ): AiProductSelection {
        fun List<String>.fillGuaranteed(min: Int, category: String): List<String> {
            val real = this.filter { name ->
                dishes.any { dish ->
                    dish.name.equals(name, ignoreCase = true) &&
                            !hasForbiddenAllergen(dish, allergens)
                }
            }
            if (real.size >= min) return real

            val existingNames = real.map { it.lowercase() }.toSet()
            val extras = dishes
                .filter { dish ->
                    dish.category == category &&
                            dish.isForAiGeneration &&
                            dish.name.lowercase() !in existingNames &&
                            !hasForbiddenAllergen(dish, allergens)
                }
                .shuffled()
                .take(min - real.size)
                .map { it.name }

            return real + extras
        }

        return sel.copy(
            breakfast = sel.breakfast.fillGuaranteed(2, "breakfast"),
            lunch = sel.lunch.fillGuaranteed(3, "lunch"),
            dinner = sel.dinner.fillGuaranteed(2, "dinner"),
            snacks = sel.snacks.fillGuaranteed(2, "snack")
        )
    }

    private fun filterExistingProducts(sel: AiProductSelection, dishes: List<DishEntity>): AiProductSelection {
        fun List<String>.keepExisting() = filter { name ->
            dishes.any { it.name.equals(name, ignoreCase = true) }
        }
        return sel.copy(
            breakfast = sel.breakfast.keepExisting(),
            lunch = sel.lunch.keepExisting(),
            dinner = sel.dinner.keepExisting(),
            snacks = sel.snacks.keepExisting()
        )
    }

    private fun removeAllergenProducts(
        sel: AiProductSelection,
        dishes: List<DishEntity>,
        allergens: List<String>
    ): AiProductSelection {
        if (allergens.isEmpty()) return sel

        fun List<String>.safe() = filter { name ->
            val dish = dishes.find { it.name.equals(name, ignoreCase = true) }
                ?: return@filter false

            !hasForbiddenAllergen(dish, allergens)
        }

        return sel.copy(
            breakfast = sel.breakfast.safe(),
            lunch = sel.lunch.safe(),
            dinner = sel.dinner.safe(),
            snacks = sel.snacks.safe()
        )
    }

    // ==================== РАСЧЁТ ВЕСОВ ====================

    private suspend fun calculateWeights(
        names: List<String>,
        targetCal: Int,
        maxGram: Int
    ): List<MealItem> {
        val dishes = getDishes()

        val products = names.mapNotNull { name ->
            dishes.find { it.name.equals(name, ignoreCase = true) }
        }

        if (products.isEmpty()) {
            return listOf(
                MealItem(
                    name = "Неизвестный продукт",
                    calories = targetCal.coerceAtLeast(1),
                    protein = 0.0,
                    fat = 0.0,
                    carbs = 0.0,
                    grams = 100
                )
            )
        }

        val priority = listOf(
            "meat",
            "fish",
            "garnish",
            "vegetable",
            "dairy",
            "fruit",
            "nuts",
            "bread",
            "snack",
            "drink",
            "oil",
            "breakfast"
        )

        val sorted = products.sortedBy { product ->
            priority.indexOf(product.type).let { index ->
                if (index >= 0) index else 100
            }
        }

        val minMap = mapOf(
            "meat" to 120,
            "fish" to 120,
            "garnish" to 100,
            "vegetable" to 80,
            "dairy" to 100,
            "fruit" to 100,
            "nuts" to 15,
            "oil" to 5,
            "bread" to 30,
            "snack" to 30,
            "drink" to 150,
            "breakfast" to 100
        )

        fun createItem(product: DishEntity, grams: Int): MealItem {
            val safeGrams = grams.coerceIn(1, maxGram)

            return MealItem(
                name = product.name,
                calories = (product.caloriesPer100g * safeGrams / 100.0).roundToInt().coerceAtLeast(1),
                protein = round1(product.proteinPer100g * safeGrams / 100.0),
                fat = round1(product.fatPer100g * safeGrams / 100.0),
                carbs = round1(product.carbsPer100g * safeGrams / 100.0),
                grams = safeGrams
            )
        }

        val items = sorted.map { product ->
            val startGrams = minMap[product.type] ?: 80
            createItem(product, startGrams)
        }.toMutableList()

        val startCalories = items.sumOf { it.calories }

        if (startCalories <= 0) {
            return items
        }

        // Если минимальные порции уже больше цели,
        // уменьшаем ВСЕ продукты пропорционально, а не один продукт до 1 г.
        if (startCalories > targetCal) {
            val factor = targetCal.toDouble() / startCalories.toDouble()

            return sorted.mapIndexed { index, product ->
                val oldItem = items[index]
                val newGrams = (oldItem.grams * factor)
                    .roundToInt()
                    .coerceIn(10, maxGram)

                createItem(product, newGrams)
            }
        }

        // Если калорий не хватает, равномерно добираем до цели.
        var remaining = targetCal - startCalories

        while (remaining > 10) {
            var addedSomething = false

            for (i in items.indices) {
                if (remaining <= 10) break

                val product = sorted[i]
                val currentItem = items[i]

                if (currentItem.grams >= maxGram) continue

                val addGrams = 10.coerceAtMost(maxGram - currentItem.grams)
                if (addGrams <= 0) continue

                val newGrams = currentItem.grams + addGrams
                val newItem = createItem(product, newGrams)

                val addedCalories = newItem.calories - currentItem.calories
                if (addedCalories <= 0) continue

                items[i] = newItem
                remaining -= addedCalories
                addedSomething = true
            }

            if (!addedSomething) break
        }

        // Финальная мягкая корректировка, чтобы попасть ближе к цели.
        val currentTotal = items.sumOf { it.calories }
        val diff = targetCal - currentTotal

        if (kotlin.math.abs(diff) > 15) {
            val indexToAdjust = sorted.indexOfFirst {
                it.type in listOf("meat", "fish", "garnish", "breakfast", "dairy")
            }.takeIf { it >= 0 } ?: 0

            val product = sorted[indexToAdjust]
            val currentItem = items[indexToAdjust]

            val caloriesPerGram = product.caloriesPer100g / 100.0

            if (caloriesPerGram > 0) {
                val gramsDiff = (diff / caloriesPerGram)
                    .roundToInt()

                val newGrams = (currentItem.grams + gramsDiff)
                    .coerceIn(10, maxGram)

                items[indexToAdjust] = createItem(product, newGrams)
            }
        }

        return items
    }

    private fun round1(v: Double) = (v * 10).roundToInt() / 10.0

    // ==================== КРАСИВЫЕ НАЗВАНИЯ ====================

    private suspend fun beautifyNames(token: String, plan: MealPlan): MealPlan {
        suspend fun List<MealItem>.renameIfNeeded(): List<MealItem> {
            if (isEmpty()) return this
            if (size == 1 && !first().name.startsWith("Ошибка") && !first().name.startsWith("Неизвестный")) {
                val newName = getBeautifulName(token, this)
                if (newName != null) return listOf(first().copy(name = newName))
            }
            return this
        }
        return plan.copy(
            breakfast = plan.breakfast.renameIfNeeded(),
            lunch = plan.lunch.renameIfNeeded(),
            dinner = plan.dinner.renameIfNeeded(),
            snacks = plan.snacks.renameIfNeeded()
        )
    }

    private suspend fun getBeautifulName(token: String, items: List<MealItem>): String? {
        if (items.isEmpty()) return null
        val description = items.joinToString(" + ") { "${it.name} ${it.grams}г" }
        val prompt = "Назови красиво блюдо (1-3 слова): $description\nОтвет: ТОЛЬКО название."
        val request = GigaChatRequest(model = "GigaChat",
            messages = listOf(GigaChatMessage(role = "user", content = prompt)),
            temperature = 0.5, max_tokens = 30)
        return try {
            api.generateMealPlan(token, request).choices.first().message.content.trim().replace("\"", "")
        } catch (_: Exception) { null }
    }

    private fun MealPlan.totalCalories() = breakfast.sumOf { it.calories } + lunch.sumOf { it.calories } + dinner.sumOf { it.calories } + snacks.sumOf { it.calories }
    private fun MealPlan.totalProtein() = breakfast.sumOf { it.protein } + lunch.sumOf { it.protein } + dinner.sumOf { it.protein } + snacks.sumOf { it.protein }
    private fun MealPlan.totalFat() = breakfast.sumOf { it.fat } + lunch.sumOf { it.fat } + dinner.sumOf { it.fat } + snacks.sumOf { it.fat }
    private fun MealPlan.totalCarbs() = breakfast.sumOf { it.carbs } + lunch.sumOf { it.carbs } + dinner.sumOf { it.carbs } + snacks.sumOf { it.carbs }

    fun regenerateMealPlan(profile: UserProfile, targetCalories: Double) {
        currentMealPlan = null
        generateMealPlan(profile, targetCalories)
    }

    // ==================== КОРРЕКТИРОВКА (исправленная) ====================

    private enum class MealSlot {
        BREAKFAST,
        LUNCH,
        DINNER,
        SNACKS
    }

    private enum class MealEditAction {
        REMOVE,
        ADD,
        REPLACE
    }

    private data class ParsedMealEdit(
        val action: MealEditAction,
        val fromDish: DishEntity? = null,
        val toDish: DishEntity? = null,
        val slot: MealSlot? = null
    )

    private fun normalizeUserText(text: String): String {
        return text
            .lowercase()
            .replace('ё', 'е')
            .replace(Regex("[,.:;!?()\\[\\]\"]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun detectMealSlot(text: String): MealSlot? {
        val normalized = normalizeUserText(text)

        return when {
            listOf("завтрак", "завтрака", "на завтрак", "в завтрак").any { normalized.contains(it) } -> {
                MealSlot.BREAKFAST
            }

            listOf("обед", "обеда", "на обед", "в обед").any { normalized.contains(it) } -> {
                MealSlot.LUNCH
            }

            listOf("ужин", "ужина", "на ужин", "в ужин").any { normalized.contains(it) } -> {
                MealSlot.DINNER
            }

            listOf("перекус", "перекусы", "перекусов", "в перекус", "на перекус").any { normalized.contains(it) } -> {
                MealSlot.SNACKS
            }

            else -> null
        }
    }

    private fun findDishMention(
        text: String,
        dishes: List<DishEntity>,
        excludeDish: DishEntity? = null
    ): DishEntity? {
        val normalizedText = normalizeUserText(text)

        if (normalizedText.isBlank()) return null

        return dishes
            .filter { dish -> dish.id != excludeDish?.id }
            .mapNotNull { dish ->
                val dishName = normalizeUserText(dish.name)
                val dishWords = dishName
                    .split(" ")
                    .map { it.trim() }
                    .filter { it.length >= 4 }

                val score = when {
                    normalizedText.contains(dishName) -> {
                        1000 + dishName.length
                    }

                    dishWords.any { word ->
                        normalizedText.contains(word) ||
                                normalizedText.contains(word.take(5)) ||
                                word.contains(normalizedText)
                    } -> {
                        100 + dishWords.count { word ->
                            normalizedText.contains(word) ||
                                    normalizedText.contains(word.take(5)) ||
                                    word.contains(normalizedText)
                        }
                    }

                    else -> 0
                }

                if (score > 0) {
                    dish to score
                } else {
                    null
                }
            }
            .maxByOrNull { it.second }
            ?.first
    }

    private fun removeCommandWords(text: String): String {
        return normalizeUserText(text)
            .replace("убери", "")
            .replace("убрать", "")
            .replace("удали", "")
            .replace("удалить", "")
            .replace("исключи", "")
            .replace("исключить", "")
            .replace("добавь", "")
            .replace("добавить", "")
            .replace("включи", "")
            .replace("включить", "")
            .replace("замени", "")
            .replace("заменить", "")
            .replace("поменяй", "")
            .replace("поменять", "")
            .replace("из рациона", "")
            .replace("в рацион", "")
            .replace("моем рационе", "")
            .replace("моём рационе", "")
            .replace("рационе", "")
            .replace("рацион", "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun parseMealEditInstruction(
        userMessage: String,
        dishes: List<DishEntity>
    ): ParsedMealEdit? {
        val normalized = normalizeUserText(userMessage)
        val slot = detectMealSlot(userMessage)

        val isReplace = listOf(
            "замени",
            "заменить",
            "поменяй",
            "поменять"
        ).any { normalized.contains(it) }

        if (isReplace && normalized.contains(" на ")) {
            val parts = normalized.split(" на ", limit = 2)

            if (parts.size == 2) {
                val fromPart = removeCommandWords(parts[0])
                val toPart = removeCommandWords(parts[1])

                val fromDish = findDishMention(fromPart, dishes)
                val toDish = findDishMention(toPart, dishes, excludeDish = fromDish)

                if (fromDish != null && toDish != null) {
                    return ParsedMealEdit(
                        action = MealEditAction.REPLACE,
                        fromDish = fromDish,
                        toDish = toDish,
                        slot = slot
                    )
                }
            }
        }

        val isRemove = listOf(
            "убери",
            "убрать",
            "удали",
            "удалить",
            "исключи",
            "исключить",
            "сделай без",
            "давай без",
            "хочу без",
            "без "
        ).any { normalized.contains(it) }

        if (isRemove) {
            val cleaned = removeCommandWords(normalized)
            val fromDish = findDishMention(cleaned, dishes)

            if (fromDish != null) {
                return ParsedMealEdit(
                    action = MealEditAction.REMOVE,
                    fromDish = fromDish,
                    slot = slot
                )
            }
        }

        val isAdd = listOf(
            "добавь",
            "добавить",
            "включи",
            "включить",
            "хочу добавить"
        ).any { normalized.contains(it) }

        if (isAdd) {
            val cleaned = removeCommandWords(normalized)
            val toDish = findDishMention(cleaned, dishes)

            if (toDish != null) {
                return ParsedMealEdit(
                    action = MealEditAction.ADD,
                    toDish = toDish,
                    slot = slot
                )
            }
        }

        return null
    }

    private fun inferSlotByDish(dish: DishEntity): MealSlot {
        return when (dish.category) {
            "breakfast" -> MealSlot.BREAKFAST
            "lunch" -> MealSlot.LUNCH
            "dinner" -> MealSlot.DINNER
            "snack" -> MealSlot.SNACKS
            else -> MealSlot.SNACKS
        }
    }

    private fun MutableList<String>.removeDishName(dish: DishEntity): Boolean {
        val oldSize = size

        removeAll { itemName ->
            itemName.equals(dish.name, ignoreCase = true) ||
                    itemName.contains(dish.name, ignoreCase = true) ||
                    dish.name.contains(itemName, ignoreCase = true)
        }

        return size != oldSize
    }

    private fun MutableList<String>.addDishIfMissing(dish: DishEntity) {
        val exists = any { it.equals(dish.name, ignoreCase = true) }

        if (!exists) {
            add(dish.name)
        }
    }

    private fun MutableList<String>.replaceDishName(
        fromDish: DishEntity,
        toDish: DishEntity
    ): Boolean {
        var replaced = false

        for (index in indices) {
            val itemName = this[index]

            val isMatch = itemName.equals(fromDish.name, ignoreCase = true) ||
                    itemName.contains(fromDish.name, ignoreCase = true) ||
                    fromDish.name.contains(itemName, ignoreCase = true)

            if (isMatch) {
                this[index] = toDish.name
                replaced = true
            }
        }

        return replaced
    }

    private suspend fun tryApplyControlledMealEdit(
        oldPlan: MealPlan,
        userMessage: String,
        dishes: List<DishEntity>,
        targetCal: Int,
        explanation: String
    ): Boolean {
        val edit = parseMealEditInstruction(userMessage, dishes) ?: return false

        val breakfastNames = oldPlan.breakfast.map { it.name }.toMutableList()
        val lunchNames = oldPlan.lunch.map { it.name }.toMutableList()
        val dinnerNames = oldPlan.dinner.map { it.name }.toMutableList()
        val snackNames = oldPlan.snacks.map { it.name }.toMutableList()

        fun namesBySlot(slot: MealSlot): MutableList<String> {
            return when (slot) {
                MealSlot.BREAKFAST -> breakfastNames
                MealSlot.LUNCH -> lunchNames
                MealSlot.DINNER -> dinnerNames
                MealSlot.SNACKS -> snackNames
            }
        }

        fun allSlots(): List<MealSlot> {
            return listOf(
                MealSlot.BREAKFAST,
                MealSlot.LUNCH,
                MealSlot.DINNER,
                MealSlot.SNACKS
            )
        }

        var changed = false
        var actionMessage = ""

        when (edit.action) {
            MealEditAction.REMOVE -> {
                val dish = edit.fromDish ?: return false
                val targetSlots = edit.slot?.let { listOf(it) } ?: allSlots()

                targetSlots.forEach { slot ->
                    val removed = namesBySlot(slot).removeDishName(dish)
                    if (removed) changed = true
                }

                actionMessage = if (changed) {
                    "Убрал продукт: ${dish.name}."
                } else {
                    "Продукт ${dish.name} уже отсутствует в рационе."
                }
            }

            MealEditAction.ADD -> {
                val dish = edit.toDish ?: return false
                val targetSlot = edit.slot ?: inferSlotByDish(dish)

                namesBySlot(targetSlot).addDishIfMissing(dish)
                changed = true

                actionMessage = "Добавил продукт: ${dish.name}."
            }

            MealEditAction.REPLACE -> {
                val fromDish = edit.fromDish ?: return false
                val toDish = edit.toDish ?: return false

                val targetSlots = edit.slot?.let { listOf(it) } ?: allSlots()
                var replacedSlot: MealSlot? = null

                targetSlots.forEach { slot ->
                    val replaced = namesBySlot(slot).replaceDishName(fromDish, toDish)

                    if (replaced) {
                        changed = true
                        replacedSlot = slot
                    }
                }

                if (!changed) {
                    val slotForNewDish = edit.slot ?: inferSlotByDish(toDish)
                    namesBySlot(slotForNewDish).addDishIfMissing(toDish)
                    changed = true
                } else {
                    val slotForNewDish = replacedSlot ?: edit.slot ?: inferSlotByDish(toDish)
                    namesBySlot(slotForNewDish).addDishIfMissing(toDish)
                }

                actionMessage = "Заменил ${fromDish.name} на ${toDish.name}."
            }
        }

        fun fillMinimumProducts(
            names: MutableList<String>,
            category: String,
            minCount: Int,
            blockedDish: DishEntity?
        ) {
            val existing = names.map { it.lowercase() }.toSet()

            val extras = dishes
                .filter { dish ->
                    dish.category == category &&
                            dish.isForAiGeneration &&
                            dish.name.lowercase() !in existing &&
                            dish.id != blockedDish?.id &&
                            !hasForbiddenAllergen(dish, lastUserAllergens)
                }
                .shuffled()
                .take((minCount - names.size).coerceAtLeast(0))
                .map { it.name }

            names.addAll(extras)
        }

        val blockedDish = when (edit.action) {
            MealEditAction.REMOVE -> edit.fromDish
            MealEditAction.REPLACE -> edit.fromDish
            MealEditAction.ADD -> null
        }

        fillMinimumProducts(breakfastNames, "breakfast", 2, blockedDish)
        fillMinimumProducts(lunchNames, "lunch", 3, blockedDish)
        fillMinimumProducts(dinnerNames, "dinner", 2, blockedDish)
        fillMinimumProducts(snackNames, "snack", 2, blockedDish)

        val bfCal = (targetCal * 0.28).toInt()
        val luCal = (targetCal * 0.38).toInt()
        val dnCal = (targetCal * 0.27).toInt()
        val snCal = targetCal - bfCal - luCal - dnCal

        val finalPlan = MealPlan(
            breakfast = calculateWeights(breakfastNames, bfCal, lastPortionLimit),
            lunch = calculateWeights(lunchNames, luCal, lastPortionLimit),
            dinner = calculateWeights(dinnerNames, dnCal, lastPortionLimit),
            snacks = calculateWeights(snackNames, snCal, lastPortionLimit)
        )

        currentMealPlan = finalPlan

        val fullMessage = buildString {
            if (explanation.isNotBlank()) {
                append(explanation)
                append("\n")
            }

            append(actionMessage)
            append("\n")
            append("Рацион обновлён: ${finalPlan.totalCalories()} ккал")
        }

        chatDao.insert(
            ChatMessageEntity(
                userId = userId,
                role = "assistant",
                content = fullMessage
            )
        )

        return true
    }

    private fun extractCaloriesFromText(text: String): Int? {
        val normalized = text.lowercase().replace('ё', 'е')

        val regex = Regex("""(\d{3,4})\s*(ккал|калор|калорий)?""")

        return regex
            .findAll(normalized)
            .mapNotNull { match ->
                match.groupValues[1].toIntOrNull()
            }
            .firstOrNull { it in 500..6000 }
    }

    private fun resolveTargetCalories(
        userMessage: String,
        currentCalories: Int
    ): Int {
        val normalized = userMessage.lowercase().replace('ё', 'е')

        val explicitCalories = extractCaloriesFromText(normalized)
        if (explicitCalories != null) {
            lastGeneratedTargetCalories = explicitCalories
            return explicitCalories
        }

        val asksForOwnNorm = listOf(
            "моя норма",
            "моей нормы",
            "мою норму",
            "до нормы",
            "к норме",
            "норма калорий",
            "нормы калорий",
            "дневная норма",
            "дневной нормы"
        ).any { normalized.contains(it) }

        if (asksForOwnNorm && lastGeneratedTargetCalories in 500..6000) {
            return lastGeneratedTargetCalories
        }

        val mentionsCalories = listOf("калор", "ккал")
            .any { normalized.contains(it) }

        val wantLower = mentionsCalories && listOf(
            "меньше",
            "снизь",
            "снизить",
            "убавь",
            "убавить",
            "уменьш",
            "слишком много",
            "перебор",
            "много калор",
            "слишком калор"
        ).any { normalized.contains(it) }

        val wantHigher = mentionsCalories && listOf(
            "больше",
            "увелич",
            "добавь калор",
            "набрать",
            "побольше",
            "добери",
            "прибав"
        ).any { normalized.contains(it) }

        return when {
            wantLower -> {
                if (lastGeneratedTargetCalories in 500..6000) {
                    lastGeneratedTargetCalories
                } else {
                    (currentCalories * 0.85).toInt().coerceAtLeast(500)
                }
            }

            wantHigher -> {
                if (
                    lastGeneratedTargetCalories in 500..6000 &&
                    currentCalories < lastGeneratedTargetCalories
                ) {
                    lastGeneratedTargetCalories
                } else {
                    (currentCalories * 1.15).toInt().coerceAtMost(6000)
                }
            }

            lastGeneratedTargetCalories in 500..6000 -> {
                lastGeneratedTargetCalories
            }

            else -> currentCalories
        }
    }

    private suspend fun refineMealPlan(userMessage: String) {
        if (!isMealPlanEditRequest(userMessage)) {
            getAiResponse(userMessage)
            return
        }

        val oldPlan = currentMealPlan ?: return

        isLoading = true

        try {
            val token = "Bearer ${GigaChatAuth.getAccessToken()}"
            val dishes = getDishes()
                .filter { !hasForbiddenAllergen(it, lastUserAllergens) }

            val currentCal = oldPlan.totalCalories()
            val targetCal = resolveTargetCalories(userMessage, currentCal)

            val normalizedMessage = userMessage.lowercase().replace('ё', 'е')

            val explanation = when {
                extractCaloriesFromText(userMessage) != null -> {
                    "Пересчитываю рацион на $targetCal ккал."
                }

                listOf(
                    "моя норма",
                    "моей нормы",
                    "мою норму",
                    "до нормы",
                    "к норме",
                    "норма калорий",
                    "нормы калорий",
                    "дневная норма",
                    "дневной нормы"
                ).any { normalizedMessage.contains(it) } -> {
                    "Снижаю калорийность до вашей дневной нормы ($targetCal ккал)."
                }

                targetCal < currentCal -> {
                    "Снижаю калорийность примерно до $targetCal ккал."
                }

                targetCal > currentCal -> {
                    "Повышаю калорийность примерно до $targetCal ккал."
                }

                else -> ""
            }

            val wasEditedLocally = tryApplyControlledMealEdit(
                oldPlan = oldPlan,
                userMessage = userMessage,
                dishes = dishes,
                targetCal = targetCal,
                explanation = explanation
            )

            if (wasEditedLocally) {
                return
            }

            val prompt = buildRefinePrompt(userMessage, oldPlan, targetCal, dishes)

            val request = GigaChatRequest(
                model = "GigaChat",
                messages = listOf(
                    GigaChatMessage(
                        role = "system",
                        content = "Ты диетолог. Отвечай ТОЛЬКО JSON с полями breakfast, lunch, dinner, snacks."
                    ),
                    GigaChatMessage(role = "user", content = prompt)
                ),
                temperature = 0.3,
                max_tokens = 1000
            )

            val resp = api.generateMealPlan(token, request)
            val json = resp.choices.first().message.content
                .replace("```json", "")
                .replace("```", "")
                .trim()

            var newSel = try {
                Gson().fromJson(json, AiProductSelection::class.java)
            } catch (_: Exception) {
                applyLocalEdit(
                    oldPlan = oldPlan,
                    message = userMessage,
                    dishes = dishes,
                    targetCal = targetCal
                )
                return
            }

            newSel = filterExistingProducts(newSel, dishes)
            newSel = removeAllergenProducts(newSel, dishes, lastUserAllergens)
            newSel = enforceMinimumRealProducts(newSel, dishes, lastUserAllergens)

            val bfCal = (targetCal * 0.28).toInt()
            val luCal = (targetCal * 0.38).toInt()
            val dnCal = (targetCal * 0.27).toInt()
            val snCal = targetCal - bfCal - luCal - dnCal

            val plan = MealPlan(
                calculateWeights(newSel.breakfast, bfCal, lastPortionLimit),
                calculateWeights(newSel.lunch, luCal, lastPortionLimit),
                calculateWeights(newSel.dinner, dnCal, lastPortionLimit),
                calculateWeights(newSel.snacks, snCal, lastPortionLimit)
            )

            currentMealPlan = plan

            val msg = if (explanation.isNotEmpty()) {
                "$explanation\nРацион обновлён: ${plan.totalCalories()} ккал"
            } else {
                "Рацион обновлён: ${plan.totalCalories()} ккал"
            }

            chatDao.insert(
                ChatMessageEntity(
                    userId = userId,
                    role = "assistant",
                    content = msg
                )
            )
        } catch (e: Exception) {
            chatDao.insert(
                ChatMessageEntity(
                    userId = userId,
                    role = "assistant",
                    content = "Не удалось обновить рацион: ${e.message ?: "ошибка связи"}"
                )
            )
        } finally {
            isLoading = false
        }
    }

    private fun buildRefinePrompt(userMessage: String, oldPlan: MealPlan, targetCal: Int, dishes: List<DishEntity>): String {
        val list = dishes.joinToString("\n") { "- ${it.name}" }
        return """
            Пользователь просит изменить рацион: "$userMessage"
            Текущий рацион (JSON): ${Gson().toJson(oldPlan)}
            Необходимая калорийность: $targetCal ккал.
            Доступные продукты:
            $list
            Предложи новый набор продуктов (только названия) в формате JSON.
            Не придумывай новые названия, используй только продукты из списка.
        """.trimIndent()
    }

    private suspend fun applyLocalEdit(
        oldPlan: MealPlan,
        message: String,
        dishes: List<DishEntity>,
        targetCal: Int = oldPlan.totalCalories()
    ) {
        val normalizedMessage = message
            .lowercase()
            .replace('ё', 'е')

        val wordsToRemove = normalizedMessage
            .split(" ", ",", ".", "!", "?", ":", ";")
            .map { it.trim() }
            .filter { it.length > 2 }

        val removeCandidates = dishes
            .filter { dish ->
                val dishName = dish.name.lowercase().replace('ё', 'е')

                wordsToRemove.any { word ->
                    dishName.contains(word) || word.contains(dishName)
                }
            }
            .map { it.name }

        fun List<MealItem>.removeAndFill(
            category: String,
            minCount: Int
        ): List<MealItem> {
            val filtered = this.filter { item ->
                removeCandidates.none { removeName ->
                    item.name.contains(removeName, ignoreCase = true)
                }
            }

            if (filtered.size >= minCount) return filtered

            val existingNames = filtered
                .map { it.name.lowercase() }
                .toSet()

            val extras = dishes
                .filter { dish ->
                    dish.category == category &&
                            dish.isForAiGeneration &&
                            dish.name.lowercase() !in existingNames &&
                            removeCandidates.none { removeName ->
                                dish.name.contains(removeName, ignoreCase = true)
                            } &&
                            !hasForbiddenAllergen(dish, lastUserAllergens)
                }
                .shuffled()
                .take(minCount - filtered.size)

            val extraItems = extras.map { product ->
                val grams = 100
                val calories = (product.caloriesPer100g * grams / 100.0).roundToInt()

                MealItem(
                    name = product.name,
                    calories = calories,
                    protein = round1(product.proteinPer100g * grams / 100),
                    fat = round1(product.fatPer100g * grams / 100),
                    carbs = round1(product.carbsPer100g * grams / 100),
                    grams = grams
                )
            }

            return filtered + extraItems
        }

        val newBreakfast = oldPlan.breakfast.removeAndFill("breakfast", 2)
        val newLunch = oldPlan.lunch.removeAndFill("lunch", 3)
        val newDinner = oldPlan.dinner.removeAndFill("dinner", 2)
        val newSnacks = oldPlan.snacks.removeAndFill("snack", 2)

        val bfCal = (targetCal * 0.28).toInt()
        val luCal = (targetCal * 0.38).toInt()
        val dnCal = (targetCal * 0.27).toInt()
        val snCal = targetCal - bfCal - luCal - dnCal

        val finalPlan = MealPlan(
            breakfast = redistributeCalories(newBreakfast, bfCal),
            lunch = redistributeCalories(newLunch, luCal),
            dinner = redistributeCalories(newDinner, dnCal),
            snacks = redistributeCalories(newSnacks, snCal)
        )

        currentMealPlan = finalPlan

        chatDao.insert(
            ChatMessageEntity(
                userId = userId,
                role = "assistant",
                content = "Рацион обновлён (локально): ${finalPlan.totalCalories()} ккал"
            )
        )
    }

    private fun redistributeCalories(
        items: List<MealItem>,
        target: Int
    ): List<MealItem> {
        if (items.isEmpty()) return items
        if (target <= 0) return items

        val currentCalories = items.sumOf { it.calories }
        if (currentCalories <= 0) return items

        val factor = target.toDouble() / currentCalories.toDouble()

        return items.map { item ->
            val newCalories = (item.calories * factor)
                .roundToInt()
                .coerceAtLeast(1)

            val newGrams = (item.grams * factor)
                .roundToInt()
                .coerceIn(1, lastPortionLimit)

            MealItem(
                name = item.name,
                calories = newCalories,
                protein = round1(item.protein * factor),
                fat = round1(item.fat * factor),
                carbs = round1(item.carbs * factor),
                grams = newGrams
            )
        }
    }

    // ==================== СОХРАНЕНИЕ / ОЧИСТКА ====================

    private fun getTodayStartMillis(): Long =
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private suspend fun addMealItemsToDiary(
        items: List<MealItem>,
        mealType: String,
        dayStart: Long
    ) {
        items.forEach { item ->
            val dish = dishDao.getDishByName(item.name) ?: return@forEach

            diaryDao.addEntry(
                DiaryEntryEntity(
                    userId = userId,
                    date = dayStart,
                    dishId = dish.id,
                    grams = item.grams.toDouble(),
                    mealType = mealType
                )
            )
        }
    }

    fun saveToDiary() {
        val plan = currentMealPlan ?: return

        viewModelScope.launch {
            val today = LocalDate.now().toString()
            val dayStart = getTodayStartMillis()

            val existingPlan = aiMealPlanDao.getByDate(today, userId)
            val diaryEntriesCount = diaryDao.getEntriesCountForDay(dayStart, userId)

            if (existingPlan?.isSavedToDiary == true && diaryEntriesCount > 0) {
                chatDao.insert(
                    ChatMessageEntity(
                        userId = userId,
                        role = "assistant",
                        content = "Этот рацион уже добавлен в дневник."
                    )
                )
                return@launch
            }

            // Если карточка ИИ-рациона осталась, но в дневнике уже нет продуктов,
            // считаем её устаревшей и перезаписываем новым рационом.
            aiMealPlanDao.deleteByDate(today, userId)

            val entity = AiMealPlanEntity(
                userId = userId,
                date = today,
                jsonContent = Gson().toJson(plan),
                totalCalories = plan.totalCalories(),
                totalProtein = plan.totalProtein(),
                totalFat = plan.totalFat(),
                totalCarbs = plan.totalCarbs(),
                isSavedToDiary = true
            )

            aiMealPlanDao.insert(entity)

            addMealItemsToDiary(plan.breakfast, "BREAKFAST", dayStart)
            addMealItemsToDiary(plan.lunch, "LUNCH", dayStart)
            addMealItemsToDiary(plan.dinner, "DINNER", dayStart)
            addMealItemsToDiary(plan.snacks, "SNACK", dayStart)

            chatDao.insert(
                ChatMessageEntity(
                    userId = userId,
                    role = "assistant",
                    content = "✅ Рацион добавлен в дневник!"
                )
            )
        }
    }

    fun clearChat() { viewModelScope.launch { chatDao.clearAll(userId); currentMealPlan = null } }

    private suspend fun getAiResponse(text: String) {
        try {
            val token = "Bearer ${GigaChatAuth.getAccessToken()}"
            val request = GigaChatRequest(
                model = "GigaChat",
                messages = listOf(
                    GigaChatMessage(role = "system",
                        content = "Ты диетолог. Отвечай кратко и понятно. " +
                                "Если пользователь задаёт вопрос о питании, отвечай справочно. " +
                                "Не изменяй рацион и не пиши, что рацион обновлён. " +
                                "Если вопрос не о питании, вежливо откажись."),
                    GigaChatMessage(role = "user", content = text)
                ),
                max_tokens = 500
            )
            val answer = api.generateMealPlan(token, request).choices.first().message.content
            chatDao.insert(ChatMessageEntity(userId = userId, role = "assistant", content = answer))
        } catch (e: Exception) {
            chatDao.insert(ChatMessageEntity(userId = userId, role = "assistant", content = "Ошибка связи"))
        }
    }

    private fun buildSelectionPrompt(profile: UserProfile, target: Int, dishes: List<DishEntity>): String {
        val allergies = profile.allergies.joinToString().ifEmpty { "нет" }
        val breakfastCal = (target * 0.28).toInt()
        val lunchCal = (target * 0.38).toInt()
        val dinnerCal = (target * 0.27).toInt()
        val snacksCal = target - breakfastCal - lunchCal - dinnerCal
        val list = dishes.joinToString("\n") { "- ${it.name}" }

        val goalInst = when (profile.goal) {
            Goal.LOSE_WEIGHT -> "Похудение. Выбирай низкокалорийные продукты, больше овощей."
            Goal.GAIN_MUSCLE -> "Набор массы. Выбирай калорийные продукты с высоким белком."
            else -> "Поддержание. Сбалансированное питание."
        }

        val sampleBreakfast = listOf("Овсянка на воде", "Творог 5%").joinToString("\",\"")
        val sampleLunch = listOf("Куриная грудка", "Гречка отварная", "Салат овощной").joinToString("\",\"")
        val sampleDinner = listOf("Запечённая рыба", "Брокколи на пару").joinToString("\",\"")
        val sampleSnacks = listOf("Яблоко", "Грецкий орех").joinToString("\",\"")

        return """
        $goalInst
        Калорий: $target ккал.
        Аллергии: $allergies. Исключай продукты с этими аллергенами!
        Завтрак $breakfastCal ккал (2 продукта), обед $lunchCal ккал (3 продукта), ужин $dinnerCal ккал (2 продукта), перекусы $snacksCal ккал (2 продукта).
        Используй ТОЛЬКО продукты из списка ниже (точные названия). Не придумывай своих!
        Список продуктов:
        $list
        
        Пример ответа (обязательно используй реальные названия из списка):
        {"breakfast":["$sampleBreakfast"],"lunch":["$sampleLunch"],"dinner":["$sampleDinner"],"snacks":["$sampleSnacks"]}
        Твой ответ должен быть только таким JSON.
        """.trimIndent()
    }
}