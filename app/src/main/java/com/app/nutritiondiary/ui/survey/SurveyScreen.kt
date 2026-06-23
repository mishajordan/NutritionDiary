package com.app.nutritiondiary.ui.survey

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.app.nutritiondiary.domain.BmrCalculator
import com.app.nutritiondiary.domain.model.ActivityLevel
import com.app.nutritiondiary.domain.model.Gender
import com.app.nutritiondiary.domain.model.Goal
import com.app.nutritiondiary.domain.model.UserProfile
import com.app.nutritiondiary.domain.validation.ProfileValidationService
import com.app.nutritiondiary.domain.validation.ValidationResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SurveyScreen(
    initialProfile: UserProfile? = null,
    initialTargetCalories: Double? = null,
    onProfileSaved: (UserProfile, Double) -> Unit
) {
    var name by remember { mutableStateOf(initialProfile?.name ?: "") }
    var age by remember { mutableStateOf(initialProfile?.age?.toString() ?: "") }
    var height by remember { mutableStateOf(initialProfile?.heightCm?.toString() ?: "") }
    var weight by remember { mutableStateOf(initialProfile?.weightKg?.toString() ?: "") }
    var selectedGender by remember { mutableStateOf(initialProfile?.gender) }
    var selectedActivity by remember { mutableStateOf(initialProfile?.activityLevel) }
    var selectedGoal by remember { mutableStateOf(initialProfile?.goal) }

    var errorMessage by remember { mutableStateOf("") }

    val allergies = remember {
        val initialAllergies = initialProfile?.allergies ?: emptyList()
        mutableStateListOf(
            "Молоко" to (initialAllergies.contains("Молоко")),
            "Орехи" to (initialAllergies.contains("Орехи")),
            "Глютен" to (initialAllergies.contains("Глютен")),
            "Яйца" to (initialAllergies.contains("Яйца")),
            "Рыба" to (initialAllergies.contains("Рыба")),
            "Соевые продукты" to (initialAllergies.contains("Соевые продукты"))
        )
    }

    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            if (initialProfile == null) "Давайте настроим ваш профиль"
            else "Редактирование профиля",
            style = MaterialTheme.typography.headlineSmall
        )

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Ваше имя") },
            modifier = Modifier.fillMaxWidth()
        )

        Text("Пол", style = MaterialTheme.typography.titleMedium)
        Row(modifier = Modifier.selectableGroup()) {
            Gender.entries.forEach { gender ->
                Row(
                    Modifier
                        .selectable(
                            selected = selectedGender == gender,
                            onClick = { selectedGender = gender },
                            role = Role.RadioButton
                        )
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selectedGender == gender, onClick = null)
                    Text(
                        text = if (gender == Gender.MALE) "Мужской" else "Женский",
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }
        }

        OutlinedTextField(
            value = age,
            onValueChange = { age = it.filter { ch -> ch.isDigit() } },
            label = { Text("Возраст") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = height,
            onValueChange = { height = it.filter { ch -> ch.isDigit() } },
            label = { Text("Рост (см)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = weight,
            onValueChange = { if (it.matches(Regex("^\\d*\\.?\\d*$"))) weight = it },
            label = { Text("Вес (кг)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )

        Text("Уровень активности", style = MaterialTheme.typography.titleMedium)
        ActivityLevel.entries.forEach { level ->
            Row(
                Modifier
                    .selectable(
                        selected = selectedActivity == level,
                        onClick = { selectedActivity = level },
                        role = Role.RadioButton
                    )
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = selectedActivity == level, onClick = null)
                Text(text = level.label, modifier = Modifier.padding(start = 8.dp))
            }
        }

        Text("Цель", style = MaterialTheme.typography.titleMedium)
        Goal.entries.forEach { goal ->
            Row(
                Modifier
                    .selectable(
                        selected = selectedGoal == goal,
                        onClick = { selectedGoal = goal },
                        role = Role.RadioButton
                    )
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = selectedGoal == goal, onClick = null)
                Text(text = goal.label, modifier = Modifier.padding(start = 8.dp))
            }
        }

        Text("Аллергии (выберите при наличии)", style = MaterialTheme.typography.titleMedium)
        allergies.forEachIndexed { index, (allergy, checked) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { allergies[index] = allergy to it }
                )
                Text(text = allergy, modifier = Modifier.padding(start = 8.dp))
            }
        }

        if (errorMessage.isNotBlank()) {
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        Button(
            onClick = {
                errorMessage = ""
                val validator = ProfileValidationService()

                // Проверка имени
                when (val nameResult = validator.validateName(name)) {
                    is ValidationResult.Error -> { errorMessage = nameResult.message; return@Button }
                    else -> {}
                }

                // Проверка возраста
                when (val ageResult = validator.validateAge(age)) {
                    is ValidationResult.Error -> { errorMessage = ageResult.message; return@Button }
                    else -> {}
                }

                // Проверка роста
                when (val heightResult = validator.validateHeight(height)) {
                    is ValidationResult.Error -> { errorMessage = heightResult.message; return@Button }
                    else -> {}
                }

                // Проверка веса
                when (val weightResult = validator.validateWeight(weight)) {
                    is ValidationResult.Error -> { errorMessage = weightResult.message; return@Button }
                    else -> {}
                }

                // Проверка выбора пола, активности, цели
                when (val selResult = validator.checkSelections(selectedGender, selectedActivity, selectedGoal)) {
                    is ValidationResult.Error -> { errorMessage = selResult.message; return@Button }
                    else -> {}
                }

                val profile = UserProfile(
                    name = name,
                    gender = selectedGender!!,
                    age = age.toInt(),
                    heightCm = height.toInt(),
                    weightKg = weight.toDouble(),
                    activityLevel = selectedActivity!!,
                    allergies = allergies.filter { it.second }.map { it.first },
                    preferences = emptyList(),
                    goal = selectedGoal!!
                )
                val targetCalories = BmrCalculator.calculateTargetCalories(profile)
                onProfileSaved(profile, targetCalories)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            enabled = true
        ) {
            Text(if (initialProfile == null) "Рассчитать норму калорий" else "Сохранить изменения")
        }
    }
}