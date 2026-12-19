package com.example.push

import com.example.data.NotificationSettingsState

/**
 * Client-side interface for push notifications via FCM.
 *
 * IMPLEMENTATION STATUS: DEFERRED.
 *
 * Anvil MC implements this end-to-end against Firebase Cloud Messaging:
 *   - `ArmMCMessagingService` (1115 smali lines) routes data messages on `type`:
 *     `pc_transfer_request`, `remote_start`, `referral_reward`, `promo_arm`, generic.
 *   - `onNewToken` writes the FCM token to Firestore `users/{uid}`.
 *   - Notification channel `fcm_notifications`; deep-link target `subscription`.
 *   - Typed data messages map to in-app actions (PC transfer, remote start, etc.).
 *
 * MineHost does NOT yet have Firebase/FCM configuration, a push backend, or a token
 * registry. Until that infrastructure exists this interface is deliberately
 * unimplemented: [isConfigured] is false and [register]/[send] return
 * [PushResult.Unavailable] describing why. No UI is allowed to show push as working.
 *
 * The interface is prepared so that when FCM is provisioned, a single implementation
 * can be swapped in (e.g. via DI or a provider registry) without touching the local
 * notification code ([MineHostNotificationManager] remains the local-only path).
 */
sealed class PushResult {
    object Registered : PushResult()
    data class Subscribed(val topic: String) : PushResult()
    data class Sent(val messageId: String) : PushResult()
    object AlreadyRegistered : PushResult()
    data class Unavailable(val reason: String) : PushResult()
    data class Failure(val message: String, val cause: Throwable? = null) : PushResult()
}

/**
 * Typed push message kinds recovered from Anvil's `ArmMCMessagingService`.
 */
enum class PushMessageType {
    PC_TRANSFER_REQUEST,
    REMOTE_START,
    REFERRAL_REWARD,
    PROMO_ARM,
    GENERIC
}

/**
 * Contract for a push notification provider (FCM in Anvil).
 *
 * All suspending methods are safe to call from any coroutine context. An
 * implementation MUST NOT simulate message delivery or fabricate message IDs.
 */
interface PushProvider {

    /** Whether this provider is configured and ready to operate. */
    val isConfigured: Boolean

    /** A human-readable reason why the provider is unavailable, or null when configured. */
    val unavailableReason: String?

    /** The current push registration token, or null when unregistered/unavailable. */
    val registrationToken: String?

    /**
     * Registers the device for push, optionally subscribing to [topics].
     * Returns [PushResult.Registered] on success.
     */
    suspend fun register(topics: Set<String> = emptySet()): PushResult

    /** Subscribes the device to [topic]. */
    suspend fun subscribe(topic: String): PushResult

    /** Unsubscribes the device from [topic]. */
    suspend fun unsubscribe(topic: String): PushResult

    /**
     * Sends a typed push message to a target device/user.
     * [payload] is the opaque data payload forwarded to the cloud push service.
     */
    suspend fun send(
        targetUserId: String,
        type: PushMessageType,
        payload: Map<String, String>
    ): PushResult

    /** Unregisters the device from push and clears its token. */
    suspend fun unregister(): PushResult

    /** Handles an incoming push message received while the app is running. */
    fun onMessageReceived(data: Map<String, String>): PushMessageType?

    /** The local notification settings that gate whether push surfacing is allowed. */
    fun notificationSettings(): NotificationSettingsState?
}

/**
 * Default in-memory implementation that is intentionally unavailable.
 *
 * Use this until Firebase/FCM credentials and a push backend are provisioned.
 * Every call returns [PushResult.Unavailable] with an actionable reason, so callers
 * and UI can surface an honest "push not configured" state instead of pretending
 * messages are delivered.
 */
object UnavailablePushProvider : PushProvider {
    override val isConfigured: Boolean = false
    override val unavailableReason: String =
        "Firebase Cloud Messaging is not configured. Provision FCM credentials, the " +
        "google-services config, and a push backend token registry, then bind a " +
        "PushProvider implementation."

    override val registrationToken: String? = null

    override suspend fun register(topics: Set<String> = emptySet()): PushResult =
        PushResult.Unavailable(unavailableReason)

    override suspend fun subscribe(topic: String): PushResult =
        PushResult.Unavailable(unavailableReason)

    override suspend fun unsubscribe(topic: String): PushResult =
        PushResult.Unavailable(unavailableReason)

    override suspend fun send(
        targetUserId: String,
        type: PushMessageType,
        payload: Map<String, String>
    ): PushResult = PushResult.Unavailable(unavailableReason)

    override suspend fun unregister(): PushResult =
        PushResult.Unavailable(unavailableReason)

    override fun onMessageReceived(data: Map<String, String>): PushMessageType? = null

    override fun notificationSettings(): NotificationSettingsState? = null
}
