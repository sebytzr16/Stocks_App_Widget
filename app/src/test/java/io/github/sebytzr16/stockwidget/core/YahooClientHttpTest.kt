package io.github.sebytzr16.stockwidget.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** Exercises the real HttpURLConnection transport against a local fake HTTP server. */
class YahooClientHttpTest {

    private fun client(
        readTimeoutMs: Int = 2_000,
        bodyDeadlineMs: Long = 5_000,
        maxBodyBytes: Int = 8 * 1024 * 1024,
    ) = YahooClient(
        userAgent = YahooClient.USER_AGENT,
        now = { 1_800_000_000_000L },
        sleep = { },
        jitter = { it / 5 },
        transport = null,
        connectTimeoutMs = 1_000,
        readTimeoutMs = readTimeoutMs,
        bodyDeadlineMs = bodyDeadlineMs,
        maxBodyBytes = maxBodyBytes,
    )

    private class FakeHttpServer(private val handler: (Socket) -> Unit) : AutoCloseable {
        private val server = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        private val failure = AtomicReference<Throwable?>(null)
        private val done = CountDownLatch(1)
        val port: Int get() = server.localPort
        private val thread = Thread {
            try {
                server.accept().use(handler)
            } catch (_: SocketException) {
                // Closed by the test while the client had already finished.
            } catch (t: Throwable) {
                failure.set(t)
            } finally {
                done.countDown()
            }
        }.apply {
            isDaemon = true
            name = "fake-yahoo-http"
            start()
        }

        fun await(timeoutMs: Long = 3_000) {
            assertTrue("fake HTTP handler did not finish", done.await(timeoutMs, TimeUnit.MILLISECONDS))
            failure.get()?.let { throw AssertionError("fake HTTP handler failed", it) }
        }

        override fun close() {
            server.close()
            thread.join(2_000)
        }
    }

    private fun readRequestHead(socket: Socket): List<String> {
        val input = socket.getInputStream()
        val lines = mutableListOf<String>()
        val line = StringBuilder()
        while (true) {
            val b = input.read()
            if (b < 0) break
            if (b == '\n'.code) {
                val text = line.toString().trimEnd('\r')
                line.setLength(0)
                if (text.isEmpty()) break
                lines += text
            } else {
                line.append(b.toChar())
            }
        }
        return lines
    }

    private fun respond(socket: Socket, status: String, headers: List<String>, body: ByteArray) {
        val head = buildString {
            append("HTTP/1.1 ").append(status).append("\r\n")
            headers.forEach { append(it).append("\r\n") }
            append("Content-Length: ").append(body.size).append("\r\n")
            append("\r\n")
        }
        val out = socket.getOutputStream()
        out.write(head.toByteArray(Charsets.US_ASCII))
        out.write(body)
        out.flush()
    }

    @Test(timeout = 5_000)
    fun fetchReads2xxBodyHeadersCookiesAndSendsCredentialedCookie() {
        val request = AtomicReference<List<String>>(emptyList())
        val body = """{"ok":"café"}""".toByteArray(Charsets.UTF_8)
        val server = FakeHttpServer { socket ->
            request.set(readRequestHead(socket))
            respond(
                socket,
                "200 OK",
                listOf(
                    "Content-Type: application/json",
                    "Retry-After: 7",
                    "Location: /next",
                    "Set-Cookie: A1=abc123; Path=/; Secure",
                    "Set-Cookie: A3=def456; Path=/",
                    "Connection: close",
                ),
                body,
            )
        }
        server.use {
            val response = client().fetch("http://127.0.0.1:${server.port}/quote?x=1", "A1=sent", credentialed = true)
            server.await()
            assertEquals(200, response.code)
            assertEquals("""{"ok":"café"}""", response.body)
            assertEquals("7", response.retryAfter)
            assertEquals("/next", response.location)
            assertEquals(listOf("A1=abc123; Path=/; Secure", "A3=def456; Path=/"), response.setCookies.sorted())

            val lines = request.get()
            assertEquals("GET /quote?x=1 HTTP/1.1", lines.first())
            val headers = lines.drop(1).associate {
                it.substringBefore(':').lowercase() to it.substringAfter(':').trim()
            }
            assertEquals(YahooClient.USER_AGENT, headers["user-agent"])
            assertEquals("application/json, */*", headers["accept"])
            assertEquals("A1=sent", headers["cookie"])
        }
    }

    @Test(timeout = 5_000)
    fun fetchWithoutCredentialsDoesNotSendCookie() {
        val request = AtomicReference<List<String>>(emptyList())
        val server = FakeHttpServer { socket ->
            request.set(readRequestHead(socket))
            respond(socket, "200 OK", listOf("Connection: close"), "{}".toByteArray())
        }
        server.use {
            val response = client().fetch("http://127.0.0.1:${server.port}/quote", "A1=secret", credentialed = false)
            server.await()
            assertEquals(200, response.code)
            val headers = request.get().drop(1).associate {
                it.substringBefore(':').lowercase() to it.substringAfter(':').trim()
            }
            assertFalse(headers.containsKey("cookie"))
        }
    }

