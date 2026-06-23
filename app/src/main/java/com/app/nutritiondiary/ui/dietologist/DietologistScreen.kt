package com.app.nutritiondiary.ui.dietologist

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.app.nutritiondiary.data.local.entity.ChatMessageEntity
import com.app.nutritiondiary.domain.model.MealItem
import com.app.nutritiondiary.domain.model.MealPlan
import com.app.nutritiondiary.domain.model.UserProfile

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DietologistScreen(
    viewModel: DietologistViewModel,
    userProfile: UserProfile,
    targetCalories: Double
) {
    val messages by viewModel.messages.collectAsState()
    val listState = rememberLazyListState()
    val mealPlan = viewModel.currentMealPlan

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ИИ-диетолог") },
                actions = {
                    TextButton(onClick = { viewModel.clearChat() }) {
                        Text("Очистить")
                    }
                }
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .imePadding()
            ) {
                if (mealPlan == null && !viewModel.isLoading) {
                    Button(
                        onClick = { viewModel.generateMealPlan(userProfile, targetCalories) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Составить рацион на ${targetCalories.toInt()} ккал")
                    }
                    Spacer(Modifier.height(8.dp))
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = viewModel.inputText,
                        onValueChange = viewModel::onInputChange,
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Спросите диетолога...") },
                        maxLines = 3
                    )
                    IconButton(
                        onClick = { viewModel.sendMessage() },
                        enabled = viewModel.inputText.isNotBlank() && !viewModel.isLoading
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Отправить")
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                ChatBubble(msg, mealPlan, viewModel, userProfile, targetCalories)
            }
        }

        LaunchedEffect(messages.size, mealPlan) {
            if (messages.isNotEmpty()) {
                listState.animateScrollToItem(messages.size - 1)
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessageEntity,
    mealPlan: MealPlan?,
    viewModel: DietologistViewModel,
    userProfile: UserProfile,
    targetCalories: Double
) {
    val isUser = message.role == "user"

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        if (!isUser && message.content.contains("Рацион готов") && mealPlan != null) {
            MealPlanCard(mealPlan, viewModel, userProfile, targetCalories)
        } else {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isUser)
                        MaterialTheme.colorScheme.primaryContainer
                    else
                        MaterialTheme.colorScheme.secondaryContainer
                ),
                modifier = Modifier.widthIn(max = 300.dp)
            ) {
                Text(
                    text = message.content,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
private fun MealPlanCard(
    mealPlan: MealPlan,
    viewModel: DietologistViewModel,
    userProfile: UserProfile,
    targetCalories: Double
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "Ваш рацион",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            // Считаем тоталы прямо здесь
            val totalCalories = mealPlan.breakfast.sumOf { it.calories } +
                    mealPlan.lunch.sumOf { it.calories } +
                    mealPlan.dinner.sumOf { it.calories } +
                    mealPlan.snacks.sumOf { it.calories }

            val totalProtein = mealPlan.breakfast.sumOf { it.protein } +
                    mealPlan.lunch.sumOf { it.protein } +
                    mealPlan.dinner.sumOf { it.protein } +
                    mealPlan.snacks.sumOf { it.protein }

            val totalFat = mealPlan.breakfast.sumOf { it.fat } +
                    mealPlan.lunch.sumOf { it.fat } +
                    mealPlan.dinner.sumOf { it.fat } +
                    mealPlan.snacks.sumOf { it.fat }

            val totalCarbs = mealPlan.breakfast.sumOf { it.carbs } +
                    mealPlan.lunch.sumOf { it.carbs } +
                    mealPlan.dinner.sumOf { it.carbs } +
                    mealPlan.snacks.sumOf { it.carbs }

            Text(
                "$totalCalories ккал",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(Modifier.height(12.dp))

            MealSection("Завтрак", mealPlan.breakfast)
            MealSection("Обед", mealPlan.lunch)
            MealSection("Ужин", mealPlan.dinner)
            MealSection("Перекусы", mealPlan.snacks)

            Spacer(Modifier.height(12.dp))

            // Итого БЖУ
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                MacroBadge("Белки", totalProtein.toInt())
                MacroBadge("Жиры", totalFat.toInt())
                MacroBadge("Углеводы", totalCarbs.toInt())
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { viewModel.saveToDiary() },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("В дневник")
                }
                OutlinedButton(
                    onClick = { viewModel.regenerateMealPlan(userProfile, targetCalories) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Другой")
                }
            }
        }
    }
}

@Composable
private fun MealSection(title: String, items: List<MealItem>) {
    if (items.isEmpty()) return

    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
    )

    Column(
        modifier = Modifier.padding(start = 4.dp)
    ) {
        items.forEach { item ->
            MealItemRow(item)
            if (item != items.last()) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 2.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }
    }
}

@Composable
private fun MealItemRow(item: MealItem) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Название: гибкая ширина, обрезается с многоточием
        Text(
            text = item.name,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium
        )

        Spacer(modifier = Modifier.width(8.dp))

        // Калории + вес: фиксированная правая часть
        Column(
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = "${item.calories} ккал",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "${item.grams}г",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MacroBadge(label: String, value: Int) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "$value",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall
        )
    }
}