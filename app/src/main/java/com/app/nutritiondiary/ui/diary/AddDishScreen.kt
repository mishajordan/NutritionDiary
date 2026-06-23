package com.app.nutritiondiary.ui.diary

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.app.nutritiondiary.data.local.entity.DishEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddDishScreen(
    dishes: List<DishEntity>,
    onAdd: (DishEntity, Double, String) -> Unit,
    onBack: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedDish by remember { mutableStateOf<DishEntity?>(null) }
    var grams by remember { mutableStateOf("100") }
    var selectedMealType by remember { mutableStateOf("BREAKFAST") }

    val mealTypes = listOf(
        "BREAKFAST" to "Завтрак",
        "LUNCH" to "Обед",
        "DINNER" to "Ужин",
        "SNACK" to "Перекус"
    )

    val filteredDishes = dishes.filter {
        it.name.contains(searchQuery, ignoreCase = true)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Добавить блюдо") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            if (selectedDish == null) {
                // Поиск и список блюд
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Поиск блюда") },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filteredDishes) { dish ->
                        DishListItem(
                            dish = dish,
                            onClick = { selectedDish = dish }
                        )
                    }
                }
            } else {
                // Форма добавления
                Text(
                    text = selectedDish!!.name,
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "${selectedDish!!.caloriesPer100g.toInt()} ккал / 100г",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Граммы
                OutlinedTextField(
                    value = grams,
                    onValueChange = { if (it.matches(Regex("^\\d*$"))) grams = it },
                    label = { Text("Граммы") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Приём пищи
                Text("Приём пищи", style = MaterialTheme.typography.titleMedium)
                mealTypes.forEach { (type, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        RadioButton(
                            selected = selectedMealType == type,
                            onClick = { selectedMealType = type }
                        )
                        Text(
                            text = label,
                            modifier = Modifier.padding(start = 8.dp, top = 12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                val gramsValue = grams.toDoubleOrNull()

                Button(
                    onClick = {
                        val value = grams.toDoubleOrNull() ?: return@Button
                        if (value <= 0) return@Button

                        onAdd(selectedDish!!, value, selectedMealType)
                        onBack()
                    },
                    enabled = gramsValue != null && gramsValue > 0,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Добавить в дневник")
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { selectedDish = null },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Выбрать другое блюдо")
                }
            }
        }
    }
}

@Composable
private fun DishListItem(dish: DishEntity, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = dish.name,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${dish.caloriesPer100g.toInt()} ккал / 100г • ${dish.category}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}