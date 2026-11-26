package com.soilsense.app

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.pm.PackageManager
import android.graphics.*
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.*
import android.app.AlertDialog
import android.app.Activity
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.UUID
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private val mainHandler = Handler(Looper.getMainLooper())
    private var socket: BluetoothSocket? = null
    private var readerThread: Thread? = null
    private var moisture = -1
    private var rawValue = -1
    private var connected = false

    private lateinit var root: LinearLayout
    private lateinit var gauge: MoistureGauge
    private lateinit var statusText: TextView
    private lateinit var connectionText: TextView
    private lateinit var rawText: TextView
    private lateinit var connectButton: Button
    private lateinit var alertList: LinearLayout
    private lateinit var scroll: ScrollView

    private val alerts = mutableListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        updateUi()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun buildUi() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(20))
            setBackgroundColor(Color.rgb(13, 24, 35))
        }

        val scroller = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroller.addView(content)
        root.addView(scroller, LinearLayout.LayoutParams(-1, 0, 1f))

        content.addView(label("SOILSENSE", 13, Color.rgb(91, 221, 169), true))
        content.addView(label("Your soil, at a glance", 25, Color.WHITE, true).apply {
            setPadding(0, dp(5), 0, dp(3))
        })
        content.addView(label("LIVE BLUETOOTH MONITOR", 11, Color.rgb(151, 171, 188), true))

        val connectionCard = card()
        connectionText = label("●  Disconnected", 14, Color.rgb(255, 190, 105), true)
        connectionCard.addView(connectionText)
        connectButton = Button(this).apply {
            text = "CONNECT HC-05"
            isAllCaps = false
            setOnClickListener { showPairedDevices() }
        }
        connectionCard.addView(connectButton, LinearLayout.LayoutParams(-1, dp(48)).apply {
            topMargin = dp(12)
        })
        content.addView(connectionCard)

        val gaugeCard = card()
        gaugeCard.addView(label("SOIL MOISTURE", 12, Color.rgb(151, 171, 188), true))
        gauge = MoistureGauge(this)
        gaugeCard.addView(gauge, LinearLayout.LayoutParams(-1, dp(220)))
        statusText = label("Waiting for sensor data", 17, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
        }
        gaugeCard.addView(statusText)
        content.addView(gaugeCard)

        val rawCard = card()
        rawCard.addView(label("SENSOR DETAILS", 12, Color.rgb(151, 171, 188), true))
        rawText = label("Raw reading: --", 15, Color.WHITE, false).apply {
            setPadding(0, dp(10), 0, 0)
        }
        rawCard.addView(rawText)
        content.addView(rawCard)

        val alertCard = card()
        alertCard.addView(label("RECENT ACTIVITY", 12, Color.rgb(151, 171, 188), true))
        alertList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        alertList.addView(label("No alerts yet. Your updates will appear here.", 14, Color.LTGRAY, false))
        alertCard.addView(alertList)
        content.addView(alertCard)

        val footer = label("Keep Bluetooth enabled and stay within HC-05 range.", 12, Color.rgb(125, 146, 163), false)
        footer.gravity = Gravity.CENTER
        footer.setPadding(0, dp(14), 0, 0)
        content.addView(footer)

        setContentView(root)
    }

    private fun card(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            setBackgroundColor(Color.rgb(25, 39, 53))
            val lp = LinearLayout.LayoutParams(-1, -2)
            lp.topMargin = dp(14)
            layoutParams = lp
        }
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    private fun hasBluetoothPermission(): Boolean {
        return Build.VERSION.SDK_INT < 31 ||
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    }

    private fun showPairedDevices() {
        if (Build.VERSION.SDK_INT >= 31 && !hasBluetoothPermission()) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 41)
            return
        }

        val adapter = BluetoothAdapter.getDefaultAdapter()
        if (adapter == null) {
            toast("This phone does not support Bluetooth.")
            return
        }
        if (!adapter.isEnabled) {
            toast("Please turn on Bluetooth in Android settings.")
            return
        }

        try {
            val devices = adapter.bondedDevices?.toList().orEmpty()
            if (devices.isEmpty()) {
                toast("Pair HC-05 in Android Bluetooth settings first.")
                return
            }
            val names = devices.map { "${it.name ?: "Bluetooth device"}  (${it.address})" }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle("Choose your HC-05")
                .setItems(names) { _, which -> connect(devices[which]) }
                .setNegativeButton("Cancel", null)
                .show()
        } catch (_: SecurityException) {
            toast("Bluetooth permission is required.")
        }
    }

    private fun connect(device: BluetoothDevice) {
        disconnect()
        connectionText.text = "●  Connecting to ${device.name ?: "device"}..."
        connectButton.isEnabled = false

        readerThread = thread(name = "SoilSenseBluetooth") {
            try {
                val s = device.createRfcommSocketToServiceRecord(sppUuid)
                s.connect()
                socket = s
                mainHandler.post {
                    connected = true
                    connectionText.text = "●  Connected: ${device.name ?: "HC-05"}"
                    connectionText.setTextColor(Color.rgb(91, 221, 169))
                    connectButton.text = "CHOOSE DEVICE"
                    connectButton.isEnabled = true
                    toast("Bluetooth connected")
                }

                val reader = BufferedReader(InputStreamReader(s.inputStream))
                while (!Thread.currentThread().isInterrupted) {
                    val line = reader.readLine() ?: break
                    handleLine(line.trim())
                }
            } catch (e: Exception) {
                mainHandler.post { toast("Connection lost. Check HC-05 power and range.") }
            } finally {
                try { socket?.close() } catch (_: Exception) {}
                socket = null
                mainHandler.post {
                    connected = false
                    connectionText.text = "●  Disconnected"
                    connectionText.setTextColor(Color.rgb(255, 190, 105))
                    connectButton.text = "CONNECT HC-05"
                    connectButton.isEnabled = true
                }
            }
        }
    }

    private fun handleLine(line: String) {
        if (line.isBlank()) return
        when {
            line.startsWith("MOISTURE:", true) -> {
                line.substringAfter(":").toIntOrNull()?.let { value ->
                    moisture = value.coerceIn(0, 100)
                    mainHandler.post { updateUi() }
                }
            }
            line.startsWith("RAW:", true) -> {
                line.substringAfter(":").toIntOrNull()?.let { value ->
                    rawValue = value
                    mainHandler.post { updateUi() }
                }
            }
            line.startsWith("ALERT:", true) || line.startsWith("STATUS:", true) -> {
                addAlert(line)
            }
        }
    }

    private fun addAlert(message: String) {
        val stamp = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
            .format(java.util.Date())
        mainHandler.post {
            alerts.add(0, "$stamp   $message")
            while (alerts.size > 8) alerts.removeAt(alerts.lastIndex)
            alertList.removeAllViews()
            alerts.forEach {
                alertList.addView(label("•  $it", 13, Color.WHITE, false).apply {
                    setPadding(0, dp(9), 0, dp(9))
                })
            }
        }
    }

    private fun updateUi() {
        if (!::gauge.isInitialized) return
        gauge.value = moisture
        gauge.invalidate()
        rawText.text = if (rawValue >= 0) "Raw reading: $rawValue" else "Raw reading: --"

        statusText.text = when {
            moisture < 0 -> "Waiting for sensor data"
            moisture <= 30 -> "DRY  •  Water may be needed"
            moisture >= 80 -> "VERY WET"
            else -> "HEALTHY  •  Moisture detected"
        }
        statusText.setTextColor(
            when {
                moisture < 0 -> Color.LTGRAY
                moisture <= 30 -> Color.rgb(255, 173, 93)
                else -> Color.rgb(91, 221, 169)
            }
        )
    }

    private fun disconnect() {
        try { socket?.close() } catch (_: Exception) {}
        socket = null
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41 && grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            showPairedDevices()
        } else if (requestCode == 41) {
            toast("Bluetooth permission was denied.")
        }
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }
}

private class MoistureGauge(context: android.content.Context) : View(context) {
    var value: Int = -1
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(48, 65, 80)
        style = Paint.Style.STROKE
        strokeWidth = 20f
        strokeCap = Paint.Cap.ROUND
    }
    private val progress = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 20f
        strokeCap = Paint.Cap.ROUND
    }
    private val number = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize =  sixty()
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }
    private val caption = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(151, 171, 188)
        textAlign = Paint.Align.CENTER
        textSize = 13f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f + 8f
        val radius = minOf(width * 0.30f, height * 0.37f)
        val rect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawArc(rect, 135f, 270f, false, track)
        progress.color = when {
            value < 0 -> Color.rgb(91, 115, 133)
            value <= 30 -> Color.rgb(255, 173, 93)
            else -> Color.rgb(54, 201, 143)
        }
        if (value >= 0) canvas.drawArc(rect, 135f, 270f * value / 100f, false, progress)
        val main = if (value < 0) "--" else "$value%"
        canvas.drawText(main, cx, cy + 12f, number)
        canvas.drawText("MOISTURE LEVEL", cx, cy + 42f, caption)
    }

    private fun sixty() = 58f
}
