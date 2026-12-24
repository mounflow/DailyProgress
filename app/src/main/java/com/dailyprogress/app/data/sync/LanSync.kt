package com.dailyprogress.app.data.sync

import com.dailyprogress.app.domain.repository.BackupFormat
import com.dailyprogress.app.domain.repository.BackupStore
import com.dailyprogress.app.domain.repository.SyncPeer
import com.dailyprogress.app.domain.sync.SyncMerger
import com.dailyprogress.app.domain.sync.SyncOutcome
import com.dailyprogress.app.domain.sync.SyncProblem
import com.dailyprogress.app.domain.sync.SyncSummary
import com.dailyprogress.app.domain.usecase.settings.BackupUseCases
import com.dailyprogress.app.domain.usecase.settings.problems
import com.dailyprogress.app.model.BackupData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * 同一 Wi-Fi 下两台手机直接同步（架构 §11.1）。
 * 走的还是备份文件的 JSON（和导出/导入同一个格式），只是外面包了一层 AES-GCM：密钥由配对码推出来，
 * 配对码本身不传输（请求头里带的是它的 HMAC，对方用来核对）。
 * 接收方把两边数据用 [SyncMerger] 合并、写回本机，再把合并结果交还给发起方；发起方替换本机数据。
 */
class LanSync(
    private val store: BackupStore,
    private val format: BackupFormat,
    private val clock: Clock,
    private val maxBytes: Int = BackupUseCases.MAX_FILE_BYTES,
) : SyncPeer {
    override fun localAddresses(): List<String> {
        val found = ArrayList<String>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (nif in interfaces) {
                if (!nif.isUp || nif.isLoopback) continue
                for (address in nif.inetAddresses) {
                    if (address is Inet4Address && !address.isLoopbackAddress && address.isSiteLocalAddress) {
                        address.hostAddress?.let { found += it }
                    }
                }
            }
        }
        return found.distinct()
    }

    override fun newCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = SecureRandom()
        return buildString { repeat(8) { append(chars[random.nextInt(chars.length)]) } }
    }

    override suspend fun host(code: String, onListening: (port: Int) -> Unit): SyncOutcome = withContext(Dispatchers.IO) {
        val normalized = code.trim().uppercase()
        val server = try {
            ServerSocket(0, 1, null)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@withContext SyncOutcome.Failed(SyncProblem.FAILED)
        }
        try {
            server.soTimeout = ACCEPT_POLL_MS
            onListening(server.localPort)
            while (true) {
                currentCoroutineContext().ensureActive()
                val client = try {
                    server.accept()
                } catch (_: SocketTimeoutException) {
                    continue
                }
                // 连错了（配对码不对、不是同步请求）就回个错误接着等，不把这次等待结束掉
                val outcome = try {
                    client.use { handleHost(it, normalized) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (outcome != null) return@withContext outcome
            }
            @Suppress("UNREACHABLE_CODE")
            SyncOutcome.Failed(SyncProblem.FAILED)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            SyncOutcome.Failed(SyncProblem.FAILED)
        } finally {
            runCatching { server.close() }
        }
    }

    /** 处理一台连上来的手机：成功了返回结果；配对码不对或请求不对返回 null（继续等下一台） */
    private suspend fun handleHost(client: Socket, code: String): SyncOutcome? {
        client.soTimeout = IO_TIMEOUT_MS
        val out = client.getOutputStream()
        val request = try {
            readRequest(client.getInputStream())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (request == null || request.method != "POST" || request.path != "/sync") {
            runCatching { writeResponse(out, 400, EMPTY) }
            return null
        }
        if (!constantTimeEquals(request.auth, authToken(code))) {
            runCatching { writeResponse(out, 403, EMPTY) }
            return null
        }
        val remote = try {
            val json = decrypt(code, request.body) ?: error("decrypt")
            val data = format.decode(json) ?: error("decode")
            if (data.problems().isNotEmpty()) error("invalid")
            data
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            runCatching { writeResponse(out, 400, EMPTY) }
            return null
        }
        val merged = try {
            val local = store.readAll()
            val result = SyncMerger.merge(local, remote, exportedAt())
            store.replaceAll(result)
            result
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            runCatching { writeResponse(out, 500, EMPTY) }
            return SyncOutcome.Failed(SyncProblem.FAILED)
        }
        val payload = encrypt(code, format.encode(merged))
        runCatching { writeResponse(out, 200, payload) }
        return SyncOutcome.Done(summary(merged))
    }

    override suspend fun join(host: String, port: Int, code: String): SyncOutcome = withContext(Dispatchers.IO) {
        val normalized = code.trim().uppercase()
        val local = try {
            store.readAll()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@withContext SyncOutcome.Failed(SyncProblem.FAILED)
        }
        val body = encrypt(normalized, format.encode(local))
        val socket = try {
            Socket().apply {
                connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
                soTimeout = IO_TIMEOUT_MS
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@withContext SyncOutcome.Failed(SyncProblem.UNREACHABLE)
        }
        socket.use { client ->
            try {
                val out = client.getOutputStream()
                val head = buildString {
                    append("POST /sync HTTP/1.1\r\n")
                    append("Host: ").append(host).append("\r\n")
                    append("X-Sync-Auth: ").append(authToken(normalized)).append("\r\n")
                    append("Content-Type: application/octet-stream\r\n")
                    append("Content-Length: ").append(body.size).append("\r\n")
                    append("Connection: close\r\n\r\n")
                }
                out.write(head.toByteArray(Charsets.US_ASCII))
                out.write(body)
                out.flush()
                val response = readResponse(client.getInputStream()) ?: return@withContext SyncOutcome.Failed(SyncProblem.UNREACHABLE)
                when (response.status) {
                    200 -> {
                        val merged = try {
                            val json = decrypt(normalized, response.body) ?: error("decrypt")
                            val data = format.decode(json) ?: error("decode")
                            if (data.problems().isNotEmpty()) error("invalid")
                            data
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            return@withContext SyncOutcome.Failed(SyncProblem.BAD_DATA)
                        }
                        try {
                            store.replaceAll(merged)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            return@withContext SyncOutcome.Failed(SyncProblem.FAILED)
                        }
                        SyncOutcome.Done(summary(merged))
                    }
                    403 -> SyncOutcome.Failed(SyncProblem.BAD_CODE)
                    400 -> SyncOutcome.Failed(SyncProblem.BAD_DATA)
                    else -> SyncOutcome.Failed(SyncProblem.FAILED)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                SyncOutcome.Failed(SyncProblem.UNREACHABLE)
            }
        }
    }

    private data class Request(val method: String, val path: String, val auth: String, val body: ByteArray)
    private data class Response(val status: Int, val body: ByteArray)

    private fun readRequest(input: InputStream): Request? {
        val stream = BufferedInputStream(input)
        val first = readLine(stream) ?: return null
        val parts = first.split(' ')
        if (parts.size < 2) return null
        var auth = ""
        var length = -1
        while (true) {
            val line = readLine(stream) ?: return null
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val name = line.substring(0, colon).trim().lowercase()
            val value = line.substring(colon + 1).trim()
            when (name) {
                "x-sync-auth" -> auth = value
                "content-length" -> length = value.toIntOrNull() ?: -1
            }
        }
        if (length !in 1..maxBytes) return null
        val body = readExact(stream, length) ?: return null
        return Request(parts[0].uppercase(), parts[1], auth, body)
    }

    private fun readResponse(input: InputStream): Response? {
        val stream = BufferedInputStream(input)
        val first = readLine(stream) ?: return null
        val status = first.split(' ').getOrNull(1)?.toIntOrNull() ?: return null
        var length = -1
        while (true) {
            val line = readLine(stream) ?: return null
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            if (line.substring(0, colon).trim().lowercase() == "content-length") {
                length = line.substring(colon + 1).trim().toIntOrNull() ?: -1
            }
        }
        if (length !in 0..maxBytes) return null
        val body = if (length == 0) EMPTY else readExact(stream, length) ?: return null
        return Response(status, body)
    }

    private fun readLine(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) return if (out.size() == 0) null else out.toString(Charsets.UTF_8)
            if (b == '\n'.code) return out.toString(Charsets.UTF_8).trimEnd('\r')
            if (out.size() > MAX_HEADER_BYTES) return null
            out.write(b)
        }
    }

    private fun readExact(input: InputStream, length: Int): ByteArray? {
        val out = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(out, read, length - read)
            if (n < 0) return null
            read += n
        }
        return out
    }

    private fun writeResponse(out: OutputStream, status: Int, body: ByteArray) {
        val reason = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            403 -> "Forbidden"
            else -> "Error"
        }
        val head = "HTTP/1.1 $status $reason\r\nContent-Type: application/octet-stream\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        out.write(head.toByteArray(Charsets.US_ASCII))
        if (body.isNotEmpty()) out.write(body)
        out.flush()
    }

    private fun exportedAt(): String =
        DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(Instant.now(clock).atZone(clock.zone).truncatedTo(ChronoUnit.SECONDS))

    private fun summary(data: BackupData) = SyncSummary(
        plans = data.plans.size,
        entries = data.entries.count { it.deletedAt == null },
        conversations = data.conversations.size,
    )

    private fun constantTimeEquals(a: String, b: String): Boolean = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    private fun deriveKey(code: String): ByteArray {
        val spec = PBEKeySpec(code.toCharArray(), SALT, ITERATIONS, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun authToken(code: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(deriveKey(code), "HmacSHA256"))
        return Base64.getEncoder().encodeToString(mac.doFinal(AUTH_TEXT))
    }

    private fun encrypt(code: String, text: String): ByteArray {
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(deriveKey(code), "AES"), GCMParameterSpec(TAG_BITS, iv))
        val encrypted = cipher.doFinal(text.toByteArray(Charsets.UTF_8))
        return iv + encrypted
    }

    private fun decrypt(code: String, payload: ByteArray): String? {
        if (payload.size <= IV_BYTES) return null
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(deriveKey(code), "AES"), GCMParameterSpec(TAG_BITS, payload, 0, IV_BYTES))
            String(cipher.doFinal(payload, IV_BYTES, payload.size - IV_BYTES), Charsets.UTF_8)
        }.getOrNull()
    }

    private companion object {
        val EMPTY = ByteArray(0)
        val SALT = "dailyprogress-sync-v1".toByteArray(Charsets.UTF_8)
        val AUTH_TEXT = "dailyprogress-sync-auth".toByteArray(Charsets.UTF_8)
        const val ITERATIONS = 20_000
        const val IV_BYTES = 12
        const val TAG_BITS = 128
        const val ACCEPT_POLL_MS = 250
        const val CONNECT_TIMEOUT_MS = 8_000
        const val IO_TIMEOUT_MS = 120_000
        const val MAX_HEADER_BYTES = 16 * 1024
    }
}
