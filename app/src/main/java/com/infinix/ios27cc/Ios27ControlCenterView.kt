package com.infinix.ios27cc

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

@SuppressLint("ViewConstructor")
class Ios27ControlCenterView(
    context: Context,
    private val glassTintPercent: Int,
    private val cornerRadiusDp: Int
) : LinearLayout(context) {

    private var flashOn = false
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val cam = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager

    init {
        orientation = VERTICAL
        setPadding(dp(16), dp(28), dp(16), dp(24))
        gravity = Gravity.CENTER_HORIZONTAL
        buildHeader()
        addSpacer(14)
        buildRow1()
        addSpacer(14)
        buildRow2()
    }

    private fun buildHeader() {
        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val addBtn = circleBtn("+", 34) { open(Settings.ACTION_SETTINGS) }
        val title = TextView(context).apply {
            text = "Control Center"
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        val pwrBtn = circleBtn("\u23FB", 34) { open(Settings.ACTION_DEVICE_INFO_SETTINGS) }
        header.addView(addBtn)
        header.addView(title)
        header.addView(pwrBtn)
        addView(header)
    }

    private fun buildRow1() {
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val conn = glassCard().apply {
            orientation = VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LayoutParams(0, dp(164), 1f).apply { marginEnd = dp(10) }
        }
        val rTop = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        rTop.addView(toggleCircle("\u2708", "#FF9F0A", false) {
            open(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
        })
        rTop.addView(View(context).apply { layoutParams = LayoutParams(dp(10), 1) })
        rTop.addView(toggleCircle("WiFi", "#0A84FF", true) {
            open(Settings.ACTION_WIFI_SETTINGS)
        })
        val rBot = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        rBot.addView(toggleCircle("\u21C5", "#30D158", true) {
            open(Settings.ACTION_NETWORK_OPERATOR_SETTINGS)
        })
        rBot.addView(View(context).apply { layoutParams = LayoutParams(dp(10), 1) })
        rBot.addView(toggleCircle("BT", "#0A84FF", true) {
            open(Settings.ACTION_BLUETOOTH_SETTINGS)
        })
        conn.addView(rTop)
        conn.addView(rBot)

        val media = glassCard().apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LayoutParams(0, dp(164), 1f).apply { marginStart = dp(10) }
        }
        media.addView(TextView(context).apply {
            text = "Now Playing"
            setTextColor(Color.argb(220, 255, 255, 255))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        })
        media.addView(TextView(context).apply {
            text = "Media Audio"
            setTextColor(Color.argb(150, 255, 255, 255))
            textSize = 11f
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(16))
        })
        val mCtrl = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
        }
        mCtrl.addView(flatBtn("<<") { mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) })
        mCtrl.addView(flatBtn("||>") { mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) })
        mCtrl.addView(flatBtn(">>") { mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) })
        media.addView(mCtrl)

        row.addView(conn)
        row.addView(media)
        addView(row)
    }

    private fun buildRow2() {
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val sliders = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(0, dp(176), 1f).apply { marginEnd = dp(10) }
        }
        sliders.addView(verticalSlider("\u2600", getBright()) { setBright(it) }.apply {
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(8) }
        })
        sliders.addView(verticalSlider("\u266A", getVol()) { setVol(it) }.apply {
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(8) }
        })

        val grid = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutParams = LayoutParams(0, dp(176), 1f).apply { marginStart = dp(10) }
        }
        val gTop = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        lateinit var flashBtn: TextView
        flashBtn = tileBtn("Flash") {
            flashOn = !flashOn
            setFlash(flashOn)
            flashBtn.background = glassBg(24f, flashOn, Color.parseColor("#FFD60A"))
            flashBtn.setTextColor(if (flashOn) Color.BLACK else Color.WHITE)
        }
        gTop.addView(flashBtn)
        gTop.addView(View(context).apply { layoutParams = LayoutParams(dp(12), 1) })
        gTop.addView(tileBtn("\u27F3") { toggleRotate() })

        val gBot = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        gBot.addView(tileBtn("\u263E") { open(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS) })
        gBot.addView(View(context).apply { layoutParams = LayoutParams(dp(12), 1) })
        gBot.addView(tileBtn("\u2699") { open(Settings.ACTION_SETTINGS) })

        grid.addView(gTop)
        grid.addView(View(context).apply { layoutParams = LayoutParams(1, dp(12)) })
        grid.addView(gBot)

        row.addView(sliders)
        row.addView(grid)
        addView(row)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun verticalSlider(icon: String, initP: Float, onChg: (Float) -> Unit): FrameLayout {
        val wrap = FrameLayout(context).apply {
            background = glassBg(cornerRadiusDp.toFloat(), false)
            clipToOutline = true
        }
        val fill = View(context).apply { setBackgroundColor(Color.argb(230, 255, 255, 255)) }
        wrap.addView(fill, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 0, Gravity.BOTTOM))
        wrap.addView(TextView(context).apply {
            text = icon
            textSize = 18f
            setTextColor(Color.argb(220, 40, 40, 45))
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(44), Gravity.BOTTOM)
        })
        var prog = initP.coerceIn(0.05f, 1f)
        wrap.post {
            fill.layoutParams = (fill.layoutParams as FrameLayout.LayoutParams).apply {
                height = (wrap.height * prog).roundToInt()
            }
        }
        wrap.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    prog = 1f - (e.y / v.height.toFloat()).coerceIn(0f, 1f)
                    fill.layoutParams = (fill.layoutParams as FrameLayout.LayoutParams).apply {
                        height = (v.height * prog).roundToInt()
                    }
                    onChg(prog)
                    true
                }
                else -> false
            }
        }
        return wrap
    }

    private fun glassCard() = LinearLayout(context).apply {
        background = glassBg(cornerRadiusDp.toFloat(), false)
    }

    private fun glassBg(rDp: Float, active: Boolean, activeCol: Int = Color.WHITE): GradientDrawable {
        val a = (38 + (glassTintPercent * 1.45f)).roundToInt().coerceIn(30, 195)
        val col = if (active) activeCol else Color.argb(a, 30, 32, 42)
        val sA = (90 + (glassTintPercent * 0.6f)).roundToInt().coerceIn(70, 170)
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(rDp)
            setColor(col)
            setStroke(dp(1), Color.argb(sA, 255, 255, 255))
        }
    }

    private fun toggleCircle(sym: String, hex: String, act: Boolean, click: () -> Unit) =
        TextView(context).apply {
            text = sym; textSize = 13f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = glassBg(99f, act, Color.parseColor(hex))
            layoutParams = LayoutParams(dp(52), dp(52))
            setOnClickListener { click() }
        }

    private fun tileBtn(sym: String, click: () -> Unit) = TextView(context).apply {
        text = sym; textSize = 16f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD
        background = glassBg(24f, false)
        layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        setOnClickListener { click() }
    }

    private fun circleBtn(sym: String, sDp: Int, click: () -> Unit) = TextView(context).apply {
        text = sym; textSize = 16f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        background = glassBg(99f, false)
        layoutParams = LayoutParams(dp(sDp), dp(sDp))
        setOnClickListener { click() }
    }

    private fun flatBtn(sym: String, click: () -> Unit) = TextView(context).apply {
        text = sym; textSize = 16f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(10), dp(6), dp(10), dp(6))
        setOnClickListener { click() }
    }

    private fun setFlash(en: Boolean) {
        try { cam.cameraIdList.firstOrNull()?.let { cam.setTorchMode(it, en) } } catch (_: Throwable) {}
    }

    private fun toggleRotate() {
        try {
            val c = Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0)
            Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (c == 1) 0 else 1)
        } catch (_: Throwable) {}
    }

    private fun getBright(): Float = try {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f
    } catch (_: Throwable) { 0.5f }

    private fun setBright(p: Float) {
        try {
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (p * 255).roundToInt().coerceIn(5, 255))
        } catch (_: Throwable) {}
    }

    private fun getVol(): Float {
        val m = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / m.toFloat()
    }

    private fun setVol(p: Float) {
        val m = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (p * m).roundToInt().coerceIn(0, m), 0)
    }

    private fun mediaKey(code: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun open(act: String) {
        try { context.startActivity(Intent(act).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) {}
    }

    private fun addSpacer(hDp: Int) = addView(View(context).apply { layoutParams = LayoutParams(1, dp(hDp)) })
    private fun dp(v: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).roundToInt()
    private fun dpF(v: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)
}
