package com.research.zeroclick

import android.app.Activity
import android.os.Bundle
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var endpoint: EditText
    private lateinit var deviceToken: EditText
    private lateinit var status: TextView
    private lateinit var log: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 28, 22, 20)
            setBackgroundColor(0xFFF3F6FB.toInt())
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val heading = TextView(this).apply {
            text = "ZeroClick Research Monitor"
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF14213D.toInt())
        }
        content.addView(heading)
        content.addView(label("Authorized Android security research · Synthetic scenarios only"))

        content.addView(label("Secure dashboard URL (HTTPS for remote use)"))
        endpoint = EditText(this).apply {
            setSingleLine(true)
            textSize = 14f
            setText("https://YOUR-SERVICE.onrender.com")
            hint = "https://your-service.onrender.com"
        }
        content.addView(endpoint)

        content.addView(label("Device access token (provided by the project administrator)"))
        deviceToken = EditText(this).apply {
            setSingleLine(true)
            textSize = 14f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = "Paste this phone's individual token"
        }
        content.addView(deviceToken)

        val connect = Button(this).apply {
            text = "Test dashboard connection"
            setOnClickListener { checkConnection() }
        }
        content.addView(connect)

        content.addView(label("Run synthetic security event"))
        addScenarioButton(content, "Normal message", "benign_image")
        addScenarioButton(content, "Malformed metadata", "malformed_metadata")
        addScenarioButton(content, "Resource limit exceeded", "resource_exhaustion")
        addScenarioButton(content, "Unexpected format", "unexpected_format")

        status = label("Status: ready. No monitoring runs in the background.")
        status.setTextColor(0xFF14532D.toInt())
        content.addView(status)
        content.addView(label("Activity"))
        log = label("No events sent yet.")
        content.addView(log)

        val privacy = label(
            "Privacy: this app sends only a fixed synthetic scenario name and its authorized device token. " +
            "It does not read SMS, notifications, contacts, files, location, microphone, or camera."
        )
        privacy.textSize = 12f
        content.addView(privacy)

        scroll.addView(content)
        root.addView(scroll)
        setContentView(root)
    }

    private fun label(value: String): TextView =
        TextView(this).apply {
            text = value
            textSize = 15f
            setTextColor(0xFF334155.toInt())
            setPadding(0, 12, 0, 8)
        }

    private fun addScenarioButton(parent: LinearLayout, title: String, scenario: String) {
        parent.addView(Button(this).apply {
            text = title
            setOnClickListener { sendScenario(scenario) }
        })
    }

    private fun baseUrl(): String = endpoint.text.toString().trim().trimEnd('/')

    private fun validTransport(): Boolean {
        val url = baseUrl()
        return url.startsWith("https://") ||
            url.startsWith("http://10.0.2.2") ||
            url.startsWith("http://127.0.0.1") ||
            url.startsWith("http://localhost")
    }

    private fun checkConnection() {
        if (!validTransport()) {
            status.text = "Use HTTPS for remote connections. HTTP is allowed only for local emulator testing."
            return
        }
        executor.execute {
            try {
                val conn = URL(baseUrl() + "/api/health").openConnection() as HttpURLConnection
                conn.connectTimeout = 6000
                conn.readTimeout = 6000
                val code = conn.responseCode
                conn.disconnect()
                runOnUiThread { status.text = "Dashboard connection: HTTP $code" }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Connection failed: ${e.message}" }
            }
        }
    }

    private fun sendScenario(scenario: String) {
        val token = deviceToken.text.toString().trim()
        if (token.isEmpty()) {
            status.text = "Enter the individual device access token first."
            return
        }
        if (!validTransport()) {
            status.text = "Use HTTPS for remote connections. Do not send a token over public HTTP."
            return
        }
        status.text = "Sending synthetic event…"
        executor.execute {
            try {
                val conn = URL(baseUrl() + "/api/mobile-event").openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = 7000
                conn.readTimeout = 7000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.setRequestProperty("Authorization", "Bearer $token")
                val payload = JSONObject().put("scenario", scenario).toString()
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val response = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
                conn.disconnect()
                val json = JSONObject(response)
                val title = json.optString("title", json.optString("error", scenario))
                runOnUiThread {
                    status.text = "Server response: HTTP $code"
                    log.text = "Sent: $scenario\nResponse: $title\n\n" + log.text
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Send failed: ${e.message}" }
            }
        }
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}
