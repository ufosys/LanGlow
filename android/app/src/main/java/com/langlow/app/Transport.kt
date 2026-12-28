package com.langlow.app

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.URL

/** Both the widget and the activity use the same process and this same lock. */
object Controller {
    private val lock = Mutex()

    suspend fun execute(setup: Setup, action: Action): Light? = withContext(Dispatchers.IO) {
        require(setup.problem() == null)
        lock.withLock {
            if (setup.mode == Mode.BRIDGE) bridge(setup, action) else direct(setup, action)
        }
    }

    internal suspend fun direct(setup: Setup, action: Action, open: () -> Socket = { Socket() }): Light? {
        // Retain the absolute target if the acknowledgement was lost after a toggle.
        var command = action
        fun attempt(): Light? = open().use { socket ->
            socket.soTimeout = 3000
            socket.tcpNoDelay = true
            socket.connect(InetSocketAddress(setup.ip, 6668), 3000)
            val session = Session(socket.getInputStream(), socket.getOutputStream(), setup.key.toByteArray())
            session.negotiate()
            if (command == Action.Status) return@use session.status()
            if (command == Action.Toggle) command = Action.Power(!session.status().on)
            session.write(command)
            null
        }
        return try {
            attempt()
        } catch (e: IOException) {
            delay(350)
            attempt()
        }
    }

    private fun bridge(setup: Setup, action: Action): Light? {
        val request = bridgeRequest(action)
        val connection = URL(setup.bridge + "/api/" + request.path)
            .openConnection(Proxy.NO_PROXY) as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 3000
            connection.readTimeout = 40000
            connection.useCaches = false
            request.body?.let {
                val bytes = it.toString().toByteArray()
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { out -> out.write(bytes) }
            }
            if (connection.responseCode == 404 && action is Action.Adjust && action.slug != null) {
                // The PC may have a customized presets file.
                return bridge(setup, action.copy(slug = null))
            }
            check(connection.responseCode in 200..299)
            val reply = connection.inputStream.bufferedReader().use { reader ->
                val chunk = CharArray(1024)
                val text = StringBuilder()
                while (true) {
                    val read = reader.read(chunk)
                    if (read < 0) break
                    require(text.length + read <= 16384)
                    text.append(chunk, 0, read)
                }
                JsonParser.parseString(text.toString()).asJsonObject
            }
            return if (action == Action.Status) Light.bridge(reply) else null
        } finally {
            connection.disconnect()
        }
    }
}

internal data class BridgeRequest(val path: String, val body: JsonObject? = null)

internal fun bridgeRequest(action: Action): BridgeRequest {
    val body = JsonObject()
    val path = when (action) {
        Action.Status -> return BridgeRequest("status")
        Action.Toggle -> "toggle"
        is Action.Power -> { body.addProperty("on", action.on); "power" }
        is Action.Timer -> { body.addProperty("minutes", action.minutes); "timer" }
        is Action.Adjust -> with(action.light) {
            if (action.slug != null) {
                require(action.slug.matches(Regex("[a-z0-9-]+")))
                "preset/${action.slug}"
            } else {
                body.addProperty("brightness", brightness)
                if (color) { body.addProperty("hex", hex()); "color" }
                else { body.addProperty("temp", temp); "white" }
            }
        }
    }
    return BridgeRequest(path, body)
}
