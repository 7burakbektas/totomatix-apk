package com.totomatix.app

import android.annotation.SuppressLint
import android.app.Dialog
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    companion object {
        private const val APP_URL = "https://totomatix.ai.studio"
        private const val APP_HOST = "totomatix.ai.studio"
    }

    private lateinit var mainWebView: WebView
    private lateinit var bayiWebView: WebView
    private lateinit var bayiOverlay: LinearLayout
    private lateinit var bayiTitleText: TextView
    private lateinit var bayiStatusText: TextView
    private lateinit var bayiAutoPlayBtn: Button
    private lateinit var bayiCloseBtn: Button
    private var authPopupDialog: Dialog? = null

    private val handler = Handler(Looper.getMainLooper())
    private var activeCouponId: String = ""
    private var activeColumns: List<List<String>> = emptyList()
    private var currentColIdx: Int = 0
    private var isAutoRunning: Boolean = false

    private fun isAllowedHost(uri: Uri?): Boolean {
        if (uri == null) return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "https" && scheme != "http") return false
        val host = uri.host?.lowercase() ?: return false
        return host == APP_HOST.lowercase() ||
            host == "nesine.com" || host.endsWith(".nesine.com") ||
            host == "bilyoner.com" || host.endsWith(".bilyoner.com") ||
            host.endsWith(".firebaseapp.com") || host.endsWith(".web.app") ||
            host.endsWith(".run.app") ||
            host == "google.com" || host.endsWith(".google.com") ||
            host.endsWith(".gstatic.com") || host.endsWith(".googleusercontent.com")
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        mainWebView = findViewById(R.id.mainWebView)
        bayiWebView = findViewById(R.id.bayiWebView)
        bayiOverlay = findViewById(R.id.bayiOverlay)
        bayiTitleText = findViewById(R.id.bayiTitleText)
        bayiStatusText = findViewById(R.id.bayiStatusText)
        bayiAutoPlayBtn = findViewById(R.id.bayiAutoPlayBtn)
        bayiCloseBtn = findViewById(R.id.bayiCloseBtn)

        val cookieMgr = CookieManager.getInstance()
        cookieMgr.setAcceptCookie(true)
        cookieMgr.setAcceptThirdPartyCookies(mainWebView, true)
        cookieMgr.setAcceptThirdPartyCookies(bayiWebView, true)

        configureWebView(mainWebView)
        configureWebView(bayiWebView)

        mainWebView.addJavascriptInterface(AndroidBridge(), "TotoMatixAndroid")
        mainWebView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                return !isAllowedHost(request.url)
            }
        }
        mainWebView.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val popupWebView = WebView(this@MainActivity)
                configureWebView(popupWebView)
                CookieManager.getInstance().setAcceptThirdPartyCookies(popupWebView, true)

                val dialog = Dialog(
                    this@MainActivity,
                    android.R.style.Theme_Material_Light_NoActionBar
                )
                dialog.setContentView(
                    popupWebView,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                dialog.setOnDismissListener {
                    popupWebView.destroy()
                    if (authPopupDialog === dialog) {
                        authPopupDialog = null
                    }
                }

                popupWebView.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        v: WebView,
                        request: WebResourceRequest
                    ): Boolean {
                        return !isAllowedHost(request.url)
                    }
                }
                popupWebView.webChromeClient = object : WebChromeClient() {
                    override fun onCloseWindow(window: WebView?) {
                        dialog.dismiss()
                    }
                }

                authPopupDialog?.dismiss()
                authPopupDialog = dialog
                dialog.show()

                transport.webView = popupWebView
                resultMsg.sendToTarget()
                return true
            }
        }
        bayiWebView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                return !isAllowedHost(request.url)
            }
        }

        bayiAutoPlayBtn.setOnClickListener {
            if (isAutoRunning) {
                stopAutoLoop()
            } else {
                startAutoLoop()
            }
        }

        bayiCloseBtn.setOnClickListener {
            closeBayiOverlay()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (authPopupDialog?.isShowing == true) {
                    authPopupDialog?.dismiss()
                } else if (bayiOverlay.visibility == View.VISIBLE) {
                    if (bayiWebView.canGoBack()) {
                        bayiWebView.goBack()
                    } else {
                        closeBayiOverlay()
                    }
                } else if (mainWebView.canGoBack()) {
                    mainWebView.goBack()
                } else {
                    finish()
                }
            }
        })

        mainWebView.loadUrl(APP_URL)
    }

    override fun onDestroy() {
        authPopupDialog?.dismiss()
        authPopupDialog = null
        super.onDestroy()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView(wv: WebView) {
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = true
            userAgentString = userAgentString.replace("; wv)", ")").replace("; wv", "")
        }
    }

    private fun closeBayiOverlay() {
        stopAutoLoop()
        bayiOverlay.visibility = View.GONE
        CookieManager.getInstance().flush()
    }

    private fun stopAutoLoop() {
        isAutoRunning = false
        handler.removeCallbacksAndMessages(null)
        bayiAutoPlayBtn.text = "Otomatik İşaretle"
    }

    private fun startAutoLoop() {
        if (activeColumns.isEmpty() || currentColIdx >= activeColumns.size) return
        isAutoRunning = true
        bayiAutoPlayBtn.text = "Durdur"

        val stepRunnable = object : Runnable {
            override fun run() {
                if (!isAutoRunning || currentColIdx >= activeColumns.size) {
                    stopAutoLoop()
                    return
                }
                val picksJson = JSONArray(activeColumns[currentColIdx]).toString()
                val js = """
                    (function(picks) {
                        var rows = [];
                        var els = document.querySelectorAll('tr, [class*="row"], [class*="match"], [class*="Match"], [data-testid]');
                        for (var i = 0; i < els.length; i++) {
                            var el = els[i];
                            if (el.querySelectorAll('button, label, span, a, div').length > 40) continue;
                            var btns = el.querySelectorAll('button, label, input[type="checkbox"], [role="button"]');
                            var b1 = null, b0 = null, b2 = null;
                            for (var j = 0; j < btns.length; j++) {
                                var txt = (btns[j].textContent || btns[j].value || '').trim();
                                if (!b1 && txt === '1') b1 = btns[j];
                                else if (!b0 && (txt === '0' || txt === 'X' || txt === 'x')) b0 = btns[j];
                                else if (!b2 && txt === '2') b2 = btns[j];
                            }
                            if (b1 && b0 && b2) rows.push({ '1': b1, '0': b0, '2': b2 });
                        }
                        if (rows.length < 15) return 'NO_TABLE';
                        for (var k = 0; k < 15 && k < picks.length; k++) {
                            var btn = rows[k][picks[k]];
                            if (btn && typeof btn.click === 'function') btn.click();
                        }
                        return 'OK';
                    })($picksJson);
                """.trimIndent()

                val stepIndex = currentColIdx
                bayiWebView.evaluateJavascript(js) { rawResult ->
                    val cleaned = rawResult?.trim('"') ?: ""
                    if (cleaned == "OK") {
                        currentColIdx++
                        bayiStatusText.text = "Kolon $currentColIdx / ${activeColumns.size} işaretlendi"
                        val eventJson = JSONObject()
                            .put("couponId", activeCouponId)
                            .put("colIdx", stepIndex)
                            .toString()
                        mainWebView.evaluateJavascript(
                            "window.dispatchEvent(new CustomEvent('totomatix:android-column-played', { detail: $eventJson }));",
                            null
                        )
                        if (currentColIdx < activeColumns.size && isAutoRunning) {
                            handler.postDelayed(this, 450L)
                        } else {
                            stopAutoLoop()
                            bayiStatusText.text = "Tüm kolonlar (${activeColumns.size}) işaretlendi. Bayi ekranından onaylayabilirsiniz."
                        }
                    } else {
                        stopAutoLoop()
                        bayiStatusText.text = "Spor Toto 15 maç tablosu bulunamadı. Önce giriş yapıp Spor Toto ekranını açın."
                    }
                }
            }
        }
        handler.post(stepRunnable)
    }

    inner class AndroidBridge {
        @JavascriptInterface
        fun startBayiPlay(jobJson: String) {
            handler.post {
                try {
                    val obj = JSONObject(jobJson)
                    val platform = obj.optString("platform", "nesine")
                    activeCouponId = obj.optString("couponId", "")
                    val colsArr = obj.optJSONArray("columns") ?: JSONArray()
                    val parsed = mutableListOf<List<String>>()
                    for (i in 0 until colsArr.length()) {
                        val rowArr = colsArr.optJSONArray(i) ?: continue
                        val rowList = mutableListOf<String>()
                        for (j in 0 until rowArr.length()) {
                            val pick = when (rowArr.optString(j, "1")) {
                                "0" -> "0"
                                "2" -> "2"
                                else -> "1"
                            }
                            rowList.add(pick)
                        }
                        if (rowList.size == 15) parsed.add(rowList)
                    }
                    activeColumns = parsed
                    currentColIdx = 0
                    stopAutoLoop()

                    val targetUrl = if (platform == "bilyoner") {
                        bayiTitleText.text = "Bilyoner.com Spor Toto"
                        "https://www.bilyoner.com/spor-toto"
                    } else {
                        bayiTitleText.text = "Nesine.com Spor Toto"
                        "https://www.nesine.com/sportoto"
                    }
                    bayiStatusText.text = "Hazır: ${activeColumns.size} kolon · Giriş yapıp Otomatik İşaretle'ye basın"
                    bayiOverlay.visibility = View.VISIBLE
                    bayiWebView.loadUrl(targetUrl)
                } catch (_: Exception) {
                    bayiStatusText.text = "Kupon verisi okunamadı."
                }
            }
        }

        @JavascriptInterface
        fun stopBayiPlay() {
            handler.post {
                closeBayiOverlay()
            }
        }
    }
}
