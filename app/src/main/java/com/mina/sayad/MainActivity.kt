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
import android.webkit.JavascriptInterface
import android.webkit.WebResourceResponse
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
import java.io.ByteArrayInputStream
import java.io.InputStream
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
    private val probeRows = LinkedHashMap<String, String>()
    @Volatile
    private var lastAssetMiss: String? = null
    private val installStamp: Long by lazy {
        try {
            packageManager.getPackageInfo(packageName, 0).lastUpdateTime
        } catch (t: Throwable) {
            0L
        }
    }
    private var probePanel: LinearLayout? = null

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
        view.addJavascriptInterface(ProbeBridge(), "SayadProbe")
        view.webViewClient = Client()
        webView = view

        frame.removeAllViews()
        frame.addView(view, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        mark("webview:attached")

        try {
            view.loadUrl(VIRTUAL_ORIGIN + "/index.html")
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

        override fun shouldInterceptRequest(
            view: WebView,
            request: WebResourceRequest
        ): WebResourceResponse? {
            val host = request.url?.host ?: return null
            if (!VIRTUAL_HOST.equals(host, ignoreCase = true)) return null
            return try {
                serveAsset(request)
            } catch (t: Throwable) {
                lastAssetMiss = (request.url?.path ?: "?") + " - " + describe(t)
                notFound()
            }
        }

        override fun onPageFinished(view: WebView, url: String) {
            mark("page:finished")
            runAssetProbe(view)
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
        appendProbeInfo(body)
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

    // ------------------------------------------------------ virtual asset origin

    /**
     * Serves everything under the virtual origin from the APK assets, so the page
     * gets a real https origin instead of file://. That is what lets fetch(), XHR
     * and Three.js loaders work, with no INTERNET permission and no socket.
     */
    private fun serveAsset(request: WebResourceRequest): WebResourceResponse {
        val raw = request.url.path ?: "/"
        val path = if (raw.isEmpty() || raw == "/") "index.html" else raw.removePrefix("/")
        val mime = mimeFor(path)
        val opened = openAsset(path)
        if (opened == null) {
            lastAssetMiss = path
            return notFound()
        }
        val total = opened.first
        val stream = opened.second
        val headers = HashMap<String, String>()
        headers["Content-Type"] = mime
        headers["Accept-Ranges"] = "bytes"
        headers["Cache-Control"] = "no-cache"
        val etag = "\"" + total.toString(16) + "-" + installStamp.toString(16) + "\""
        headers["ETag"] = etag
        val askedForRange = !request.requestHeaders?.entries?.firstOrNull {
            it.key.equals("Range", true)
        }?.value.isNullOrBlank()
        val ifNoneMatch = request.requestHeaders?.entries?.firstOrNull {
            it.key.equals("If-None-Match", true)
        }?.value
        if (!askedForRange && ifNoneMatch != null && ifNoneMatch.trim() == etag) {
            try {
                stream.close()
            } catch (t: Throwable) {
            }
            return WebResourceResponse(mime, null, 304, "Not Modified", headers,
                ByteArrayInputStream(ByteArray(0)))
        }

        var start = 0L
        var end = total - 1
        var partial = false
        val rangeHeader = request.requestHeaders?.entries?.firstOrNull {
            it.key.equals("Range", true)
        }?.value
        if (!rangeHeader.isNullOrBlank()) {
            val m = RANGE.find(rangeHeader)
            if (m != null) {
                val from = m.groupValues[1]
                val to = m.groupValues[2]
                if (from.isNotEmpty()) {
                    start = from.toLong()
                    if (to.isNotEmpty()) end = minOf(to.toLong(), total - 1)
                } else if (to.isNotEmpty()) {
                    start = maxOf(0L, total - to.toLong())
                    end = total - 1
                }
                if (start < 0L || start > end || start >= total) {
                    try {
                        stream.close()
                    } catch (t: Throwable) {
                    }
                    headers["Content-Range"] = "bytes */" + total
                    return WebResourceResponse(mime, null, 416, "Range Not Satisfiable",
                        headers, ByteArrayInputStream(ByteArray(0)))
                }
                partial = true
            }
        }

        val length = end - start + 1
        var skipped = 0L
        while (skipped < start) {
            val got = try {
                stream.skip(start - skipped)
            } catch (t: Throwable) {
                0L
            }
            if (got > 0L) {
                skipped += got
            } else {
                if (stream.read() < 0) break
                skipped += 1L
            }
        }
        headers["Content-Length"] = length.toString()
        if (partial) headers["Content-Range"] = "bytes " + start + "-" + end + "/" + total
        val status = if (partial) 206 else 200
        val reason = if (partial) "Partial Content" else "OK"
        if (request.method.equals("HEAD", true)) {
            try {
                stream.close()
            } catch (t: Throwable) {
            }
            return WebResourceResponse(mime, null, status, reason, headers,
                ByteArrayInputStream(ByteArray(0)))
        }
        return WebResourceResponse(mime, null, status, reason, headers,
            LimitedStream(stream, length))
    }

    private fun notFound(): WebResourceResponse {
        val headers = HashMap<String, String>()
        headers["Content-Type"] = "text/plain"
        headers["Content-Length"] = "0"
        return WebResourceResponse("text/plain", null, 404, "Not Found", headers,
            ByteArrayInputStream(ByteArray(0)))
    }

    /** Length plus an open stream, preferring a real file descriptor so ranges are cheap. */
    private fun openAsset(path: String): Pair<Long, InputStream>? {
        try {
            val fd = assets.openFd(path)
            return fd.length to fd.createInputStream()
        } catch (t: Throwable) {
        }
        try {
            val bytes = assets.open(path).use { it.readBytes() }
            return bytes.size.toLong() to ByteArrayInputStream(bytes)
        } catch (t: Throwable) {
        }
        return null
    }

    private fun mimeFor(path: String): String {
        val ext = path.substringAfterLast('.', "").lowercase(Locale.US)
        return when (ext) {
            "html", "htm" -> "text/html"
            "js", "mjs" -> "application/javascript"
            "css" -> "text/css"
            "json" -> "application/json"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "svg" -> "image/svg+xml"
            "ico" -> "image/x-icon"
            "ktx" -> "image/ktx"
            "glb" -> "model/gltf-binary"
            "gltf" -> "model/gltf+json"
            "bin", "dat" -> "application/octet-stream"
            "mp3" -> "audio/mpeg"
            "ogg", "oga" -> "audio/ogg"
            "wav" -> "audio/wav"
            "m4a", "aac" -> "audio/mp4"
            "webm" -> "audio/webm"
            "mp4" -> "video/mp4"
            "ttf" -> "font/ttf"
            "otf" -> "font/otf"
            "woff" -> "font/woff"
            "woff2" -> "font/woff2"
            "wasm" -> "application/wasm"
            "txt" -> "text/plain; charset=utf-8"
            "xml" -> "application/xml"
            else -> "application/octet-stream"
        }
    }

    private class LimitedStream(
        private val inner: InputStream,
        private var remaining: Long
    ) : InputStream() {
        override fun read(): Int {
            if (remaining <= 0L) return -1
            val b = inner.read()
            if (b >= 0) remaining -= 1
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (remaining <= 0L) return -1
            val want = minOf(len.toLong(), remaining).toInt()
            val n = inner.read(b, off, want)
            if (n > 0) remaining -= n
            return n
        }

        override fun close() {
            try {
                inner.close()
            } catch (t: Throwable) {
            }
        }
    }

    // ------------------------------------------------------------- asset probe

    /** One row per asset group, reported from the page itself, so the phone is the proof. */
    private inner class ProbeBridge {
        @JavascriptInterface
        fun report(group: String, ok: Boolean, detail: String) {
            val line = (if (ok) "✓ " else "✗ ") + group + "   " + detail
            runOnUiThread {
                probeRows[group] = line
                refreshProbeRows()
            }
        }
    }

    private fun runAssetProbe(view: WebView) {
        try {
            showProbePanel()
            view.evaluateJavascript(PROBE_JS, null)
            mark("probe:sent")
        } catch (t: Throwable) {
            extra.append("probe failed: ").append(describe(t)).append("\n")
        }
    }

    private fun showProbePanel() {
        val frame = root ?: return
        val old = probePanel
        if (old != null) {
            try {
                frame.removeView(old)
            } catch (t: Throwable) {
            }
        }
        val panel = LinearLayout(this)
        panel.orientation = LinearLayout.VERTICAL
        panel.setBackgroundColor(Color.parseColor("#D90B1A22"))
        panel.setPadding(28, 22, 28, 22)
        panel.setOnClickListener { dismissProbePanel() }
        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.gravity = android.view.Gravity.TOP or android.view.Gravity.START
        lp.setMargins(24, 88, 24, 24)
        frame.addView(panel, lp)
        probePanel = panel
        refreshProbeRows()
        panel.postDelayed({ dismissProbePanel() }, 25000L)
    }

    private fun dismissProbePanel() {
        val frame = root ?: return
        val panel = probePanel ?: return
        probePanel = null
        try {
            frame.removeView(panel)
        } catch (t: Throwable) {
        }
    }

    private fun refreshProbeRows() {
        val panel = probePanel ?: return
        panel.removeAllViews()
        val title = TextView(this)
        title.text = "assets · " + BUILD_TAG
        title.setTextColor(Color.parseColor("#9FE3FF"))
        title.textSize = 11f
        panel.addView(title)
        for (group in PROBE_GROUPS) {
            val row = TextView(this)
            row.text = probeRows[group] ?: ("… " + group)
            row.setTextColor(Color.WHITE)
            row.textSize = 11f
            row.typeface = Typeface.MONOSPACE
            panel.addView(row)
        }
    }

    private fun appendProbeInfo(sb: StringBuilder) {
        sb.append("---- assets over ").append(VIRTUAL_ORIGIN).append(" ----\n")
        if (probeRows.isEmpty()) sb.append("probe has not reported yet\n")
        sb.append("last asset miss: ").append(lastAssetMiss ?: "none").append("\n")
        for (group in PROBE_GROUPS) {
            sb.append(probeRows[group] ?: ("… " + group)).append("\n")
        }
        sb.append("\n")
    }

    private companion object {
        const val BUILD_TAG = "1.25.0"
        const val VIRTUAL_HOST = "appassets.androidplatform.net"
        const val VIRTUAL_ORIGIN = "https://appassets.androidplatform.net"
        val RANGE: Regex = Regex("bytes=(\\d*)-(\\d*)")
        val PROBE_GROUPS = arrayOf("index.html", "tex/", "models/", "audio/", "range 206",
            "glb cold", "glb warm", "webp cold", "webp warm")
        val PROBE_JS: String = """
            (function () {
              function send(g, ok, d) { try { SayadProbe.report(g, ok, d); } catch (e) {} }
              function one(path, key, mode) {
                var t0 = performance.now();
                return fetch(path, { cache: mode }).then(function (r) {
                  if (!r.ok) throw new Error("HTTP " + r.status);
                  return r.arrayBuffer().then(function (b) {
                    return { ms: Math.round(performance.now() - t0),
                             kb: Math.round(b.byteLength / 1024), status: r.status };
                  });
                }).then(function (o) {
                  send(key, true, o.ms + " ms · " + o.kb + " KB · HTTP " + o.status);
                }).catch(function (e) {
                  send(key, false, String((e && e.message) || e));
                });
              }
              var items = [["index.html", "index.html"], ["tex/", "tex/probe.json"],
                           ["models/", "models/placeholder.txt"], ["audio/", "audio/placeholder.txt"]];
              for (var i = 0; i < items.length; i++) {
                (function (it) {
                  fetch(it[1], { cache: "no-store" }).then(function (r) {
                    if (!r.ok) throw new Error("HTTP " + r.status);
                    return r.arrayBuffer();
                  }).then(function (b) {
                    send(it[0], true, b.byteLength + " B");
                  }).catch(function (e) {
                    send(it[0], false, String((e && e.message) || e));
                  });
                })(items[i]);
              }
              fetch("tex/probe.json", { headers: { Range: "bytes=0-3" }, cache: "no-store" })
                .then(function (r) {
                  if (r.status !== 206) throw new Error("HTTP " + r.status + ", want 206");
                  return r.arrayBuffer();
                }).then(function (b) {
                  send("range 206", true, b.byteLength + " B");
                }).catch(function (e) {
                  send("range 206", false, String((e && e.message) || e));
                });
              one("models/probe_1mb.glb", "glb cold", "reload").then(function () {
                return one("models/probe_1mb.glb", "glb warm", "default");
              });
              one("tex/probe_1mb.webp", "webp cold", "reload").then(function () {
                return one("tex/probe_1mb.webp", "webp warm", "default");
              });
            })();
        """.trimIndent()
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
