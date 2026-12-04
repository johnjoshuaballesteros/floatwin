package com.example.floatwin

import android.Manifest
import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*

class MainActivity : Activity() {

    private val BG = Color.parseColor("#0F172A")
    private val CARD = Color.parseColor("#1E293B")
    private val FIELD = Color.parseColor("#334155")
    private val BLUE = Color.parseColor("#2563EB")
    private val VIOLET = Color.parseColor("#7C3AED")
    private val MUTED = Color.parseColor("#94A3B8")

    private lateinit var permBtn: Button

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, r: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(r).toFloat()
    }

    private fun btnParams() = LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(10) }

    private fun primaryButton(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; setTextColor(Color.WHITE); textSize = 15f
        background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(BLUE, VIOLET))
            .apply { cornerRadius = dp(14).toFloat() }
        stateListAnimator = null
        layoutParams = btnParams()
        setOnClickListener { onClick() }
    }

    private fun ghostButton(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; setTextColor(Color.WHITE); textSize = 14f
        background = GradientDrawable().apply {
            setColor(Color.TRANSPARENT); cornerRadius = dp(14).toFloat(); setStroke(dp(1), MUTED)
        }
        stateListAnimator = null
        layoutParams = btnParams()
        setOnClickListener { onClick() }
    }

    private fun label(t: String) = TextView(this).apply {
        text = t; setTextColor(MUTED); textSize = 12f; setPadding(0, 0, 0, dp(6))
    }

    private fun card(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(CARD, 16)
        setPadding(dp(16), dp(14), dp(16), dp(16))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
        views.forEach { addView(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BG
        window.navigationBarColor = BG

        // ---------- Header ----------
        val logo = ImageView(this).apply { setImageResource(R.mipmap.ic_launcher) }
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
            addView(TextView(context).apply {
                text = "FloatWin"; setTextColor(Color.WHITE); textSize = 26f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            addView(TextView(context).apply {
                text = "Side panel • Floating • Multitask"; setTextColor(MUTED); textSize = 13f
            })
        }
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(logo, LinearLayout.LayoutParams(dp(60), dp(60)))
            addView(titles)
        }

        // ---------- Piliin ang app ----------
        val sites = FloatingService.SITES
        val url = EditText(this).apply {
            setText(sites[0].url); hint = "URL (https://...)"
            setTextColor(Color.WHITE); setHintTextColor(MUTED); textSize = 14f
            setSingleLine(true)
            background = rounded(FIELD, 10)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
        }
        val spinner = Spinner(this).apply {
            background = rounded(FIELD, 10)
            adapter = object : ArrayAdapter<String>(
                this@MainActivity, android.R.layout.simple_spinner_item, sites.map { it.icon + "  " + it.name }
            ) {
                init { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    val v = super.getView(position, convertView, parent) as TextView
                    v.setTextColor(Color.WHITE)
                    v.text = "${getItem(position)}   ▾"
                    return v
                }
            }
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    url.setText(sites[pos].url)
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }

        // ---------- Mga button ----------
        permBtn = ghostButton("1. Payagan ang \"Display over other apps\"") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        val start = primaryButton("2. Start Floating Window") {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Payagan muna ang overlay permission", Toast.LENGTH_LONG).show()
            } else {
                val u = url.text.toString().trim().ifEmpty { sites[0].url }
                startForegroundService(Intent(this, FloatingService::class.java).putExtra("url", u))
                moveTaskToBack(true)
            }
        }
        val stop = ghostButton("Stop") {
            startService(Intent(this, FloatingService::class.java).setAction("STOP"))
        }

        val freeformTitle = TextView(this).apply {
            text = "Freeform launcher (experimental)"
            setTextColor(Color.WHITE); textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(dp(4), dp(22), 0, dp(2))
        }
        val freeformNote = TextView(this).apply {
            text = "Subukang buksan ang naka-install na app sa maliit na window. Gagana lang sa phone na may freeform support."
            setTextColor(MUTED); textSize = 12f; setPadding(dp(4), 0, dp(4), dp(8))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(28), dp(16), dp(4))
            addView(headerRow)
            addView(card(label("PILIIN ANG APP / WEBSITE"), spinner, url))
            addView(permBtn)
            addView(start)
            addView(stop)
            addView(freeformTitle)
            addView(freeformNote)
        }

        // ---------- Listahan ng apps ----------
        val pm = packageManager
        val apps = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
        ).sortedBy { it.loadLabel(pm).toString().lowercase() }
        val labels = apps.map { it.loadLabel(pm).toString() }

        val list = ListView(this).apply {
            setBackgroundColor(BG)
            divider = null
            setHeaderDividersEnabled(false)
            addHeaderView(header, null, false)
            adapter = object : ArrayAdapter<String>(
                this@MainActivity, android.R.layout.simple_list_item_1, labels
            ) {
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    val v = super.getView(position, convertView, parent) as TextView
                    v.setTextColor(Color.WHITE); textSizeFix(v)
                    v.setBackgroundColor(Color.TRANSPARENT)
                    v.setPadding(dp(24), dp(14), dp(24), dp(14))
                    return v
                }
            }
            setOnItemClickListener { _, _, pos, _ ->
                val idx = pos - headerViewsCount
                if (idx < 0) return@setOnItemClickListener
                val ai = apps[idx].activityInfo
                val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setClassName(ai.packageName, ai.name)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
                val dm = resources.displayMetrics
                val bounds = Rect(dm.widthPixels / 10, dm.heightPixels / 6,
                    dm.widthPixels * 9 / 10, dm.heightPixels * 2 / 3)
                try {
                    val opts = ActivityOptions.makeBasic().setLaunchBounds(bounds)
                    startActivity(i, opts.toBundle())
                } catch (e: Exception) {
                    Toast.makeText(this@MainActivity, "Hindi supported: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
        setContentView(list)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    private fun textSizeFix(v: TextView) { v.textSize = 15f }

    override fun onResume() {
        super.onResume()
        permBtn.text = if (Settings.canDrawOverlays(this)) "✓ Overlay permission: ON"
        else "1. Payagan ang \"Display over other apps\""
    }
}
