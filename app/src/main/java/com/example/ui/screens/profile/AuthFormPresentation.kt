package com.example.ui.screens.profile

/**
 * Pure local validation for the recovered login / sign-up / link-account forms.
 * Validation only checks what the user typed; the account backends themselves are
 * pending and return honest failures through [com.example.backend.BackendRegistry].
 */
object AuthFormPresentation {
    const val MIN_PASSWORD_LENGTH = 8
    const val ERROR_EMAIL = "Enter a valid email address."
    const val ERROR_PASSWORD = "Enter your password."
    const val ERROR_PASSWORD_SHORT = "Password must be at least 8 characters."
    const val ERROR_TOS = "Agree to the Terms of Service to continue."

    private val EMAIL_PATTERN = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun isValidEmail(value: String): Boolean = EMAIL_PATTERN.matches(value.trim())

    fun validateLogin(email: String, password: String): String? = when {
        !isValidEmail(email) -> ERROR_EMAIL
        password.isEmpty() -> ERROR_PASSWORD
        else -> null
    }

    fun validateSignUp(email: String, password: String, tosAccepted: Boolean): String? = when {
        !isValidEmail(email) -> ERROR_EMAIL
        password.length < MIN_PASSWORD_LENGTH -> ERROR_PASSWORD_SHORT
        !tosAccepted -> ERROR_TOS
        else -> null
    }

    fun validateLink(email: String, password: String): String? = when {
        !isValidEmail(email) -> ERROR_EMAIL
        password.length < MIN_PASSWORD_LENGTH -> ERROR_PASSWORD_SHORT
        else -> null
    }

    fun validateResetEmail(email: String): String? =
        if (isValidEmail(email)) null else ERROR_EMAIL
}
