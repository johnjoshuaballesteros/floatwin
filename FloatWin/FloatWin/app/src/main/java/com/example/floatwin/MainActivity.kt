package com.example.floatwin

import android.Manifest
import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.*

class MainActivity : Activity() {

    private val dp get() = resources.displayMetrics.density

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pad = (16 * dp).toInt()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }

        val title = TextView(this).apply { text = "FloatWin"; textSize = 24f }
        val url = EditText(this).apply { setText("https://m.facebook.com"); hint = "URL (https://...)" }

        val sites = FloatingService.SITES
        val spinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                sites.map { it.first })
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    url.setText(sites[pos].second)
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }

        val perm = Button(this).apply {
            text = "1. Payagan ang \"Display over other apps\""
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
        }
        val start = Button(this).apply {
            text = "2. Start Floating Window"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(this@MainActivity, "Payagan muna ang overlay permission", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                val u = url.text.toString().trim().ifEmpty { "https://m.facebook.com" }
                startForegroundService(Intent(this@MainActivity, FloatingService::class.java).putExtra("url", u))
                // Bumalik sa home para makapagbukas ka ng ibang app (hal. COC)
                moveTaskToBack(true)
            }
        }
        val stop = Button(this).apply {
            text = "Stop"
            setOnClickListener {
                startService(Intent(this@MainActivity, FloatingService::class.java).setAction("STOP"))
            }
        }

        val hint = TextView(this).apply {
            text = "\nSubukang buksan sa freeform window (kailangan ng phone na may freeform support):"
        }

        val pm = packageManager
        val apps = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
        ).sortedBy { it.loadLabel(pm).toString().lowercase() }
        val list = ListView(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_list_item_1,
                apps.map { it.loadLabel(pm).toString() })
            setOnItemClickListener { _, _, pos, _ ->
                val ai = apps[pos].activityInfo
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

        listOf(title, url, spinner, perm, start, stop, hint).forEach { root.addView(it) }
        root.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }
}
