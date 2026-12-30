package com.tailorflow.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.io.File
import java.security.MessageDigest
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var webView: WebView
    private var tts: TextToSpeech? = null
    private var ttsReady: Boolean = false
    private var pendingCallNumber: String? = null
    private val REQ_CALL_PHONE = 1001

    // === 3-DAY TRIAL + 365-DAY AMC SETTINGS ===
    private val TRIAL_DAYS = 3L
    private val AMC_DAYS = 365L
    private val DAY_MS = 24L * 60L * 60L * 1000L
    private val TRIAL_DURATION_MS = TRIAL_DAYS * DAY_MS
    private val AMC_DURATION_MS = AMC_DAYS * DAY_MS
    private val OWNER_SECRET = "TF_OWNER_SECRET_2026_PRIVATE"
    private val trialPrefs by lazy { getSharedPreferences("tailorflow_trial_prefs", Context.MODE_PRIVATE) }


    private val dataFile: File
        get() = File(filesDir, "tailorflow_local_db.json")

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tts = TextToSpeech(this, this)

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            addJavascriptInterface(AndroidBridge(), "AndroidBridge")
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val uri = request?.url ?: return false
                    return handleExternalUri(uri)
                }

                @Deprecated("Deprecated in Java")
                override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                    if (url == null) return false
                    return handleExternalUri(Uri.parse(url))
                }
            }
        }

        setContentView(webView)
        webView.loadUrl("file:///android_asset/index.html")

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    finish()
                }
            }
        })
    }

    private fun handleExternalUri(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
        return when {
            scheme == "tel" -> {
                makeSimCall(uri.schemeSpecificPart)
                true
            }
            scheme == "https" && (uri.host?.contains("wa.me") == true || uri.host?.contains("api.whatsapp.com") == true) -> {
                openWhatsApp(uri.toString())
                true
            }
            scheme == "http" || scheme == "https" || scheme == "mailto" -> {
                startActivity(Intent(Intent.ACTION_VIEW, uri))
                true
            }
            else -> false
        }
    }

    private fun formatIndianPhone(raw: String): String {
        val cleaned = raw.replace(Regex("[^\\d+]"), "")
        return if (cleaned.length == 10 && !cleaned.startsWith("+")) {
            "+91$cleaned"
        } else {
            cleaned
        }
    }

    private fun makeSimCall(rawNumber: String) {
        val phone = formatIndianPhone(rawNumber)
        if (phone.isEmpty()) {
            Toast.makeText(this, "Invalid phone number", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = Uri.parse("tel:$phone")
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
            try {
                startActivity(Intent(Intent.ACTION_CALL, uri))
            } catch (e: Exception) {
                startActivity(Intent(Intent.ACTION_DIAL, uri))
            }
        } else {
            pendingCallNumber = phone
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CALL_PHONE), REQ_CALL_PHONE)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CALL_PHONE) {
            val number = pendingCallNumber
            pendingCallNumber = null
            if (!number.isNullOrEmpty()) {
                val uri = Uri.parse("tel:$number")
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    startActivity(Intent(Intent.ACTION_CALL, uri))
                } else {
                    startActivity(Intent(Intent.ACTION_DIAL, uri))
                }
            }
        }
    }

    private fun openWhatsApp(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "WhatsApp not installed on this phone", Toast.LENGTH_SHORT).show()
        }
    }

    private fun speakOffline(text: String, langCode: String) {
        if (!ttsReady || tts == null) {
            Toast.makeText(this, "Offline voice engine initializing...", Toast.LENGTH_SHORT).show()
            return
        }
        val locale = when {
            langCode.startsWith("mr") -> Locale("mr", "IN")
            langCode.startsWith("hi") -> Locale("hi", "IN")
            else -> Locale("en", "IN")
        }
        val res = tts?.setLanguage(locale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.setLanguage(Locale("en", "IN"))
        }
        tts?.setSpeechRate(0.95f)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tailorflow_notice")
    }

    private fun printCurrentPage(jobName: String) {
        val printManager = getSystemService(Context.PRINT_SERVICE) as PrintManager
        val adapter = webView.createPrintDocumentAdapter(jobName)
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }


    private fun getDeviceCode(): String {
        val rawId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: "00000000"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rawId.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02X".format(it) }
            .take(8)
        return "TF-${digest.substring(0, 4)}-${digest.substring(4, 8)}"
    }

    private fun computeAmcPasskey(deviceCode: String, amcYear: Int): String {
        val payload = "${deviceCode.trim().uppercase(Locale.ROOT)}:Y$amcYear:$OWNER_SECRET"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(payload.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02X".format(it) }
            .take(8)
        return "KEY-${digest.substring(0, 4)}-${digest.substring(4, 8)}"
    }

    private fun startCameraBarcodeScanner() {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .enableAutoZoom()
            .build()
        val scanner = GmsBarcodeScanning.getClient(this, options)
        scanner.startScan()
            .addOnSuccessListener { barcode ->
                val raw = barcode.rawValue ?: ""
                if (raw.isNotBlank()) {
                    val safe = raw.replace("\\", "\\\\").replace("'", "\\'")
                    webView.evaluateJavascript("if(window.onNativeBarcodeScanned) window.onNativeBarcodeScanned('$safe');", null)
                }
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Scanner error: ${e.message ?: "Unavailable"}", Toast.LENGTH_SHORT).show()
            }
    }

    override fun onInit(status: Int) {
        ttsReady = (status == TextToSpeech.SUCCESS)
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    inner class AndroidBridge {
        @JavascriptInterface
        fun saveData(json: String): Boolean {
            return try {
                dataFile.writeText(json, Charsets.UTF_8)
                true
            } catch (e: Exception) {
                false
            }
        }

        @JavascriptInterface
        fun loadData(): String {
            return try {
                if (dataFile.exists()) dataFile.readText(Charsets.UTF_8) else ""
            } catch (e: Exception) {
                ""
            }
        }

        @JavascriptInterface
        fun callNumber(phone: String) {
            runOnUiThread { makeSimCall(phone) }
        }

        @JavascriptInterface
        fun openWhatsAppMessage(phone: String, message: String) {
            runOnUiThread {
                val clean = phone.replace(Regex("\\D"), "")
                val full = if (clean.length == 10) "91$clean" else clean
                val url = "https://wa.me/$full?text=${Uri.encode(message)}"
                openWhatsApp(url)
            }
        }

        @JavascriptInterface
        fun speak(text: String, lang: String) {
            runOnUiThread { speakOffline(text, lang) }
        }

        @JavascriptInterface
        fun printPage(title: String) {
            runOnUiThread { printCurrentPage(title.ifBlank { "TailorFlow_Document" }) }
        }


        @JavascriptInterface
        fun shareBackup(json: String, title: String) {
            runOnUiThread {
                try {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_SUBJECT, title.ifBlank { "TailorFlow_Backup" })
                        putExtra(Intent.EXTRA_TEXT, json)
                    }
                    startActivity(Intent.createChooser(shareIntent, "Save or Share TailorFlow Backup"))
                } catch (e: Exception) {
                    Toast.makeText(this@MainActivity, "Could not open share sheet", Toast.LENGTH_SHORT).show()
                }
            }
        }


        @JavascriptInterface
        fun scanBarcode() {
            runOnUiThread { startCameraBarcodeScanner() }
        }

        @JavascriptInterface
        fun getTrialStatus(): String {
            val now = System.currentTimeMillis()
            var startMs = trialPrefs.getLong("trial_start_ms", 0L)
            var lastSeenMs = trialPrefs.getLong("last_seen_ms", 0L)
            if (startMs == 0L) {
                startMs = now
                lastSeenMs = now
                trialPrefs.edit()
                    .putLong("trial_start_ms", startMs)
                    .putLong("last_seen_ms", lastSeenMs)
                    .apply()
            }
            val clockTampered = now + 300_000L < lastSeenMs
            if (!clockTampered && now > lastSeenMs) {
                trialPrefs.edit().putLong("last_seen_ms", now).apply()
            }

            val amcYear = trialPrefs.getInt("amc_year", 0)
            val amcExpiry = trialPrefs.getLong("amc_expiry_ms", 0L)
            if (amcYear > 0 && amcExpiry > 0L) {
                val rem = (amcExpiry - now).coerceAtLeast(0L)
                val expired = clockTampered || rem <= 0L
                val days = rem / DAY_MS
                val hours = (rem % DAY_MS) / (60L * 60L * 1000L)
                return "{\"mode\":\"amc\",\"amcYear\":$amcYear,\"nextYear\":${amcYear + 1},\"unlocked\":${!expired},\"expired\":$expired,\"remainingMs\":$rem,\"days\":$days,\"hours\":$hours,\"clockTampered\":$clockTampered}"
            }

            val elapsed = (now - startMs).coerceAtLeast(0L)
            val rem = (TRIAL_DURATION_MS - elapsed).coerceAtLeast(0L)
            val expired = clockTampered || rem <= 0L
            val days = rem / DAY_MS
            val hours = (rem % DAY_MS) / (60L * 60L * 1000L)
            return "{\"mode\":\"trial\",\"amcYear\":0,\"nextYear\":1,\"unlocked\":false,\"expired\":$expired,\"remainingMs\":$rem,\"days\":$days,\"hours\":$hours,\"clockTampered\":$clockTampered}"
        }

        @JavascriptInterface
        fun getDeviceId(): String {
            return getDeviceCode()
        }

        @JavascriptInterface
        fun activateWithCode(code: String): Boolean {
            val currentYear = trialPrefs.getInt("amc_year", 0)
            val targetYear = currentYear + 1
            val expected = computeAmcPasskey(getDeviceCode(), targetYear)
            val ok = code.trim().uppercase(Locale.ROOT) == expected
            if (ok) {
                val now = System.currentTimeMillis()
                val base = maxOf(now, trialPrefs.getLong("amc_expiry_ms", 0L))
                trialPrefs.edit()
                    .putInt("amc_year", targetYear)
                    .putLong("amc_expiry_ms", base + AMC_DURATION_MS)
                    .putLong("last_seen_ms", now)
                    .apply()
            }
            return ok
        }

        @JavascriptInterface
        fun showToast(msg: String) {
            runOnUiThread { Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show() }
        }
    }
}
