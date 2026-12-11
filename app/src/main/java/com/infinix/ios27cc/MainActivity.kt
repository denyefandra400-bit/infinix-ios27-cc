package com.infinix.ios27cc

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    @SuppressLint("WorldReadableFiles")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = try {
            @Suppress("DEPRECATION")
            getSharedPreferences("ios27_cc_prefs", Context.MODE_WORLD_READABLE)
        } catch (_: SecurityException) {
            getSharedPreferences("ios27_cc_prefs", Context.MODE_PRIVATE)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 72, 48, 48)
        }

        val title = TextView(this).apply {
            text = "iOS 27 Control Center (Infinix)"
            textSize = 22f
            setPadding(0, 0, 0, 24)
        }

        val enableSwitch = Switch(this).apply {
            text = "Aktifkan Panel Control Center iOS 27"
            isChecked = prefs.getBoolean("module_enabled", true)
            setOnCheckedChangeListener { _, isChecked ->
                prefs.edit().putBoolean("module_enabled", isChecked).apply()
            }
        }

        val glassLabel = TextView(this).apply {
            text = "Liquid Glass (Clear - Tinted): ${prefs.getInt("glass_tint", 35)}%"
            setPadding(0, 36, 0, 12)
        }

        val glassSlider = SeekBar(this).apply {
            max = 100
            progress = prefs.getInt("glass_tint", 35)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    glassLabel.text = "Liquid Glass (Clear - Tinted): $value%"
                    prefs.edit().putInt("glass_tint", value).apply()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        val radiusLabel = TextView(this).apply {
            text = "Kelengkungan Sudut: ${prefs.getInt("corner_radius", 28)}dp"
            setPadding(0, 36, 0, 12)
        }

        val radiusSlider = SeekBar(this).apply {
            max = 40
            progress = prefs.getInt("corner_radius", 28)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    val c = value.coerceAtLeast(12)
                    radiusLabel.text = "Kelengkungan Sudut: ${c}dp"
                    prefs.edit().putInt("corner_radius", c).apply()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        val restartBtn = Button(this).apply {
            text = "Terapkan (Restart SystemUI via Root)"
            setOnClickListener {
                try {
                    Runtime.getRuntime().exec(arrayOf("su", "-c", "killall com.android.systemui"))
                    Toast.makeText(this@MainActivity, "SystemUI dimulai ulang...", Toast.LENGTH_SHORT).show()
                } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, "Silakan reboot HP manual.", Toast.LENGTH_LONG).show()
                }
            }
        }

        val info = TextView(this).apply {
            text = "\n1. Aktifkan module di LSPosed.\n2. Centang Scope: System UI.\n3. Tekan Restart SystemUI atau Reboot."
            textSize = 13f
            setPadding(0, 24, 0, 0)
        }

        root.addView(title)
        root.addView(enableSwitch)
        root.addView(glassLabel)
        root.addView(glassSlider)
        root.addView(radiusLabel)
        root.addView(radiusSlider)
        root.addView(restartBtn)
        root.addView(info)
        setContentView(root)
    }
}
