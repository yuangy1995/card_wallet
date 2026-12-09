package com.example.creditcard.utils

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WebDAVClientTest {
    @Test
    fun parseBackupListXmlSupportsPrefixedAndDefaultNamespacesAndPlusInFilename() {
        val prefixedXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <D:multistatus xmlns:D="DAV:">
              <D:response>
                <D:href>/dav/credit-card-backup/</D:href>
                <D:propstat><D:prop><D:getcontentlength>0</D:getcontentlength></D:prop></D:propstat>
              </D:response>
              <D:response>
                <D:href>/dav/credit-card-backup/2026-09-14T10-00-00+08-00---(2)%5BSyncV4%5D%5BAndroid%5D%5B%E8%87%AA%5D.json</D:href>
                <D:propstat>
                  <D:prop>
                    <D:getcontentlength>4096</D:getcontentlength>
                    <D:getlastmodified>Mon, 14 Sep 2026 02:00:00 GMT</D:getlastmodified>
                  </D:prop>
                </D:propstat>
              </D:response>
            </D:multistatus>
        """.trimIndent()

        val prefixed = WebDAVClient.parseBackupListXml(prefixedXml)
        assertEquals(1, prefixed.size)
        assertEquals("2026-09-14T10-00-00+08-00---(2)[SyncV4][Android][自].json", prefixed.single().filename)
        assertEquals(4096L, prefixed.single().size)

        val defaultNsXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <multistatus xmlns="DAV:">
              <response>
                <href>/dav/credit-card-backup/2026-09-15T12-30-00Z---(3)%5BSyncV4%5D%5BWeb%5D%5B%E8%87%AA%5D.json</href>
                <propstat>
                  <prop>
                    <getcontentlength>2048</getcontentlength>
                    <getlastmodified>Tue, 15 Sep 2026 12:30:00 GMT</getlastmodified>
                  </prop>
                </propstat>
              </response>
            </multistatus>
        """.trimIndent()

        val defaultNs = WebDAVClient.parseBackupListXml(defaultNsXml)
        assertEquals(1, defaultNs.size)
        assertEquals("2026-09-15T12-30-00Z---(3)[SyncV4][Web][自].json", defaultNs.single().filename)
        assertEquals(2048L, defaultNs.single().size)
    }

    @Test
    fun decodePercentEncodedPreservesLiteralPlus() {
        assertEquals("a+b c[自].json", WebDAVClient.decodePercentEncoded("a+b%20c%5B%E8%87%AA%5D.json"))
    }

    @Test
    fun validateContentRangeChecksStartAndBounds() {
        WebDAVClient.validateContentRange("bytes 100-199/200", 100L, "sample.json")
        WebDAVClient.validateContentRange("bytes 100-199/*", 100L, "sample.json")

        assertThrows(IOException::class.java) {
            WebDAVClient.validateContentRange(null, 100L, "sample.json")
        }
        assertThrows(IOException::class.java) {
            WebDAVClient.validateContentRange("bytes 0-199/200", 100L, "sample.json")
        }
        assertThrows(IOException::class.java) {
            WebDAVClient.validateContentRange("bytes 100-200/200", 100L, "sample.json")
        }
    }

    @Test
    fun cancelAllImmediatelyAbortsBlockedDownloadWithoutRetrying() {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setSocketPolicy(SocketPolicy.NO_RESPONSE)
        )
        server.start()
        try {
            val baseUrl = server.url("/dav").toString()
            val start = System.nanoTime()
            val canceller = thread(start = true) {
                Thread.sleep(250)
                WebDAVClient.cancelAll()
            }
            assertThrows(WebDAVClient.TransferCancelledException::class.java) {
                WebDAVClient.restoreBackupOrThrow(baseUrl, "u", "p", "sample.json")
            }
            canceller.join(2_000)
            val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)
            assertTrue("Cancel should abort quickly without retrying, took ${elapsedMs}ms", elapsedMs < 3_000)
            assertEquals("Cancelled download must not retry", 1, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun getBackupListUsesDirectPropfindAndCreatesDirOn404() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setResponseCode(201))
        server.start()
        try {
            val baseUrl = server.url("/dav").toString()
            val files = WebDAVClient.getBackupList(baseUrl, "u", "p")
            assertEquals(0, files.size)
            val first = server.takeRequest(2, TimeUnit.SECONDS)!!
            val second = server.takeRequest(2, TimeUnit.SECONDS)!!
            assertEquals("PROPFIND", first.method)
            assertEquals("1", first.getHeader("Depth"))
            assertEquals(0L, first.bodySize)
            assertEquals("MKCOL", second.method)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun getBackupListFallsBackToXmlBodyAndRetriesTransientError() {
        val server = MockWebServer()
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <D:multistatus xmlns:D="DAV:">
              <D:response>
                <D:href>/dav/credit-card-backup/2026-12-09T12-00-00Z---(1)%5BSyncV4%5D%5BMac%5D%5B%E8%87%AA%5D.json</D:href>
                <D:propstat><D:prop><D:getcontentlength>512</D:getcontentlength></D:prop></D:propstat>
              </D:response>
            </D:multistatus>
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(400))
        server.enqueue(MockResponse().setResponseCode(207).setBody(xml))
        server.start()
        try {
            val baseUrl = server.url("/dav").toString()
            val files = WebDAVClient.getBackupList(baseUrl, "u", "p")
            assertEquals(1, files.size)
            val first = server.takeRequest(2, TimeUnit.SECONDS)!!
            val second = server.takeRequest(2, TimeUnit.SECONDS)!!
            assertEquals(0L, first.bodySize)
            assertTrue(second.bodySize > 0L)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun adaptiveDualStackDnsPrefersIpv4ByDefaultAndSupportsFlipping() {
        val v6 = InetAddress.getByName("2408:8459:2c70::1")
        val v4 = InetAddress.getByName("192.168.8.10")
        val ipv4First = WebDAVClient.AdaptiveDualStackDns.reorder(listOf(v6, v4), ipv6First = false)
        assertEquals(listOf(v4, v6), ipv4First)
        val ipv6First = WebDAVClient.AdaptiveDualStackDns.reorder(listOf(v4, v6), ipv6First = true)
        assertEquals(listOf(v6, v4), ipv6First)
        val v6Only = WebDAVClient.AdaptiveDualStackDns.reorder(listOf(v6), ipv6First = false)
        assertEquals(listOf(v6), v6Only)
    }

    @Test
    fun selectSnapshotsToReadDeduplicatesSameSourceAndOldSnapshotsButKeepsCrossDeviceRace() {
        val newestMac = BackupFile("2026-12-09T13-00-00Z---(114)[SyncV4][Mac][自].json", 18_000_000L, 0L)
        val recentWeb = BackupFile("2026-12-09T12-55-00Z---(114)[SyncV4][Web][自].json", 18_000_000L, 0L)
        val olderMac = BackupFile("2026-12-09T12-50-00Z---(114)[SyncV4][Mac][自].json", 18_000_000L, 0L)
        val ancientIos = BackupFile("2026-12-09T10-00-00Z---(114)[SyncV4][iOS][自].json", 18_000_000L, 0L)
        val selected = SyncCoordinator.selectSnapshotsToRead(
            recentAutomaticFiles = listOf(newestMac, recentWeb, olderMac, ancientIos),
            hasLocalRecords = true,
            newestAlreadySynced = false,
            processedSet = emptySet(),
            lastSnapshotUtc = 0L
        )
        assertEquals(listOf(newestMac, recentWeb), selected)
        val emptyDbSelected = SyncCoordinator.selectSnapshotsToRead(
            recentAutomaticFiles = listOf(newestMac, recentWeb, olderMac, ancientIos),
            hasLocalRecords = false,
            newestAlreadySynced = false,
            processedSet = emptySet(),
            lastSnapshotUtc = 0L
        )
        assertEquals(listOf(newestMac, recentWeb), emptyDbSelected)
    }

    @Test
    fun restoreBackupResumesAcrossMoreThanFourPartialDisconnectsWhenMakingProgress() {
        val chunkSize = 40 * 1024
        val totalChunks = 6
        val payload = buildString(chunkSize * totalChunks) {
            repeat(totalChunks) { idx ->
                append(('a' + idx).toString().repeat(chunkSize))
            }
        }
        val payloadBytes = payload.toByteArray(Charsets.UTF_8)
        val server = MockWebServer()
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse {
                val rangeHeader = request.getHeader("Range")
                val start = if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                    rangeHeader.removePrefix("bytes=").substringBefore("-").toLong()
                } else {
                    0L
                }
                val startInt = start.toInt()
                val remaining = payloadBytes.size - startInt
                return if (remaining > chunkSize) {
                    val partial = okio.Buffer().write(payloadBytes, startInt, chunkSize)
                    val response = MockResponse()
                        .setResponseCode(if (startInt == 0) 200 else 206)
                        .setBody(partial)
                        .setHeader("Content-Length", remaining.toString())
                        .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
                    if (startInt > 0) {
                        response.setHeader("Content-Range", "bytes $startInt-${payloadBytes.size - 1}/${payloadBytes.size}")
                    }
                    response
                } else {
                    val rest = okio.Buffer().write(payloadBytes, startInt, remaining)
                    val response = MockResponse()
                        .setResponseCode(if (startInt == 0) 200 else 206)
                        .setBody(rest)
                    if (startInt > 0) {
                        response.setHeader("Content-Range", "bytes $startInt-${payloadBytes.size - 1}/${payloadBytes.size}")
                    }
                    response
                }
            }
        }
        server.start()
        try {
            val baseUrl = server.url("/dav").toString()
            val downloaded = WebDAVClient.restoreBackupOrThrow(baseUrl, "u", "p", "snap.json")
            assertEquals(payload, downloaded)
            assertTrue("expected more than 4 resumed requests, got ${server.requestCount}", server.requestCount > 4)
        } finally {
            server.shutdown()
        }
    }
}
