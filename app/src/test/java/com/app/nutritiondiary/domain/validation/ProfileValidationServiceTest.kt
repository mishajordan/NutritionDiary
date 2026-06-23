package com.app.nutritiondiary.domain.validation

import com.app.nutritiondiary.domain.model.ActivityLevel
import com.app.nutritiondiary.domain.model.Gender
import com.app.nutritiondiary.domain.model.Goal
import org.junit.Assert.*
import org.junit.Test

class ProfileValidationServiceTest {

    private val service = ProfileValidationService()

    @Test
    fun `validateName – empty name returns error`() {
        val result = service.validateName("")
        assertTrue(result is ValidationResult.Error)
        assertEquals("Введите имя", (result as ValidationResult.Error).message)
    }

    @Test
    fun `validateName – too short name returns error`() {
        val result = service.validateName("A")
        assertTrue(result is ValidationResult.Error)
    }

    @Test
    fun `validateName – name with digits returns error`() {
        val result = service.validateName("Иван1")
        assertTrue(result is ValidationResult.Error)
    }

    @Test
    fun `validateAge – out of range returns error`() {
        val result = service.validateAge("0")
        assertTrue(result is ValidationResult.Error)
        assertEquals("Возраст должен быть от 1 до 120 лет", (result as ValidationResult.Error).message)
    }

    @Test
    fun `validateAge – valid age returns ok`() {
        val result = service.validateAge("25")
        assertEquals(ValidationResult.Ok, result)
    }

    @Test
    fun `validateHeight – out of range returns error`() {
        val result = service.validateHeight("300")
        assertTrue(result is ValidationResult.Error)
    }

    @Test
    fun `validateWeight – out of range returns error`() {
        val result = service.validateWeight("5.0")
        assertTrue(result is ValidationResult.Error)
    }

    @Test
    fun `checkSelections – missing gender returns error`() {
        val result = service.checkSelections(null, ActivityLevel.LIGHT, Goal.MAINTAIN)
        assertTrue(result is ValidationResult.Error)
    }

    @Test
    fun `checkSelections – all valid returns ok`() {
        val result = service.checkSelections(Gender.MALE, ActivityLevel.LIGHT, Goal.MAINTAIN)
        assertEquals(ValidationResult.Ok, result)
    }
}