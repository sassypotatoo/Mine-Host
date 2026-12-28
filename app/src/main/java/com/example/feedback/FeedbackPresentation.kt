package com.example.feedback

import java.text.NumberFormat
import java.util.Locale

data class FeedbackCategoryOption(
    val category: FeedbackCategory,
    val label: String,
    val hint: String,
)

sealed interface FeedbackLogState {
    data object Empty : FeedbackLogState
    data object Uploading : FeedbackLogState
    data class Attached(val attachment: FeedbackAttachment) : FeedbackLogState
    data class Failed(val reason: String? = null) : FeedbackLogState
}

data class FeedbackLogRow(
    val title: String,
    val detail: String,
    val detailIsError: Boolean = false,
    val enabled: Boolean,
    val alpha: Float,
    val showProgress: Boolean = false,
    val showRemove: Boolean = false,
)

/** Pure recovered copy/formatting for sheet_feedback.xml. */
object FeedbackPresentation {
    const val TITLE = "Send feedback"
    const val SUBTITLE = "We read every message."
    const val SEND = "Send"
    const val SIGN_IN_TO_SEND = "Sign in to send"
    const val SUCCESS_TITLE = "Thanks for the feedback"
    const val SUCCESS_MESSAGE = "We'll take a look at it."
    const val CLOSE = "Close"

    const val DEVICE_INFO_TITLE = "Include device info"
    const val DEVICE_INFO_DESC =
        "Phone model, Android version and server types. The app version is always sent."

    const val ATTACH_LOG_TITLE = "Attach server log"
    const val ATTACH_LOG_DESC = "Uploads your console so we can see what went wrong."
    const val ATTACH_LOG_ATTACHED = "Server log attached"
    const val ATTACH_LOG_UPLOADING = "Uploading log"
    const val ATTACH_LOG_FAILED = "Couldn't upload. Tap to try again."
    const val ATTACH_LOG_EMPTY = "No server log yet. Start your server first."
    const val ATTACH_LOG_REMOVE = "Remove log"

    const val CONTACT_TITLE = "You can email me about this"
    const val CONTACT_DESC_TEMPLATE = "Replies will be sent to %1\$s"

    const val ERROR_NETWORK = "Couldn't send. Check your connection and try again."
    const val ERROR_RATE_LIMITED = "You've sent a lot of feedback today. Try again later."

    const val HINT_IDEA = "What would make MineHost better for you?"
    const val HINT_PROBLEM = "What happened, and what did you expect?"
    const val HINT_OTHER = "What's on your mind?"

    const val COUNTER_FORMAT = "%1\$s / %2\$s"
    const val MAX_MESSAGE_LENGTH = 2000
    const val MIN_MESSAGE_LENGTH = 10
    const val COUNTER_VISIBLE_AT = 1800

    const val DRAFT_PREFS = "feedback_prefs"
    const val DRAFT_CATEGORY_KEY = "draft_category"
    const val DRAFT_TEXT_KEY = "draft_text"

    /** Recovered pill order: Idea, Problem, Other. */
    val categories: List<FeedbackCategoryOption> = listOf(
        FeedbackCategoryOption(FeedbackCategory.IDEA, "Idea", HINT_IDEA),
        FeedbackCategoryOption(FeedbackCategory.PROBLEM, "Problem", HINT_PROBLEM),
        FeedbackCategoryOption(FeedbackCategory.OTHER, "Other", HINT_OTHER),
    )

    fun option(category: FeedbackCategory): FeedbackCategoryOption =
        categories.first { it.category == category }

    fun hint(category: FeedbackCategory): String = option(category).hint

    fun categoryFromKey(key: String?): FeedbackCategory? =
        FeedbackCategory.entries.firstOrNull { it.key == key }

    /** Recovered counter becomes visible at 1,800 characters and uses grouped numbers. */
    fun counterText(length: Int): String? {
        if (length < COUNTER_VISIBLE_AT) return null
        val format = NumberFormat.getIntegerInstance()
        return String.format(
            Locale.ROOT,
            COUNTER_FORMAT,
            format.format(length),
            format.format(MAX_MESSAGE_LENGTH),
        )
    }

    fun sendLabel(signedIn: Boolean): String = if (signedIn) SEND else SIGN_IN_TO_SEND

    fun isSendEnabled(
        signedIn: Boolean,
        message: String,
        sending: Boolean,
        uploadingLog: Boolean,
    ): Boolean {
        if (sending || uploadingLog) return false
        if (!signedIn) return true
        return message.trim().length >= MIN_MESSAGE_LENGTH
    }

    fun sendButtonAlpha(
        signedIn: Boolean,
        message: String,
        sending: Boolean,
        uploadingLog: Boolean,
    ): Float = if (isSendEnabled(signedIn, message, sending, uploadingLog) || sending) 1f else 0.4f

    fun contactDescription(email: String): String = CONTACT_DESC_TEMPLATE.format(email)

    fun failureMessage(failure: Throwable?, fallback: String = ERROR_NETWORK): String =
        failure?.message?.trim()?.takeIf { it.isNotEmpty() } ?: fallback

    fun logRow(state: FeedbackLogState, hasLogs: Boolean): FeedbackLogRow = when (state) {
        FeedbackLogState.Empty -> FeedbackLogRow(
            title = ATTACH_LOG_TITLE,
            detail = if (hasLogs) ATTACH_LOG_DESC else ATTACH_LOG_EMPTY,
            enabled = hasLogs,
            alpha = if (hasLogs) 1f else 0.5f,
        )
        FeedbackLogState.Uploading -> FeedbackLogRow(
            title = ATTACH_LOG_UPLOADING,
            detail = ATTACH_LOG_DESC,
            enabled = false,
            alpha = 1f,
            showProgress = true,
        )
        is FeedbackLogState.Attached -> FeedbackLogRow(
            title = ATTACH_LOG_ATTACHED,
            detail = state.attachment.displayLabel(),
            enabled = false,
            alpha = 1f,
            showRemove = true,
        )
        is FeedbackLogState.Failed -> FeedbackLogRow(
            title = ATTACH_LOG_TITLE,
            detail = state.reason?.trim()?.takeIf { it.isNotEmpty() } ?: ATTACH_LOG_FAILED,
            detailIsError = true,
            enabled = hasLogs,
            alpha = if (hasLogs) 1f else 0.5f,
        )
    }

    fun buildDraft(
        category: FeedbackCategory,
        message: String,
        includeDeviceInfo: Boolean,
        deviceInfo: FeedbackDeviceInfo?,
        signedInEmail: String?,
        allowContactReply: Boolean,
        attachment: FeedbackAttachment?,
        source: String,
        appVersionName: String,
        appVersionCode: Int,
    ): FeedbackDraft {
        val email = signedInEmail?.trim()?.takeIf { it.isNotEmpty() }
        val includeInfo = includeDeviceInfo && deviceInfo != null
        return FeedbackDraft(
            category = category,
            message = message.trim(),
            includeDeviceInfo = includeInfo,
            deviceInfo = if (includeInfo) deviceInfo else null,
            contactEmail = if (allowContactReply) email else null,
            attachment = if (category == FeedbackCategory.PROBLEM) attachment else null,
            source = source,
            appVersionName = appVersionName,
            appVersionCode = appVersionCode,
        )
    }
}
