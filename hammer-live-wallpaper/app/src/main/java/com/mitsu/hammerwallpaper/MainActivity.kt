package com.mitsu.hammerwallpaper

import android.app.Activity
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color
import android.view.Gravity

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
            setBackgroundColor(Color.rgb(24, 28, 36))
        }
        val title = TextView(this).apply {
            text = "🔨 HAMMER LIVE WALLPAPER\n\nДва строителя оживят рабочий стол: первый разобьёт стекло, второй его починит."
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(12, 12, 12, 28)
        }
        val button = Button(this).apply {
            text = "УСТАНОВИТЬ ЖИВЫЕ ОБОИ"
            setOnClickListener {
                val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                    putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                        ComponentName(this@MainActivity, HammerWallpaperService::class.java))
                }
                startActivity(intent)
            }
        }
        layout.addView(title)
        layout.addView(button)
        setContentView(layout)
    }
}
