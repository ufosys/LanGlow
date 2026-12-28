package com.langlow.app

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.util.Properties
import javax.crypto.AEADBadTagException

class ProtocolTest {
    private val vectors = Properties().apply {
        requireNotNull(ProtocolTest::class.java.getResourceAsStream("/tuya35.properties")).use { load(it) }
    }
    private fun fixture(name: String) = vectors.getProperty(name).chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    private val key = ByteArray(16) { it.toByte() }
    private val local = ByteArray(16) { (it + 16).toByte() }
    private val remote = ByteArray(16) { (it + 32).toByte() }
    private fun iv(seq: Int) = ByteArray(12) { (it + 64 + seq).toByte() }
    private fun read(raw: ByteArray, secret: ByteArray) = Tuya35.read(DataInputStream(raw.inputStream()), secret)

    @Test fun tinyTuyaFramingAndSessionKey() {
        val start = Tuya35.pack(1, 3, key, local, iv(1))
        assertArrayEquals(byteArrayOf(0, 0, 0x66, 0x99.toByte()), start.copyOf(4))
        assertArrayEquals(byteArrayOf(0, 0, 0x99.toByte(), 0x66), start.takeLast(4).toByteArray())
        assertArrayEquals(fixture("start"), start)
        assertArrayEquals(fixture("challenge"), Tuya35.pack(2, 4, key,
            ByteArray(4) + remote + Tuya35.proof(key, local), iv(2)))
        assertArrayEquals(fixture("finish"), Tuya35.pack(3, 5, key, Tuya35.proof(key, remote), iv(3)))
        assertArrayEquals(fixture("session"), Tuya35.sessionKey(key, local, remote))
    }

    @Test fun controlAndQueryMatchTinyTuya() {
        val session = fixture("session")
        assertArrayEquals(fixture("query"), Tuya35.pack(4, Tuya35.QUERY, session, "{}".toByteArray(), iv(4)))
        val body = Tuya35.control(Action.Adjust(Light(brightness = 54, temp = 32)), 1700000000)
        assertArrayEquals(fixture("control"), Tuya35.pack(5, Tuya35.CONTROL, session, body, iv(5)))
    }

    @Test fun completeExchangeOverMemoryStreams() {
        val incoming = fixture("challenge") + fixture("reply") + fixture("ack")
        val out = ByteArrayOutputStream()
        val session = Session(incoming.inputStream(), out, key)
        session.negotiate(local)
        val light = session.status()
        assertEquals(900, light.countdown)
        assertEquals(54, light.brightness)
        session.write(Action.Power(false))
        val sent = DataInputStream(out.toByteArray().inputStream())
        assertArrayEquals(local, Tuya35.read(sent, key).payload)
        assertArrayEquals(Tuya35.proof(key, remote), Tuya35.read(sent, key).payload)
        val query = Tuya35.read(sent, fixture("session"))
        assertEquals(3, query.sequence)
        assertEquals("{}", query.payload.decodeToString())
        assertTrue(Tuya35.read(sent, fixture("session")).payload.decodeToString().contains(""""20":false"""))
        assertEquals(0, sent.available())
    }

    @Test fun rejectsBadProof() {
        val challenge = Tuya35.pack(2, 4, key, ByteArray(4) + remote + ByteArray(32), iv(2))
        val session = Session(challenge.inputStream(), ByteArrayOutputStream(), key)
        assertThrows(IllegalArgumentException::class.java) { session.negotiate(local) }
    }

    @Test fun acceptsEmptyAcknowledgementBeforeChallenge() {
        val ack = Tuya35.pack(1, 3, key, ByteArray(4), iv(10))
        val incoming = ack + fixture("challenge") + fixture("reply")
        val session = Session(incoming.inputStream(), ByteArrayOutputStream(), key)
        session.negotiate(local)
        assertEquals(54, session.status().brightness)
    }

    @Test fun rejectsDamagedOrTruncatedMessages() {
        val original = fixture("start")
        for (offset in listOf(6, 18, 30, original.lastIndex - 4)) {
            val modified = original.clone()
            modified[offset] = (modified[offset].toInt() xor 1).toByte()
            assertThrows(AEADBadTagException::class.java) { read(modified, key) }
        }
        for (offset in listOf(0, 14, original.lastIndex)) {
            val modified = original.clone()
            modified[offset] = 1
            assertThrows(IllegalArgumentException::class.java) { read(modified, key) }
        }
        assertThrows(EOFException::class.java) { read(original.copyOf(30), key) }
    }

    @Test fun passiveAnnouncementRequiresMatchingId() {
        assertTrue(Discovery.matches(fixture("announcement"), "fixture"))
        assertFalse(Discovery.matches(fixture("announcement"), "different"))
    }
}
