package com.github.avbox.osc.ui

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.github.avbox.osc.R
import com.github.avbox.osc.agg.AggBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

/**
 * Full-screen host for the aggregated modes that are not part of AVBox itself
 * (红果短剧 / 番茄小说 / 听书 / 多平台直播). The page is served by the loopback
 * Go core started in [AggBridge]; nothing leaves the device except the media
 * requests the page itself makes.
 */
class AggWebActivity : AppCompatActivity() {

    companion object {
        private const val EXTRA_MODE = "agg_mode"
        private const val EXTRA_TITLE = "agg_title"

        fun start(context: Context, mode: String, title: String) {
            context.startActivity(
                Intent(context, AggWebActivity::class.java)
                    .putExtra(EXTRA_MODE, mode)
                    .putExtra(EXTRA_TITLE, title)
            )
        }
    }

    private lateinit var root: FrameLayout
    private lateinit var content: FrameLayout
    private lateinit var webView: WebView
    private lateinit var loading: View
    private lateinit var failure: View
    private lateinit var failureText: TextView

    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null
    private var pageStarted = false
    // True while the page (or native video fullscreen) asked for landscape.
    private var hostLandscape = false

    inner class HostBridge {
        @JavascriptInterface
        fun setLandscape(on: Boolean) {
            runOnUiThread { applyLandscape(on) }
        }

        @JavascriptInterface
        fun isMobileApp(): Boolean = true
    }

    private val dark get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        content = FrameLayout(this).apply {
            setBackgroundColor(if (dark) Color.parseColor("#121212") else Color.WHITE)
        }
        root.addView(content, FrameLayout.LayoutParams(MATCH, MATCH))

        webView = WebView(this).apply {
            addJavascriptInterface(HostBridge(), "JuyingHost")
            setBackgroundColor(if (dark) Color.parseColor("#121212") else Color.WHITE)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                loadWithOverviewMode = true
                useWideViewPort = true
                cacheMode = WebSettings.LOAD_DEFAULT
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
            }
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    pageStarted = true
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    hideLoading()
                }

                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                    if (request?.isForMainFrame == true) showFailure(error?.description?.toString().orEmpty())
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return false
                    val scheme = uri.scheme?.lowercase().orEmpty()
                    if (scheme == "http" || scheme == "https") return false
                    // Hand external schemes (login / payment / market) to the system.
                    return try {
                        startActivity(Intent(Intent.ACTION_VIEW, uri))
                        true
                    } catch (e: ActivityNotFoundException) {
                        true
                    } catch (e: SecurityException) {
                        true
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view == null || fullscreenView != null) return
                    fullscreenView = view
                    fullscreenCallback = callback
                    root.addView(view, FrameLayout.LayoutParams(MATCH, MATCH))
                    content.visibility = View.INVISIBLE
                    // 视频全屏时自动切到横屏。
                    applyLandscape(true)
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        hide(WindowInsetsCompat.Type.systemBars())
                    }
                }

                override fun onHideCustomView() {
                    exitFullscreen()
                }
            }
        }
        content.addView(webView, FrameLayout.LayoutParams(MATCH, MATCH))

        loading = buildLoading()
        content.addView(loading, FrameLayout.LayoutParams(MATCH, MATCH))
        failure = buildFailure()
        failure.visibility = View.GONE
        content.addView(failure, FrameLayout.LayoutParams(MATCH, MATCH))

        ViewCompat.setOnApplyWindowInsetsListener(content) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !dark
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = !dark

        setContentView(root)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    fullscreenView != null -> exitFullscreen()
                    // 网页用「伪全屏横屏」时，返回键先退回竖屏而不是离开页面。
                    hostLandscape -> {
                        applyLandscape(false)
                        notifyLandscapeExit()
                    }
                    ::webView.isInitialized && webView.canGoBack() -> webView.goBack()
                    else -> finish()
                }
            }
        })

        loadCore()
    }

    override fun onResume() {
        super.onResume()
        if (::webView.isInitialized) webView.onResume()
    }

    override fun onPause() {
        if (::webView.isInitialized) webView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        runCatching { webView.stopLoading() }
        runCatching {
            webView.webChromeClient = null
            webView.webViewClient = WebViewClient()
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
        super.onDestroy()
    }

    private fun loadCore() {
        pageStarted = false
        loading.visibility = View.VISIBLE
        failure.visibility = View.GONE
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { AggBridge.ensureStarted(applicationContext) }
            result.onSuccess { base ->
                val mode = intent.getStringExtra(EXTRA_MODE).orEmpty()
                val url = if (mode.isEmpty()) "$base/" else "$base/#feed?mode=${Uri.encode(mode)}&channel=&filter="
                webView.loadUrl(url)
            }.onFailure { showFailure(it.message ?: getString(R.string.agg_core_failed)) }
        }
    }

    private fun hideLoading() {
        loading.visibility = View.GONE
        failure.visibility = View.GONE
        if (pageStarted) content.requestFocus()
    }

    private fun showFailure(message: String) {
        loading.visibility = View.GONE
        failure.visibility = View.VISIBLE
        failureText.text = buildString {
            append(getString(R.string.agg_core_failed))
            if (message.isNotBlank()) append("：").append(message)
        }
    }

    private fun exitFullscreen() {
        val view = fullscreenView ?: return
        root.removeView(view)
        fullscreenView = null
        content.visibility = View.VISIBLE
        val callback = fullscreenCallback
        fullscreenCallback = null
        runCatching { callback?.onCustomViewHidden() }
        applyLandscape(false)
        notifyLandscapeExit()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
            show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun applyLandscape(on: Boolean) {
        hostLandscape = on
        runCatching {
            requestedOrientation = if (on) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (on) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else if (fullscreenView == null) {
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun notifyLandscapeExit() {
        if (!::webView.isInitialized) return
        runCatching {
            webView.evaluateJavascript("window.__juyingExitLandscape && window.__juyingExitLandscape()", null)
        }
    }

    private fun buildLoading(): View = FrameLayout(this).apply {
        isClickable = true
        addView(LinearLayout(this@AggWebActivity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(ProgressBar(this@AggWebActivity), LinearLayout.LayoutParams(dp(40), dp(40)))
            addView(TextView(this@AggWebActivity).apply {
                text = getString(R.string.agg_core_loading)
                textSize = 14f
                setTextColor(if (dark) Color.parseColor("#B0B0B0") else Color.parseColor("#666666"))
            }, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(14) })
        }, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
    }

    private fun buildFailure(): View = FrameLayout(this).apply {
        isClickable = true
        addView(LinearLayout(this@AggWebActivity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
            failureText = TextView(this@AggWebActivity).apply {
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(if (dark) Color.parseColor("#D0D0D0") else Color.parseColor("#333333"))
            }
            addView(failureText, LinearLayout.LayoutParams(WRAP, WRAP))
            addView(Button(this@AggWebActivity).apply {
                text = getString(R.string.agg_core_retry)
                setOnClickListener { loadCore() }
            }, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(16) })
        }, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
