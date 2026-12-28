package com.langlow.app

import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ModelsTest {
    @Test fun whitePowerAndTimer() {
        assertEquals("""{"20":false}""", Action.Power(false).dps().toString())
        assertEquals("""{"20":true,"21":"white","22":10,"23":1000}""",
            Action.Adjust(Light(brightness = 1, temp = 100)).dps().toString())
        assertEquals("""{"26":0}""", Action.Timer(0).dps().toString())
        assertEquals("""{"26":86400}""", Action.Timer(1440).dps().toString())
        assertThrows(IllegalArgumentException::class.java) { Action.Timer(1441) }
        assertThrows(IllegalArgumentException::class.java) { Action.Timer(-1) }
    }

    @Test fun colorUsesHsvValueInsteadOfWhiteLevel() {
        val light = Light.direct("""{"dps":{"dps":{"20":true,"21":"colour","22":1000,"23":0,"24":"007803e801f4","26":45}}}""")
        assertEquals(50, light.brightness)
        assertEquals(120, light.hue)
        assertEquals("#00ff00", light.hex())
        assertEquals(45, light.countdown)
        assertEquals("""{"20":true,"21":"colour","24":"007803e801f4"}""", Action.Adjust(light).dps().toString())
        assertEquals("00000000000a", Light(hue = 0, saturation = 0, brightness = 1).hsv())
        assertEquals("016803e803e8", Light(hue = 360, saturation = 100, brightness = 100).hsv())
    }

    @Test fun bridgeRoutesAndColor() {
        val light = Light.bridge(JsonParser.parseString(
            """{"on":true,"mode":"color","brightness":70,"temp":10,"hex":"#0000ff","countdown_seconds":90}"""
        ).asJsonObject)
        assertEquals(240, light.hue)
        assertEquals(90, light.countdown)
        assertEquals("status", bridgeRequest(Action.Status).path)
        assertEquals("toggle", bridgeRequest(Action.Toggle).path)
        assertEquals("color", bridgeRequest(Action.Adjust(light)).path)
        assertEquals("#0000ff", bridgeRequest(Action.Adjust(light)).body!!["hex"].asString)
        assertEquals("white", bridgeRequest(Action.Adjust(Light())).path)
        assertEquals("preset/daylight", bridgeRequest(Action.Adjust(Light(), "daylight")).path)
        assertEquals(60, bridgeRequest(Action.Timer(60)).body!!["minutes"].asInt)
    }

    private val host = listOf(10, 123, 45, 67).joinToString(".")
    private val direct = Setup("Living room", ip = host, id = "fixture", key = "x".repeat(16))

    @Test fun transientDisconnectClosesBothAttempts() {
        var attempts = 0
        var closed = 0
        assertThrows(java.net.SocketTimeoutException::class.java) {
            runBlocking {
                Controller.direct(direct, Action.Status) {
                    attempts++
                    object : java.net.Socket() {
                        override fun setSoTimeout(timeout: Int) = Unit
                        override fun setTcpNoDelay(on: Boolean) = Unit
                        override fun connect(endpoint: java.net.SocketAddress, timeout: Int) {
                            throw java.net.SocketTimeoutException()
                        }
                        override fun close() { closed++ }
                    }
                }
            }
        }
        assertEquals(2, attempts)
        assertEquals(2, closed)
    }

    @Test fun configurationFailureIsNotRetried() {
        var attempts = 0
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                Controller.direct(direct, Action.Toggle) {
                    attempts++
                    throw IllegalArgumentException()
                }
            }
        }
        assertEquals(1, attempts)
    }

    @Test fun shareRoundTripDoesNotIncludeUnusedSecrets() {
        assertEquals(direct, Setup.parse(direct.export()))
        assertEquals(direct, Setup.parse("[${direct.export()}]"))
        val bridge = direct.copy(mode = Mode.BRIDGE, bridge = "http://$host:8765")
        val text = bridge.export()
        assertFalse(text.contains(direct.key))
        assertFalse(text.contains(direct.id))
        assertEquals(Setup(direct.name, Mode.BRIDGE, bridge = bridge.bridge), Setup.parse(text))
        assertFalse(direct.toString().contains(direct.key))
    }

    @Test fun rejectsUnsafeOrIncompleteImports() {
        for (bad in listOf("{}", "[]", direct.export().replace("3.5", "3.4"),
                direct.export().replace(direct.key, "short"))) {
            assertThrows(IllegalArgumentException::class.java) { Setup.parse(bad) }
        }
        for (bad in listOf("https://$host:8765", "http://example.org:8765", "http://$host:8765/path",
                "http://127.0.0.1:8765", "http://$host@other:8765", "http://$host:1234")) {
            assertNotNull(Setup(mode = Mode.BRIDGE, bridge = bad).problem())
        }
    }
}
