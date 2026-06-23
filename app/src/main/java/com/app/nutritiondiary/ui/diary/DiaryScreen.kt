package com.app.nutritiondiary.ui.diary

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.app.nutritiondiary.data.local.entity.AiMealPlanEntity
import com.app.nutritiondiary.data.local.entity.DiaryEntryEntity
import com.app.nutritiondiary.data.local.entity.DishEntity
import com.app.nutritiondiary.domain.model.MealItem
import com.app.nutritiondiary.domain.model.MealPlan
import com.google.gson.Gson
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.*

@Composable
fun DiaryScreen(
    userId: Long,
    targetCalories: Double,
    entries: List<Pair<DiaryEntryEntity, DishEntity>>,
    aiPlans: List<AiMealPlanEntity>,
    currentCalories: Double,
    currentProtein: Double,
    currentFat: Double,
    currentCarbs: Double,
    onDeleteClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val dateFormat = SimpleDateFormat("dd MMMM", Locale.forLanguageTag("ru"))
    val today = dateFormat.format(Date())
    val todayDate = LocalDate.now().toString()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Дневник питания",
            style = MaterialTheme.typography.headlineMedium
        )

        Text(
            text = today,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(8.dp))

        CalorieProgressCard(
            current = currentCalories,
            target = targetCalories,
            protein = currentProtein,
            fat = currentFat,
            carbs = currentCarbs
        )

        Spacer(modifier = Modifier.height(8.dp))

        val todayPlan = aiPlans.find { it.date == todayDate }
        if (todayPlan != null) {
            ExpandableMealPlanCard(todayPlan)
        }

        if (entries.isEmpty() && aiPlans.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Нет записей\nНажмите + чтобы добавить блюдо\nили сгенерируйте рацион в ИИ-диетологе",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            entries.forEach { (entry, dish) ->
                DiaryEntryCard(
                    dish = dish,
                    grams = entry.grams,
                    mealType = entry.mealType,
                    onDelete = { onDeleteClick(entry.id) }
                )
            }

            val historyPlans = aiPlans.filter { it.date != todayDate }

            if (historyPlans.isNotEmpty()) {
                Text(
                    text = "История рационов",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
                )

                historyPlans.forEach { plan ->
                    HistoryPlanCard(plan)
                }
            }
        }

        Spacer(modifier = Modifier.height(80.dp))
    }
}

@Composable
private fun ExpandableMealPlanCard(plan: AiMealPlanEntity) {
    var expanded by remember { mutableStateOf(false) }

    val mealPlan = remember(plan.jsonContent) {
        try {
            Gson().fromJson(plan.jsonContent, MealPlan::class.java)
        } catch (_: Exception) {
            null
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "ИИ-рацион",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        text = "${plan.totalCalories} ккал",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Text(
                        text = "Б:${plan.totalProtein.toInt()} Ж:${plan.totalFat.toInt()} У:${plan.totalCarbs.toInt()}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Icon(
                    imageVector = if (expanded) {
                        Icons.Default.KeyboardArrowUp
                    } else {
                        Icons.Default.KeyboardArrowDown
                    },
                    contentDescription = if (expanded) {
                        "Свернуть"
                    } else {
                        "Развернуть"
                    }
                )
            }

            if (plan.isSavedToDiary) {
                Text(
                    text = "✅ В дневнике",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (expanded) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                if (mealPlan != null) {
                    MealPlanDetail(mealPlan)
                } else {
                    Text(
                        text = "⚠️ Ошибка формата. Содержимое JSON:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )

                    Text(
                        text = plan.jsonContent,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MealPlanDetail(mealPlan: MealPlan) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MealGroup("Завтрак", mealPlan.breakfast)
        MealGroup("Обед", mealPlan.lunch)
        MealGroup("Ужин", mealPlan.dinner)
        MealGroup("Перекусы", mealPlan.snacks)
    }
}

@Composable
private fun MealGroup(
    title: String,
    items: List<MealItem>
) {
    if (items.isEmpty()) return

    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 4.dp)
    )

    Column(
        modifier = Modifier.padding(start = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEach { item ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = "${item.calories} ккал, ${item.grams}г",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HistoryPlanCard(plan: AiMealPlanEntity) {
    val dateFormat = SimpleDateFormat("dd MMMM", Locale.forLanguageTag("ru"))

    val displayDate = remember(plan.date) {
        try {
            val date = LocalDate.parse(plan.date)
            dateFormat.format(
                Date.from(
                    date
                        .atStartOfDay(ZoneId.systemDefault())
                        .toInstant()
                )
            )
        } catch (_: Exception) {
            plan.date
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = displayDate,
                    style = MaterialTheme.typography.titleSmall
                )

                Text(
                    text = "${plan.totalCalories} ккал",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (plan.isSavedToDiary) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Сохранено",
                    tint = MaterialTheme.colorScheme.tertiary
                )
            }
        }
    }
}

@Composable
private fun CalorieProgressCard(
    current: Double,
    target: Double,
    protein: Double,
    fat: Double,
    carbs: Double
) {
    val safeTarget = if (target > 0.0) target else 1.0
    val rawProgress = (current / safeTarget).toFloat()
    val progress = rawProgress.coerceIn(0f, 1f)
    val remaining = target - current
    val isOverLimit = current > target && target > 0.0

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = "${current.toInt()}",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "из ${target.toInt()} ккал",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = if (remaining > 0) {
                        "Осталось: ${remaining.toInt()}"
                    } else {
                        "Перебор: ${(-remaining).toInt()}"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isOverLimit) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp),
                color = if (isOverLimit) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                MacroItem("Белки", protein, MaterialTheme.colorScheme.tertiary)
                MacroItem("Жиры", fat, MaterialTheme.colorScheme.secondary)
                MacroItem("Углеводы", carbs, MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun MacroItem(
    label: String,
    value: Double,
    color: androidx.compose.ui.graphics.Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "${value.toInt()}г",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )

        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DiaryEntryCard(
    dish: DishEntity,
    grams: Double,
    mealType: String,
    onDelete: () -> Unit
) {
    val calories = (dish.caloriesPer100g * grams / 100.0).toInt()

    val mealTypeLabel = when (mealType) {
        "BREAKFAST" -> "Завтрак"
        "LUNCH" -> "Обед"
        "DINNER" -> "Ужин"
        else -> "Перекус"
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = dish.name,
                    style = MaterialTheme.typography.titleMedium
                )

                Text(
                    text = "$mealTypeLabel • ${grams.toInt()}г • $calories ккал",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Удалить",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}