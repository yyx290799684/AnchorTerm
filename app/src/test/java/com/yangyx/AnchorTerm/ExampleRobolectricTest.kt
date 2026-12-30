package com.yangyx.AnchorTerm

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.yangyx.AnchorTerm.data.ShortcutProfileRepository
import com.yangyx.AnchorTerm.model.ConnectionState
import com.yangyx.AnchorTerm.model.ShortcutItem
import com.yangyx.AnchorTerm.model.ShortcutItemType
import com.yangyx.AnchorTerm.model.ShortcutKeyCode
import com.yangyx.AnchorTerm.model.CredentialProfile
import com.yangyx.AnchorTerm.model.ProtocolType
import com.yangyx.AnchorTerm.model.SessionConfig
import com.yangyx.AnchorTerm.model.SessionGroup
import com.yangyx.AnchorTerm.model.ShortcutProfile
import com.yangyx.AnchorTerm.server.LanConsoleDelegate
import com.yangyx.AnchorTerm.server.LanSessionDraft
import com.yangyx.AnchorTerm.server.LanWebConsoleServer
import com.yangyx.AnchorTerm.service.DeviceNotificationItem
import com.yangyx.AnchorTerm.service.SessionForegroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.HttpURLConnection
import java.net.URL

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun shortcutRepositoryItemsRoundTripJson() {
    val original = listOf(
      ShortcutItem("k1", "TAB", ShortcutItemType.KEY, ShortcutKeyCode.TAB.name, false),
      ShortcutItem("p1", "Routes", ShortcutItemType.PHRASE, "display ip routing-table", true)
    )
    val encoded = ShortcutProfileRepository.encodeItems(original)
    val decoded = ShortcutProfileRepository.decodeItems(encoded)
    assertEquals(original, decoded)
  }

  @Test
  fun foregroundServiceDevicesRoundTripJson() {
    val devices = listOf(
      DeviceNotificationItem("t1", "HZ-GUYI-NE40E-S1", "10.0.0.1:22", "SSH", ConnectionState.CONNECTED, 123456L),
      DeviceNotificationItem("t2", "prod-web-01", "10.0.0.2:22", "SSH", ConnectionState.RECONNECTING, 0L)
    )
    val json = SessionForegroundService.encodeDevices(devices)
    val decoded = SessionForegroundService.decodeDevices(json)
    assertEquals(devices, decoded)
  }

  @Test
  fun liveUpdateNotificationQualifiesForPromotion() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val singleConnected = listOf(
      DeviceNotificationItem("t1", "HZ-GUYI-NE40E-S1", "10.0.0.1:22", "SSH", ConnectionState.CONNECTED, System.currentTimeMillis() - 5000L)
    )
    val singleNotif = SessionForegroundService.buildLiveUpdateNotification(context, 1, 0, singleConnected)
    assertTrue((singleNotif.flags and android.app.Notification.FLAG_ONGOING_EVENT) != 0)
    assertTrue(singleNotif.extras.getBoolean(android.app.Notification.EXTRA_REQUEST_PROMOTED_ONGOING, false))
    assertEquals("HZ-GUYI-NE40E-S1", singleNotif.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString())
    assertEquals("android.app.Notification\$BigTextStyle", singleNotif.extras.getString(android.app.Notification.EXTRA_TEMPLATE))

    val multi = listOf(
      DeviceNotificationItem("t1", "Router-1", "10.0.0.1:22", "SSH", ConnectionState.CONNECTED, System.currentTimeMillis() - 10_000L),
      DeviceNotificationItem("t2", "Server-2", "10.0.0.2:22", "SSH", ConnectionState.CONNECTED, System.currentTimeMillis() - 3_000L)
    )
    val multiNotif = SessionForegroundService.buildLiveUpdateNotification(context, 2, 0, multi)
    assertTrue((multiNotif.flags and android.app.Notification.FLAG_ONGOING_EVENT) != 0)
    assertTrue(multiNotif.extras.getBoolean(android.app.Notification.EXTRA_REQUEST_PROMOTED_ONGOING, false))
    assertEquals("android.app.Notification\$BigTextStyle", multiNotif.extras.getString(android.app.Notification.EXTRA_TEMPLATE))
    val multiBigText = multiNotif.extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
    assertTrue(multiBigText.contains("Router-1"))
    assertTrue(multiBigText.contains("Server-2"))
    assertFalse(multiBigText.contains("(SSH)"))

    // Disconnect banner with 1 remaining device
    val bannerNotif = SessionForegroundService.buildLiveUpdateNotification(
      context = context,
      sessionCount = 1,
      transfers = 0,
      devices = singleConnected,
      transientBanner = "Disconnected Router-2"
    )
    assertEquals("Disconnected Router-2", bannerNotif.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString())
    assertTrue(bannerNotif.extras.getBoolean(android.app.Notification.EXTRA_REQUEST_PROMOTED_ONGOING, false))

    // LAN Web Console keep-alive notification when 0 terminal sessions are active
    val lanNotif = SessionForegroundService.buildLiveUpdateNotification(
      context = context,
      sessionCount = 0,
      transfers = 0,
      devices = emptyList(),
      lanServerPort = 9898
    )
    assertTrue((lanNotif.flags and android.app.Notification.FLAG_ONGOING_EVENT) != 0)
    assertTrue(lanNotif.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.contains("9898") == true)
  }

  @Test
  fun lanServerParsesJsonAndWrapperPayloads() {
    val single = LanWebConsoleServer.parseSingleSessionJson(
      JSONObject()
        .put("name", "Edge-1")
        .put("host", "10.1.1.1")
        .put("port", 2200)
        .put("protocol", "SSH")
        .put("username", "netops")
        .put("groupName", "WAN")
        .put("password", "s3cr3t")
    )
    assertEquals("Edge-1", single.config.name)
    assertEquals(2200, single.config.port)
    assertEquals(ProtocolType.SSH, single.config.protocol)
    assertEquals("WAN", single.config.groupName)
    assertEquals("s3cr3t", single.password)

    val fromArray = LanWebConsoleServer.parseBatchImportPayload(
      """[{"name":"A","host":"10.0.0.2","protocol":"TELNET"},{"host":"10.0.0.3"}]"""
    )
    assertEquals(2, fromArray.size)
    assertEquals(ProtocolType.TELNET, fromArray[0].config.protocol)
    assertEquals(23, fromArray[0].config.port)
    assertEquals(22, fromArray[1].config.port)

    val fromWrapper = LanWebConsoleServer.parseBatchImportPayload(
      JSONObject()
        .put("defaultGroup", "Imported")
        .put("text", "root@172.16.0.10:22\nDB,172.16.0.11,22,SSH,dba,,")
        .toString()
    )
    assertEquals(2, fromWrapper.size)
    assertEquals("Imported", fromWrapper[0].config.groupName)
    assertEquals("DB", fromWrapper[1].config.name)
  }

  @Test
  fun lanServerEnforcesPinDedupCredentialBindingBatchAndResilience() {
    val saved = mutableListOf(
      SessionConfig(id = "s1", name = "Core", host = "10.0.0.1", port = 22, username = "admin")
    )
    val groups = mutableListOf(SessionGroup(id = "g1", name = "Default"))
    val creds = listOf(
      CredentialProfile(id = "c1", label = "NetOps", username = "netadmin")
    )
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val server = LanWebConsoleServer(
      scope = scope,
      delegate = object : LanConsoleDelegate {
        override suspend fun currentSessions(): List<SessionConfig> = saved.toList()
        override suspend fun currentGroups(): List<SessionGroup> = groups.toList()
        override suspend fun currentCredentials(): List<CredentialProfile> = creds
        override suspend fun currentShortcutSchemes(): List<ShortcutProfile> = emptyList()
        override suspend fun saveSession(config: SessionConfig, password: String?) {
          saved.removeAll { it.id == config.id }
          saved.add(config)
        }
        override suspend fun deleteSession(id: String) { saved.removeAll { it.id == id } }
        override suspend fun deleteSessions(ids: List<String>) { saved.removeAll { it.id in ids } }
        override suspend fun moveSessionsToGroup(ids: List<String>, groupName: String) {
          for (i in saved.indices) {
            if (saved[i].id in ids) saved[i] = saved[i].copy(groupName = groupName)
          }
        }
        override suspend fun bindCredentialToSessions(ids: List<String>, credential: CredentialProfile) {
          for (i in saved.indices) {
            if (saved[i].id in ids) {
              saved[i] = saved[i].copy(
                credentialId = credential.id,
                username = credential.username,
                authType = credential.authType,
                keyId = credential.keyId
              )
            }
          }
        }
        override suspend fun unbindCredentialFromSessions(ids: List<String>) {
          for (i in saved.indices) {
            if (saved[i].id in ids) saved[i] = saved[i].copy(credentialId = null)
          }
        }
        override suspend fun setShortcutProfileForSessions(ids: List<String>, shortcutProfileId: String?) {
          for (i in saved.indices) {
            if (saved[i].id in ids) saved[i] = saved[i].copy(shortcutProfileId = shortcutProfileId)
          }
        }
        override suspend fun importSessions(items: List<LanSessionDraft>): Int {
          items.forEach { saved.add(it.config) }
          return items.size
        }
        override suspend fun createGroup(name: String, notes: String, shortcutProfileId: String?): Result<SessionGroup> {
          val g = SessionGroup(id = "g_${groups.size + 1}", name = name, notes = notes, shortcutProfileId = shortcutProfileId)
          groups.add(g)
          return Result.success(g)
        }
        override suspend fun updateGroup(group: SessionGroup, newName: String, newNotes: String, shortcutProfileId: String?): Result<SessionGroup> =
          Result.success(group.copy(name = newName, notes = newNotes, shortcutProfileId = shortcutProfileId))
        override suspend fun deleteGroup(group: SessionGroup) { groups.removeAll { it.id == group.id } }
      }
    )

    try {
      server.start(port = 0, regeneratePin = true, bindSynchronously = true)
      val status = server.status.value
      assertTrue(status.running)
      assertTrue(status.port > 0)

      // 0. Aborted/empty client socket must never crash server
      java.net.Socket("127.0.0.1", status.port).use { it.close() }

      // 1. Rejects API without PIN
      val unauth = (URL("http://127.0.0.1:${status.port}/api/state").openConnection() as HttpURLConnection).apply {
        connectTimeout = 3000
        readTimeout = 3000
      }
      assertEquals(401, unauth.responseCode)
      unauth.disconnect()

      // 2. Accepts API with valid PIN and never exposes password field
      val auth = (URL("http://127.0.0.1:${status.port}/api/state").openConnection() as HttpURLConnection).apply {
        connectTimeout = 3000
        readTimeout = 3000
        setRequestProperty("X-Access-Pin", status.accessPin)
      }
      assertEquals(200, auth.responseCode)
      val stateBody = auth.inputStream.bufferedReader().readText()
      auth.disconnect()
      assertTrue(stateBody.contains("Core"))
      assertFalse(stateBody.contains("\"password\""))

      // 3a. Same host+username but different name is NOT a duplicate
      val diffNameConn = (URL("http://127.0.0.1:${status.port}/api/sessions").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("X-Access-Pin", status.accessPin)
        outputStream.use {
          it.write("""{"name":"Core-Backup","host":"10.0.0.1","port":22,"username":"ADMIN","protocol":"SSH"}""".toByteArray())
        }
      }
      assertEquals(200, diffNameConn.responseCode)
      diffNameConn.disconnect()

      // 3b. Same name+host+username but different port is NOT a duplicate
      val diffPortConn = (URL("http://127.0.0.1:${status.port}/api/sessions").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("X-Access-Pin", status.accessPin)
        outputStream.use {
          it.write("""{"name":"Core","host":"10.0.0.1","port":2222,"username":"admin","protocol":"SSH"}""".toByteArray())
        }
      }
      assertEquals(200, diffPortConn.responseCode)
      diffPortConn.disconnect()

      // 3c. All 4 fields matching (name + host + port + username, case-insensitive) returns 409 warning
      val dupConn = (URL("http://127.0.0.1:${status.port}/api/sessions").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("X-Access-Pin", status.accessPin)
        outputStream.use {
          it.write("""{"name":"core","host":"10.0.0.1","port":22,"username":"ADMIN","protocol":"SSH"}""".toByteArray())
        }
      }
      assertEquals(409, dupConn.responseCode)
      val dupBody = JSONObject(dupConn.errorStream.bufferedReader().readText())
      assertTrue(dupBody.getBoolean("duplicate"))
      dupConn.disconnect()

      // 3d. Retrying with allowDuplicate=true succeeds
      val allowDupConn = (URL("http://127.0.0.1:${status.port}/api/sessions").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("X-Access-Pin", status.accessPin)
        outputStream.use {
          it.write("""{"name":"core","host":"10.0.0.1","port":22,"username":"ADMIN","protocol":"SSH","allowDuplicate":true}""".toByteArray())
        }
      }
      assertEquals(200, allowDupConn.responseCode)
      allowDupConn.disconnect()

      // 4. Batch import with defaultCredentialId binds credential and deduplicates
      val impConn = (URL("http://127.0.0.1:${status.port}/api/sessions/import").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("X-Access-Pin", status.accessPin)
        outputStream.use {
          val payload = JSONObject()
            .put("defaultGroup", "Lab")
            .put("defaultCredentialId", "c1")
            .put("text", "10.0.0.2\n10.0.0.2\n10.0.0.3")
            .toString()
          it.write(payload.toByteArray())
        }
      }
      assertEquals(200, impConn.responseCode)
      val impResp = JSONObject(impConn.inputStream.bufferedReader().readText())
      impConn.disconnect()
      assertEquals(2, impResp.getInt("importedCount"))
      assertEquals(1, impResp.getInt("skippedCount"))
      assertEquals("c1", saved.first { it.host == "10.0.0.2" }.credentialId)
      assertEquals("netadmin", saved.first { it.host == "10.0.0.2" }.username)

      // 5. Batch moveGroup and delete
      val idsToManage = saved.filter { it.host != "10.0.0.1" }.map { it.id }
      val moveConn = (URL("http://127.0.0.1:${status.port}/api/sessions/batch").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("X-Access-Pin", status.accessPin)
        outputStream.use {
          val payload = JSONObject()
            .put("action", "moveGroup")
            .put("groupName", "Prod")
            .put("ids", org.json.JSONArray(idsToManage))
            .toString()
          it.write(payload.toByteArray())
        }
      }
      assertEquals(200, moveConn.responseCode)
      moveConn.disconnect()
      assertTrue(saved.filter { it.id in idsToManage }.all { it.groupName == "Prod" })

      val delConn = (URL("http://127.0.0.1:${status.port}/api/sessions/batch").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("X-Access-Pin", status.accessPin)
        outputStream.use {
          val payload = JSONObject()
            .put("action", "delete")
            .put("ids", org.json.JSONArray(idsToManage))
            .toString()
          it.write(payload.toByteArray())
        }
      }
      assertEquals(200, delConn.responseCode)
      delConn.disconnect()
      assertEquals(4, saved.size)
    } finally {
      server.stop()
      scope.cancel()
    }
  }
}
