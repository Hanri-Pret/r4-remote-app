package com.r4remote.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class DeviceState(val on: Boolean, val sensor: Int, val rssi: Int, val uptime: Long)

data class UiState(
    val config: Config? = null,
    val broker: BrokerState = BrokerState.Idle,
    val brokerError: String? = null,
    val deviceOnline: Boolean? = null,   // null = not heard yet
    val device: DeviceState? = null,
    val lastSeen: Long = 0L,
    val pending: Boolean = false,
    val noReply: Boolean = false,
    val log: List<String> = emptyList(),
    val lockEnabled: Boolean = false,
    val locked: Boolean = false,
)

data class HistoryState(
    val hours: Int = 24,
    val loading: Boolean = false,
    val error: String? = null,
    val points: List<HistoryPoint> = emptyList(),
)

class RemoteViewModel(app: Application) : AndroidViewModel(app), MqttLink.Events {

    private val store = SecureStore(app)
    private val link = MqttLink(this)
    private var replyTimer: Job? = null
    private var foreground = false

    private val _ui = MutableStateFlow(
        UiState(
            config = store.loadConfig(),
            lockEnabled = store.lockEnabled,
            locked = store.lockEnabled,
        )
    )
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private val _history = MutableStateFlow(HistoryState())
    val history: StateFlow<HistoryState> = _history.asStateFlow()

    // ---------- lifecycle (called by MainActivity) ----------

    fun onForeground() {
        foreground = true
        _ui.value.config?.let { connect(it) }
    }

    fun onBackground() {
        foreground = false
        link.disconnect() // no connection (and no battery use) while the app isn't on screen
    }

    private fun connect(cfg: Config) {
        _ui.update { it.copy(deviceOnline = null, brokerError = null) }
        link.connect(cfg)
    }

    // ---------- setup ----------

    /** Returns null on success, or an error message to show. */
    fun applySetupCode(text: String): String? {
        val cfg = try {
            Config.fromSetupCode(text)
        } catch (e: IllegalArgumentException) {
            return e.message ?: "Invalid setup code."
        }
        store.saveConfig(cfg)
        _ui.update { it.copy(config = cfg, device = null, lastSeen = 0L, log = emptyList()) }
        _history.value = HistoryState()
        if (foreground) connect(cfg)
        return null
    }

    fun forget() {
        link.disconnect()
        store.clear()
        _ui.value = UiState()
        _history.value = HistoryState()
    }

    // ---------- app lock ----------

    fun setLockEnabled(enabled: Boolean) {
        store.lockEnabled = enabled
        _ui.update { it.copy(lockEnabled = enabled) }
    }

    fun lock() {
        if (_ui.value.lockEnabled) _ui.update { it.copy(locked = true) }
    }

    fun unlocked() = _ui.update { it.copy(locked = false) }

    // ---------- commands ----------

    fun send(cmd: String) {
        val cfg = _ui.value.config ?: return
        if (!link.publish(cfg.topicCmd, cmd)) return
        if (cmd == "STATE") return
        _ui.update { it.copy(pending = true, noReply = false) }
        replyTimer?.cancel()
        replyTimer = viewModelScope.launch {
            delay(5_000)
            if (_ui.value.pending) {
                _ui.update { it.copy(pending = false, noReply = true) }
                onLog("No reply from the board")
            }
        }
    }

    // ---------- history ----------

    fun loadHistory(hours: Int = _history.value.hours) {
        val cfg = _ui.value.config ?: return
        if (!cfg.hasHistory) return
        _history.update { it.copy(hours = hours, loading = true, error = null) }
        viewModelScope.launch {
            try {
                val points = History.load(cfg, hours)
                _history.update { it.copy(loading = false, points = points) }
            } catch (e: Exception) {
                _history.update {
                    it.copy(loading = false, error = e.message ?: "Couldn't load history. Check your internet.")
                }
            }
        }
    }

    // ---------- MQTT events (arrive on background threads; StateFlow is thread-safe) ----------

    override fun onBroker(state: BrokerState, error: String?) {
        _ui.update {
            it.copy(
                broker = state,
                brokerError = error ?: if (state == BrokerState.Connected) null else it.brokerError,
            )
        }
    }

    override fun onMessage(topic: String, text: String) {
        val cfg = _ui.value.config ?: return
        when (topic) {
            cfg.topicStatus -> {
                val online = text.trim().equals("online", ignoreCase = true)
                _ui.update { it.copy(deviceOnline = online) }
                onLog(if (online) "Board is online" else "Board went offline")
            }
            cfg.topicState -> try {
                val o = JSONObject(text)
                val state = DeviceState(
                    on = o.optBoolean("on"),
                    sensor = o.optInt("sensor"),
                    rssi = o.optInt("rssi"),
                    uptime = o.optLong("uptime"),
                )
                _ui.update {
                    it.copy(device = state, lastSeen = System.currentTimeMillis(), pending = false, noReply = false)
                }
            } catch (e: Exception) {
                onLog("Unreadable state message: ${text.take(80)}")
            }
        }
    }

    override fun onLog(line: String) {
        val stamp = LocalTime.now().format(TIME)
        _ui.update { it.copy(log = (listOf("$stamp  $line") + it.log).take(60)) }
    }

    override fun onCleared() {
        link.disconnect()
    }

    private companion object {
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
    }
}
