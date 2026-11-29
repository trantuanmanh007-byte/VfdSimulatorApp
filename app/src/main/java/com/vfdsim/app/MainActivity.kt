package com.vfdsim.app

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView

    private val versionUrl =
        "https://raw.githubusercontent.com/trantuanmanh007-byte/VfdSimulatorApp/main/version.json"
    private val bundledWebVersion = 1

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#0f172a"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.builtInZoomControls = false
            overScrollMode = WebView.OVER_SCROLL_NEVER
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
        }

        ViewCompat.setOnApplyWindowInsetsListener(webView) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        setContentView(webView)
        loadLocalHtml()
        checkOtaUpdate()
    }

    private fun loadLocalHtml() {
        val prefs = getSharedPreferences("ota_prefs", MODE_PRIVATE)
        val savedVersion = prefs.getInt("web_version", 0)
        val otaFile = File(filesDir, "index.html")

        if (savedVersion < bundledWebVersion) {
            if (otaFile.exists()) otaFile.delete()
            prefs.edit().putInt("web_version", bundledWebVersion).apply()
        }

        val htmlContent = if (otaFile.exists()) {
            otaFile.readText(Charsets.UTF_8)
        } else {
            assets.open("index.html").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }

        webView.loadDataWithBaseURL(
            "https://vfdsim.local/",
            htmlContent,
            "text/html",
            "UTF-8",
            null
        )
    }

    private fun checkOtaUpdate() {
        Thread {
            try {
                val prefs = getSharedPreferences("ota_prefs", MODE_PRIVATE)
                val currentVersion = prefs.getInt("web_version", bundledWebVersion)

                val metaText = httpGet("$versionUrl?t=${System.currentTimeMillis()}") ?: return@Thread
                val json = JSONObject(metaText)
                val remoteVersion = json.getInt("web_version")
                val htmlUrl = json.getString("html_url")
                val changelog = json.optString("changelog", "Cải thiện giao diện và tính năng.")

                if (remoteVersion > currentVersion) {
                    val newHtml = httpGet("$htmlUrl?t=${System.currentTimeMillis()}") ?: return@Thread
                    if (!newHtml.contains("<html", ignoreCase = true)) return@Thread

                    val tmpFile = File(filesDir, "index.html.tmp")
                    val targetFile = File(filesDir, "index.html")
                    tmpFile.writeText(newHtml, Charsets.UTF_8)
                    tmpFile.renameTo(targetFile)

                    prefs.edit().putInt("web_version", remoteVersion).apply()

                    runOnUiThread {
                        AlertDialog.Builder(this)
                            .setTitle("Đã có bản cập nhật v$remoteVersion")
                            .setMessage("$changelog\n\nÁp dụng ngay bây giờ?")
                            .setPositiveButton("Cập nhật ngay") { _, _ -> loadLocalHtml() }
                            .setNegativeButton("Để sau", null)
                            .show()
                    }
                }
            } catch (_: Exception) {
                // Ngoại tuyến hoặc lỗi mạng -> chạy bản offline hiện có
            }
        }.start()
    }

    private fun httpGet(urlString: String): String? {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 8000
            requestMethod = "GET"
            useCaches = false
        }
        return try {
            if (conn.responseCode == 200) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else null
        } finally {
            conn.disconnect()
        }
    }
}
