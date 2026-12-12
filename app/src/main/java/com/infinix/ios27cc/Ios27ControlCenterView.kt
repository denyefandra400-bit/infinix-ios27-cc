package com.infinix.ios27cc

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.telephony.TelephonyManager
import android.text.TextUtils
import android.util.TypedValue
import android.view.*
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@SuppressLint("ViewConstructor")
class Ios27ControlCenterView(
    context: Context,
    private val glassTintPercent: Int,
    private val cornerRadiusDp: Int
) : LinearLayout(context) {

    private var flashOn = false
    private val interactiveViews = mutableListOf<View>()

    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val cam = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val btMgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val telMgr = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    private val notifMgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    private val batMgr = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    private val mediaMgr = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager

    private lateinit var batteryText: TextView
    private lateinit var airBtn: View
    private lateinit var btBtn: View
    private lateinit var wifiBtn: View
    private lateinit var dataBtn: View
    private lateinit var rotBtn: View
    private lateinit var focusBtn: LinearLayout
    private lateinit var focusLabel: TextView
    private lateinit var flashBtn: View
    private lateinit var mediaTitle: TextView
    private lateinit var mediaArtist: TextView
    private lateinit var mediaArtView: ImageView
    private lateinit var playIconView: IconView
    private var brightnessUpdate: (() -> Unit)? = null
    private var volumeUpdate: (() -> Unit)? = null

    init {
        orientation = VERTICAL
        setPadding(dp(20), dp(34), dp(20), dp(24))
        gravity = Gravity.CENTER_HORIZONTAL
        clipChildren = false
        clipToPadding = false
        isClickable = true

        buildHeaderAndStatus()
        addSpacer(14)
        buildRow1ConnectivityAndMedia()
        addSpacer(14)
        buildRow2ControlsAndSliders()
        addSpacer(14)
        buildRow3BottomCircles()

        try {
            cam.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    flashOn = enabled
                    post { updateGelState(flashBtn, enabled, Color.parseColor("#FFD60A"), Color.BLACK, Color.WHITE) }
                }
            }, null)
        } catch (_: Throwable) {}

        refreshStates()
    }

    fun isInteractiveTouch(rawX: Float, rawY: Float): Boolean {
        val loc = IntArray(2)
        for (v in interactiveViews) {
            if (!v.isShown) continue
            v.getLocationOnScreen(loc)
            if (rawX >= loc[0] && rawX <= loc[0] + v.width &&
                rawY >= loc[1] && rawY <= loc[1] + v.height
            ) return true
        }
        return false
    }

    fun refreshStates() {
        val cap = try { batMgr?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100 } catch (_: Throwable) { 100 }
        batteryText.text = "$cap%"

        updateGelState(airBtn, isAirplaneOn(), Color.parseColor("#FF9F0A"), Color.WHITE, Color.WHITE)
        updateGelState(wifiBtn, isWifiOn(), Color.parseColor("#0A84FF"), Color.WHITE, Color.WHITE)
        updateGelState(btBtn, isBtOn(), Color.parseColor("#0A84FF"), Color.WHITE, Color.WHITE)
        updateGelState(dataBtn, isDataOn(), Color.parseColor("#30D158"), Color.WHITE, Color.WHITE)
        updateGelState(rotBtn, !isAutoRotateOn(), Color.parseColor("#FF453A"), Color.WHITE, Color.WHITE)

        val dndOn = isDndOn()
        updateGelState(focusBtn, dndOn, Color.parseColor("#5E5CE6"), Color.WHITE, Color.WHITE)
        focusLabel.text = if (dndOn) "Focus On" else "Focus"

        updateGelState(flashBtn, flashOn, Color.parseColor("#FFD60A"), Color.BLACK, Color.WHITE)
        brightnessUpdate?.invoke()
        volumeUpdate?.invoke()
        updateMediaInfo()
    }

    private fun buildHeaderAndStatus() {
        val topBar = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val addBtn = gelIconCircle(IconType.PLUS, 34, 99f) { openIntent(Settings.ACTION_SETTINGS) }
        val spacer = View(context).apply { layoutParams = LayoutParams(0, 1, 1f) }
        val pwrBtn = gelIconCircle(IconType.POWER, 34, 99f) { openIntent(Settings.ACTION_DEVICE_INFO_SETTINGS) }
        topBar.addView(addBtn); topBar.addView(spacer); topBar.addView(pwrBtn)
        addView(topBar)

        val status = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(8), dp(4), dp(2))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val sigIcon = IconView(context, IconType.SIGNAL, Color.WHITE).apply {
            layoutParams = LayoutParams(dp(16), dp(11)).apply { marginEnd = dp(5) }
        }
        val netText = TextView(context).apply {
            text = "Infinix"
            setTextColor(Color.argb(240, 255, 255, 255))
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        batteryText = TextView(context).apply {
            text = "100%"
            setTextColor(Color.argb(240, 255, 255, 255))
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(0, 0, dp(5), 0)
        }
        val batIcon = IconView(context, IconType.BATTERY, Color.WHITE).apply {
            layoutParams = LayoutParams(dp(22), dp(12))
        }
        status.addView(sigIcon); status.addView(netText); status.addView(batteryText); status.addView(batIcon)
        addView(status)
    }

    private fun buildRow1ConnectivityAndMedia() {
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL; clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val cardRadius = dpF(32f)

        val connCard = LinearLayout(context).apply {
            orientation = VERTICAL; clipChildren = false; clipToPadding = false
            background = LiquidGlassGelDrawable(cardRadius, glassTintPercent, false, 0)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LayoutParams(0, dp(168), 1f).apply { marginEnd = dp(8) }
        }
        val rTop = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER
            clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        airBtn = gelIconCircle(IconType.AIRPLANE, 58, 99f) { toggleAirplane() }
        btBtn = gelIconCircle(IconType.BLUETOOTH, 58, 99f) { toggleBluetooth() }
        rTop.addView(airBtn); rTop.addView(View(context).apply { layoutParams = LayoutParams(dp(12), 1) }); rTop.addView(btBtn)

        val rBot = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER
            clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        wifiBtn = gelIconCircle(IconType.WIFI, 58, 99f) { toggleWifi() }
        dataBtn = gelIconCircle(IconType.DATA, 58, 99f) { toggleData() }
        rBot.addView(wifiBtn); rBot.addView(View(context).apply { layoutParams = LayoutParams(dp(12), 1) }); rBot.addView(dataBtn)
        connCard.addView(rTop); connCard.addView(rBot)

        val mediaWrap = FrameLayout(context).apply {
            background = LiquidGlassGelDrawable(cardRadius, glassTintPercent, false, 0)
            clipToOutline = true
            layoutParams = LayoutParams(0, dp(168), 1f).apply { marginStart = dp(8) }
        }
        mediaArtView = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        mediaWrap.addView(mediaArtView)

        val scrim = View(context).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(25, 0, 0, 0), Color.argb(175, 10, 12, 18))
            )
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        mediaWrap.addView(scrim)

        val mediaOverlay = LinearLayout(context).apply {
            orientation = VERTICAL; gravity = Gravity.BOTTOM or Gravity.START
            clipChildren = false; clipToPadding = false
            setPadding(dp(14), dp(14), dp(14), dp(12))
            background = LiquidGlassGelDrawable(cardRadius, 0, false, 0)
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        val topMedia = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        topMedia.addView(View(context).apply { layoutParams = LayoutParams(0, 1, 1f) })
        topMedia.addView(IconView(context, IconType.MUSIC_WAVE, Color.argb(235, 255, 255, 255)).apply {
            layoutParams = LayoutParams(dp(18), dp(18))
        })

        mediaTitle = TextView(context).apply {
            text = "Now Playing"; setTextColor(Color.WHITE); textSize = 13.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
        }
        mediaArtist = TextView(context).apply {
            text = "Tap Play"; setTextColor(Color.argb(200, 255, 255, 255)); textSize = 11.5f
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(1), 0, dp(10))
        }
        val mCtrls = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER; clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val prevB = flatIconBtn(IconType.PREV) { sendMediaAction(0) }
        val playWrap = FrameLayout(context).apply {
            layoutParams = LayoutParams(dp(42), dp(32))
            setPadding(dp(8), dp(4), dp(8), dp(4))
            playIconView = IconView(context, IconType.PLAY, Color.WHITE).apply {
                layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            }
            addView(playIconView)
            attachGelTap(this) { sendMediaAction(1) }
        }
        val nextB = flatIconBtn(IconType.NEXT) { sendMediaAction(2) }
        mCtrls.addView(prevB); mCtrls.addView(playWrap); mCtrls.addView(nextB)

        mediaOverlay.addView(topMedia); mediaOverlay.addView(mediaTitle); mediaOverlay.addView(mediaArtist); mediaOverlay.addView(mCtrls)
        mediaWrap.addView(mediaOverlay)

        row.addView(connCard); row.addView(mediaWrap)
        addView(row)
    }

    private fun buildRow2ControlsAndSliders() {
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL; clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(154))
        }

        val leftCol = LinearLayout(context).apply {
            orientation = VERTICAL; clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(8) }
        }
        val circlesRow = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER; clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        rotBtn = gelIconCircle(IconType.ROTATE_LOCK, 68, 99f) { toggleAutoRotate() }
        val mirrorBtn = gelIconCircle(IconType.MIRROR, 68, 99f) { openIntent("android.settings.CAST_SETTINGS") }
        circlesRow.addView(rotBtn)
        circlesRow.addView(View(context).apply { layoutParams = LayoutParams(0, 1, 1f) })
        circlesRow.addView(mirrorBtn)

        focusBtn = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), 0, dp(20), 0)
            background = LiquidGlassGelDrawable(dpF(99f), glassTintPercent, false, 0)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(68)).apply { topMargin = dp(14) }
        }
        val moonIcon = IconView(context, IconType.MOON, Color.WHITE).apply {
            layoutParams = LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(12) }
        }
        focusLabel = TextView(context).apply {
            text = "Focus"; setTextColor(Color.WHITE); textSize = 15f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        focusBtn.addView(moonIcon); focusBtn.addView(focusLabel)
        attachGelTap(focusBtn) { toggleDnd() }

        leftCol.addView(circlesRow); leftCol.addView(focusBtn)

        val rightSliders = LinearLayout(context).apply {
            orientation = HORIZONTAL; clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(8) }
        }
        val bRes = createGelVerticalSlider(
            IconType.SUN, Color.parseColor("#FF9F0A"), { getBright() }, { setBright(it) }
        )
        brightnessUpdate = bRes.second
        val vRes = createGelVerticalSlider(
            IconType.VOLUME, Color.parseColor("#38BDF8"), { getVol() }, { setVol(it) }
        )
        volumeUpdate = vRes.second

        rightSliders.addView(bRes.first.apply { layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(7) } })
        rightSliders.addView(vRes.first.apply { layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(7) } })

        row.addView(leftCol); row.addView(rightSliders)
        addView(row)
    }

    private fun buildRow3BottomCircles() {
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER
            clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(70))
        }
        flashBtn = gelIconCircle(IconType.FLASH, 68, 99f) { toggleFlash() }
        val timerBtn = gelIconCircle(IconType.TIMER, 68, 99f) { openClockTimer() }
        val calcBtn = gelIconCircle(IconType.CALC, 68, 99f) { openAppByCategory(Intent.CATEGORY_APP_CALCULATOR, "calculator") }
        val camBtn = gelIconCircle(IconType.CAMERA, 68, 99f) { openIntent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA) }

        val gap = { View(context).apply { layoutParams = LayoutParams(0, 1, 1f) } }
        row.addView(flashBtn); row.addView(gap())
        row.addView(timerBtn); row.addView(gap())
        row.addView(calcBtn); row.addView(gap())
        row.addView(camBtn)
        addView(row)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createGelVerticalSlider(
        iconType: IconType,
        iconTint: Int,
        getter: () -> Float,
        setter: (Float) -> Unit
    ): Pair<FrameLayout, () -> Unit> {
        val capsuleR = dpF(32f)
        val wrap = FrameLayout(context).apply {
            background = LiquidGlassGelDrawable(capsuleR, glassTintPercent, false, 0)
            clipToOutline = true
            isClickable = true
        }
        val fill = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.argb(238, 250, 251, 255))
            }
        }
        wrap.addView(fill, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 0, Gravity.BOTTOM))

        val iconView = IconView(context, iconType, iconTint).apply {
            layoutParams = FrameLayout.LayoutParams(dp(24), dp(24), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = dp(16)
            }
        }
        wrap.addView(iconView)

        val rimOverlay = View(context).apply {
            background = LiquidGlassGelDrawable(capsuleR, 0, false, 0)
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        wrap.addView(rimOverlay)

        var prog = getter().coerceIn(0.10f, 1f)
        val applyHeight = {
            if (wrap.height > 0) {
                fill.layoutParams = (fill.layoutParams as FrameLayout.LayoutParams).apply {
                    height = (wrap.height * prog).roundToInt().coerceAtLeast(dp(18))
                }
            }
        }
        wrap.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> applyHeight() }

        wrap.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.pivotX = v.width / 2f; v.pivotY = v.height / 2f
                    (v.background as? LiquidGlassGelDrawable)?.setPressedGlow(1f)
                    v.animate().cancel()
                    v.animate().scaleX(1.06f).scaleY(1.03f).setDuration(105)
                        .setInterpolator(OvershootInterpolator(2.4f)).start()
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    prog = 1f - (e.y / v.height.coerceAtLeast(1).toFloat()).coerceIn(0.02f, 1f)
                    applyHeight(); setter(prog); true
                }
                MotionEvent.ACTION_MOVE -> {
                    prog = 1f - (e.y / v.height.coerceAtLeast(1).toFloat()).coerceIn(0.02f, 1f)
                    applyHeight(); setter(prog); true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    (v.background as? LiquidGlassGelDrawable)?.setPressedGlow(0f)
                    v.animate().cancel()
                    v.animate().scaleX(0.95f).scaleY(0.97f).setDuration(60).withEndAction {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(240)
                            .setInterpolator(OvershootInterpolator(3.4f)).start()
                    }.start()
                    true
                }
                else -> false
            }
        }
        interactiveViews.add(wrap)
        val updater: () -> Unit = {
            prog = getter().coerceIn(0.10f, 1f)
            applyHeight()
        }
        return Pair(wrap, updater)
    }

    private fun gelIconCircle(type: IconType, sizeDp: Int, radiusDp: Float, onClick: () -> Unit): FrameLayout {
        val box = FrameLayout(context).apply {
            background = LiquidGlassGelDrawable(dpF(radiusDp), glassTintPercent, false, 0)
            layoutParams = LayoutParams(dp(sizeDp), dp(sizeDp))
        }
        val icSize = (sizeDp * 0.42f).roundToInt()
        val ic = IconView(context, type, Color.WHITE).apply {
            layoutParams = FrameLayout.LayoutParams(dp(icSize), dp(icSize), Gravity.CENTER)
        }
        box.addView(ic)
        attachGelTap(box, onClick)
        return box
    }

    private fun flatIconBtn(type: IconType, onClick: () -> Unit): FrameLayout {
        val box = FrameLayout(context).apply {
            layoutParams = LayoutParams(dp(38), dp(32))
            setPadding(dp(8), dp(5), dp(8), dp(5))
        }
        box.addView(IconView(context, type, Color.WHITE).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        })
        attachGelTap(box, onClick)
        return box
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachGelTap(view: View, onClick: () -> Unit) {
        view.isClickable = true
        view.isFocusable = true
        interactiveViews.add(view)
        view.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.pivotX = v.width / 2f
                    v.pivotY = v.height / 2f
                    (v.background as? LiquidGlassGelDrawable)?.setPressedGlow(1f)
                    v.animate().cancel()
                    v.animate().scaleX(1.14f).scaleY(1.09f).setDuration(110)
                        .setInterpolator(OvershootInterpolator(2.6f)).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    (v.background as? LiquidGlassGelDrawable)?.setPressedGlow(0f)
                    v.animate().cancel()
                    v.animate().scaleX(0.92f).scaleY(0.94f).setDuration(65).withEndAction {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(260)
                            .setInterpolator(OvershootInterpolator(3.6f)).start()
                    }.start()
                }
            }
            false
        }
        view.setOnClickListener { onClick() }
    }

    private fun updateGelState(view: View, active: Boolean, activeColor: Int, activeIconCol: Int, offIconCol: Int) {
        view.background = LiquidGlassGelDrawable(dpF(99f), glassTintPercent, active, activeColor)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val c = view.getChildAt(i)
                if (c is IconView) c.setIconColor(if (active) activeIconCol else offIconCol)
                if (c is TextView) c.setTextColor(if (active) activeIconCol else offIconCol)
            }
        }
    }

    private fun isWifiOn() = try { wifi.isWifiEnabled } catch (_: Throwable) { false }
    @Suppress("DEPRECATION")
    private fun toggleWifi() {
        val next = !isWifiOn()
        val ok = try { wifi.setWifiEnabled(next) } catch (_: Throwable) { false }
        if (!ok) openIntent("android.settings.panel.action.WIFI", Settings.ACTION_WIFI_SETTINGS)
        postDelayed({ refreshStates() }, 250)
    }

    private fun isBtOn() = try { btMgr?.adapter?.isEnabled == true } catch (_: Throwable) { false }
    @Suppress("DEPRECATION")
    private fun toggleBluetooth() {
        val adp = btMgr?.adapter
        val ok = try {
            if (adp == null) false else if (adp.isEnabled) adp.disable() else adp.enable()
        } catch (_: Throwable) { false }
        if (!ok) openIntent(Settings.ACTION_BLUETOOTH_SETTINGS)
        postDelayed({ refreshStates() }, 300)
    }

    private fun isDataOn() = try { telMgr?.isDataEnabled == true } catch (_: Throwable) { false }
    @Suppress("DEPRECATION")
    private fun toggleData() {
        val next = !isDataOn()
        var ok = false
        try { telMgr?.let { it.isDataEnabled = next; ok = true } } catch (_: Throwable) {}
        if (!ok) openIntent("android.settings.panel.action.INTERNET_CONNECTIVITY", Settings.ACTION_DATA_ROAMING_SETTINGS)
        postDelayed({ refreshStates() }, 300)
    }

    private fun isAirplaneOn() = try {
        Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
    } catch (_: Throwable) { false }

    private fun toggleAirplane() {
        val next = !isAirplaneOn()
        var ok = false
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE)
            cm.javaClass.getMethod("setAirplaneMode", Boolean::class.javaPrimitiveType).invoke(cm, next)
            ok = true
        } catch (_: Throwable) {}
        if (!ok) openIntent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
        postDelayed({ refreshStates() }, 300)
    }

    private fun isDndOn() = try {
        val f = notifMgr?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
        f != NotificationManager.INTERRUPTION_FILTER_ALL
    } catch (_: Throwable) { false }

    private fun toggleDnd() {
        try {
            val next = if (isDndOn()) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY
            notifMgr?.setInterruptionFilter(next)
            refreshStates()
        } catch (_: Throwable) { openIntent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS) }
    }

    private fun toggleFlash() {
        try {
            val id = cam.cameraIdList.firstOrNull() ?: return
            flashOn = !flashOn
            cam.setTorchMode(id, flashOn)
            updateGelState(flashBtn, flashOn, Color.parseColor("#FFD60A"), Color.BLACK, Color.WHITE)
        } catch (_: Throwable) {}
    }

    private fun isAutoRotateOn() = try {
        Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
    } catch (_: Throwable) { false }

    private fun toggleAutoRotate() {
        try {
            val next = if (isAutoRotateOn()) 0 else 1
            Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, next)
            refreshStates()
        } catch (_: Throwable) { openIntent(Settings.ACTION_DISPLAY_SETTINGS) }
    }

    private fun getBright(): Float {
        try {
            val f = Settings.System.getFloat(context.contentResolver, "screen_brightness_float", -1f)
            if (f in 0f..1f) return f
            return Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f
        } catch (_: Throwable) { return 0.5f }
    }

    private fun setBright(p: Float) {
        val c = p.coerceIn(0.02f, 1f)
        try {
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putFloat(context.contentResolver, "screen_brightness_float", c)
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (c * 255).roundToInt().coerceIn(5, 255))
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

    private fun activeMedia(): MediaController? = try {
        mediaMgr?.getActiveSessions(null)?.firstOrNull()
    } catch (_: Throwable) { null }

    private fun updateMediaInfo() {
        val c = activeMedia()
        if (c == null) {
            mediaTitle.text = "Now Playing"; mediaArtist.text = "No Active Media"
            mediaArtView.setImageDrawable(null); playIconView.setType(IconType.PLAY)
            return
        }
        val meta = c.metadata
        mediaTitle.text = meta?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Playing Media"
        mediaArtist.text = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "Audio"
        val bmp = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        mediaArtView.setImageDrawable(bmp?.let { BitmapDrawable(resources, it) })
        val isPlaying = c.playbackState?.state == PlaybackState.STATE_PLAYING
        playIconView.setType(if (isPlaying) IconType.PAUSE else IconType.PLAY)
    }

    private fun sendMediaAction(type: Int) {
        val c = activeMedia()
        if (c != null) {
            when (type) {
                0 -> c.transportControls.skipToPrevious()
                1 -> if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause() else c.transportControls.play()
                2 -> c.transportControls.skipToNext()
            }
            postDelayed({ updateMediaInfo() }, 200)
        } else {
            val code = when (type) { 0 -> KeyEvent.KEYCODE_MEDIA_PREVIOUS; 1 -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE; else -> KeyEvent.KEYCODE_MEDIA_NEXT }
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        }
    }

    private fun openClockTimer() {
        try {
            context.startActivity(Intent(AlarmClock.ACTION_SET_TIMER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Throwable) { openAppByCategory(Intent.CATEGORY_DEFAULT, "deskclock") }
    }

    private fun openAppByCategory(cat: String, pkgKeyword: String) {
        try {
            context.startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, cat).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: Throwable) {}
        try {
            val pm = context.packageManager
            val match = pm.getInstalledApplications(0).firstOrNull { it.packageName.contains(pkgKeyword, true) }
            if (match != null) {
                pm.getLaunchIntentForPackage(match.packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let {
                    context.startActivity(it)
                }
            }
        } catch (_: Throwable) {}
    }

    private fun openIntent(action: String, fallback: String? = null) {
        try { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: Throwable) { if (fallback != null) openIntent(fallback) }
    }

    private fun addSpacer(hDp: Int) = addView(View(context).apply { layoutParams = LayoutParams(1, dp(hDp)) })
    private fun dp(v: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).roundToInt()
    private fun dpF(v: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    enum class IconType { PLUS, POWER, SIGNAL, BATTERY, AIRPLANE, BLUETOOTH, WIFI, DATA, MUSIC_WAVE, PREV, PLAY, PAUSE, NEXT, ROTATE_LOCK, MIRROR, MOON, SUN, VOLUME, FLASH, TIMER, CALC, CAMERA }

    private class IconView(ctx: Context, private var type: IconType, private var col: Int) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        fun setIconColor(c: Int) { col = c; invalidate() }
        fun setType(t: IconType) { type = t; invalidate() }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            val s = min(w, h); val cx = w / 2f; val cy = h / 2f
            p.color = col
            when (type) {
                IconType.PLUS -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.12f
                    canvas.drawLine(cx - s * 0.27f, cy, cx + s * 0.27f, cy, p)
                    canvas.drawLine(cx, cy - s * 0.27f, cx, cy + s * 0.27f, p)
                }
                IconType.POWER -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.12f
                    val r = s * 0.29f
                    canvas.drawArc(cx - r, cy - r, cx + r, cy + r, -55f, 290f, false, p)
                    canvas.drawLine(cx, cy - r * 1.15f, cx, cy, p)
                }
                IconType.SIGNAL -> {
                    p.style = Paint.Style.FILL
                    val bw = w * 0.17f; val gap = w * 0.08f
                    for (i in 0..3) {
                        val bh = h * (0.30f + i * 0.22f)
                        val x = i * (bw + gap)
                        canvas.drawRoundRect(x, h - bh, x + bw, h, bw / 2f, bw / 2f, p)
                    }
                }
                IconType.BATTERY -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = h * 0.13f
                    canvas.drawRoundRect(1f, 1.5f, w - 4f, h - 1.5f, h * 0.30f, h * 0.30f, p)
                    p.style = Paint.Style.FILL
                    canvas.drawRoundRect(3.5f, 3.8f, w - 7f, h - 3.8f, h * 0.18f, h * 0.18f, p)
                    canvas.drawRoundRect(w - 3f, h * 0.32f, w - 0.5f, h * 0.68f, 2f, 2f, p)
                }
                IconType.WIFI -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.105f
                    for (i in 1..3) {
                        val r = s * (0.165f * i)
                        canvas.drawArc(cx - r, cy + s * 0.18f - r, cx + r, cy + s * 0.18f + r, -135f, 90f, false, p)
                    }
                    p.style = Paint.Style.FILL
                    canvas.drawCircle(cx, cy + s * 0.24f, s * 0.075f, p)
                }
                IconType.AIRPLANE -> {
                    p.style = Paint.Style.FILL
                    val path = Path().apply {
                        moveTo(cx, cy - s * 0.36f); lineTo(cx + s * 0.09f, cy - s * 0.10f)
                        lineTo(cx + s * 0.36f, cy + s * 0.06f); lineTo(cx + s * 0.36f, cy + s * 0.15f)
                        lineTo(cx + s * 0.09f, cy + s * 0.08f); lineTo(cx + s * 0.08f, cy + s * 0.26f)
                        lineTo(cx + s * 0.18f, cy + s * 0.34f); lineTo(cx + s * 0.18f, cy + s * 0.40f)
                        lineTo(cx, cy + s * 0.34f); lineTo(cx - s * 0.18f, cy + s * 0.40f)
                        lineTo(cx - s * 0.18f, cy + s * 0.34f); lineTo(cx - s * 0.08f, cy + s * 0.26f)
                        lineTo(cx - s * 0.09f, cy + s * 0.08f); lineTo(cx - s * 0.36f, cy + s * 0.15f)
                        lineTo(cx - s * 0.36f, cy + s * 0.06f); lineTo(cx - s * 0.09f, cy - s * 0.10f); close()
                    }
                    canvas.drawPath(path, p)
                }
                IconType.BLUETOOTH -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.095f
                    val path = Path().apply {
                        moveTo(cx - s * 0.17f, cy - s * 0.17f); lineTo(cx + s * 0.17f, cy + s * 0.15f)
                        lineTo(cx, cy + s * 0.33f); lineTo(cx, cy - s * 0.33f)
                        lineTo(cx + s * 0.17f, cy - s * 0.15f); lineTo(cx - s * 0.17f, cy + s * 0.17f)
                    }
                    canvas.drawPath(path, p)
                }
                IconType.DATA -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.095f
                    canvas.drawLine(cx - s * 0.13f, cy - s * 0.25f, cx - s * 0.13f, cy + s * 0.25f, p)
                    canvas.drawLine(cx - s * 0.24f, cy - s * 0.12f, cx - s * 0.13f, cy - s * 0.27f, p)
                    canvas.drawLine(cx - s * 0.02f, cy - s * 0.12f, cx - s * 0.13f, cy - s * 0.27f, p)
                    canvas.drawLine(cx + s * 0.13f, cy - s * 0.25f, cx + s * 0.13f, cy + s * 0.25f, p)
                    canvas.drawLine(cx + s * 0.02f, cy + s * 0.12f, cx + s * 0.13f, cy + s * 0.27f, p)
                    canvas.drawLine(cx + s * 0.24f, cy + s * 0.12f, cx + s * 0.13f, cy + s * 0.27f, p)
                }
                IconType.MUSIC_WAVE -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.12f
                    canvas.drawLine(cx - s * 0.28f, cy - s * 0.10f, cx - s * 0.28f, cy + s * 0.10f, p)
                    canvas.drawLine(cx - s * 0.10f, cy - s * 0.28f, cx - s * 0.10f, cy + s * 0.28f, p)
                    canvas.drawLine(cx + s * 0.10f, cy - s * 0.18f, cx + s * 0.10f, cy + s * 0.18f, p)
                    canvas.drawLine(cx + s * 0.28f, cy - s * 0.24f, cx + s * 0.28f, cy + s * 0.24f, p)
                }
                IconType.PLAY -> {
                    p.style = Paint.Style.FILL
                    val path = Path().apply {
                        moveTo(cx - s * 0.22f, cy - s * 0.30f); lineTo(cx + s * 0.30f, cy); lineTo(cx - s * 0.22f, cy + s * 0.30f); close()
                    }
                    canvas.drawPath(path, p)
                }
                IconType.PAUSE -> {
                    p.style = Paint.Style.FILL
                    canvas.drawRoundRect(cx - s * 0.24f, cy - s * 0.28f, cx - s * 0.06f, cy + s * 0.28f, 3f, 3f, p)
                    canvas.drawRoundRect(cx + s * 0.06f, cy - s * 0.28f, cx + s * 0.24f, cy + s * 0.28f, 3f, 3f, p)
                }
                IconType.PREV -> {
                    p.style = Paint.Style.FILL
                    val path = Path().apply {
                        moveTo(cx + s * 0.04f, cy - s * 0.24f); lineTo(cx - s * 0.28f, cy); lineTo(cx + s * 0.04f, cy + s * 0.24f); close()
                        moveTo(cx + s * 0.32f, cy - s * 0.24f); lineTo(cx + s * 0.02f, cy); lineTo(cx + s * 0.32f, cy + s * 0.24f); close()
                    }
                    canvas.drawPath(path, p)
                }
                IconType.NEXT -> {
                    p.style = Paint.Style.FILL
                    val path = Path().apply {
                        moveTo(cx - s * 0.32f, cy - s * 0.24f); lineTo(cx - s * 0.02f, cy); lineTo(cx - s * 0.32f, cy + s * 0.24f); close()
                        moveTo(cx - s * 0.04f, cy - s * 0.24f); lineTo(cx + s * 0.28f, cy); lineTo(cx - s * 0.04f, cy + s * 0.24f); close()
                    }
                    canvas.drawPath(path, p)
                }
                IconType.ROTATE_LOCK -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.09f
                    val r = s * 0.31f
                    canvas.drawArc(cx - r, cy - r, cx + r, cy + r, 30f, 270f, false, p)
                    p.style = Paint.Style.FILL
                    canvas.drawRoundRect(cx - s * 0.14f, cy - s * 0.04f, cx + s * 0.14f, cy + s * 0.18f, 4f, 4f, p)
                    p.style = Paint.Style.STROKE
                    canvas.drawArc(cx - s * 0.09f, cy - s * 0.18f, cx + s * 0.09f, cy + s * 0.02f, 180f, 180f, false, p)
                }
                IconType.MIRROR -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.085f
                    canvas.drawRoundRect(cx - s * 0.28f, cy - s * 0.25f, cx + s * 0.12f, cy + s * 0.13f, 5f, 5f, p)
                    canvas.drawRoundRect(cx - s * 0.12f, cy - s * 0.09f, cx + s * 0.28f, cy + s * 0.27f, 5f, 5f, p)
                }
                IconType.MOON -> {
                    p.style = Paint.Style.FILL
                    val path = Path().apply {
                        addCircle(cx, cy, s * 0.32f, Path.Direction.CW)
                        val cut = Path().apply { addCircle(cx + s * 0.15f, cy - s * 0.12f, s * 0.26f, Path.Direction.CW) }
                        op(cut, Path.Op.DIFFERENCE)
                    }
                    canvas.drawPath(path, p)
                }
                IconType.SUN -> {
                    p.style = Paint.Style.FILL; canvas.drawCircle(cx, cy, s * 0.18f, p)
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.095f
                    for (a in 0 until 360 step 45) {
                        val rad = Math.toRadians(a.toDouble())
                        canvas.drawLine(
                            cx + (cos(rad) * s * 0.26f).toFloat(), cy + (sin(rad) * s * 0.26f).toFloat(),
                            cx + (cos(rad) * s * 0.39f).toFloat(), cy + (sin(rad) * s * 0.39f).toFloat(), p
                        )
                    }
                }
                IconType.VOLUME -> {
                    p.style = Paint.Style.FILL
                    val path = Path().apply {
                        moveTo(cx - s * 0.30f, cy - s * 0.12f); lineTo(cx - s * 0.14f, cy - s * 0.12f)
                        lineTo(cx + s * 0.04f, cy - s * 0.28f); lineTo(cx + s * 0.04f, cy + s * 0.28f)
                        lineTo(cx - s * 0.14f, cy + s * 0.12f); lineTo(cx - s * 0.30f, cy + s * 0.12f); close()
                    }
                    canvas.drawPath(path, p)
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.09f
                    canvas.drawArc(cx + s * 0.04f, cy - s * 0.18f, cx + s * 0.22f, cy + s * 0.18f, -55f, 110f, false, p)
                    canvas.drawArc(cx + s * 0.04f, cy - s * 0.30f, cx + s * 0.34f, cy + s * 0.30f, -55f, 110f, false, p)
                }
                IconType.FLASH -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.085f
                    val path = Path().apply {
                        moveTo(cx - s * 0.18f, cy - s * 0.32f); lineTo(cx + s * 0.18f, cy - s * 0.32f)
                        lineTo(cx + s * 0.10f, cy - s * 0.10f); lineTo(cx + s * 0.10f, cy + s * 0.34f)
                        lineTo(cx - s * 0.10f, cy + s * 0.34f); lineTo(cx - s * 0.10f, cy - s * 0.10f); close()
                    }
                    canvas.drawPath(path, p)
                    canvas.drawCircle(cx, cy + s * 0.06f, s * 0.04f, p)
                }
                IconType.TIMER -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.085f
                    canvas.drawCircle(cx, cy + s * 0.05f, s * 0.29f, p)
                    canvas.drawLine(cx - s * 0.10f, cy - s * 0.33f, cx + s * 0.10f, cy - s * 0.33f, p)
                    canvas.drawLine(cx, cy + s * 0.05f, cx + s * 0.14f, cy - s * 0.09f, p)
                }
                IconType.CALC -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.08f
                    canvas.drawRoundRect(cx - s * 0.25f, cy - s * 0.31f, cx + s * 0.25f, cy + s * 0.31f, 6f, 6f, p)
                    p.style = Paint.Style.FILL
                    canvas.drawRoundRect(cx - s * 0.15f, cy - s * 0.21f, cx + s * 0.15f, cy - s * 0.07f, 2f, 2f, p)
                    for (r in 0..1) for (c in 0..2) {
                        canvas.drawCircle(cx - s * 0.12f + c * s * 0.12f, cy + s * 0.04f + r * s * 0.13f, s * 0.038f, p)
                    }
                }
                IconType.CAMERA -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.085f
                    canvas.drawRoundRect(cx - s * 0.31f, cy - s * 0.20f, cx + s * 0.31f, cy + s * 0.25f, 7f, 7f, p)
                    canvas.drawCircle(cx, cy + s * 0.025f, s * 0.13f, p)
                    canvas.drawLine(cx - s * 0.10f, cy - s * 0.25f, cx + s * 0.10f, cy - s * 0.25f, p)
                }
            }
        }
    }

    private class LiquidGlassGelDrawable(
        private val radiusPx: Float,
        private val tintPercent: Int,
        private val active: Boolean,
        private val activeColor: Int
    ) : Drawable() {
        private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val rect = RectF()
        private var pressedGlow = 0f

        fun setPressedGlow(g: Float) {
            pressedGlow = g.coerceIn(0f, 1f)
            invalidateSelf()
        }

        override fun getOutline(outline: Outline) {
            val b = bounds
            val r = min(radiusPx, min(b.width(), b.height()) / 2f)
            outline.setRoundRect(b, r)
        }

        override fun draw(canvas: Canvas) {
            rect.set(bounds)
            val r = min(radiusPx, min(rect.width(), rect.height()) / 2f)

            if (active) {
                bodyPaint.shader = LinearGradient(
                    0f, rect.top, 0f, rect.bottom,
                    activeColor, adjustAlpha(activeColor, 215), Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, r, r, bodyPaint)
            } else if (tintPercent > 0 || pressedGlow > 0f) {
                val aTop = (20 + tintPercent * 0.72f + pressedGlow * 45f).roundToInt().coerceIn(18, 160)
                val aBot = (36 + tintPercent * 0.85f + pressedGlow * 25f).roundToInt().coerceIn(28, 175)
                val lum = (30 + pressedGlow * 120f).roundToInt().coerceIn(30, 180)
                bodyPaint.shader = LinearGradient(
                    0f, rect.top, 0f, rect.bottom,
                    Color.argb(aTop, lum, lum + 4, lum + 16),
                    Color.argb(aBot, 16, 18, 26),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, r, r, bodyPaint)
            }

            val inset = 2f
            val innerRect = RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
            val topSheen = ((if (active) 95 else 46) + pressedGlow * 90f).roundToInt().coerceAtMost(210)
            val botSheen = ((if (active) 40 else 24) + pressedGlow * 55f).roundToInt().coerceAtMost(140)
            sheenPaint.shader = LinearGradient(
                0f, innerRect.top, 0f, innerRect.bottom,
                intArrayOf(
                    Color.argb(topSheen, 255, 255, 255),
                    Color.argb((pressedGlow * 35f).roundToInt(), 255, 255, 255),
                    Color.argb(0, 255, 255, 255),
                    Color.argb(botSheen, 255, 255, 255)
                ),
                floatArrayOf(0f, 0.25f, 0.78f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(innerRect, maxOf(1f, r - inset), maxOf(1f, r - inset), sheenPaint)

            rimPaint.strokeWidth = 2.6f + pressedGlow * 1.1f
            val hiRim = ((if (active) 220 else 190) + pressedGlow * 60f).roundToInt().coerceAtMost(255)
            rimPaint.shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                intArrayOf(
                    Color.argb(hiRim, 255, 255, 255),
                    Color.argb(28 + (pressedGlow * 60f).roundToInt(), 255, 255, 255),
                    Color.argb(24 + (pressedGlow * 50f).roundToInt(), 255, 255, 255),
                    Color.argb((140 + pressedGlow * 80f).roundToInt().coerceAtMost(245), 255, 255, 255)
                ),
                floatArrayOf(0f, 0.35f, 0.65f, 1f),
                Shader.TileMode.CLAMP
            )
            val s = 1.3f
            canvas.drawRoundRect(rect.left + s, rect.top + s, rect.right - s, rect.bottom - s, r, r, rimPaint)
        }

        private fun adjustAlpha(c: Int, a: Int) = Color.argb(a, Color.red(c), Color.green(c), Color.blue(c))
        override fun setAlpha(alpha: Int) { bodyPaint.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { bodyPaint.colorFilter = cf }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
