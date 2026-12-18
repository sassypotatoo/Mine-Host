package com.example

import android.app.Application
import java.io.File
import com.example.backup.BackupManagerV2
import com.example.data.ServerProfile
import com.example.data.ServerProfileRepository
import com.example.server.players.PlayerStateProvider
import com.example.server.ServerManager
import com.example.server.ServerStatus
import com.example.server.isBlocking
import com.example.server.scheduling.TaskScheduler
import com.example.server.updates.EngineUpdateRepository
import com.example.server.version.EngineVersionCatalogRepository
import com.example.auth.SupabaseAuthManager
import com.example.ai.AiAssistantService
import com.example.ai.AiCredentialStore
import com.example.auth.SupabaseRestClient
import com.example.friends.FriendAccessRepository
import com.example.marketplace.MarketplaceCatalogRepository
import com.example.marketplace.MarketplaceInstaller
import com.example.referral.ReferralStore
import com.example.tutorial.TutorialStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

class MineHostApplication : Application() {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    
    // Application-scoped singleton repositories
    val catalogRepository: EngineVersionCatalogRepository by lazy {
        EngineVersionCatalogRepository(this)
    }

    val updateRepository: EngineUpdateRepository by lazy {
        EngineUpdateRepository(this, OkHttpClient(), catalogRepository)
    }

    val profileRepository: ServerProfileRepository by lazy {
        ServerProfileRepository(this, catalogRepository)
    }

    /** Application-scoped owner of real server processes. UI selection cannot destroy it. */
    val serverManager: ServerManager by lazy {
        ServerManager(this, catalogRepository).apply {
            setProfileRepositoryProvider { profileRepository.profiles.value }
        }
    }

    /** Owns the Anvil-ported scheduled-task execution engine (port batch B3). */
    val taskScheduler: TaskScheduler by lazy {
        TaskScheduler(
            context = this,
            scope = applicationScope,
            callbacks = object : TaskScheduler.TaskSchedulerCallbacks {
                override fun onLog(serverId: String, message: String) {
                    // Anvil routed console lines to its n4/b console sink. MineHost exposes
                    // them through ServerManager's public log stream.
                    serverManager.emitConsoleLine(serverId, message)
                }

                override fun sendCommand(serverId: String, command: String) {
                    serverManager.sendCommand(serverId, command)
                }

                override fun restartServer(serverId: String) {
                    serverManager.restartServer(serverId)
                }

                override suspend fun createBackup(serverId: String) {
                    // Anvil's LiveBackup job (save-off → zip → upload to Google Drive → save-on)
                    // is adapted to MineHost's local consistent-save + BackupManagerV2 route.
                    val profile = profileRepository.profiles.value.firstOrNull { it.id == serverId }
                        ?: return
                    val serverRoot = File(profile.serverDirectory).canonicalFile
                    if (!serverRoot.exists()) return

                    // Request an authoritative save when online, matching ScheduledBackupWorker.
                    val status = serverManager.getStatus(serverId)
                    if (status == ServerStatus.ONLINE) {
                        val saved = serverManager.requestConsistentSave(serverId)
                        if (saved.isFailure) return
                    } else if (status.isBlocking()) {
                        return
                    }

                    val metadata = BackupManagerV2.Metadata(
                        serverUuid = profile.id,
                        engineId = profile.engineId,
                        engineVersionId = profile.engineVersionId,
                        javaVersion = catalogRepository
                            .findVersion(profile.engineVersionId)?.runtimeJavaVersion ?: 17,
                        levelName = profile.levelName,
                    )
                    val result = BackupManagerV2(serverRoot).create(metadata, "scheduled")
                    if (!result.success) {
                        // Surface the failure to the console rather than silently swallowing it.
                        serverManager.emitConsoleLine(serverId, "[Anvil] Scheduled backup failed: ${result.message}")
                    }
                }

                override fun getProfiles(): List<ServerProfile> =
                    profileRepository.profiles.value

                override fun getServerStatus(serverId: String): ServerStatus =
                    serverManager.getStatus(serverId)

                override fun getPlayerCount(serverId: String): Int? {
                    val state = PlayerStateProvider.getState(serverId).value
                    return if (state.isTrackingAvailable) state.onlineNames.size else null
                }

                override fun getServerStartedAt(serverId: String): Long? =
                    serverManager.getStartedAtMillis(serverId)

                override fun supportsSaveAll(serverId: String): Boolean =
                    serverManager.getStatus(serverId) == ServerStatus.ONLINE

                override fun supportsBackup(serverId: String): Boolean = true

                override fun isLegacyTellraw(serverId: String): Boolean = false
            },
        )
    }

