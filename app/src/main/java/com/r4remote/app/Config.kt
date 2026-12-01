package com.r4remote.app

import org.json.JSONObject
import java.util.Base64

/**
 * Everything the app needs to reach the board. It arrives once, in the setup QR code,
 * and is then stored encrypted on the phone (see SecureStore).
 */
data class Config(
    val host: String,        // EMQX deployment address
    val port: Int,           // 8883 = MQTT over TLS
    val user: String,        // this phone's broker login
    val pass: String,
    val dev: String,         // DEVICE_ID from the sketch
    val name: String,        // friendly name shown in the app
    val sbUrl: String,       // optional: Supabase project URL, for History
    val sbKey: String,       // optional: Supabase publishable key, for History
) {
    val hasHistory: Boolean get() = sbUrl.isNotBlank() && sbKey.isNotBlank()

    val topicCmd: String get() = "home/$dev/cmd"
    val topicState: String get() = "home/$dev/state"
    val topicStatus: String get() = "home/$dev/status"

    fun toJson(): String = JSONObject()
        .put("v", 1)
        .put("host", host)
        .put("port", port)
        .put("user", user)
        .put("pass", pass)
        .put("dev", dev)
        .put("name", name)
        .put("sbUrl", sbUrl)
        .put("sbKey", sbKey)
        .toString()

    companion object {
        const val PREFIX = "r4remote:"
        private val DEVICE_ID = Regex("^[A-Za-z0-9_-]{1,40}$")
        private val HOST = Regex("^[A-Za-z0-9.-]{3,253}$")

        /** Reads the text inside the setup QR code: "r4remote:" + base64url(JSON). */
        fun fromSetupCode(raw: String): Config {
            val text = raw.filterNot { it.isWhitespace() }
            require(text.startsWith(PREFIX, ignoreCase = true)) {
                "That isn't an R4 Remote setup code. Make one with make-qr.html."
            }
            val json = try {
                String(Base64.getUrlDecoder().decode(text.substring(PREFIX.length)), Charsets.UTF_8)
            } catch (e: IllegalArgumentException) {
                throw IllegalArgumentException("The setup code is incomplete or damaged. Scan or copy it again.")
            }
            return fromJson(json)
        }

        fun fromJson(json: String): Config {
            val o = try {
                JSONObject(json)
            } catch (e: Exception) {
                throw IllegalArgumentException("The setup code is damaged. Make a new one.")
            }
            val host = o.optString("host").trim()
                .replace(Regex("^[a-zA-Z]+://"), "")
                .substringBefore('/')
                .substringBefore(':')
            val port = o.optInt("port", 8883)
            val user = o.optString("user").trim()
            val pass = o.optString("pass")
            val dev = o.optString("dev").trim()
            val name = o.optString("name").trim().ifEmpty { dev }
            val sbUrl = o.optString("sbUrl").trim().trimEnd('/')
            val sbKey = o.optString("sbKey").trim()

            require(host.contains('.') && HOST.matches(host)) { "The broker address is missing or invalid." }
            require(port in 1..65535) { "The broker port is invalid." }
            require(user.isNotEmpty() && pass.isNotEmpty()) { "The username or password is missing." }
            require(DEVICE_ID.matches(dev)) { "The device ID may only use letters, numbers, - and _." }
            require(sbUrl.isEmpty() || sbUrl.startsWith("https://")) { "The Supabase URL must start with https://" }

            return Config(host, port, user, pass, dev, name, sbUrl, sbKey)
        }
    }
}
