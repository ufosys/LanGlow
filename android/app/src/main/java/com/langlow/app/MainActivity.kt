package com.langlow.app

import android.app.Application
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {
    private val model by viewModels<GlowModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent { GlowApp(model) }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                model.visible = true
                try {
                    snapshotFlow { model.setup to (model.editing || model.about) }.collectLatest { (setup, editing) ->
                        if (setup != null && !editing) {
                            while (true) {
                                model.refresh()
                                delay(9000)
                            }
                        }
                    }
                } finally {
                    model.visible = false
                }
            }
        }
    }
}

class GlowModel(private val app: Application) : AndroidViewModel(app) {
    var loaded by mutableStateOf(false)
    var setup by mutableStateOf<Setup?>(null)
        private set
    var about by mutableStateOf(false)
    var editing by mutableStateOf(false)
    var theme by mutableStateOf(Theme.MIDNIGHT)
        private set
    var light by mutableStateOf(Light())
        private set
    var online by mutableStateOf<Boolean?>(null)
        private set
    var until by mutableLongStateOf(0L)
        private set
    var pending by mutableIntStateOf(0)
        private set
    var visible = false
    var message by mutableStateOf<String?>(null)
    private var revision = 0
    private var debounce: Job? = null
    private var reading = false
    private var confirmed = Light()

    init {
        viewModelScope.launch {
            try {
                theme = Storage.theme(app)
                setup = Storage.load(app)
            } catch (_: Exception) {
                message = "Could not open saved settings. Enter the setup again."
            } finally {
                editing = setup == null
                loaded = true
            }
        }
    }

    fun cycleTheme() {
        theme = Theme.entries[(theme.ordinal + 1) % Theme.entries.size]
        message = theme.title
        viewModelScope.launch {
            runCatching { Storage.setTheme(app, theme) }.onFailure { message = "Theme could not be saved." }
        }
    }

    suspend fun save(value: Setup): Boolean {
        return try {
            Storage.save(app, value)
            revision++
            debounce?.cancel()
            setup = value
            online = null
            confirmed = Light()
            light = Light()
            until = 0L
            editing = false
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun refresh() {
        val target = setup ?: return
        if (reading || pending > 0 || debounce?.isActive == true || editing || !visible) return
        val start = revision
        reading = true
        try {
            val result = requireNotNull(Controller.execute(target, Action.Status))
            if (start != revision) return
            confirmed = result
            light = result
            until = if (result.countdown == 0) 0L else android.os.SystemClock.elapsedRealtime() + result.countdown * 1000L
            online = true
            runCatching { GlowWidget.render(app, result) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (start == revision) online = false
        } finally {
            reading = false
        }
    }

    fun reconnect() {
        viewModelScope.launch { refresh() }
    }

    fun adjust(next: Light, continuous: Boolean = false, slug: String? = null) {
        revision++
        debounce?.cancel()
        light = next.copy(on = true)
        val command = Action.Adjust(light, slug)
        if (continuous) {
            debounce = viewModelScope.launch {
                delay(140)
                debounce = null
                write(command)
            }
        } else write(command)
    }

    fun toggle() {
        debounce?.cancel()
        // Another family member may have switched the bulb since our last poll.
        if (online == true) light = light.copy(on = !light.on)
        write(Action.Toggle)
    }

    fun timer(minutes: Int) = write(Action.Timer(minutes))

    private fun write(action: Action) {
        val target = setup ?: return
        revision++
        pending++
        viewModelScope.launch {
            var ok = false
            try {
                Controller.execute(target, action)
                ok = true
                if (target == setup) {
                    online = true
                    if (action is Action.Timer) {
                        until = if (action.minutes == 0) 0L else android.os.SystemClock.elapsedRealtime() + action.minutes * 60000L
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (target == setup) {
                    online = false
                    if (pending == 1 && debounce?.isActive != true) light = confirmed
                    message = "Couldn’t reach the light. Check power and Wi-Fi."
                }
            } finally {
                pending--
            }
            if (ok && target == setup && pending == 0) {
                delay(220)
                refresh()
            }
        }
    }
}
