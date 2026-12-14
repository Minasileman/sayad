package com.mina.sayad

import android.app.Activity
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-screen shell for the bundled fishing game (assets/index.html).
 *
 * Launch goes straight into the game. The diagnostic screen is now only the
 * fallback path: it appears when the WebView cannot be created, when the page
 * fails to load, when the renderer process dies, or when startup throws. It
 * prints the app version, the Android build, the WebView provider and the full
 * stack trace on screen instead of letting the app die silently.
 */
class MainActivity : Activity() {

    private var root: FrameLayout? = null
    private var webView: WebView? = null
    private var steps = StringBuilder()
    private var extra = StringBuilder()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        recordUncaughtExceptions()
        mark("onCreate:begin")
        try {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
            hideSystemBars()
            consumePreviousCrash()
            if (!openWebView()) showDiagnostics()
        } catch (t: Throwable) {
            extra.append("onCreate threw:\n").append(describe(t)).append("\n")
            mark("onCreate:FAILED")
            showDiagnostics()
        }
        mark("onCreate:end")
    }

    // ---------------------------------------------------------------- webview

    /** Creates the WebView and loads the game. Returns false instead of throwing. */
    private fun openWebView(): Boolean {
        mark("webview:begin")
        val frame = root ?: FrameLayout(this).also {
            it.setBackgroundColor(BACKGROUND)
            root = it
            setContentView(it)
        }

        val view: WebView
        try {
            view = WebView(this)
        } catch (t: Throwable) {
            mark("webview:construct-FAILED")
            extra.append("WebView construction threw:\n").append(describe(t)).append("\n")
            return false
        }
        mark("webview:constructed")

        try {
            val s = view.settings
            s.javaScriptEnabled = true
            s.domStorageEnabled = true
            s.mediaPlaybackRequiresUserGesture = false
            s.setSupportZoom(false)
            s.builtInZoomControls = false
            s.displayZoomControls = false
            s.useWideViewPort = true
            s.loadWithOverviewMode = false
            s.textZoom = 100
        } catch (t: Throwable) {
            extra.append("settings: ").append(describe(t)).append("\n")
        }

        view.setBackgroundColor(BACKGROUND)
        view.overScrollMode = View.OVER_SCROLL_NEVER
        view.isLongClickable = false
        view.isVerticalScrollBarEnabled = false
        view.isHorizontalScrollBarEnabled = false
        view.webViewClient = Client()
        webView = view

        frame.removeAllViews()
        frame.addView(view, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        mark("webview:attached")

        try {
            view.loadUrl("file:///android_asset/index.html")
            mark("webview:loadUrl-called")
        } catch (t: Throwable) {
            mark("webview:loadUrl-FAILED")
            extra.append("loadUrl threw:\n").append(describe(t)).append("\n")
            detach(view)
            return false
        }
        return true
    }

    private fun attemptWebView(button: Button) {
        button.isEnabled = false
        if (!openWebView()) showDiagnostics()
    }

    private inner class Client : WebViewClient() {

        override fun onPageFinished(view: WebView, url: String) {
            mark("page:finished")
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            val crashed = try {
                detail.didCrash()
            } catch (t: Throwable) {
                false
            }
            mark("renderer:gone didCrash=" + crashed)
            detach(view)
            extra.append("renderer died, didCrash=").append(crashed).append("\n")
            showDiagnostics()
            return true
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) return
            val code = try {
                error.errorCode.toString()
            } catch (t: Throwable) {
                "?"
            }
            val text = try {
                error.description?.toString() ?: ""
            } catch (t: Throwable) {
                ""
            }
            mark("page:error " + code)
            extra.append("page load error: ").append(code).append(" ").append(text).append("\n")
            showDiagnostics()
        }
    }

    private fun detach(view: WebView) {
        try {
            (view.parent as? ViewGroup)?.removeView(view)
        } catch (t: Throwable) {
        }
        try {
            view.destroy()
        } catch (t: Throwable) {
        }
        if (webView === view) webView = null
    }

    // ---------------------------------------------------------- fallback screen

    private fun showDiagnostics() {
        val body = StringBuilder()
        body.append("التطبيق مش قادر يشغّل اللعبة. صوّر الشاشة دي وابعتها.\n\n")
        body.append("SAYAD build ").append(BUILD_TAG).append("\n\n")
        appendAppInfo(body)
        body.append("\n")
        appendOsInfo(body)
        body.append("\n")
        appendWebViewInfo(body)
        body.append("\n")
        appendPreviousRun(body)
        if (extra.isNotEmpty()) {
            body.append("\n---- last WebView attempt ----\n")
            body.append(extra)
            body.append("\n")
        }

import android.app.Activity
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-screen shell for the bundled fishing game (assets/index.html).
 *
 * Launch goes straight into the game. The diagnostic screen is now only the
 * fallback path: it appears when the WebView cannot be created, when the page
 * fails to load, when the renderer process dies, or when startup throws. It
 * prints the app version, the Android build, the WebView provider and the full
 * stack trace on screen instead of letting the app die silently.
 */
class MainActivity : Activity() {

    private var root: FrameLayout? = null
    private var webView: WebView? = null
    private var steps = StringBuilder()
    private var extra = StringBuilder()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        recordUncaughtExceptions()
        mark("onCreate:begin")
        try {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
            hideSystemBars()
            consumePreviousCrash()
            if (!openWebView()) showDiagnostics()
        } catch (t: Throwable) {
            extra.append("onCreate threw:\n").append(describe(t)).append("\n")
            mark("onCreate:FAILED")
            showDiagnostics()
        }
        mark("onCreate:end")
    }

    // ---------------------------------------------------------------- webview

    /** Creates the WebView and loads the game. Returns false instead of throwing. */
    private fun openWebView(): Boolean {
        mark("webview:begin")
        val frame = root ?: FrameLayout(this).also {
            it.setBackgroundColor(BACKGROUND)
            root = it
            setContentView(it)
        }

        val view: WebView
        try {
            view = WebView(this)
        } catch (t: Throwable) {
            mark("webview:construct-FAILED")
            extra.append("WebView construction threw:\n").append(describe(t)).append("\n")
            return false
        }
        mark("webview:constructed")

        try {
            val s = view.settings
            s.javaScriptEnabled = true
            s.domStorageEnabled = true
            s.mediaPlaybackRequiresUserGesture = false
            s.setSupportZoom(false)
            s.builtInZoomControls = false
            s.displayZoomControls = false
            s.useWideViewPort = true
            s.loadWithOverviewMode = false
            s.textZoom = 100
        } catch (t: Throwable) {
            extra.append("settings: ").append(describe(t)).append("\n")
        }

        view.setBackgroundColor(BACKGROUND)
        view.overScrollMode = View.OVER_SCROLL_NEVER
        view.isLongClickable = false
        view.isVerticalScrollBarEnabled = false
        view.isHorizontalScrollBarEnabled = false
        view.webViewClient = Client()
        webView = view

        frame.removeAllViews()
        frame.addView(view, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        mark("webview:attached")

        try {
            view.loadUrl("file:///android_asset/index.html")
            mark("webview:loadUrl-called")
        } catch (t: Throwable) {
            mark("webview:loadUrl-FAILED")
            extra.append("loadUrl threw:\n").append(describe(t)).append("\n")
            detach(view)
            return false
        }
        return true
    }

    private fun attemptWebView(button: Button) {
        button.isEnabled = false
        if (!openWebView()) showDiagnostics()
    }

    private inner class Client : WebViewClient() {

        override fun onPageFinished(view: WebView, url: String) {
            mark("page:finished")
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            val crashed = try {
                detail.didCrash()
            } catch (t: Throwable) {
                false
            }
            mark("renderer:gone didCrash=" + crashed)
            detach(view)
            extra.append("renderer died, didCrash=").append(crashed).append("\n")
            showDiagnostics()
            return true
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) return
            val code = try {
                error.errorCode.toString()
            } catch (t: Throwable) {
                "?"
            }
            val text = try {
                error.description?.toString() ?: ""
            } catch (t: Throwable) {
                ""
            }
            mark("page:error " + code)
            extra.append("page load error: ").append(code).append(" ").append(text).append("\n")
            showDiagnostics()
        }
    }

    private fun detach(view: WebView) {
        try {
            (view.parent as? ViewGroup)?.removeView(view)
        } catch (t: Throwable) {
        }
        try {
            view.destroy()
        } catch (t: Throwable) {
        }
        if (webView === view) webView = null
    }

    // ---------------------------------------------------------- fallback screen

    private fun showDiagnostics() {
        val body = StringBuilder()
        body.append("التطبيق مش قادر يشغّل اللعبة. صوّر الشاشة دي وابعتها.\n\n")
        body.append("SAYAD build ").append(BUILD_TAG).append("\n\n")
        appendAppInfo(body)
        body.append("\n")
        appendOsInfo(body)
        body.append("\n")
        appendWebViewInfo(body)
        body.append("\n")
        appendPreviousRun(body)
        if (extra.isNotEmpty()) {
            body.append("\n---- last WebView attempt ----\n")
            body.append(extra)
            body.append("\n")
        }

        try {
            val frame = root ?: FrameLayout(this).also {
                it.setBackgroundColor(BACKGROUND)
                root = it
                setContentView(it)
            }
            frame.removeAllViews()

            val column = LinearLayout(this)
            column.orientation = LinearLayout.VERTICAL
            column.setPadding(40, 72, 40, 72)
            column.setBackgroundColor(BACKGROUND)

            val text = TextView(this)
            text.text = body.toString()
            text.setTextColor(Color.WHITE)
            text.textSize = 13f
            text.typeface = Typeface.MONOSPACE
            text.setTextIsSelectable(true)
            column.addView(text)

            val retry = Button(this)
            retry.text = "إعادة المحاولة"
            retry.setOnClickListener { attemptWebView(retry) }
            column.addView(retry)

            val scroll = ScrollView(this)
            scroll.setBackgroundColor(BACKGROUND)
            scroll.addView(column)
            frame.addView(scroll, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            mark("diagnostics:rendered")
        } catch (t: Throwable) {
            showPlainFallback(t)
        }
    }

    private fun appendAppInfo(sb: StringBuilder) {
        sb.append("app package : ").append(packageName).append("\n")
        try {
            val pi = packageManager.getPackageInfo(packageName, 0)
            sb.append("app version : ").append(pi.versionName ?: "?")
                .append(" (code ").append(codeOf(pi)).append(")\n")
            sb.append("installed   : ").append(time(pi.firstInstallTime)).append("\n")
            sb.append("last update : ").append(time(pi.lastUpdateTime)).append("\n")
        } catch (t: Throwable) {
            sb.append("app version : unreadable - ").append(t).append("\n")
        }
    }

    private fun appendOsInfo(sb: StringBuilder) {
        sb.append("android     : ").append(Build.VERSION.RELEASE)
            .append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n")
        sb.append("build id    : ").append(Build.DISPLAY ?: "?").append("\n")
        try {
            sb.append("patch level : ").append(Build.VERSION.SECURITY_PATCH ?: "?").append("\n")
        } catch (t: Throwable) {
            sb.append("patch level : ?\n")
        }
        sb.append("device      : ").append(Build.MANUFACTURER).append(" ")
            .append(Build.MODEL).append(" (").append(Build.DEVICE).append(")\n")
        try {
            sb.append("cpu abi     : ").append(Build.SUPPORTED_ABIS.joinToString(", ")).append("\n")
        } catch (t: Throwable) {
            sb.append("cpu abi     : ?\n")
        }
    }

    private fun appendWebViewInfo(sb: StringBuilder) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val pi = WebView.getCurrentWebViewPackage()
                if (pi == null) {
                    sb.append("webview     : NONE - system reports no provider\n")
                } else {
                    val enabled = try {
                        pi.applicationInfo?.enabled ?: true
                    } catch (t: Throwable) {
                        true
                    }
                    sb.append("webview     : ").append(pi.packageName)
                        .append(" ").append(pi.versionName ?: "?")
                        .append(" (code ").append(codeOf(pi)).append(")")
                        .append(" enabled=").append(enabled).append("\n")
                }
            } catch (t: Throwable) {
                sb.append("webview     : provider query failed - ").append(t).append("\n")
            }
        } else {
            sb.append("webview     : provider query needs API 26+\n")
        }
        sb.append("candidates  :\n")
        for (name in CANDIDATE_WEBVIEWS) {
            try {
                val pi = packageManager.getPackageInfo(name, 0)
                val enabled = try {
                    pi.applicationInfo?.enabled ?: true
                } catch (t: Throwable) {
                    true
                }
                sb.append("  ").append(name).append(" ").append(pi.versionName ?: "?")
                    .append(" enabled=").append(enabled).append("\n")
            } catch (e: PackageManager.NameNotFoundException) {
                sb.append("  ").append(name).append(" not installed\n")
            } catch (t: Throwable) {
                sb.append("  ").append(name).append(" unreadable - ").append(t).append("\n")
            }
        }
    }

    private fun appendPreviousRun(sb: StringBuilder) {
        val stepFile = File(filesDir, "last_steps.txt")
        if (stepFile.exists()) {
            val text = try {
                stepFile.readText()
            } catch (t: Throwable) {
                ""
            }
            if (text.isNotBlank()) {
                sb.append("prev launch :\n")
                for (line in text.trim().split("\n")) {
                    sb.append("  ").append(line).append("\n")
                }
            }
        }
        val crashFile = File(filesDir, "last_crash.txt")
        if (crashFile.exists()) {
            val text = try {
                crashFile.readText()
            } catch (t: Throwable) {
                ""
            }
            if (text.isNotBlank()) {
                sb.append("prev crash  :\n").append(text).append("\n")
            }
        }
    }

    /** Reads a crash left by the previous run once, without blocking the launch. */
    private fun consumePreviousCrash() {
        try {
            val file = File(filesDir, "last_crash.txt")
            if (!file.exists()) return
            val text = file.readText()
            file.delete()
            if (text.isNotBlank()) {
                extra.append("previous run crashed:\n").append(text).append("\n")
            }
        } catch (t: Throwable) {
        }
    }

    // --------------------------------------------------------------- helpers

    /** Appends a step to the on-screen trace and to disk, so a silent death leaves a trail. */
    private fun mark(step: String) {
        try {
            steps.append(time(System.currentTimeMillis())).append("  ").append(step).append("\n")
            File(filesDir, "last_steps.txt").writeText(steps.toString())
        } catch (t: Throwable) {
        }
    }

    private fun codeOf(pi: PackageInfo): String {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pi.longVersionCode.toString()
            else pi.versionCode.toString()
        } catch (t: Throwable) {
            "?"
        }
    }

    private fun time(millis: Long): String {
        return try {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(millis))
        } catch (t: Throwable) {
            millis.toString()
        }
    }

    private fun recordUncaughtExceptions() {
        try {
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                try {
                    File(filesDir, "last_crash.txt").writeText(
                        "thread: " + thread.name + "\n" + describe(error))
                } catch (t: Throwable) {
                }
                if (previous != null) previous.uncaughtException(thread, error)
            }
        } catch (t: Throwable) {
        }
    }

    private fun describe(t: Throwable): String {
        val writer = StringWriter()
        try {
            t.printStackTrace(PrintWriter(writer))
        } catch (ignored: Throwable) {
            return t.toString()
        }
        return writer.toString()
    }

    private fun showPlainFallback(t: Throwable) {
        try {
            val text = TextView(this)
            text.text = "SAYAD " + BUILD_TAG + "\ndiagnostics failed\n\n" + describe(t)
            text.setTextColor(Color.WHITE)
            text.textSize = 13f
            text.typeface = Typeface.MONOSPACE
            text.setTextIsSelectable(true)
            text.setBackgroundColor(BACKGROUND)
            setContentView(text)
        } catch (ignored: Throwable) {
        }
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        try {
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        } catch (t: Throwable) {
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onResume() {
        super.onResume()
        try {
            webView?.onResume()
        } catch (t: Throwable) {
        }
        hideSystemBars()
    }

    override fun onPause() {
        try {
            webView?.onPause()
        } catch (t: Throwable) {
        }
        super.onPause()
    }

    override fun onDestroy() {
        val view = webView
        webView = null
        if (view != null) detach(view)
        super.onDestroy()
    }

    private companion object {
        const val BUILD_TAG = "1.12.0"
        val BACKGROUND: Int = Color.parseColor("#0B1A22")
        val CANDIDATE_WEBVIEWS = arrayOf(
            "com.google.android.webview",
            "com.android.webview",
            "com.android.chrome",
            "com.google.android.trichromelibrary",
            "com.google.android.webview.beta",
            "com.google.android.webview.dev"
        )
    }
}
