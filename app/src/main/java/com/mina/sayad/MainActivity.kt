package com.mina.sayad

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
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

/**
 * Plain full-screen shell for the bundled fishing game (assets/index.html).
 *
 * Deliberately boring: a platform Activity, no AndroidX, no lifecycle library,
 * no API call that needs a version guard. Nothing here is allowed to kill the
 * app silently: every startup step is wrapped and any failure is drawn on the
 * screen as selectable text so it can be read and sent back.
 */
class MainActivity : Activity() {

    private var root: FrameLayout? = null
    private var webView: WebView? = null
    private var problem: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        recordUncaughtExceptions()
        try {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
            hideSystemBars()
            showGame()
            showPreviousCrashIfAny()
        } catch (t: Throwable) {
            showProblem("مقدرتش أفتح اللعبة", describe(t), false)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun showGame() {
        val frame = root ?: FrameLayout(this).also {
            it.setBackgroundColor(BACKGROUND)
            root = it
            setContentView(it)
        }
        if (webView != null) return

        val view: WebView
        try {
            view = WebView(this)
        } catch (t: Throwable) {
            showProblem(
                "متصفح النظام مش متاح",
                "التطبيق محتاج \"Android System WebView\" أو \"Chrome\" مثبّت ومحدّث على التليفون.\n\n" + describe(t),
                false
            )
            return
        }

        view.setBackgroundColor(BACKGROUND)
        view.overScrollMode = View.OVER_SCROLL_NEVER
        view.isLongClickable = false
        view.isVerticalScrollBarEnabled = false
        view.isHorizontalScrollBarEnabled = false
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
            // Settings are best effort; a missing setter must not stop the game.
        }
        view.webViewClient = GameClient()
        webView = view
        frame.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        try {
            view.loadUrl("file:///android_asset/index.html")
        } catch (t: Throwable) {
            showProblem("مقدرتش أحمّل اللعبة", describe(t), false)
        }
    }

    private inner class GameClient : WebViewClient() {

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            val crashed = try {
                detail.didCrash()
            } catch (t: Throwable) {
                false
            }
            detach(view)
            showProblem(
                if (crashed) "محرّك العرض قفل" else "النظام قفل محرّك العرض",
                (if (crashed)
                    "عملية عرض الصفحة (WebView) عملت كراش أثناء تشغيل اللعبة. غالبًا ده بسبب كرت الشاشة أو نسخة WebView قديمة."
                else
                    "النظام قفل عملية العرض، غالبًا لضغط على الذاكرة.") +
                    "\n\nجرّب تحديث \"Android System WebView\" و\"Chrome\" من Google Play، وبعدها افتح التطبيق تاني.\n\n" +
                    "التفاصيل: didCrash=" + crashed,
                false
            )
            return true
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) {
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
                showProblem("اللعبة مش بتحمّل", "كود الخطأ: $code\n$text", false)
            }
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

    /** Draws the failure on screen instead of letting the process die. */
    private fun showProblem(title: String, body: String, offerContinue: Boolean) {
        try {
            val box = LinearLayout(this)
            box.orientation = LinearLayout.VERTICAL
            box.setPadding(48, 96, 48, 96)
            box.setBackgroundColor(BACKGROUND)

            val heading = TextView(this)
            heading.text = title
            heading.setTextColor(Color.WHITE)
            heading.textSize = 19f
            heading.typeface = Typeface.DEFAULT_BOLD
            box.addView(heading)

            val detail = TextView(this)
            detail.text = body
            detail.setTextColor(ACCENT)
            detail.textSize = 12f
            detail.typeface = Typeface.MONOSPACE
            detail.setTextIsSelectable(true)
            detail.setPadding(0, 32, 0, 32)
            box.addView(detail)

            if (offerContinue) {
                val button = Button(this)
                button.text = "متابعة"
                button.setOnClickListener { dismissProblem() }
                box.addView(button)
            }

            val scroll = ScrollView(this)
            scroll.setBackgroundColor(BACKGROUND)
            scroll.addView(box)

            val frame = root ?: FrameLayout(this).also {
                it.setBackgroundColor(BACKGROUND)
                root = it
                setContentView(it)
            }
            frame.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            scroll.bringToFront()
            problem = scroll
        } catch (t: Throwable) {
            try {
                val fallback = TextView(this)
                fallback.text = title + "\n\n" + body
                fallback.setTextColor(Color.WHITE)
                fallback.setBackgroundColor(BACKGROUND)
                fallback.setTextIsSelectable(true)
                setContentView(fallback)
            } catch (ignored: Throwable) {
            }
        }
    }

    private fun dismissProblem() {
        val view = problem
        problem = null
        if (view != null) {
            try {
                (view.parent as? ViewGroup)?.removeView(view)
            } catch (t: Throwable) {
            }
        }
        hideSystemBars()
    }

    /** Shows the trace of the previous run's crash once, then forgets it. */
    private fun showPreviousCrashIfAny() {
        try {
            val file = File(filesDir, "last_crash.txt")
            if (!file.exists()) return
            val text = file.readText()
            file.delete()
            if (text.isNotBlank()) {
                showProblem("التطبيق قفل في المرة اللي فاتت", text, true)
            }
        } catch (t: Throwable) {
        }
    }

    /** Keeps the last crash on disk so the next launch can show it. */
    private fun recordUncaughtExceptions() {
        try {
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                try {
                    File(filesDir, "last_crash.txt").writeText("thread: " + thread.name + "\n" + describe(error))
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
        val BACKGROUND: Int = Color.parseColor("#0B1A22")
        val ACCENT: Int = Color.parseColor("#B8D8E8")
    }
}
