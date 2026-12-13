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
 * Diagnostic build: nothing in the startup path touches WebView.
 *
 * Launch draws a plain text screen: the installed version and code, when it was
 * installed and last updated, the Android release and SDK, the device model, and
 * the WebView provider the system reports (queried from the package manager, not
 * by creating a WebView). A single button creates the WebView and loads the game
 * inside try/catch, so a failure there is printed on the same screen instead of
 * killing the app. Crashes are still written to disk and shown on next launch.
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
            showDiagnostics()
        } catch (t: Throwable) {
            showPlainFallback(t)
        }
        mark("onCreate:diagnostics-shown")
    }

    // ---------------------------------------------------------------- screen

    private fun showDiagnostics() {
        val body = StringBuilder()
        body.append("SAYAD - DIAGNOSTIC BUILD\n")
        body.append("build tag : ").append(BUILD_TAG).append("\n\n")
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
        text.textDirection = View.TEXT_DIRECTION_LTR
        text.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        column.addView(text)

        val start = Button(this)
        start.text = "1. Create WebView and load the game"
        start.setOnClickListener { attemptWebView(start) }
        column.addView(start)

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(BACKGROUND)
        scroll.addView(column)
        frame.addView(scroll, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        mark("diagnostics:rendered")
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

    // ------------------------------------------------------------- webview

    private fun attemptWebView(button: Button) {
        button.isEnabled = false
        mark("webview:begin")
        try {
            val view = WebView(this)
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
            view.webViewClient = Client()
            webView = view

            val frame = root ?: return
            frame.removeAllViews()
            frame.addView(view, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            mark("webview:attached")

            view.loadUrl("file:///android_asset/index.html")
            mark("webview:loadUrl-called")
        } catch (t: Throwable) {
            mark("webview:FAILED")
            extra.append("WebView step threw:\n").append(describe(t)).append("\n")
            showDiagnostics()
        }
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

    override fun onDestroy() {
        val view = webView
        webView = null
        if (view != null) detach(view)
        super.onDestroy()
    }

    private companion object {
        const val BUILD_TAG = "diag-1.0.2"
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
