package com.langlow.app

import android.content.Context
import android.net.wifi.WifiManager
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

object Discovery {
    // Public Tuya broadcast format constant, shared by all implementations.
    private val broadcastKey = MessageDigest.getInstance("MD5").digest("yGAdlopoPVldABfn".toByteArray())

    private fun legacy(bytes: ByteArray): ByteArray {
        if (bytes.firstOrNull() == '{'.code.toByte()) return bytes
        return Cipher.getInstance("AES/ECB/PKCS5Padding").run {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(broadcastKey, "AES"))
            doFinal(bytes)
        }
    }

    internal fun matches(bytes: ByteArray, id: String): Boolean {
        if (id.isBlank() || bytes.size < 4) return false
        val payload = when (ByteBuffer.wrap(bytes).int) {
            Tuya35.PREFIX -> Tuya35.read(DataInputStream(bytes.inputStream()), broadcastKey).payload
            0x55aa -> {
                require(bytes.size >= 28 && ByteBuffer.wrap(bytes, bytes.size - 4, 4).int == 0xaa55)
                legacy(bytes.copyOfRange(20, bytes.size - 8))
            }
            else -> legacy(bytes)
        }
        val obj = JsonParser.parseString(payload.decodeToString().trim('\u0000')).asJsonObject
        return (obj["gwId"] ?: obj["id"] ?: obj["devId"])?.asString == id
    }

    /** Listen only during setup. Use the matching datagram's source, never an advertised URL. */
    suspend fun find(context: Context, id: String): String? = withContext(Dispatchers.IO) {
        require(id.isNotBlank())
        val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
        val lock = wifi.createMulticastLock("LanGlowDiscovery")
        val sockets = mutableListOf<DatagramSocket>()
        try {
            lock.acquire()
            for (port in listOf(6666, 6667, 7000)) {
                val socket = DatagramSocket(null)
                try {
                    socket.reuseAddress = true
                    socket.soTimeout = 180
                    socket.bind(InetSocketAddress(port))
                    sockets.add(socket)
                } catch (_: java.io.IOException) {
                    socket.close()
                }
            }
            val end = System.nanoTime() + 10_000_000_000L
            val buffer = ByteArray(4096)
            while (sockets.isNotEmpty() && currentCoroutineContext().isActive && System.nanoTime() < end) {
                for (socket in sockets) {
                    val packet = DatagramPacket(buffer, buffer.size)
                    try {
                        socket.receive(packet)
                    } catch (_: SocketTimeoutException) {
                        continue
                    }
                    val address = packet.address.hostAddress.orEmpty()
                    if (privateIp(address) && runCatching { matches(buffer.copyOf(packet.length), id) }.getOrDefault(false)) {
                        return@withContext address
                    }
                }
            }
            null
        } finally {
            sockets.forEach { it.close() }
            if (lock.isHeld) lock.release()
        }
    }
}