    val authManager: SupabaseAuthManager by lazy { SupabaseAuthManager(this) }

    val supabaseRestClient: SupabaseRestClient by lazy { SupabaseRestClient(authManager) }

    val friendAccessRepository: FriendAccessRepository by lazy {
        FriendAccessRepository(this, authManager, supabaseRestClient)
    }

    val marketplaceCatalogRepository: MarketplaceCatalogRepository by lazy {
        MarketplaceCatalogRepository(this)
    }

    val marketplaceInstaller: MarketplaceInstaller by lazy {
        MarketplaceInstaller(this)
    }

    val batchPreparationManager: com.example.server.BatchPreparationManager by lazy {
        com.example.server.BatchPreparationManager(this, catalogRepository, applicationScope)
    }

    val aiCredentialStore: AiCredentialStore by lazy { AiCredentialStore(this) }

    /** Records the referral code from an opened referral link (attribution only). */
    val referralStore: ReferralStore by lazy { ReferralStore(this) }

    /** Guided-tour state: whether it has been shown, and replay requests. */
    val tutorialStore: TutorialStore by lazy { TutorialStore(this) }

    val aiAssistantService: AiAssistantService by lazy {
        AiAssistantService(aiCredentialStore, authManager)
    }

    override fun onCreate() {
        super.onCreate()
        migratePreferences()
        com.example.notifications.MineHostNotificationManager.createChannels(this)
        // Initialize long-lived repositories without coupling them to an Activity.
        serverManager
        authManager
        // Load profiles, then start the scheduled-task engine.
        applicationScope.launch {
            profileRepository.loadProfiles()
            taskScheduler.start()
        }
    }

    override fun onTerminate() {
        super.onTerminate()
        taskScheduler.stop()
    }

    private fun migratePreferences() {
        val uiPrefs = getSharedPreferences("minehost_ui_prefs", MODE_PRIVATE)
        
        // Only run migration once if not recorded
        if (uiPrefs.getBoolean("migration_complete_v1", false)) {
            return
        }

        val editor = uiPrefs.edit()
        var changed = false

        val oldPrefs = getSharedPreferences("minehost_settings", MODE_PRIVATE)
        val hasOldPrefs = oldPrefs.all.isNotEmpty()

        // Helper to migrate a boolean
        fun migrateBoolean(oldKey: String, newKey: String, prefsToReadFrom: android.content.SharedPreferences) {
            if (!uiPrefs.contains(newKey) && prefsToReadFrom.contains(oldKey)) {
                val oldVal = prefsToReadFrom.getBoolean(oldKey, false)
                editor.putBoolean(newKey, oldVal)
                editor.remove(oldKey) // Remove old key from new prefs if it was somehow written there
                changed = true
            }
        }

        // Migrate notify_plugin -> notify_plugins (from old settings or old key in new prefs)
        if (hasOldPrefs) migrateBoolean(com.example.data.MineHostPreferenceKeys.OLD_NOTIFY_PLUGINS, com.example.data.MineHostPreferenceKeys.NOTIFY_PLUGINS, oldPrefs)
        migrateBoolean(com.example.data.MineHostPreferenceKeys.OLD_NOTIFY_PLUGINS, com.example.data.MineHostPreferenceKeys.NOTIFY_PLUGINS, uiPrefs)

        // Migrate notify_quiet_hours -> quiet_hours
        if (hasOldPrefs) migrateBoolean(com.example.data.MineHostPreferenceKeys.OLD_QUIET_HOURS, com.example.data.MineHostPreferenceKeys.QUIET_HOURS, oldPrefs)
        migrateBoolean(com.example.data.MineHostPreferenceKeys.OLD_QUIET_HOURS, com.example.data.MineHostPreferenceKeys.QUIET_HOURS, uiPrefs)

        // Migrate automatic_engine_updates -> automatic_engine_update_checks
        if (hasOldPrefs) migrateBoolean(com.example.data.MineHostPreferenceKeys.OLD_AUTOMATIC_ENGINE_UPDATES, com.example.data.MineHostPreferenceKeys.AUTOMATIC_ENGINE_UPDATE_CHECKS, oldPrefs)
        migrateBoolean(com.example.data.MineHostPreferenceKeys.OLD_AUTOMATIC_ENGINE_UPDATES, com.example.data.MineHostPreferenceKeys.AUTOMATIC_ENGINE_UPDATE_CHECKS, uiPrefs)

        editor.putBoolean("migration_complete_v1", true)
        editor.apply()
    }
}