    @Test(timeout = 5_000)
    fun fetchKeepsNon2xxStatusCookiesAndEmptyBody() {
        val server = FakeHttpServer { socket ->
            readRequestHead(socket)
            respond(socket, "404 Not Found", listOf("Set-Cookie: A1=abc; Path=/", "Connection: close"), "ignored".toByteArray())
        }
        server.use {
            val response = client().fetch("http://127.0.0.1:${server.port}/fc", null, credentialed = true)
            server.await()
            assertEquals(404, response.code)
            assertEquals("", response.body)
            assertEquals(listOf("A1=abc; Path=/"), response.setCookies)
        }
    }

    @Test(timeout = 5_000)
    fun readTimeoutStopsASilentServer() {
        val server = FakeHttpServer { socket ->
            readRequestHead(socket)
            Thread.sleep(400)
        }
        server.use {
            val error = assertThrows(IOException::class.java) {
                client(readTimeoutMs = 150).fetch("http://127.0.0.1:${server.port}/slow", null, credentialed = false)
            }
            assertTrue("expected a socket timeout, got $error", error is SocketTimeoutException)
            server.await()
        }
    }

    @Test(timeout = 8_000)
    fun oversizedResponseBodyIsRejectedInsteadOfBufferedWhole() {
        val bodySize = 12 * 1024 * 1024
        val chunkSize = 16 * 1024
        val written = AtomicInteger()
        val server = FakeHttpServer { socket ->
            readRequestHead(socket)
            val out = socket.getOutputStream()
            try {
                out.write(
                    "HTTP/1.1 200 OK\r\nContent-Length: $bodySize\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII),
                )
                out.flush()
                repeat(bodySize / chunkSize) {
                    out.write(ByteArray(chunkSize) { 'a'.code.toByte() })
                    out.flush()
                    written.addAndGet(chunkSize)
                    Thread.sleep(5)
                }
            } catch (_: IOException) {
                // The client hangs up as soon as the cap is crossed.
            }
        }
        server.use {
            val startedAt = System.nanoTime()
            val error = assertThrows(IOException::class.java) {
                client(maxBodyBytes = 1024).fetch("http://127.0.0.1:${server.port}/large", null, credentialed = false)
            }
            val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L
            assertTrue(error.message.orEmpty().contains("too large"))
            assertTrue("client consumed $bodySize bytes before rejecting", written.get() < bodySize)
            assertTrue("client rejected too late (${elapsedMs}ms)", elapsedMs < 2_000L)
            server.await()
        }
    }

    @Test(timeout = 5_000)
    fun slowProgressingBodyIsNotAbortedByTheIdleDeadline() {
        val body = ByteArray(20) { 'a'.code.toByte() }
        val server = FakeHttpServer { socket ->
            readRequestHead(socket)
            val out = socket.getOutputStream()
            out.write(
                "HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII),
            )
            out.flush()
            try {
                for (b in body) {
                    out.write(b.toInt())
                    out.flush()
                    Thread.sleep(40)
                }
            } catch (_: IOException) {
                // The test fails on the assertion below if the client hangs up early.
            }
        }
        server.use {
            val response = client(readTimeoutMs = 2_000, bodyDeadlineMs = 500)
                .fetch("http://127.0.0.1:${server.port}/drip", null, credentialed = false)
            server.await()
            assertEquals(String(body, Charsets.US_ASCII), response.body)
        }
    }

    @Test(timeout = 5_000)
    fun stalledBodyIsAbortedAfterTheIdleDeadline() {
        val server = FakeHttpServer { socket ->
            readRequestHead(socket)
            val out = socket.getOutputStream()
            out.write(
                "HTTP/1.1 200 OK\r\nContent-Length: 100\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII),
            )
            out.write('a'.code)
            out.flush()
            Thread.sleep(400)
        }
        server.use {
            val error = assertThrows(IOException::class.java) {
                client(readTimeoutMs = 2_000, bodyDeadlineMs = 150)
                    .fetch("http://127.0.0.1:${server.port}/stalled", null, credentialed = false)
            }
            assertTrue(error.message.orEmpty().contains("timed out"))
            server.await()
        }
    }

    @Test(timeout = 6_000)
    fun fetchKeepsTheConnectionReusableForTheNextRequest() {
        val requests = AtomicInteger()
        val server = FakeHttpServer { socket ->
            repeat(2) { index ->
                val lines = readRequestHead(socket)
                assertEquals("GET /${if (index == 0) "first" else "second"} HTTP/1.1", lines.first())
                requests.incrementAndGet()
                respond(socket, "200 OK", emptyList(), (if (index == 0) "{}" else "[]").toByteArray())
            }
        }
        server.use {
            val client = client()
            val base = "http://127.0.0.1:${server.port}"
            val first = client.fetch("$base/first", null, credentialed = false)
            val second = client.fetch("$base/second", null, credentialed = false)
            server.await()
            assertEquals("{}", first.body)
            assertEquals("[]", second.body)
            assertEquals(2, requests.get())
        }
    }
}
