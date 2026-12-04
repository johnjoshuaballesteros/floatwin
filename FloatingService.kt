package com.example.floatwin

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.*
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import kotlin.math.abs

class FloatingService : Service() {

    data class Site(
        val name: String, val icon: String, val url: String,
        val pkg: String? = null, val desktop: Boolean = false
    )

    companion object {
        const val FLOAT = 0
        const val LEFT = 1
        const val RIGHT = 2
        const val DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

        val SITES = listOf(
            Site("Facebook", "📘", "https://m.facebook.com", "com.facebook.katana"),
            // messenger.com ay sarado na (Abril 2026) -> facebook.com/messages
            Site("Messenger", "💬", "https://www.facebook.com/messages", "com.facebook.orca", desktop = true),
            Site("YouTube", "▶️", "https://m.youtube.com", "com.google.android.youtube"),
            Site("Instagram", "📷", "https://www.instagram.com", "com.instagram.android"),
            Site("TikTok", "🎵", "https://www.tiktok.com", "com.zhiliaoapp.musically"),
            Site("X", "✖️", "https://x.com", "com.twitter.android"),
            Site("Gmail", "✉️", "https://mail.google.com", "com.google.android.gm"),
            Site("Google", "🔎", "https://www.google.com", "com.google.android.googlequicksearchbox"),
            Site("Maps", "🗺️", "https://www.google.com/maps", "com.google.android.apps.maps"),
            Site("Telegram", "✈️", "https://web.telegram.org/a", "org.telegram.messenger"),
            Site("WhatsApp", "🟢", "https://web.whatsapp.com", "com.whatsapp", desktop = true),
            Site("Discord", "👾", "https://discord.com/app", "com.discord"),
            Site("Reddit", "👽", "https://www.reddit.com", "com.reddit.frontpage"),
            Site("Spotify", "🎧", "https://open.spotify.com", "com.spotify.music"),
            Site("Claude", "✨", "https://claude.ai", "com.anthropic.claude"),
            Site("Translate", "🌐", "https://translate.google.com", "com.google.android.apps.translate")
        )
    }

    // ---- Kulay ----
    private val C_BG = Color.parseColor("#0F172A")
    private val C_BAR = Color.parseColor("#1E293B")
    private val C_CHIP = Color.parseColor("#273449")
    private val C_LINE = Color.parseColor("#334155")
    private val C_MUTED = Color.parseColor("#94A3B8")
    private val C_TEXT = Color.parseColor("#CBD5E1")
    private val BLUE = Color.parseColor("#2563EB")
    private val VIOLET = Color.parseColor("#7C3AED")

    // ---- State ----
    private lateinit var wm: WindowManager
    private lateinit var prefs: SharedPreferences
    private var panel: Panel? = null
    private var bubble: TextView? = null
    private lateinit var plp: WindowManager.LayoutParams
    private lateinit var blp: WindowManager.LayoutParams
    private lateinit var web: WebView
    private lateinit var titleText: TextView
    private lateinit var progressHolder: FrameLayout
    private lateinit var progressBar: View
    private lateinit var grabL: TextView
    private lateinit var grabR: TextView
    private lateinit var resizeRow: TextView
    private lateinit var bgDrawable: GradientDrawable
    private val chips = mutableListOf<TextView>()
    private var defaultUA = ""
    private var current = 0
    private var mode = RIGHT
    private var expanded = true
    private var bubbleSide = RIGHT
    private var gameLock = false
    private var focusableNow = false
    private var realApp = false
    private var alphaIdx = 0
    private val alphas = floatArrayOf(1f, 0.85f, 0.7f)

    private var dockW = 0
    private var dockY = 0
    private var floatW = 0
    private var floatH = 0
    private var floatX = 0
    private var floatY = 0
    private var bubbleY = 0

