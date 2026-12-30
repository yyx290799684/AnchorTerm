package com.yangyx.AnchorTerm

import android.app.Application
import com.yangyx.AnchorTerm.data.AppPreferences
import com.yangyx.AnchorTerm.data.CredentialRepository
import com.yangyx.AnchorTerm.data.GroupRepository
import com.yangyx.AnchorTerm.data.KeywordSchemeStore
import com.yangyx.AnchorTerm.data.MacroRepository
import com.yangyx.AnchorTerm.data.MobileTermDatabase
import com.yangyx.AnchorTerm.data.SecurityRepository
import com.yangyx.AnchorTerm.data.SessionRepository
import com.yangyx.AnchorTerm.data.ShortcutProfileRepository
import com.yangyx.AnchorTerm.data.TransferRepository
import com.yangyx.AnchorTerm.protocol.NetworkMonitor
import com.yangyx.AnchorTerm.security.BiometricLockManager
import com.yangyx.AnchorTerm.security.KeystoreCipher
import com.yangyx.AnchorTerm.security.SecretVault
import com.yangyx.AnchorTerm.security.SessionLogger
import com.yangyx.AnchorTerm.service.SessionForegroundService

class AppContainer(application: Application) {
    val cipher = KeystoreCipher()
    val secretVault = SecretVault(application, cipher)
    val biometricLockManager = BiometricLockManager(application)
    val sessionLogger = SessionLogger(application, cipher)
    val database = MobileTermDatabase.getInstance(application)
    val preferences = AppPreferences(application)
    val sessionRepository = SessionRepository(database.sessionDao(), secretVault)
    val credentialRepository = CredentialRepository(
        database.credentialDao(),
        database.sessionDao(),
        secretVault
    )
    val groupRepository = GroupRepository(
        database.groupDao(),
        database.sessionDao()
    )
    val shortcutProfileRepository = ShortcutProfileRepository(
        database.shortcutProfileDao(),
        database.sessionDao(),
        database.groupDao()
    )
    val macroRepository = MacroRepository(
        database.macroDao(),
        secretVault
    )
    val securityRepository = SecurityRepository(
        database.knownHostDao(),
        database.sshKeyDao(),
        secretVault
    )
    val transferRepository = TransferRepository(database.transferRecordDao())
    val keywordSchemeStore = KeywordSchemeStore(application)
    val networkMonitor = NetworkMonitor(application)

    init {
        sessionLogger.secretProvider = { macroRepository.cachedSecretValues() }
    }
}

class MobileTermApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        SessionForegroundService.ensureChannels(this)
        container.networkMonitor.start()
    }
}
