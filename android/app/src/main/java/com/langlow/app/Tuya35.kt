package com.langlow.app

import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** The 3.5 wire format, shared by authenticated TCP frames and 6699 discovery packets. */
internal object Tuya35 {
    const val PREFIX = 0x00006699
    const val SUFFIX = 0x00009966
    const val QUERY = 0x10
    const val CONTROL = 0x0d
    private val version = "3.5".toByteArray() + ByteArray(12)
    private val random = SecureRandom()
    fun nonce(size: Int) = ByteArray(size).also(random::nextBytes)

    data class Frame(val sequence: Int, val command: Int, val payload: ByteArray)

    private fun gcm(mode: Int, key: ByteArray, iv: ByteArray, aad: ByteArray, data: ByteArray): ByteArray {
        require(key.size == 16 && iv.size == 12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        if (aad.isNotEmpty()) cipher.updateAAD(aad)
        return cipher.doFinal(data)
    }

    fun pack(sequence: Int, command: Int, key: ByteArray, payload: ByteArray, iv: ByteArray = nonce(12)): ByteArray {
        // Length counts IV + ciphertext + tag, excluding the suffix. AAD omits the magic.
        val header = ByteBuffer.allocate(18).putInt(PREFIX).putShort(0)
            .putInt(sequence).putInt(command).putInt(payload.size + 28).array()
        val sealedData = gcm(Cipher.ENCRYPT_MODE, key, iv, header.copyOfRange(4, 18), payload)
        return header + iv + sealedData + ByteBuffer.allocate(4).putInt(SUFFIX).array()
    }

    fun read(input: DataInputStream, key: ByteArray): Frame {
        val header = ByteArray(18).also { input.readFully(it) }
        val fields = ByteBuffer.wrap(header)
        require(fields.int == PREFIX && fields.short.toInt() == 0)
        val sequence = fields.int
        val command = fields.int
        val length = fields.int
        require(length in 28..65536)
        val iv = ByteArray(12).also { input.readFully(it) }
        val sealedData = ByteArray(length - 12).also { input.readFully(it) }
        require(input.readInt() == SUFFIX)
        return Frame(sequence, command, gcm(Cipher.DECRYPT_MODE, key, iv, header.copyOfRange(4, 18), sealedData))
    }

    fun proof(key: ByteArray, nonce: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, "HmacSHA256"))
            doFinal(nonce)
        }

    fun sessionKey(key: ByteArray, local: ByteArray, remote: ByteArray): ByteArray {
        require(local.size == 16 && remote.size == 16)
        val mixed = ByteArray(16) { (local[it].toInt() xor remote[it].toInt()).toByte() }
        // Tuya uses only the 16 ciphertext bytes of this derivation, without the tag.
        return gcm(Cipher.ENCRYPT_MODE, key, local.copyOf(12), byteArrayOf(), mixed).copyOf(16)
    }

    fun control(action: Action, seconds: Long): ByteArray {
        val body = """{"protocol":5,"t":$seconds,"data":{"dps":${action.dps()}}}"""
        return version + body.toByteArray()
    }

    fun response(frame: Frame): ByteArray {
        val data = frame.payload
        require(data.size >= 4 && ByteBuffer.wrap(data).int == 0) { "Device rejected command" }
        val offset = if (data.size >= 19 && data.copyOfRange(4, 19).contentEquals(version)) 19 else 4
        return data.copyOfRange(offset, data.size)
    }
}

internal class Session(input: InputStream, private val output: OutputStream, private var key: ByteArray) {
    private val stream = DataInputStream(input)
    private var sequence = 1

    private fun send(command: Int, body: ByteArray) {
        output.write(Tuya35.pack(sequence++, command, key, body))
        output.flush()
    }

    fun negotiate(local: ByteArray = Tuya35.nonce(16)) {
        send(3, local)
        // Some firmware sends an empty ACK before the challenge, as handled
        // by TinyTuya's two-read negotiation. Authenticate both frames.
        var frame = Tuya35.read(stream, key)
        var reply = Tuya35.response(frame)
        if (reply.isEmpty() && frame.command in 3..4) {
            frame = Tuya35.read(stream, key)
            reply = Tuya35.response(frame)
        }
        require(frame.command == 4)
        require(reply.size == 48 && MessageDigest.isEqual(
            Tuya35.proof(key, local), reply.copyOfRange(16, 48)
        )) { "Device authentication failed" }
        val remote = reply.copyOf(16)
        send(5, Tuya35.proof(key, remote))
        key = Tuya35.sessionKey(key, local, remote)
    }

    fun status(): Light {
        send(Tuya35.QUERY, "{}".toByteArray())
        repeat(4) {
            val frame = Tuya35.read(stream, key)
            val body = Tuya35.response(frame)
            if (body.isNotEmpty() && frame.command in listOf(Tuya35.QUERY, 8, 10)) {
                return Light.direct(body.decodeToString().trimEnd('\u0000'))
            }
        }
        error("Missing status response")
    }

    fun write(action: Action) {
        send(Tuya35.CONTROL, Tuya35.control(action, System.currentTimeMillis() / 1000))
        repeat(4) {
            val frame = Tuya35.read(stream, key)
            Tuya35.response(frame)
            if (frame.command in listOf(Tuya35.CONTROL, 7, 8)) return
        }
        error("Missing control acknowledgement")
    }
}