    // ---- Helpers ----
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, r: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(r).toFloat()
    }

    private fun screen(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.currentWindowMetrics.bounds
            Pair(b.width(), b.height())
        } else {
            val dm = resources.displayMetrics
            Pair(dm.widthPixels, dm.heightPixels)
        }
    }

    private fun statusH(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    private fun baseFlags() = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH

    private fun newLp(w: Int, h: Int, flags: Int) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START }

    override fun onBind(i: Intent?): IBinder? = null

    // ---- Lifecycle ----
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "STOP" -> { stopSelf(); return START_NOT_STICKY }
            "SHOW" -> { if (panel != null) expand(); return START_STICKY }
        }
        startForeground(1, buildNotification())
        val url = intent?.getStringExtra("url")
        if (panel == null) {
            wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            prefs = getSharedPreferences("floatwin", MODE_PRIVATE)
            loadPrefs()
            buildPanel()
            buildBubble()
            if (url != null) openUrl(url) else selectSite(current, false)
            expand()
        } else if (url != null) {
            openUrl(url)
            expand()
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (panel == null) return
        if (expanded) applyMode() else collapse()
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
        val show = PendingIntent.getService(
            this, 1, Intent(this, FloatingService::class.java).setAction("SHOW"),
            PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, "float")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("FloatWin is running")
            .setContentText("I-tap para ipakita ang panel")
            .setContentIntent(show)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stop)
            .build()
    }

    // ---- Prefs ----
    private fun loadPrefs() {
        mode = prefs.getInt("mode", RIGHT)
        dockW = prefs.getInt("dockW", dp(300))
        dockY = prefs.getInt("dockY", statusH() + dp(80))
        floatW = prefs.getInt("floatW", dp(300))
        floatH = prefs.getInt("floatH", dp(450))
        floatX = prefs.getInt("floatX", dp(20))
        floatY = prefs.getInt("floatY", dp(120))
        bubbleSide = prefs.getInt("bubbleSide", RIGHT)
        bubbleY = prefs.getInt("bubbleY", dp(240))
        alphaIdx = prefs.getInt("alpha", 0).coerceIn(0, alphas.size - 1)
        current = prefs.getInt("site", 0).coerceIn(0, SITES.size - 1)
    }

    private fun savePrefs() {
        prefs.edit()
            .putInt("mode", mode).putInt("dockW", dockW).putInt("dockY", dockY)
            .putInt("floatW", floatW).putInt("floatH", floatH)
            .putInt("floatX", floatX).putInt("floatY", floatY)
            .putInt("bubbleSide", bubbleSide).putInt("bubbleY", bubbleY)
            .putInt("alpha", alphaIdx).putInt("site", current)
            .apply()
    }

    // ---- Panel na may focus logic ----
    private inner class Panel(ctx: Context) : LinearLayout(ctx) {
        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> setFocusableWindow(true)      // para makapag-type
                MotionEvent.ACTION_OUTSIDE -> setFocusableWindow(false)  // balik sa game
            }
            return super.dispatchTouchEvent(ev)
        }

        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP && web.canGoBack()) web.goBack()
                return true
            }
            return super.dispatchKeyEvent(event)
        }
    }

    private fun setFocusableWindow(f: Boolean) {
        val p = panel ?: return
        val want = f && !gameLock
        if (want == focusableNow) return
        focusableNow = want
        plp.flags = if (want) baseFlags() else baseFlags() or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        try { wm.updateViewLayout(p, plp) } catch (_: Exception) {}
    }

    private fun updatePanel() {
        val p = panel ?: return
        try { wm.updateViewLayout(p, plp) } catch (_: Exception) {}
    }

    // ---- Build UI ----
    @SuppressLint("SetJavaScriptEnabled")
    private fun buildPanel() {
        val p = Panel(this).apply {
            orientation = LinearLayout.HORIZONTAL
            clipToOutline = true
            outlineProvider = ViewOutlineProvider.BACKGROUND
        }
        bgDrawable = GradientDrawable().apply { setColor(C_BG); setStroke(dp(1), C_LINE) }
        p.background = bgDrawable

        fun makeGrab(): TextView = TextView(this).apply {
            text = "⋮"; gravity = Gravity.CENTER; setTextColor(C_MUTED); textSize = 18f
            setBackgroundColor(C_BAR); visibility = View.GONE
        }
        grabL = makeGrab()
        grabR = makeGrab()
        attachGrab(grabL, true)
        attachGrab(grabR, false)

        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // --- Title bar ---
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setBackgroundColor(C_BAR)
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), 0, dp(2), 0)
        }
        titleText = TextView(this).apply {
            text = "⠿  FloatWin"; setTextColor(Color.WHITE); textSize = 13f; maxLines = 1
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        bar.addView(titleText, LinearLayout.LayoutParams(0, dp(40), 1f))
        attachDrag(titleText)

        fun barBtn(label: String, onClick: () -> Unit) {
            val tv = TextView(this).apply {
                text = label; setTextColor(C_TEXT); textSize = 18f; gravity = Gravity.CENTER
            }
            tv.setOnClickListener { onClick() }
            bar.addView(tv, LinearLayout.LayoutParams(dp(38), dp(40)))
        }
        barBtn("⇔") { cycleMode() }
        barBtn("−") { collapse() }
        barBtn("✕") { stopSelf() }
        content.addView(bar)

        // --- Pills at chips ---
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        fun pill(label: String, onClick: (TextView) -> Unit): TextView {
            val tv = TextView(this).apply {
                text = label; textSize = 13f; setTextColor(C_TEXT); gravity = Gravity.CENTER
                setPadding(dp(11), dp(6), dp(11), dp(6)); background = rounded(C_CHIP, 12)
            }
            tv.setOnClickListener { onClick(tv) }
            row.addView(tv, LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(3), 0, dp(3), 0) })
            return tv
        }

        pill("‹") { if (web.canGoBack()) web.goBack() }
        pill("⟳") { web.reload() }
        pill("WEB") { b ->
            realApp = !realApp
            b.text = if (realApp) "APP" else "WEB"
            b.background = rounded(if (realApp) BLUE else C_CHIP, 12)
            toast(
                if (realApp) "APP mode: bubuksan ang TUNAY na app sa maliit na window (kailangan ng freeform support ng phone)"
                else "WEB mode: bubukas sa loob ng panel"
            )
        }
        pill("◐") {
            alphaIdx = (alphaIdx + 1) % alphas.size
            panel?.alpha = alphas[alphaIdx]
            savePrefs()
        }
        pill("🎮") { b ->
            gameLock = !gameLock
            b.background = rounded(if (gameLock) BLUE else C_CHIP, 12)
            setFocusableWindow(false)
            toast(
                if (gameLock) "Game mode ON: hindi aagawin ang focus ng game (hindi makakapag-type)"
                else "Game mode OFF: makakapag-type ka na sa panel"
            )
        }
        row.addView(View(this).apply { setBackgroundColor(C_LINE) },
            LinearLayout.LayoutParams(dp(1), dp(20)).apply { setMargins(dp(4), 0, dp(4), 0) })

        SITES.forEachIndexed { i, s ->
            val tv = pill("${s.icon} ${s.name}") { selectSite(i, true) }
            chips.add(tv)
        }
        content.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; addView(row)
        }, LinearLayout.LayoutParams(-1, -2))

        // --- Loading bar ---
        progressHolder = FrameLayout(this)
        progressBar = View(this).apply { setBackgroundColor(Color.parseColor("#60A5FA")); visibility = View.GONE }
        progressHolder.addView(progressBar, FrameLayout.LayoutParams(0, dp(3)))
        content.addView(progressHolder, LinearLayout.LayoutParams(-1, dp(3)))

        // --- WebView ---
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val scheme = request.url.scheme ?: return true
                    return !(scheme == "http" || scheme == "https")
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    showProgress(newProgress)
                }
            }
        }
        defaultUA = web.settings.userAgentString
        content.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))

        // --- Resize handle (float mode) ---
        resizeRow = TextView(this).apply {
            text = "◢"; gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(0, 0, dp(8), 0); setTextColor(C_MUTED); textSize = 16f
            setBackgroundColor(C_BAR)
        }
        attachFloatResize(resizeRow)
        content.addView(resizeRow, LinearLayout.LayoutParams(-1, dp(24)))

        p.addView(grabL, LinearLayout.LayoutParams(dp(18), -1))
        p.addView(content, LinearLayout.LayoutParams(0, -1, 1f))
        p.addView(grabR, LinearLayout.LayoutParams(dp(18), -1))
        p.alpha = alphas[alphaIdx]

        plp = newLp(dp(300), dp(450), baseFlags() or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE).apply {
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        panel = p
        layoutForMode()
        wm.addView(p, plp)
    }

    private fun showProgress(p: Int) {
        val w = progressHolder.width * p / 100
        progressBar.layoutParams = FrameLayout.LayoutParams(w, dp(3))
        progressBar.visibility = if (p in 1..99) View.VISIBLE else View.GONE
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildBubble() {
        val size = dp(52)
        val b = TextView(this).apply {
            text = "FW"; setTextColor(Color.WHITE); textSize = 15f; gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(BLUE, VIOLET))
                .apply { shape = GradientDrawable.OVAL }
            elevation = dp(6).toFloat()
            visibility = View.GONE
        }
        blp = newLp(
            size, size,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        )
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var moved = false
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        b.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { sx = blp.x; sy = blp.y; tx = e.rawX; ty = e.rawY; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(e.rawX - tx) > slop || abs(e.rawY - ty) > slop) moved = true
                    if (moved) {
                        val h = screen().second
                        blp.x = sx + (e.rawX - tx).toInt()
                        blp.y = (sy + (e.rawY - ty).toInt()).coerceIn(statusH(), h - size)
                        try { wm.updateViewLayout(b, blp) } catch (_: Exception) {}
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved) expand() else snapBubble()
            }
            true
        }
        bubble = b
        wm.addView(b, blp)
    }

    private fun snapBubble() {
        val b = bubble ?: return
        val w = screen().first
        val size = dp(52)
        val target = if (blp.x + size / 2 < w / 2) -dp(16) else w - size + dp(16)
        bubbleSide = if (target < 0) LEFT else RIGHT
        bubbleY = blp.y
        savePrefs()
        ValueAnimator.ofInt(blp.x, target).apply {
            duration = 180
            addUpdateListener {
                blp.x = it.animatedValue as Int
                try { wm.updateViewLayout(b, blp) } catch (_: Exception) {}
            }
            start()
        }
    }

    // ---- Drag / resize ----
    @SuppressLint("ClickableViewAccessibility")
    private fun attachDrag(handle: View) {
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var dragging = false
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { sx = plp.x; sy = plp.y; tx = e.rawX; ty = e.rawY; dragging = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - tx
                    val dy = e.rawY - ty
                    if (!dragging && (abs(dx) > slop || abs(dy) > slop)) dragging = true
                    if (dragging) {
                        val h = screen().second
                        val top = statusH()
                        plp.x = sx + dx.toInt()
                        plp.y = (sy + dy.toInt()).coerceIn(top, (h - dp(60)).coerceAtLeast(top))
                        updatePanel()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) dropPanel(e.rawX)
            }
            true
        }
    }

    // Bitawan sa gilid -> dumidikit. Bitawan sa gitna -> floating.
    private fun dropPanel(rawX: Float) {
        val w = screen().first
        when {
            rawX < w * 0.12f -> { dockY = plp.y; mode = LEFT }
            rawX > w * 0.88f -> { dockY = plp.y; mode = RIGHT }
            else -> {
                floatX = plp.x; floatY = plp.y
                floatW = plp.width.coerceAtMost(dp(360))
                floatH = plp.height.coerceAtMost(dp(540))
                mode = FLOAT
            }
        }
        applyMode()
        savePrefs()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachGrab(grab: View, isLeftStrip: Boolean) {
        var w0 = 0; var tx = 0f
        grab.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { w0 = plp.width; tx = e.rawX }
                MotionEvent.ACTION_MOVE -> {
                    val sw = screen().first
                    val dx = (e.rawX - tx).toInt()
                    val nw = (if (isLeftStrip) w0 - dx else w0 + dx).coerceIn(dp(220), (sw * 0.92f).toInt())
                    plp.width = nw
                    plp.x = if (isLeftStrip) sw - nw else 0
                    dockW = nw
                    updatePanel()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> savePrefs()
            }
            true
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachFloatResize(handle: View) {
        var w0 = 0; var h0 = 0; var tx = 0f; var ty = 0f
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { w0 = plp.width; h0 = plp.height; tx = e.rawX; ty = e.rawY }
                MotionEvent.ACTION_MOVE -> {
                    plp.width = (w0 + (e.rawX - tx).toInt()).coerceAtLeast(dp(200))
                    plp.height = (h0 + (e.rawY - ty).toInt()).coerceAtLeast(dp(240))
                    floatW = plp.width; floatH = plp.height
                    updatePanel()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> savePrefs()
            }
            true
        }
    }

    // ---- Mode / layout ----
    private fun cycleMode() {
        val next = when (mode) { FLOAT -> LEFT; LEFT -> RIGHT; else -> FLOAT }
        if (mode == FLOAT) {
            floatX = plp.x; floatY = plp.y; floatW = plp.width; floatH = plp.height
        } else {
            dockY = plp.y; dockW = plp.width
        }
        mode = next
        applyMode()
        savePrefs()
    }

    private fun layoutForMode() {
        val (w, h) = screen()
        val top = statusH()
        if (mode == FLOAT) {
            plp.width = floatW.coerceIn(dp(200), w)
            plp.height = floatH.coerceIn(dp(240), (h - top).coerceAtLeast(dp(240)))
            plp.x = floatX.coerceIn(0, (w - plp.width).coerceAtLeast(0))
            plp.y = floatY.coerceIn(top, (h - plp.height).coerceAtLeast(top))
        } else {
            plp.width = dockW.coerceIn(dp(220), (w * 0.92f).toInt())
            plp.height = ((h - top) * 0.8f).toInt()
            plp.x = if (mode == LEFT) 0 else w - plp.width
            plp.y = dockY.coerceIn(top, (h - plp.height).coerceAtLeast(top))
        }
        grabL.visibility = if (mode == RIGHT) View.VISIBLE else View.GONE
        grabR.visibility = if (mode == LEFT) View.VISIBLE else View.GONE
        resizeRow.visibility = if (mode == FLOAT) View.VISIBLE else View.GONE
        bgDrawable.cornerRadius = if (mode == FLOAT) dp(14).toFloat() else 0f
        panel?.invalidateOutline()
    }

    private fun applyMode() {
        layoutForMode()
        updatePanel()
    }

    // ---- Expand / collapse ----
    private fun expand() {
        val p = panel ?: return
        expanded = true
        if (mode != FLOAT) mode = bubbleSide     // dumikit sa gilid kung nasaan ang bubble
        bubble?.visibility = View.GONE
        p.visibility = View.VISIBLE
        applyMode()
        savePrefs()
    }

    private fun collapse() {
        val b = bubble ?: return
        val (w, h) = screen()
        expanded = false
        bubbleSide = when (mode) {
            LEFT -> LEFT
            RIGHT -> RIGHT
            else -> if (plp.x + plp.width / 2 < w / 2) LEFT else RIGHT
        }
        val size = dp(52)
        blp.x = if (bubbleSide == LEFT) -dp(16) else w - size + dp(16)
        blp.y = (plp.y + dp(20)).coerceIn(statusH(), h - dp(100))
        bubbleY = blp.y
        panel?.visibility = View.GONE
        b.visibility = View.VISIBLE
        try { wm.updateViewLayout(b, blp) } catch (_: Exception) {}
        setFocusableWindow(false)
        savePrefs()
    }

    // ---- Sites ----
    private fun styleChip(tv: TextView, selected: Boolean) {
        tv.setTextColor(if (selected) Color.WHITE else C_TEXT)
        tv.background = if (selected)
            GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(BLUE, VIOLET))
                .apply { cornerRadius = dp(12).toFloat() }
        else rounded(C_CHIP, 12)
    }

    private fun selectSite(i: Int, fromTap: Boolean) {
        current = i
        chips.forEachIndexed { idx, tv -> styleChip(tv, idx == i) }
        val s = SITES[i]
        titleText.text = "⠿  ${s.icon} ${s.name}"
        prefs.edit().putInt("site", i).apply()
        if (fromTap && realApp && s.pkg != null && launchReal(s)) return
        web.settings.userAgentString = if (s.desktop) DESKTOP_UA else defaultUA
        web.loadUrl(s.url)
    }

    private fun openUrl(url: String) {
        val i = SITES.indexOfFirst { it.url == url }
        if (i >= 0) {
            selectSite(i, false)
        } else {
            chips.forEach { styleChip(it, false) }
            titleText.text = "⠿  🌐 Custom"
            web.settings.userAgentString = defaultUA
            web.loadUrl(url)
        }
    }

    // Subukang buksan ang TUNAY na app sa freeform window
    private fun launchReal(s: Site): Boolean {
        val freeform = packageManager.hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT) ||
                Settings.Global.getInt(contentResolver, "enable_freeform_support", 0) == 1
        if (!freeform) {
            toast("Walang freeform support ang phone mo, kaya WEB version ang ibubukas. Gamitin ang built-in pop-up/floating window ng phone para sa tunay na app.")
            return false
        }
        val intent = packageManager.getLaunchIntentForPackage(s.pkg!!)
        if (intent == null) {
            toast("Hindi naka-install ang ${s.name}. WEB version ang ibubukas.")
            return false
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        val bounds = Rect(plp.x, plp.y, plp.x + plp.width, plp.y + plp.height)
        return try {
            val opts = ActivityOptions.makeBasic().setLaunchBounds(bounds)
            startActivity(intent, opts.toBundle())
            collapse()
            true
        } catch (e: Exception) {
            toast("Hindi gumana: ${e.message}")
            false
        }
    }

    override fun onDestroy() {
        try { web.destroy() } catch (_: Exception) {}
        panel?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        bubble?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        panel = null; bubble = null
        super.onDestroy()
    }
}
