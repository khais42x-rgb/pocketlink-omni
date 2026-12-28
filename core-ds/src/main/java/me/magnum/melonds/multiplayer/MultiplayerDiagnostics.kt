package me.magnum.melonds.multiplayer

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import me.magnum.melonds.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object MultiplayerDiagnostics {

    fun generateReport(context: Context, activeRomName: String? = null): String {
        val app = context.applicationContext
        val nativeReport = try {
            MultiplayerNative.getDiagnosticsReport()
        } catch (e: Exception) {
            "Error fetching native report: ${e.message}"
        }

        val wifiManager = app.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val wifiInfo = wifiManager?.connectionInfo
        val powerManager = app.getSystemService(Context.POWER_SERVICE) as? PowerManager

        val sb = StringBuilder()
        sb.append("=== POCKETLINK DS MULTIPLAYER FULL SYSTEM REPORT ===\n")
        sb.append("Generated At: ").append(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())).append("\n\n")

        sb.append("[ANDROID DEVICE CONTEXT]\n")
        sb.append("App Version: PocketLink DS v").append(BuildConfig.VERSION_NAME).append(" (").append(BuildConfig.VERSION_CODE).append(")\n")
        sb.append("Device Model: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append(" (").append(Build.PRODUCT).append(")\n")
        sb.append("Android SDK: ").append(Build.VERSION.SDK_INT).append(" (RELEASE ").append(Build.VERSION.RELEASE).append(")\n")
        sb.append("Active ROM: ").append(activeRomName ?: "None / Lobby").append("\n\n")

        sb.append("[WI-FI & LOCK STATES]\n")
        sb.append("Wi-Fi Enabled: ").append(wifiManager?.isWifiEnabled == true).append("\n")
        if (wifiInfo != null) {
            sb.append("SSID: ").append(wifiInfo.ssid).append("\n")
            sb.append("Link Speed: ").append(wifiInfo.linkSpeed).append(" Mbps\n")
            sb.append("Frequency: ").append(wifiInfo.frequency).append(" MHz\n")
            sb.append("RSSI Signal: ").append(wifiInfo.rssi).append(" dBm\n")
        }
        sb.append("Power Save Mode: ").append(powerManager?.isPowerSaveMode == true).append("\n\n")

        sb.append(nativeReport)

        return sb.toString()
    }

    fun saveReport(context: Context, role: String, reportText: String): File? {
        return try {
            val app = context.applicationContext
            val dir = app.getExternalFilesDir("diagnostics") ?: app.filesDir
            if (!dir.exists()) dir.mkdirs()
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val file = File(dir, "pocketlink_report_${role.lowercase()}_$timestamp.txt")
            file.writeText(reportText)
            file
        } catch (e: Exception) {
            android.util.Log.e("MultiplayerDiagnostics", "Failed to save diagnostics report", e)
            null
        }
    }
}
