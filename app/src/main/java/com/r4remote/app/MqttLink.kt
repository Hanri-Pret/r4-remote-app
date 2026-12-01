package com.r4remote.app

import org.eclipse.paho.client.mqttv3.IMqttActionListener
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.IMqttToken
import org.eclipse.paho.client.mqttv3.MqttAsyncClient
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttException
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocketFactory

enum class BrokerState { Idle, Connecting, Connected, Failed }

/**
 * One MQTT-over-TLS connection to the broker. The server certificate is checked against
 * the phone's trusted certificate authorities, and the host name must match it.
 */
class MqttLink(private val events: Events) {

    interface Events {
        fun onBroker(state: BrokerState, error: String?)
        fun onMessage(topic: String, text: String)
        fun onLog(line: String)
    }

    private var client: MqttAsyncClient? = null
    private val scheduler = Executors.newSingleThreadScheduledExecutor()
    private var retryTask: ScheduledFuture<*>? = null

    @Synchronized
    fun connect(cfg: Config) {
        disconnect()
        val c = try {
            MqttAsyncClient(
                "ssl://${cfg.host}:${cfg.port}",
                "app-${cfg.dev}-" + UUID.randomUUID().toString().take(8),
                MemoryPersistence()
            )
        } catch (e: Exception) {
            events.onLog("Can't use this broker address: ${e.message}")
            events.onBroker(BrokerState.Failed, "The broker address in the setup code is invalid. Make a new code.")
            return
        }
        client = c
        c.setCallback(object : MqttCallbackExtended {
            override fun connectComplete(reconnect: Boolean, serverURI: String?) {
                if (client !== c) return
                events.onLog(if (reconnect) "Reconnected to broker" else "Connected to broker")
                events.onBroker(BrokerState.Connected, null)
                try {
                    c.subscribe(arrayOf(cfg.topicState, cfg.topicStatus), intArrayOf(1, 1))
                } catch (e: MqttException) {
                    events.onLog("Subscribe failed: ${describe(e)}")
                }
            }

            override fun connectionLost(cause: Throwable?) {
                if (client !== c) return
                events.onLog("Connection lost (${cause?.message ?: "network"}), reconnecting…")
                events.onBroker(BrokerState.Connecting, null)
            }

            override fun messageArrived(topic: String, message: MqttMessage) {
                if (client !== c) return
                events.onMessage(topic, String(message.payload, Charsets.UTF_8))
            }

            override fun deliveryComplete(token: IMqttDeliveryToken?) {}
        })
        attempt(c, cfg)
    }

    private fun options(cfg: Config) = MqttConnectOptions().apply {
        userName = cfg.user
        password = cfg.pass.toCharArray()
        isCleanSession = true
        keepAliveInterval = 30
        connectionTimeout = 10
        isAutomaticReconnect = true
        maxReconnectDelay = 15_000
        mqttVersion = MqttConnectOptions.MQTT_VERSION_3_1_1
        socketFactory = SSLSocketFactory.getDefault()
        isHttpsHostnameVerificationEnabled = true
    }

    private fun attempt(c: MqttAsyncClient, cfg: Config) {
        if (client !== c) return
        events.onBroker(BrokerState.Connecting, null)
        events.onLog("Connecting to ${cfg.host}:${cfg.port}")
        try {
            c.connect(options(cfg), null, object : IMqttActionListener {
                override fun onSuccess(token: IMqttToken?) {}

                override fun onFailure(token: IMqttToken?, e: Throwable?) {
                    if (client !== c) return
                    val msg = describe(e)
                    events.onLog("Connect failed: $msg")
                    val code = (e as? MqttException)?.reasonCode
                    if (code == MqttException.REASON_CODE_FAILED_AUTHENTICATION.toInt() ||
                        code == MqttException.REASON_CODE_NOT_AUTHORIZED.toInt()
                    ) {
                        events.onBroker(BrokerState.Failed, msg) // retrying won't help
                    } else {
                        events.onBroker(BrokerState.Connecting, msg)
                        scheduleRetry(c, cfg)
                    }
                }
            })
        } catch (e: MqttException) {
            events.onLog("Connect failed: ${describe(e)}")
            scheduleRetry(c, cfg)
        }
    }

    @Synchronized
    private fun scheduleRetry(c: MqttAsyncClient, cfg: Config) {
        retryTask?.cancel(false)
        retryTask = scheduler.schedule({
            synchronized(this) {
                if (client === c && !c.isConnected) attempt(c, cfg)
            }
        }, 5, TimeUnit.SECONDS)
    }

    @Synchronized
    fun publish(topic: String, text: String): Boolean {
        val c = client ?: return false
        if (!c.isConnected) return false
        return try {
            c.publish(topic, text.toByteArray(Charsets.UTF_8), 1, false)
            true
        } catch (e: MqttException) {
            events.onLog("Send failed: ${describe(e)}")
            false
        }
    }

    @Synchronized
    fun disconnect() {
        retryTask?.cancel(false)
        retryTask = null
        val c = client ?: return
        client = null
        // Closing can block for a moment, so do it off the calling thread.
        Thread {
            try {
                c.disconnectForcibly(200, 1000)
            } catch (_: Exception) {
            }
            try {
                c.close()
            } catch (_: Exception) {
            }
        }.start()
        events.onBroker(BrokerState.Idle, null)
    }

    companion object {
        fun describe(e: Throwable?): String {
            if (e == null) return "unknown error"
            var cause: Throwable? = e
            while (cause != null) {
                if (cause is SSLException) return "Secure connection failed. Check the broker address and port 8883."
                if (cause is java.net.UnknownHostException) return "Broker address not found. Check it, or check the phone's internet."
                cause = cause.cause
            }
            val code = (e as? MqttException)?.reasonCode
            return when (code) {
                MqttException.REASON_CODE_FAILED_AUTHENTICATION.toInt() ->
                    "Wrong username or password for this phone. Check EMQX Access Control → Authentication."
                MqttException.REASON_CODE_NOT_AUTHORIZED.toInt() ->
                    "This login isn't allowed to connect. Check EMQX Access Control."
                MqttException.REASON_CODE_CLIENT_TIMEOUT.toInt() ->
                    "The broker didn't answer in time."
                MqttException.REASON_CODE_SERVER_CONNECT_ERROR.toInt() ->
                    "Can't reach the broker. Check the phone's internet connection."
                else -> e.message ?: e.javaClass.simpleName
            }
        }
    }
}
