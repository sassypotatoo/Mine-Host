package com.example.feedback

import java.text.NumberFormat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackProviderTest {

    @Test
    fun unavailableProviderReportsHonestFailures() = runBlocking {
        val provider = UnavailableFeedbackProvider
        assertFalse(provider.isConfigured)
        assertNotNull(provider.unavailableReason)
        assertTrue(provider.unavailableReason.contains("isn't connected"))
        assertNotNull(provider.logUploadUnavailableReason)
        assertTrue(provider.logUploadUnavailableReason.contains("isn't connected"))

        val upload = provider.uploadLog(listOf("Starting server", "Done"))
        assertTrue(upload.isFailure)
        assertEquals(provider.logUploadUnavailableReason, upload.exceptionOrNull()?.message)

        val draft = FeedbackPresentation.buildDraft(
            category = FeedbackCategory.IDEA,
            message = "Please add a real feature",
            includeDeviceInfo = true,
            deviceInfo = FeedbackDeviceInfo("Pixel 8", 35, "arm64-v8a", "en-US", listOf("paper")),
            signedInEmail = "player@example.com",
            allowContactReply = false,
            attachment = null,
            source = "profile",
            appVersionName = "1.0",
            appVersionCode = 4,
        )
        val submitted = provider.submit(draft)
        assertTrue(submitted.isFailure)
        assertEquals(provider.unavailableReason, submitted.exceptionOrNull()?.message)
    }

    @Test
    fun recoveredCategoryOrderLabelsAndHints() {
        assertEquals(
            listOf(FeedbackCategory.IDEA, FeedbackCategory.PROBLEM, FeedbackCategory.OTHER),
            FeedbackPresentation.categories.map { it.category },
        )
        assertEquals(
            listOf("Idea", "Problem", "Other"),
            FeedbackPresentation.categories.map { it.label },
        )
        assertEquals("What would make MineHost better for you?", FeedbackPresentation.hint(FeedbackCategory.IDEA))
        assertEquals("What happened, and what did you expect?", FeedbackPresentation.hint(FeedbackCategory.PROBLEM))
        assertEquals("What's on your mind?", FeedbackPresentation.hint(FeedbackCategory.OTHER))
    }

    @Test
    fun categoryDraftKeyRoundTripsAndRejectsUnknownValues() {
        FeedbackCategory.entries.forEach { category ->
            assertEquals(category, FeedbackPresentation.categoryFromKey(category.key))
        }
        assertNull(FeedbackPresentation.categoryFromKey(null))
        assertNull(FeedbackPresentation.categoryFromKey(""))
        assertNull(FeedbackPresentation.categoryFromKey("anvil"))
    }

    @Test
    fun messageLimitsCounterAndSendState() {
        assertEquals(2000, FeedbackPresentation.MAX_MESSAGE_LENGTH)
        assertEquals(10, FeedbackPresentation.MIN_MESSAGE_LENGTH)
        assertEquals(1800, FeedbackPresentation.COUNTER_VISIBLE_AT)

        assertNull(FeedbackPresentation.counterText(1799))
        val format = NumberFormat.getIntegerInstance()
        assertEquals(
            "${format.format(1800)} / ${format.format(2000)}",
            FeedbackPresentation.counterText(1800),
        )
        assertEquals(
            "${format.format(2000)} / ${format.format(2000)}",
            FeedbackPresentation.counterText(2000),
        )

        assertTrue(FeedbackPresentation.isSendEnabled(true, "1234567890", sending = false, uploadingLog = false))
        assertTrue(FeedbackPresentation.isSendEnabled(true, "  1234567890  ", sending = false, uploadingLog = false))
        assertFalse(FeedbackPresentation.isSendEnabled(true, "short", sending = false, uploadingLog = false))
        assertFalse(FeedbackPresentation.isSendEnabled(true, "1234567890", sending = true, uploadingLog = false))
        assertFalse(FeedbackPresentation.isSendEnabled(true, "1234567890", sending = false, uploadingLog = true))
        assertTrue(FeedbackPresentation.isSendEnabled(false, "", sending = false, uploadingLog = false))
        assertEquals("Send", FeedbackPresentation.sendLabel(true))
        assertEquals("Sign in to send", FeedbackPresentation.sendLabel(false))
        assertEquals(1f, FeedbackPresentation.sendButtonAlpha(true, "1234567890", false, false), 0.0001f)
        assertEquals(0.4f, FeedbackPresentation.sendButtonAlpha(true, "short", false, false), 0.0001f)
    }

    @Test
    fun recoveredCopyAdaptsAnvilSpecificDetailsHonestly() {
        assertEquals("Send feedback", FeedbackPresentation.TITLE)
        assertEquals("We read every message.", FeedbackPresentation.SUBTITLE)
        assertEquals("Thanks for the feedback", FeedbackPresentation.SUCCESS_TITLE)
        assertEquals("We'll take a look at it.", FeedbackPresentation.SUCCESS_MESSAGE)
        assertEquals("Close", FeedbackPresentation.CLOSE)
        assertEquals(
            "Phone model, Android version and server types. The app version is always sent.",
            FeedbackPresentation.DEVICE_INFO_DESC,
        )
        assertEquals(
            "Couldn't send. Check your connection and try again.",
            FeedbackPresentation.ERROR_NETWORK,
        )
        assertEquals(
            "You've sent a lot of feedback today. Try again later.",
            FeedbackPresentation.ERROR_RATE_LIMITED,
        )
        assertFalse(FeedbackPresentation.HINT_IDEA.contains("Anvil"))
        assertFalse(FeedbackPresentation.ATTACH_LOG_DESC.contains("mclo.gs"))
        val contact = FeedbackPresentation.contactDescription("player@example.com")
        assertEquals("Replies will be sent to player@example.com", contact)
        assertFalse(contact.contains("anvil", ignoreCase = true))
    }

    @Test
    fun logRowStatesMatchRecoveredCopyAndHonesty() {
        val emptyDisabled = FeedbackPresentation.logRow(FeedbackLogState.Empty, hasLogs = false)
        assertEquals(FeedbackPresentation.ATTACH_LOG_TITLE, emptyDisabled.title)
        assertEquals(FeedbackPresentation.ATTACH_LOG_EMPTY, emptyDisabled.detail)
        assertFalse(emptyDisabled.enabled)
        assertEquals(0.5f, emptyDisabled.alpha, 0.0001f)

        val emptyReady = FeedbackPresentation.logRow(FeedbackLogState.Empty, hasLogs = true)
        assertEquals(FeedbackPresentation.ATTACH_LOG_DESC, emptyReady.detail)
        assertTrue(emptyReady.enabled)
        assertEquals(1f, emptyReady.alpha, 0.0001f)

        val uploading = FeedbackPresentation.logRow(FeedbackLogState.Uploading, hasLogs = true)
        assertEquals(FeedbackPresentation.ATTACH_LOG_UPLOADING, uploading.title)
        assertTrue(uploading.showProgress)
        assertFalse(uploading.enabled)

        val attachment = FeedbackAttachment("https://logs.example.test/abc", "logs.example.test/abc")
        val attached = FeedbackPresentation.logRow(FeedbackLogState.Attached(attachment), hasLogs = true)
        assertEquals(FeedbackPresentation.ATTACH_LOG_ATTACHED, attached.title)
        assertEquals("logs.example.test/abc", attached.detail)
        assertTrue(attached.showRemove)
        assertFalse(attached.enabled)

        val failedGeneric = FeedbackPresentation.logRow(FeedbackLogState.Failed(), hasLogs = true)
        assertEquals(FeedbackPresentation.ATTACH_LOG_FAILED, failedGeneric.detail)
        assertTrue(failedGeneric.detailIsError)
        assertTrue(failedGeneric.enabled)

        val failedHonest = FeedbackPresentation.logRow(
            FeedbackLogState.Failed("Log upload isn't connected in this build yet."),
            hasLogs = true,
        )
        assertEquals("Log upload isn't connected in this build yet.", failedHonest.detail)
        assertTrue(failedHonest.detailIsError)
    }

    @Test
    fun buildDraftTrimsAndHonorsToggles() {
        val info = FeedbackDeviceInfo("Pixel 8", 35, "arm64-v8a", "en-US", listOf("paper"))
        val attachment = FeedbackAttachment("ref")

        val trimmedOff = FeedbackPresentation.buildDraft(
            category = FeedbackCategory.PROBLEM,
            message = "  hello world  ",
            includeDeviceInfo = false,
            deviceInfo = info,
            signedInEmail = " player@example.com ",
            allowContactReply = false,
            attachment = attachment,
            source = "profile",
            appVersionName = "1.0",
            appVersionCode = 4,
        )
        assertEquals("hello world", trimmedOff.message)
        assertEquals(FeedbackCategory.PROBLEM, trimmedOff.category)
        assertFalse(trimmedOff.includeDeviceInfo)
        assertNull(trimmedOff.deviceInfo)
        assertNull(trimmedOff.contactEmail)
        assertEquals(attachment, trimmedOff.attachment)
        assertEquals("profile", trimmedOff.source)
        assertEquals("1.0", trimmedOff.appVersionName)
        assertEquals(4, trimmedOff.appVersionCode)

        val otherCategory = FeedbackPresentation.buildDraft(
            category = FeedbackCategory.IDEA,
            message = "  hello world  ",
            includeDeviceInfo = true,
            deviceInfo = info,
            signedInEmail = "player@example.com",
            allowContactReply = true,
            attachment = attachment,
            source = "profile",
            appVersionName = "1.0",
            appVersionCode = 4,
        )
        assertTrue(otherCategory.includeDeviceInfo)
        assertEquals(info, otherCategory.deviceInfo)
        assertEquals("player@example.com", otherCategory.contactEmail)
        assertNull(otherCategory.attachment)

        val noEmail = FeedbackPresentation.buildDraft(
            category = FeedbackCategory.OTHER,
            message = "  hello world  ",
            includeDeviceInfo = true,
            deviceInfo = info,
            signedInEmail = null,
            allowContactReply = true,
            attachment = null,
            source = "profile",
            appVersionName = "1.0",
            appVersionCode = 4,
        )
        assertNull(noEmail.contactEmail)
    }
}
