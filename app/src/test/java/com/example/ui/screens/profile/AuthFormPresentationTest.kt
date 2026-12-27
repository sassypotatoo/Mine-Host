package com.example.ui.screens.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthFormPresentationTest {

    @Test
    fun emailValidationRequiresLocalAndDomainParts() {
        assertTrue(AuthFormPresentation.isValidEmail("steve@craft.com"))
        assertTrue(AuthFormPresentation.isValidEmail("  player.one+tag@example.co.uk  "))
        assertFalse(AuthFormPresentation.isValidEmail(""))
        assertFalse(AuthFormPresentation.isValidEmail("steve"))
        assertFalse(AuthFormPresentation.isValidEmail("steve@craft"))
        assertFalse(AuthFormPresentation.isValidEmail("steve@craft."))
        assertFalse(AuthFormPresentation.isValidEmail("@craft.com"))
    }

    @Test
    fun loginValidationChecksEmailThenPasswordPresence() {
        assertEquals(AuthFormPresentation.ERROR_EMAIL, AuthFormPresentation.validateLogin("bad", "secret"))
        assertEquals(AuthFormPresentation.ERROR_PASSWORD, AuthFormPresentation.validateLogin("steve@craft.com", ""))
        assertNull(AuthFormPresentation.validateLogin("steve@craft.com", "x"))
    }

    @Test
    fun signUpValidationChecksEmailPasswordLengthAndTerms() {
        assertEquals(AuthFormPresentation.ERROR_EMAIL, AuthFormPresentation.validateSignUp("bad", "12345678", true))
        assertEquals(
            AuthFormPresentation.ERROR_PASSWORD_SHORT,
            AuthFormPresentation.validateSignUp("steve@craft.com", "1234567", true),
        )
        assertEquals(
            AuthFormPresentation.ERROR_TOS,
            AuthFormPresentation.validateSignUp("steve@craft.com", "12345678", false),
        )
        assertNull(AuthFormPresentation.validateSignUp("steve@craft.com", "12345678", true))
    }

    @Test
    fun linkValidationNeedsEmailAndLongEnoughPasswordOnly() {
        assertEquals(AuthFormPresentation.ERROR_EMAIL, AuthFormPresentation.validateLink("bad", "12345678"))
        assertEquals(
            AuthFormPresentation.ERROR_PASSWORD_SHORT,
            AuthFormPresentation.validateLink("steve@craft.com", "short"),
        )
        assertNull(AuthFormPresentation.validateLink("steve@craft.com", "12345678"))
    }

    @Test
    fun resetValidationRequiresValidEmail() {
        assertEquals(AuthFormPresentation.ERROR_EMAIL, AuthFormPresentation.validateResetEmail(""))
        assertNull(AuthFormPresentation.validateResetEmail("steve@craft.com"))
    }
}
