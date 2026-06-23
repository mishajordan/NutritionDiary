package com.app.nutritiondiary.domain.validation

import com.app.nutritiondiary.domain.model.ActivityLevel
import com.app.nutritiondiary.domain.model.Gender
import com.app.nutritiondiary.domain.model.Goal
import com.app.nutritiondiary.domain.model.UserProfile

sealed class ValidationResult {
    object Ok : ValidationResult()
    data class Error(val message: String) : ValidationResult()
}

class ProfileValidationService {

    fun validateName(name: String): ValidationResult {
        if (name.isBlank()) return ValidationResult.Error("Введите имя")
        if (name.length < 2) return ValidationResult.Error("Имя должно содержать хотя бы 2 символа")
        if (name.length > 50) return ValidationResult.Error("Имя не должно превышать 50 символов")
        if (!name.matches(Regex("^[a-zA-Zа-яА-Я\\s]+$"))) return ValidationResult.Error("Имя содержит недопустимые символы")
        return ValidationResult.Ok
    }

    fun validateAge(age: String): ValidationResult {
        val ageVal = age.toIntOrNull() ?: return ValidationResult.Error("Введите корректный возраст")
        if (ageVal !in 1..120) return ValidationResult.Error("Возраст должен быть от 1 до 120 лет")
        return ValidationResult.Ok
    }

    fun validateHeight(height: String): ValidationResult {
        val heightVal = height.toIntOrNull() ?: return ValidationResult.Error("Введите корректный рост")
        if (heightVal !in 50..250) return ValidationResult.Error("Рост должен быть от 50 до 250 см")
        return ValidationResult.Ok
    }

    fun validateWeight(weight: String): ValidationResult {
        val weightVal = weight.toDoubleOrNull() ?: return ValidationResult.Error("Введите корректный вес")
        if (weightVal !in 10.0..300.0) return ValidationResult.Error("Вес должен быть от 10 до 300 кг")
        return ValidationResult.Ok
    }

    fun checkSelections(gender: Gender?, activity: ActivityLevel?, goal: Goal?): ValidationResult {
        if (gender == null) return ValidationResult.Error("Выберите пол")
        if (activity == null) return ValidationResult.Error("Выберите уровень активности")
        if (goal == null) return ValidationResult.Error("Выберите цель")
        return ValidationResult.Ok
    }
}