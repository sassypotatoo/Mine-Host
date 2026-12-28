package com.example.feedback

/**
 * Feedback contract recovered from sheet_feedback.xml and X1/P.smali / X1/O.smali.
 *
 * IMPLEMENTATION STATUS: DEFERRED (production backend).
 *
 * Anvil MC sends feedback to its backend and uploads server logs to mclo.gs. MineHost has
 * no feedback endpoint or log relay yet, so [UnavailableFeedbackProvider] reports honest
 * failures instead of pretending a submission or upload succeeded. A future real provider
 * can be bound through BackendRegistry without changing the recreated sheet.
 */
enum class FeedbackCategory(val key: String) {
    IDEA("idea"),
    PROBLEM("problem"),
    OTHER("other"),
}

data class FeedbackDeviceInfo(
    val phoneModel: String?,
    val androidVersion: Int?,
    val abi: String?,
    val localeLanguageTag: String?,
    val serverTypes: List<String> = emptyList(),
)

data class FeedbackAttachment(
    val reference: String,
    val displayText: String = reference,
) {
    fun displayLabel(): String = displayText.trim().ifEmpty { reference.trim() }
}

data class FeedbackDraft(
    val category: FeedbackCategory,
    val message: String,
    val includeDeviceInfo: Boolean,
    val deviceInfo: FeedbackDeviceInfo?,
    val contactEmail: String?,
    val attachment: FeedbackAttachment?,
    val source: String,
    val appVersionName: String,
    val appVersionCode: Int,
)

interface FeedbackProvider {
    /** Whether this provider is configured and ready to operate. */
    val isConfigured: Boolean

    /** A human-readable reason why submission is unavailable, or null when configured. */
    val unavailableReason: String?

    /** A human-readable reason why log upload is unavailable, or null when configured. */
    val logUploadUnavailableReason: String?

    /** Uploads the supplied real server log lines and returns the resulting attachment. */
    suspend fun uploadLog(logLines: List<String>): Result<FeedbackAttachment>

    /** Submits the real feedback draft. */
    suspend fun submit(draft: FeedbackDraft): Result<Unit>
}

object UnavailableFeedbackProvider : FeedbackProvider {
    override val isConfigured: Boolean = false
    override val unavailableReason: String =
        "Sending feedback isn't connected in this build yet. It needs a MineHost feedback endpoint."
    override val logUploadUnavailableReason: String =
        "Log upload isn't connected in this build yet. It needs a MineHost log relay."

    override suspend fun uploadLog(logLines: List<String>): Result<FeedbackAttachment> =
        Result.failure(IllegalStateException(logUploadUnavailableReason))

    override suspend fun submit(draft: FeedbackDraft): Result<Unit> =
        Result.failure(IllegalStateException(unavailableReason))
}
