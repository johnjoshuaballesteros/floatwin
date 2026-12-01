package com.example.floatwin

import android.annotation.SuppressLint
import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.view.*
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*

class FloatingService : Service() {

    companion object {
        val SITES = listOf(
            "Facebook" to "https://m.facebook.com",
            "Messenger" to "https://www.messenger.com",
            "YouTube" to "https://m.youtube.com",
            "Instagram" to "https://www.instagram.com",
            "TikTok" to "https://www.tiktok.com",
            "X" to "https://x.com",
            "Gmail" to "https://mail.google.com",
            "Google" to "https://www.google.com",
            "Maps" to "https://www.google.com/maps",
            "Telegram" to "https://web.telegram.org/a",
            "Discord" to "https://discord.com/app",
            "Reddit" to "https://www.reddit.com",
            "Spotify" to "https://open.spotify.com",
            "Claude" to "https://claude.ai",
            "Translate" to "https://translate.google.com"
        )
    }

    private lateinit var wm: WindowManager
    private var window: LinearLayout? = null
    private var bubble: TextView? = null
    private var web: WebView? = null
    private lateinit var wlp: WindowManager.LayoutParams
    private lateinit var blp: WindowManager.LayoutParams
    private var focusable = false

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        startForeground(1, buildNotification())
        if (window == null) {
            wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            buildWindow(intent?.getStringExtra("url") ?: "https://m.facebook.com")
            buildBubble()
        }
        return START_STICKY
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("float", "Floating window", NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, FloatingService::class.java).setAction("STOP"),
            PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, "float")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("Floating window active")
            .setContentText("I-tap para i-stop")
            .setContentIntent(stop)
            .build()
    }

    private fun overlayParams(w: Int, h: Int, focus: Boolean): WindowManager.LayoutParams {
        var f = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        if (!focus) f = f or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        return WindowManager.LayoutParams(
            w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, f, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
    }

    @SuppressLint("ClickableViewAccessibility", "SetJavaScriptEnabled")
    private fun buildWindow(url: String) {
        val bg = GradientDrawable().apply {
            setColor(Color.WHITE); cornerRadius = dp(12).toFloat(); setStroke(dp(1), Color.DKGRAY)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = bg; clipToOutline = true
            outlineProvider = ViewOutlineProvider.BACKGROUND
        }

        // Title bar (drag handle + buttons)
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setBackgroundColor(Color.parseColor("#1877F2"))
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), 0, dp(4), 0)
        }
        val title = TextView(this).apply {
            text = "⠿ Drag"; setTextColor(Color.WHITE); textSize = 13f
        }
        bar.addView(title, LinearLayout.LayoutParams(0, dp(40), 1f))

        fun btn(label: String, action: () -> Unit) = TextView(this).apply {
            text = label; setTextColor(Color.WHITE); textSize = 18f; gravity = Gravity.CENTER
            setOnClickListener { action() }
        }.also { bar.addView(it, LinearLayout.LayoutParams(dp(40), dp(40))) }

        btn("‹") { web?.goBack() }
        btn("⌨") { toggleFocus() }                     // keyboard / game mode
        btn("−") { window?.visibility = View.GONE; bubble?.visibility = View.VISIBLE }
        btn("✕") { stopSelf() }
        root.addView(bar)

        // Row ng apps na pwedeng palitan habang naka-float
        val chips = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(dp(4), dp(3), dp(4), dp(3))
        }
        SITES.forEach { (name, link) ->
            chips.addView(TextView(this).apply {
                text = name; textSize = 12f; setTextColor(Color.parseColor("#1877F2"))
                setPadding(dp(10), dp(6), dp(10), dp(6))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#E7F0FF")); cornerRadius = dp(14).toFloat()
                }
                setOnClickListener { web?.loadUrl(link) }
            }, LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        root.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; addView(chips)
        }, LinearLayout.LayoutParams(-1, -2))

        // WebView
        val wv = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = WebViewClient()
            loadUrl(url)
        }
        web = wv
        root.addView(wv, LinearLayout.LayoutParams(-1, 0, 1f))

        // Resize handle
        val handle = TextView(this).apply {
            text = "◢"; gravity = Gravity.END; setPadding(0, 0, dp(6), 0)
            setTextColor(Color.GRAY); textSize = 16f
        }
        root.addView(handle, LinearLayout.LayoutParams(-1, dp(24)))

        wlp = overlayParams(dp(300), dp(450), false).apply { x = dp(20); y = dp(100) }

        // Drag
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f
        title.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = wlp.x; sy = wlp.y; tx = e.rawX; ty = e.rawY }
                MotionEvent.ACTION_MOVE -> {
                    wlp.x = sx + (e.rawX - tx).toInt(); wlp.y = sy + (e.rawY - ty).toInt()
                    wm.updateViewLayout(root, wlp)
                }
            }
            true
        }
        // Resize
        var sw = 0; var sh = 0
        handle.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sw = wlp.width; sh = wlp.height; tx = e.rawX; ty = e.rawY }
                MotionEvent.ACTION_MOVE -> {
                    wlp.width = (sw + (e.rawX - tx).toInt()).coerceAtLeast(dp(180))
                    wlp.height = (sh + (e.rawY - ty).toInt()).coerceAtLeast(dp(220))
                    wm.updateViewLayout(root, wlp)
                }
            }
            true
        }

        window = root
        wm.addView(root, wlp)
    }

    // Toggle: focusable (para makapag-type) vs not-focusable (para hindi maistorbo yung game)
    private fun toggleFocus() {
        focusable = !focusable
        val flags = if (focusable)
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        else
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        wlp.flags = flags
        wm.updateViewLayout(window, wlp)
        Toast.makeText(this, if (focusable) "Keyboard ON" else "Keyboard OFF (game mode)", Toast.LENGTH_SHORT).show()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildBubble() {
        val b = TextView(this).apply {
            text = "FB"; setTextColor(Color.WHITE); textSize = 16f; gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#1877F2")) }
            visibility = View.GONE
        }
        blp = overlayParams(dp(56), dp(56), false).apply { x = dp(10); y = dp(200) }
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var moved = false
        b.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = blp.x; sy = blp.y; tx = e.rawX; ty = e.rawY; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    if (Math.abs(e.rawX - tx) > 10 || Math.abs(e.rawY - ty) > 10) moved = true
                    blp.x = sx + (e.rawX - tx).toInt(); blp.y = sy + (e.rawY - ty).toInt()
                    wm.updateViewLayout(b, blp)
                }
                MotionEvent.ACTION_UP -> if (!moved) {
                    b.visibility = View.GONE; window?.visibility = View.VISIBLE
                }
            }
            true
        }
        bubble = b
        wm.addView(b, blp)
    }

    override fun onDestroy() {
        web?.destroy()
        window?.let { wm.removeView(it) }
        bubble?.let { wm.removeView(it) }
        window = null; bubble = null
        super.onDestroy()
    }
}
