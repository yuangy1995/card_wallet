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

    @Test
    fun restoreBackupPersistsPartialFileAcrossCallsAndResumesFromDisk() {
        val payload = "X".repeat(32 * 1024) + "Y".repeat(32 * 1024)
        val payloadBytes = payload.toByteArray(Charsets.UTF_8)
        val firstChunkLen = 32 * 1024
        val cacheDir = java.nio.file.Files.createTempDirectory("webdav-part-test").toFile()
        val server = MockWebServer()
        val recordedRanges = mutableListOf<String?>()
        var callIndex = 0
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse {
                recordedRanges += request.getHeader("Range")
                callIndex += 1
                return if (callIndex == 1) {
                    val partial = okio.Buffer().write(payloadBytes, 0, firstChunkLen)
                    MockResponse()
                        .setResponseCode(200)
                        .setBody(partial)
                        .setHeader("Content-Length", payloadBytes.size.toString())
                        .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
                } else if (callIndex == 2) {
                    // Fail cleanly on second attempt inside first call to simulate aborted sync
                    MockResponse().setResponseCode(503)
                } else {
                    val start = request.getHeader("Range")!!.removePrefix("bytes=").substringBefore("-").toInt()
                    val rest = okio.Buffer().write(payloadBytes, start, payloadBytes.size - start)
                    MockResponse()
                        .setResponseCode(206)
                        .setHeader("Content-Range", "bytes $start-${payloadBytes.size - 1}/${payloadBytes.size}")
                        .setBody(rest)
                }
            }
        }
        server.start()
        try {
            val baseUrl = server.url("/dav").toString()
            var firstFailed = false
            try {
                WebDAVClient.restoreBackupOrThrow(
                    baseUrl, "u", "p", "snap.json",
                    partialCacheDir = cacheDir,
                    expectedSize = payloadBytes.size.toLong(),
                    expectedLastModified = 123456L
                )
            } catch (_: IOException) {
                firstFailed = true
            }
            assertTrue(firstFailed)
            val partFilesAfterFailure = cacheDir.listFiles()?.filter { it.name.endsWith(".part") }.orEmpty()
            assertEquals(1, partFilesAfterFailure.size)
            val savedBytes = partFilesAfterFailure.single().length()
            assertTrue("expected persisted partial bytes > 0, got $savedBytes", savedBytes > 0L)

            val downloaded = WebDAVClient.restoreBackupOrThrow(
                baseUrl, "u", "p", "snap.json",
                partialCacheDir = cacheDir,
                expectedSize = payloadBytes.size.toLong(),
                expectedLastModified = 123456L
            )
            assertEquals(payload, downloaded)
            assertEquals("bytes=$savedBytes-", recordedRanges.last())
            assertTrue(cacheDir.listFiles()?.none { it.name.endsWith(".part") } == true)
        } finally {
            server.shutdown()
            cacheDir.deleteRecursively()
        }
    }

    @Test
    fun adaptiveDualStackDnsFallsBackToCachedAddressesOnUnknownHost() {
        WebDAVClient.AdaptiveDualStackDns.clearCache()
        WebDAVClient.AdaptiveDualStackDns.preferIpv6 = false
        val v4 = InetAddress.getByName("192.168.8.10")
        val v6 = InetAddress.getByName("2408:8459:2c70::1")
        val first = WebDAVClient.AdaptiveDualStackDns.lookupWithFallback(
            hostname = "example.test",
            nowMs = 1_000L,
            resolver = { listOf(v6, v4) }
        )
        assertEquals(listOf(v4, v6), first)
        val fallback = WebDAVClient.AdaptiveDualStackDns.lookupWithFallback(
            hostname = "example.test",
            nowMs = 2_000L,
            resolver = { throw java.net.UnknownHostException("temporary dns drop") }
        )
        assertEquals(listOf(v4, v6), fallback)
        WebDAVClient.AdaptiveDualStackDns.clearCache()
    }

    @Test
    fun restoreBackupDownloadsLargeFileInParallelChunksAndResumesCompletedChunks() {
        val chunkSize = 256 * 1024
        val totalSize = chunkSize * 4 + 12_345
        val payload = buildString(totalSize) {
            repeat(totalSize) { i -> append(('A'.code + (i % 26)).toChar()) }
        }
        val payloadBytes = payload.toByteArray(Charsets.UTF_8)
        val cacheDir = java.nio.file.Files.createTempDirectory("webdav-chunk-test").toFile()
        val server = MockWebServer()
        val failChunk2 = java.util.concurrent.atomic.AtomicBoolean(true)
        val rangeRequests = java.util.Collections.synchronizedList(mutableListOf<String>())
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse {
                val range = request.getHeader("Range") ?: return MockResponse().setResponseCode(400)
                rangeRequests.add(range)
                val bounds = range.removePrefix("bytes=").split("-")
                val start = bounds[0].toInt()
                val end = bounds[1].toInt()
                if (start == chunkSize * 2 && failChunk2.get()) {
                    return MockResponse().setResponseCode(500)
                }
                val slice = okio.Buffer().write(payloadBytes, start, end - start + 1)
                return MockResponse()
                    .setResponseCode(206)
                    .setHeader("Content-Range", "bytes $start-$end/${payloadBytes.size}")
                    .setBody(slice)
            }
        }
        server.start()
        try {
            val baseUrl = server.url("/dav").toString()
            var failedFirst = false
            try {
                WebDAVClient.restoreBackupOrThrow(
                    baseUrl, "u", "p", "large.json",
                    partialCacheDir = cacheDir,
                    expectedSize = payloadBytes.size.toLong(),
                    expectedLastModified = 999L
                )
            } catch (_: IOException) {
                failedFirst = true
            }
            assertTrue(failedFirst)
            val chunkDir = cacheDir.listFiles()?.firstOrNull { it.isDirectory && it.name.startsWith("chunks-") }
            assertTrue(chunkDir != null)
            val savedChunks = chunkDir!!.listFiles()?.filter { it.name.endsWith(".chk") }.orEmpty()
            assertTrue("expected completed chunks persisted on disk, got ${savedChunks.size}", savedChunks.isNotEmpty())

            failChunk2.set(false)
            rangeRequests.clear()
            val downloaded = WebDAVClient.restoreBackupOrThrow(
                baseUrl, "u", "p", "large.json",
                partialCacheDir = cacheDir,
                expectedSize = payloadBytes.size.toLong(),
                expectedLastModified = 999L
            )
            assertEquals(payload, downloaded)
            assertTrue("expected resumed download to fetch fewer than 5 chunks, fetched ${rangeRequests.size}", rangeRequests.size < 5)
            assertTrue(cacheDir.listFiles()?.none { it.name.startsWith("chunks-") } == true)
        } finally {
            server.shutdown()
            cacheDir.deleteRecursively()
        }
    }

    @Test
    fun restoreBackupChunkedFallsBackToSingleStreamWhenServerReturns200() {
        val totalSize = 600 * 1024
        val payload = "Z".repeat(totalSize)
        val cacheDir = java.nio.file.Files.createTempDirectory("webdav-chunk-200-test").toFile()
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setBody(payload))
        server.start()
        try {
            val baseUrl = server.url("/dav").toString()
            val downloaded = WebDAVClient.restoreBackupOrThrow(
                baseUrl, "u", "p", "norange.json",
                partialCacheDir = cacheDir,
                expectedSize = totalSize.toLong(),
                expectedLastModified = 100L
            )
            assertEquals(payload, downloaded)
            assertEquals(1, server.requestCount)
        } finally {
            server.shutdown()
            cacheDir.deleteRecursively()
        }
    }
}
