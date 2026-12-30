package com.yangyx.AnchorTerm

import androidx.test.core.app.ApplicationProvider
import com.yangyx.AnchorTerm.model.AuthType
import com.yangyx.AnchorTerm.model.ProtocolType
import com.yangyx.AnchorTerm.model.SessionConfig
import com.yangyx.AnchorTerm.security.KeystoreCipher
import com.yangyx.AnchorTerm.security.PinVerifyResult
import com.yangyx.AnchorTerm.security.SecretVault
import com.yangyx.AnchorTerm.security.SessionExporter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MobileTermRobolectricTest {

    @Test
    fun sessionExporterStripsPasswordsByDefaultAndSupportsEncryptedExport() {
        val session = SessionConfig(
            id = "s1",
            name = "Prod",
            protocol = ProtocolType.SSH,
            host = "10.0.0.5",
            port = 22,
            username = "ops",
            authType = AuthType.PASSWORD
        )

        val safeJson = SessionExporter.exportToJson(
            sessions = listOf(session),
            passwordsById = mapOf("s1" to "TopSecret!"),
            includeEncryptedSecrets = false
        )
        assertFalse(safeJson.contains("TopSecret!"))
        assertFalse(safeJson.contains("secretEnc"))
        val importedSafe = SessionExporter.importFromJson(safeJson).getOrThrow()
        assertEquals(1, importedSafe.size)
        assertNull(importedSafe.first().decryptedPassword)

        val encJson = SessionExporter.exportToJson(
            sessions = listOf(session),
            passwordsById = mapOf("s1" to "TopSecret!"),
            includeEncryptedSecrets = true,
            exportPassphrase = "StrongExportPassword"
        )
        assertFalse(encJson.contains("TopSecret!"))
        assertTrue(encJson.contains("secretEnc"))
        val importedEnc = SessionExporter.importFromJson(encJson, "StrongExportPassword").getOrThrow()
        assertEquals("TopSecret!", importedEnc.first().decryptedPassword)
        val importedWrong = SessionExporter.importFromJson(encJson, "WrongPassword").getOrThrow()
        assertNull(importedWrong.first().decryptedPassword)
    }

    @Test
    fun secretVaultEncryptsAndEnforcesPinLockout() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val cipher = KeystoreCipher(allowSoftwareFallbackForTests = true)
        val vault = SecretVault(app, cipher)

        vault.saveSessionPassword("sess_1", "MySuperSecretPass")
        assertEquals("MySuperSecretPass", vault.getSessionPassword("sess_1"))
        vault.removeSessionPassword("sess_1")
        assertNull(vault.getSessionPassword("sess_1"))

        vault.setPin("2580")
        assertTrue(vault.hasPin())
        assertEquals(PinVerifyResult.Success, vault.verifyPin("2580"))

        repeat(SecretVault.MAX_ATTEMPTS - 1) {
            val res = vault.verifyPin("0000")
            assertTrue(res is PinVerifyResult.Invalid)
        }
        val locked = vault.verifyPin("0000")
        assertTrue(locked is PinVerifyResult.LockedOut)
    }

    @Test
    fun credentialSyncsPasswordAndMetadataAcrossLinkedSessionsAndDetachesOnDelete() = kotlinx.coroutines.runBlocking {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            app,
            com.yangyx.AnchorTerm.data.MobileTermDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            val cipher = KeystoreCipher(allowSoftwareFallbackForTests = true)
            val vault = SecretVault(app, cipher)
            val credRepo = com.yangyx.AnchorTerm.data.CredentialRepository(
                db.credentialDao(),
                db.sessionDao(),
                vault
            )
            val sessRepo = com.yangyx.AnchorTerm.data.SessionRepository(db.sessionDao(), vault)

            val account = credRepo.saveCredential(
                com.yangyx.AnchorTerm.model.CredentialProfile(
                    id = "acc_1",
                    label = "Prod Ops",
                    username = "ops",
                    authType = AuthType.PASSWORD
                ),
                newPassword = "OldPassword1!"
            )

            val s1 = SessionConfig(
                id = "s1",
                name = "Web-1",
                groupName = "Prod",
                host = "10.0.0.1",
                username = account.username,
                authType = account.authType,
                credentialId = account.id
            )
            val s2 = SessionConfig(
                id = "s2",
                name = "Web-2",
                groupName = "Prod",
                host = "10.0.0.2",
                username = account.username,
                authType = account.authType,
                credentialId = account.id
            )
            sessRepo.saveSession(s1, null)
            sessRepo.saveSession(s2, null)
            assertEquals("OldPassword1!", credRepo.getPassword(account.id))

            // Update username and password once — both linked sessions sync automatically.
            credRepo.saveCredential(account.copy(username = "sre"), newPassword = "NewPassword2!")
            assertEquals("NewPassword2!", credRepo.getPassword(account.id))
            assertEquals("sre", db.sessionDao().getById("s1")?.username)
            assertEquals("sre", db.sessionDao().getById("s2")?.username)

            // Leave password blank on edit — existing password stays intact.
            credRepo.saveCredential(account.copy(username = "sre", label = "Prod SRE"), newPassword = null)
            assertEquals("NewPassword2!", credRepo.getPassword(account.id))

            // Deleting account detaches linked sessions cleanly while preserving username.
            credRepo.deleteCredential(account.id)
            assertNull(credRepo.getPassword(account.id))
            assertNull(db.sessionDao().getById("s1")?.credentialId)
            assertEquals("sre", db.sessionDao().getById("s1")?.username)
        } finally {
            db.close()
        }
    }

    @Test
    fun groupManagerCreatesRenamesAndReassignsDevicesOnDelete() = kotlinx.coroutines.runBlocking {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            app,
            com.yangyx.AnchorTerm.data.MobileTermDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            val cipher = KeystoreCipher(allowSoftwareFallbackForTests = true)
            val vault = SecretVault(app, cipher)
            val groupRepo = com.yangyx.AnchorTerm.data.GroupRepository(db.groupDao(), db.sessionDao())
            val sessRepo = com.yangyx.AnchorTerm.data.SessionRepository(db.sessionDao(), vault)

            groupRepo.ensureSeeded()
            val lab = groupRepo.createGroup("Lab", "Test servers").getOrThrow()
            assertTrue(groupRepo.createGroup("Lab").isFailure)

            sessRepo.saveSession(
                SessionConfig(id = "s_lab", name = "Lab-1", groupName = lab.name, host = "10.1.0.1"),
                password = null
            )

            val renamed = groupRepo.updateGroup(lab, "Staging", "Pre-prod").getOrThrow()
            assertEquals("Staging", db.sessionDao().getById("s_lab")?.groupName)

            groupRepo.deleteGroup(renamed)
            assertEquals("Default", db.sessionDao().getById("s_lab")?.groupName)
        } finally {
            db.close()
        }
    }

    @Test
    fun portForwardRulesPersistThroughRoomAndCodec() = kotlinx.coroutines.runBlocking {
        val local = com.yangyx.AnchorTerm.model.PortForwardRule(
            id = "pf1",
            name = "Web UI",
            type = com.yangyx.AnchorTerm.model.PortForwardType.LOCAL,
            bindHost = "127.0.0.1",
            localPort = 8080,
            targetHost = "10.0.0.5",
            targetPort = 80,
            enabled = true
        )
        val remote = com.yangyx.AnchorTerm.model.PortForwardRule(
            id = "pf2",
            name = "Reverse",
            type = com.yangyx.AnchorTerm.model.PortForwardType.REMOTE,
            bindHost = "0.0.0.0",
            localPort = 9000,
            targetHost = "127.0.0.1",
            targetPort = 3000,
            enabled = false
        )
        val dynamic = com.yangyx.AnchorTerm.model.PortForwardRule(
            id = "pf3",
            name = "SOCKS5",
            type = com.yangyx.AnchorTerm.model.PortForwardType.DYNAMIC,
            bindHost = "127.0.0.1",
            localPort = 1080,
            enabled = true
        )
        val rules = listOf(local, remote, dynamic)
        assertEquals(rules, com.yangyx.AnchorTerm.model.PortForwardCodec.decode(com.yangyx.AnchorTerm.model.PortForwardCodec.encode(rules)))
        assertTrue(com.yangyx.AnchorTerm.model.PortForwardCodec.decode("not valid json").isEmpty())

        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            app,
            com.yangyx.AnchorTerm.data.MobileTermDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            val cipher = KeystoreCipher(allowSoftwareFallbackForTests = true)
            val vault = SecretVault(app, cipher)
            val sessRepo = com.yangyx.AnchorTerm.data.SessionRepository(db.sessionDao(), vault)
            sessRepo.saveSession(
                SessionConfig(id = "s_pf", name = "Bastion", host = "10.0.0.1", portForwards = rules),
                password = null
            )
            val reloaded = db.sessionDao().getById("s_pf")
            assertEquals(rules, com.yangyx.AnchorTerm.model.PortForwardCodec.decode(reloaded?.portForwardsJson))
        } finally {
            db.close()
        }
    }

    @Test
    fun logonActionsAndMacrosPersistWithEncryptedVaultValues() = runBlocking {
        val actions = listOf(
            com.yangyx.AnchorTerm.model.LogonActionRule(
                id = "la1",
                expect = "Password:",
                send = "{PWD}",
                appendEnter = true,
                isRegex = false,
                hideInLog = true,
                enabled = true
            ),
            com.yangyx.AnchorTerm.model.LogonActionRule(
                id = "la2",
                expect = ">",
                send = "display version",
                appendEnter = true,
                isRegex = false,
                hideInLog = false,
                enabled = true
            )
        )
        assertEquals(
            actions,
            com.yangyx.AnchorTerm.model.LogonActionCodec.decode(
                com.yangyx.AnchorTerm.model.LogonActionCodec.encode(actions)
            )
        )
        assertTrue(com.yangyx.AnchorTerm.model.LogonActionCodec.decode("invalid json").isEmpty())

        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            app,
            com.yangyx.AnchorTerm.data.MobileTermDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            val cipher = KeystoreCipher(allowSoftwareFallbackForTests = true)
            val vault = SecretVault(app, cipher)
            val sessRepo = com.yangyx.AnchorTerm.data.SessionRepository(db.sessionDao(), vault)
            val macroRepo = com.yangyx.AnchorTerm.data.MacroRepository(db.macroDao(), vault)

            sessRepo.saveSession(
                SessionConfig(id = "s_la", name = "Core", host = "10.0.0.2", logonActions = actions),
                password = null
            )
            val reloadedSession = db.sessionDao().getById("s_la")
            assertEquals(actions, com.yangyx.AnchorTerm.model.LogonActionCodec.decode(reloadedSession?.logonActionsJson))

            val saved = macroRepo.saveMacro(
                com.yangyx.AnchorTerm.model.MacroEntry(
                    id = "m_pwd",
                    name = "pwd",
                    description = "Core login password",
                    isSecret = true
                ),
                newValue = "TopSecret99!"
            ).getOrThrow()
            assertEquals("PWD", saved.name)
            assertTrue(saved.hasValue)
            assertEquals("TopSecret99!", macroRepo.getValue("m_pwd"))

            // Duplicate macro name rejected
            val dup = macroRepo.saveMacro(
                com.yangyx.AnchorTerm.model.MacroEntry(id = "m_pwd2", name = "PWD", isSecret = true),
                newValue = "Other"
            )
            assertTrue(dup.isFailure)

            // Snapshot carries value and secret marker
            val snap = macroRepo.getMacroSnapshot()
            assertEquals("TopSecret99!", snap.values["PWD"])
            assertTrue(snap.secretNames.contains("PWD"))
            assertTrue(macroRepo.cachedSecretValues().contains("TopSecret99!"))

            // Delete removes from Room and SecretVault
            macroRepo.deleteMacro("m_pwd")
            assertEquals(null, macroRepo.getValue("m_pwd"))
            assertTrue(macroRepo.cachedSecretValues().isEmpty())
        } finally {
            db.close()
        }
    }
}
