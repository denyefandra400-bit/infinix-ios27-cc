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
import android.nfc.NfcAdapter
import android.os.BatteryManager
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.text.TextUtils
import android.util.TypedValue
import android.view.*
import android.view.animation.OvershootInterpolator
import android.widget.*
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
    private var currentPage = 0
    private val interactiveViews = mutableListOf<View>()

    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val cam = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val btMgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val telMgr = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    private val subMgr = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
    private val notifMgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    private val batMgr = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    private val pwrMgr = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val mediaMgr = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager

    private lateinit var sim1Text: TextView
    private lateinit var sim2Row: LinearLayout
    private lateinit var sim2Text: TextView
    private lateinit var batteryText: TextView
    private lateinit var topSilentIc: IconView
    private lateinit var topRotIc: IconView
    private lateinit var topHeadsetIc: IconView

    private lateinit var page1: LinearLayout
    private lateinit var page2: LinearLayout
    private lateinit var page3: LinearLayout
    private val navIcons = mutableListOf<IconView>()

    // Page 1 widgets
    private lateinit var airBtn: View
    private lateinit var shareBtn: View
    private lateinit var wifiBtn: View
    private lateinit var miniDataBtn: View
    private lateinit var miniBtBtn: View
    private lateinit var miniHotspotBtn: View
    private lateinit var miniVpnBtn: View
    private lateinit var rotBtn: View
    private lateinit var silentBtn: View
    private lateinit var focusBtn: LinearLayout
    private lateinit var focusLabel: TextView
    private lateinit var flashBtn: View
    private lateinit var batSaverBtn: View
    private lateinit var p1MediaArt: ImageView
    private lateinit var p1MediaTitle: TextView
    private lateinit var p1MediaArtist: TextView
    private lateinit var p1PlayIc: IconView
    private var p1BrightUpdate: (() -> Unit)? = null
    private var p1VolUpdate: (() -> Unit)? = null

    // Page 2 widgets
    private lateinit var p2MediaArt: ImageView
    private lateinit var p2MediaTitle: TextView
    private lateinit var p2MediaArtist: TextView
    private lateinit var p2PlayIc: IconView
    private lateinit var p2Seek: SeekBar
    private lateinit var p2TimeElapsed: TextView
    private lateinit var p2TimeLeft: TextView
    private lateinit var p2VolSeek: SeekBar
    private lateinit var p2OutText: TextView
    private var p2DurationMs = 0L

    // Page 3 widgets
    private lateinit var p3AirPill: LinearLayout
    private lateinit var p3AirSub: TextView
    private lateinit var p3WifiTile: LinearLayout
    private lateinit var p3WifiSub: TextView
    private lateinit var p3ShareTile: LinearLayout
    private lateinit var p3DataTile: LinearLayout
    private lateinit var p3DataSub: TextView
    private lateinit var p3BtTile: LinearLayout
    private lateinit var p3BtSub: TextView
    private lateinit var p3HotspotPill: LinearLayout
    private lateinit var p3VpnPill: LinearLayout
    private lateinit var p3NfcPill: LinearLayout
    private lateinit var p3NfcSub: TextView

    private val ticker = object : Runnable {
        override fun run() {
            if (isShown && currentPage == 1) updateMediaInfo()
            postDelayed(this, 1000)
        }
    }

    init {
        orientation = VERTICAL
        setPadding(dp(16), dp(32), dp(8), dp(22))
        clipChildren = false; clipToPadding = false
        isClickable = true

        buildHeaderAndStatus()
        addSpacer(12)

        val bodyRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }

        val pageStack = FrameLayout(context).apply {
            clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        page1 = buildPage1Main()
        page2 = buildPage2Media().apply { visibility = View.GONE }
        page3 = buildPage3Connectivity().apply { visibility = View.GONE }
        pageStack.addView(page1); pageStack.addView(page2); pageStack.addView(page3)

        val rail = buildRightNavRail()
        bodyRow.addView(pageStack)
        bodyRow.addView(rail)
        addView(bodyRow)

        try {
            cam.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    flashOn = enabled
                    post { updateGelState(flashBtn, enabled, Color.WHITE, Color.parseColor("#FF9F0A"), Color.WHITE, true) }
                }
            }, null)
        } catch (_: Throwable) {}

        refreshStates()
        postDelayed(ticker, 1000)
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

    private fun switchPage(idx: Int) {
        currentPage = idx.coerceIn(0, 2)
        val pages = listOf(page1, page2, page3)
        pages.forEachIndexed { i, p ->
            if (i == currentPage) {
                p.alpha = 0f; p.scaleX = 0.96f; p.scaleY = 0.96f
                p.visibility = View.VISIBLE
                p.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200)
                    .setInterpolator(OvershootInterpolator(1.2f)).start()
            } else {
                p.visibility = View.GONE
            }
        }
        navIcons.forEachIndexed { i, ic ->
            ic.setIconColor(if (i == currentPage) Color.WHITE else Color.argb(100, 255, 255, 255))
        }
        refreshStates()
    }

    fun refreshStates() {
        updateSimAndBattery()
        val air = isAirplaneOn()
        val wifiOn = isWifiOn()
        val btOn = isBtOn()
        val dataOn = isDataOn()
        val rotLock = !isAutoRotateOn()
        val silentOn = isSilentOn()
        val dndOn = isDndOn()
        val saverOn = isPowerSaverOn()
        val nfcOn = isNfcOn()

        // Page 1
        updateGelState(airBtn, air, Color.parseColor("#FF9F0A"), Color.WHITE, Color.WHITE, false)
        updateGelState(wifiBtn, wifiOn, Color.parseColor("#0A84FF"), Color.WHITE, Color.WHITE, false)
        updateGelState(miniDataBtn, dataOn, Color.parseColor("#30D158"), Color.WHITE, Color.WHITE, false)
        updateGelState(miniBtBtn, btOn, Color.parseColor("#0A84FF"), Color.WHITE, Color.WHITE, false)
        updateGelState(rotBtn, rotLock, Color.WHITE, Color.parseColor("#FF3B30"), Color.WHITE, false)
        updateGelState(silentBtn, silentOn, Color.WHITE, Color.parseColor("#FF3B30"), Color.WHITE, false)
        updateGelState(focusBtn, dndOn, Color.parseColor("#5E5CE6"), Color.WHITE, Color.WHITE, false)
        focusLabel.text = if (dndOn) "Fokus Aktif" else "Fokus"
        updateGelState(flashBtn, flashOn, Color.WHITE, Color.parseColor("#FF9F0A"), Color.WHITE, false)
        updateGelState(batSaverBtn, saverOn, Color.WHITE, Color.parseColor("#FF9F0A"), Color.WHITE, false)
        p1BrightUpdate?.invoke()
        p1VolUpdate?.invoke()

        // Page 3
        updateGelState(p3AirPill, air, Color.parseColor("#FF9F0A"), Color.WHITE, Color.WHITE, false)
        p3AirSub.text = if (air) "Aktif" else "Mati"
        updateGelState(p3WifiTile, wifiOn, Color.parseColor("#0A84FF"), Color.WHITE, Color.WHITE, false)
        p3WifiSub.text = if (wifiOn) "Terhubung" else "Mati"
        updateGelState(p3DataTile, dataOn, Color.parseColor("#30D158"), Color.WHITE, Color.WHITE, false)
        p3DataSub.text = if (dataOn) "Aktif" else "Mati"
        updateGelState(p3BtTile, btOn, Color.parseColor("#0A84FF"), Color.WHITE, Color.WHITE, false)
        p3BtSub.text = if (btOn) "Aktif" else "Mati"
        updateGelState(p3NfcPill, nfcOn, Color.parseColor("#0A84FF"), Color.WHITE, Color.WHITE, false)
        p3NfcSub.text = if (nfcOn) "Aktif" else "Mati"

        topSilentIc.visibility = if (silentOn) View.VISIBLE else View.GONE
        topRotIc.visibility = if (rotLock) View.VISIBLE else View.GONE
        updateMediaInfo()
    }

    private fun buildHeaderAndStatus() {
        val topBar = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(12), 0)
            clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val addBtn = gelIconCircle(IconType.PLUS, 34, 99f) { openIntent(Settings.ACTION_SETTINGS) }
        val spacer = View(context).apply { layoutParams = LayoutParams(0, 1, 1f) }
        val pwrBtn = gelIconCircle(IconType.POWER, 34, 99f) { openIntent(Settings.ACTION_DEVICE_INFO_SETTINGS) }
        topBar.addView(addBtn); topBar.addView(spacer); topBar.addView(pwrBtn)
        addView(topBar)

        val statusGrid = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.TOP
            setPadding(dp(8), dp(12), dp(14), dp(2))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val leftSims = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        val sim1Row = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        sim1Row.addView(IconView(context, IconType.SIGNAL, Color.WHITE).apply {
            layoutParams = LayoutParams(dp(16), dp(11)).apply { marginEnd = dp(6) }
        })
        sim1Row.addView(badgeBox("1"))
        sim1Text = TextView(context).apply {
            text = "Infinix"; setTextColor(Color.WHITE); textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        sim1Row.addView(sim1Text)

        sim2Row = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(3), 0, 0)
        }
        sim2Row.addView(IconView(context, IconType.SIGNAL, Color.WHITE).apply {
            layoutParams = LayoutParams(dp(16), dp(11)).apply { marginEnd = dp(6) }
        })
        sim2Row.addView(badgeBox("2"))
        sim2Text = TextView(context).apply {
            text = "SIM 2"; setTextColor(Color.WHITE); textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        sim2Row.addView(sim2Text)
        leftSims.addView(sim1Row); leftSims.addView(sim2Row)

        val rightStat = LinearLayout(context).apply {
            orientation = VERTICAL; gravity = Gravity.END
        }
        val batRow = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        topSilentIc = IconView(context, IconType.SILENT_BELL, Color.WHITE).apply {
            layoutParams = LayoutParams(dp(14), dp(14)).apply { marginEnd = dp(5) }
        }
        topRotIc = IconView(context, IconType.ROTATE_LOCK, Color.WHITE).apply {
            layoutParams = LayoutParams(dp(14), dp(14)).apply { marginEnd = dp(6) }
        }
        batteryText = TextView(context).apply {
            text = "100%"; setTextColor(Color.WHITE); textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(0, 0, dp(5), 0)
        }
        val batIc = IconView(context, IconType.BATTERY, Color.WHITE).apply {
            layoutParams = LayoutParams(dp(23), dp(12))
        }
        batRow.addView(topSilentIc); batRow.addView(topRotIc); batRow.addView(batteryText); batRow.addView(batIc)

        topHeadsetIc = IconView(context, IconType.HEADSET, Color.WHITE).apply {
            layoutParams = LayoutParams(dp(14), dp(14)).apply { topMargin = dp(4) }
        }
        rightStat.addView(batRow); rightStat.addView(topHeadsetIc)

        statusGrid.addView(leftSims); statusGrid.addView(rightStat)
        addView(statusGrid)
    }

    private fun badgeBox(num: String) = TextView(context).apply {
        text = num; textSize = 9.5f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD
        background = GradientDrawable().apply {
            cornerRadius = dpF(3f)
            setStroke(dp(1), Color.argb(190, 255, 255, 255))
        }
        layoutParams = LayoutParams(dp(14), dp(14)).apply { marginEnd = dp(5) }
    }

    private fun buildRightNavRail(): LinearLayout {
        val rail = LinearLayout(context).apply {
            orientation = VERTICAL; gravity = Gravity.CENTER
            setPadding(dp(6), dp(24), 0, 0)
            layoutParams = LayoutParams(dp(22), LayoutParams.WRAP_CONTENT)
        }
        val types = listOf(IconType.HEART, IconType.MUSIC_NOTE, IconType.WAVE_ANTENNA)
        types.forEachIndexed { idx, t ->
            val wrap = FrameLayout(context).apply {
                layoutParams = LayoutParams(dp(22), dp(34))
                setPadding(dp(4), dp(10), dp(4), dp(10))
            }
            val ic = IconView(context, t, if (idx == 0) Color.WHITE else Color.argb(100, 255, 255, 255)).apply {
                layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            }
            navIcons.add(ic); wrap.addView(ic)
            attachGelTap(wrap) { switchPage(idx) }
            rail.addView(wrap)
        }
        return rail
    }

    private fun buildPage1Main(): LinearLayout {
        val p = LinearLayout(context).apply {
            orientation = VERTICAL; clipChildren = false; clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        }
        val cardR = dpF(30f)

        // Row 1: Connectivity 2x2(+mini 2x2) + Now Playing
        val r1 = LinearLayout(context).apply {
            orientation = HORIZONTAL; clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(164))
        }
        val connCard = LinearLayout(context).apply {
            orientation = VERTICAL; clipChildren = false; clipToPadding = false
            background = LiquidGlassGelDrawable(cardR, glassTintPercent, false, 0)
            setPadding(dp(13), dp(13), dp(13), dp(13))
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(7) }
        }
        attachGelTap(connCard) { switchPage(2) }

        val cTop = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER; clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        airBtn = gelIconCircle(IconType.AIRPLANE, 54, 99f) { toggleAirplane() }
        shareBtn = gelIconCircle(IconType.AIRDROP, 54, 99f) { openIntent("android.settings.NEARBY_SHARING_SETTINGS", Settings.ACTION_WIRELESS_SETTINGS) }
        cTop.addView(airBtn); cTop.addView(View(context).apply { layoutParams = LayoutParams(0, 1, 1f) }); cTop.addView(shareBtn)

        val cBot = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER; clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        wifiBtn = gelIconCircle(IconType.WIFI, 54, 99f) { toggleWifi() }

        val miniGrid = LinearLayout(context).apply {
            orientation = VERTICAL; gravity = Gravity.CENTER
            clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(dp(56), dp(56))
        }
        val mTop = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER }
        miniDataBtn = gelIconCircle(IconType.SIGNAL, 25, 99f) { toggleData() }
        miniBtBtn = gelIconCircle(IconType.BLUETOOTH, 25, 99f) { toggleBluetooth() }
        mTop.addView(miniDataBtn); mTop.addView(View(context).apply { layoutParams = LayoutParams(dp(5), 1) }); mTop.addView(miniBtBtn)
        val mBot = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, dp(5), 0, 0) }
        miniHotspotBtn = gelIconCircle(IconType.HOTSPOT, 25, 99f) { openIntent("android.settings.TETHER_SETTINGS", Settings.ACTION_WIRELESS_SETTINGS) }
        miniVpnBtn = gelIconCircle(IconType.VPN, 25, 99f) { openIntent(Settings.ACTION_VPN_SETTINGS) }
        mBot.addView(miniHotspotBtn); mBot.addView(View(context).apply { layoutParams = LayoutParams(dp(5), 1) }); mBot.addView(miniVpnBtn)
        miniGrid.addView(mTop); miniGrid.addView(mBot)

        cBot.addView(wifiBtn); cBot.addView(View(context).apply { layoutParams = LayoutParams(0, 1, 1f) }); cBot.addView(miniGrid)
        connCard.addView(cTop); connCard.addView(cBot)

        // Now Playing Card (Page 1)
        val mediaCard = LinearLayout(context).apply {
            orientation = VERTICAL; clipChildren = false; clipToPadding = false
            background = LiquidGlassGelDrawable(cardR, glassTintPercent, false, 0)
            setPadding(dp(14), dp(14), dp(14), dp(12))
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(7) }
        }
        attachGelTap(mediaCard) { switchPage(1) }

        val mTopRow = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(48))
        }
        val thumbWrap = FrameLayout(context).apply {
            background = LiquidGlassGelDrawable(dpF(12f), 20, false, 0)
            clipToOutline = true
            layoutParams = LayoutParams(dp(46), dp(46))
        }
        p1MediaArt = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        thumbWrap.addView(p1MediaArt)
        val headBadge = FrameLayout(context).apply {
            background = LiquidGlassGelDrawable(dpF(99f), 30, false, 0)
            layoutParams = LayoutParams(dp(34), dp(34))
        }
        headBadge.addView(IconView(context, IconType.HEADSET, Color.WHITE).apply {
            layoutParams = FrameLayout.LayoutParams(dp(17), dp(17), Gravity.CENTER)
        })
        mTopRow.addView(thumbWrap); mTopRow.addView(View(context).apply { layoutParams = LayoutParams(0, 1, 1f) }); mTopRow.addView(headBadge)

        p1MediaTitle = TextView(context).apply {
            text = "Now Playing"; setTextColor(Color.WHITE); textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(10), 0, 0)
        }
        p1MediaArtist = TextView(context).apply {
            text = "Audio"; setTextColor(Color.argb(180, 255, 255, 255)); textSize = 12f
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(1), 0, dp(8))
        }
        val mBtns = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER; clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val prev1 = flatIconBtn(IconType.PREV) { sendMediaAction(0) }
        val play1Wrap = FrameLayout(context).apply {
            layoutParams = LayoutParams(dp(40), dp(30)); setPadding(dp(8), dp(3), dp(8), dp(3))
            p1PlayIc = IconView(context, IconType.PLAY, Color.WHITE).apply {
                layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            }
            addView(p1PlayIc); attachGelTap(this) { sendMediaAction(1) }
        }
        val next1 = flatIconBtn(IconType.NEXT) { sendMediaAction(2) }
        mBtns.addView(prev1); mBtns.addView(play1Wrap); mBtns.addView(next1)

        mediaCard.addView(mTopRow); mediaCard.addView(p1MediaTitle); mediaCard.addView(p1MediaArtist); mediaCard.addView(mBtns)
        r1.addView(connCard); r1.addView(mediaCard)
        p.addView(r1)
        p.addView(View(context).apply { layoutParams = LayoutParams(1, dp(14)) })

        // Row 2 & 3: Rotate + Silent + Focus (left) | Brightness + Volume (right)
        val r2 = LinearLayout(context).apply {
            orientation = HORIZONTAL; clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(152))
        }
        val leftHalf = LinearLayout(context).apply {
            orientation = VERTICAL; clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(7) }
        }
        val twoCircles = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER; clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        rotBtn = gelIconCircle(IconType.ROTATE_LOCK, 66, 99f) { toggleAutoRotate() }
        silentBtn = gelIconCircle(IconType.SILENT_BELL, 66, 99f) { toggleSilent() }
        twoCircles.addView(rotBtn); twoCircles.addView(View(context).apply { layoutParams = LayoutParams(0, 1, 1f) }); twoCircles.addView(silentBtn)

        focusBtn = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
            background = LiquidGlassGelDrawable(dpF(99f), glassTintPercent, false, 0)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(66)).apply { topMargin = dp(14) }
        }
        val moonBg = FrameLayout(context).apply {
            background = LiquidGlassGelDrawable(dpF(99f), 25, false, 0)
            layoutParams = LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(12) }
        }
        moonBg.addView(IconView(context, IconType.MOON, Color.WHITE).apply {
            layoutParams = FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER)
        })
        focusLabel = TextView(context).apply {
            text = "Fokus"; setTextColor(Color.WHITE); textSize = 14.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        focusBtn.addView(moonBg); focusBtn.addView(focusLabel)
        attachGelTap(focusBtn) { toggleDnd() }
        leftHalf.addView(twoCircles); leftHalf.addView(focusBtn)

        val rightSliders = LinearLayout(context).apply {
            orientation = HORIZONTAL; clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(7) }
        }
        val bRes = createGelVerticalSlider(IconType.SUN, Color.argb(235, 255, 255, 255), { getBright() }, { setBright(it) })
        p1BrightUpdate = bRes.second
        val vRes = createGelVerticalSlider(IconType.HEADSET, Color.parseColor("#18B8FF"), { getVol() }, { setVol(it) })
        p1VolUpdate = vRes.second
        rightSliders.addView(bRes.first.apply { layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(7) } })
        rightSliders.addView(vRes.first.apply { layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(7) } })
        r2.addView(leftHalf); r2.addView(rightSliders)
        p.addView(r2)
        p.addView(View(context).apply { layoutParams = LayoutParams(1, dp(14)) })

        // Row 4: 4 Circles
        val r4 = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER; clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(68))
        }
        flashBtn = gelIconCircle(IconType.FLASH, 66, 99f) { toggleFlash() }
        val timerBtn = gelIconCircle(IconType.TIMER, 66, 99f) { openClockTimer() }
        val calcBtn = gelIconCircle(IconType.CALC, 66, 99f) { openAppByCategory(Intent.CATEGORY_APP_CALCULATOR, "calculator") }
        val camBtn = gelIconCircle(IconType.CAMERA, 66, 99f) { openIntent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA) }
        val gap = { View(context).apply { layoutParams = LayoutParams(0, 1, 1f) } }
        r4.addView(flashBtn); r4.addView(gap()); r4.addView(timerBtn); r4.addView(gap()); r4.addView(calcBtn); r4.addView(gap()); r4.addView(camBtn)
        p.addView(r4)
        p.addView(View(context).apply { layoutParams = LayoutParams(1, dp(14)) })

        // Row 5: 3 Circles + 1 spacer
        val r5 = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER; clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(68))
        }
        val mirrorBtn = gelIconCircle(IconType.MIRROR, 66, 99f) { openIntent("android.settings.CAST_SETTINGS") }
        val qrBtn = gelIconCircle(IconType.QR, 66, 99f) { openIntent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA) }
        batSaverBtn = gelIconCircle(IconType.BAT_SAVER, 66, 99f) { togglePowerSaver() }
        val emptySlot = View(context).apply { layoutParams = LayoutParams(dp(66), dp(66)) }
        r5.addView(mirrorBtn); r5.addView(gap()); r5.addView(qrBtn); r5.addView(gap()); r5.addView(batSaverBtn); r5.addView(gap()); r5.addView(emptySlot)
        p.addView(r5)
        return p
    }

    private fun buildPage2Media(): LinearLayout {
        val p = LinearLayout(context).apply {
            orientation = VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false; clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        }
        val card = LinearLayout(context).apply {
            orientation = VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            background = LiquidGlassGelDrawable(dpF(34f), glassTintPercent, false, 0)
            setPadding(dp(22), dp(22), dp(22), dp(20))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val artWrap = FrameLayout(context).apply {
            background = LiquidGlassGelDrawable(dpF(22f), 20, false, 0)
            clipToOutline = true
            layoutParams = LayoutParams(dp(215), dp(215))
        }
        p2MediaArt = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        artWrap.addView(p2MediaArt)
        card.addView(artWrap)

        p2MediaTitle = TextView(context).apply {
            text = "Now Playing"; setTextColor(Color.WHITE); textSize = 17f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(18), 0, 0)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        p2MediaArtist = TextView(context).apply {
            text = "Audio"; setTextColor(Color.argb(190, 255, 255, 255)); textSize = 14f
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(2), 0, dp(10))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        card.addView(p2MediaTitle); card.addView(p2MediaArtist)

        p2Seek = SeekBar(context).apply {
            max = 1000
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, v: Int, fromUser: Boolean) {}
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    if (p2DurationMs > 0 && sb != null) {
                        activeMedia()?.transportControls?.seekTo((sb.progress / 1000f * p2DurationMs).toLong())
                    }
                }
            })
        }
        interactiveViews.add(p2Seek)
        card.addView(p2Seek)

        val timeRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        p2TimeElapsed = TextView(context).apply { text = "0:00"; setTextColor(Color.argb(190, 255, 255, 255)); textSize = 11.5f; layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f) }
        p2TimeLeft = TextView(context).apply { text = "-0:00"; setTextColor(Color.argb(190, 255, 255, 255)); textSize = 11.5f }
        timeRow.addView(p2TimeElapsed); timeRow.addView(p2TimeLeft)
        card.addView(timeRow)

        val ctrlRow = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(14))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val p2Prev = FrameLayout(context).apply {
            layoutParams = LayoutParams(dp(56), dp(46)); setPadding(dp(12), dp(8), dp(12), dp(8))
            addView(IconView(context, IconType.PREV, Color.WHITE).apply { layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT) })
            attachGelTap(this) { sendMediaAction(0) }
        }
        val p2Play = FrameLayout(context).apply {
            layoutParams = LayoutParams(dp(64), dp(52)); setPadding(dp(12), dp(6), dp(12), dp(6))
            p2PlayIc = IconView(context, IconType.PLAY, Color.WHITE).apply { layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT) }
            addView(p2PlayIc); attachGelTap(this) { sendMediaAction(1) }
        }
        val p2Next = FrameLayout(context).apply {
            layoutParams = LayoutParams(dp(56), dp(46)); setPadding(dp(12), dp(8), dp(12), dp(8))
            addView(IconView(context, IconType.NEXT, Color.WHITE).apply { layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT) })
            attachGelTap(this) { sendMediaAction(2) }
        }
        ctrlRow.addView(p2Prev); ctrlRow.addView(p2Play); ctrlRow.addView(p2Next)
        card.addView(ctrlRow)

        val volRow = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        p2VolSeek = SeekBar(context).apply {
            max = 100; progress = (getVol() * 100).roundToInt()
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, v: Int, fromUser: Boolean) {
                    if (fromUser) setVol(v / 100f)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        interactiveViews.add(p2VolSeek)
        volRow.addView(IconView(context, IconType.VOLUME, Color.argb(180, 255, 255, 255)).apply {
            layoutParams = LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(6) }
        })
        volRow.addView(p2VolSeek)
        card.addView(volRow)

        val outBadge = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER
            background = LiquidGlassGelDrawable(dpF(99f), 25, false, 0)
            setPadding(dp(18), dp(8), dp(18), dp(8))
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) }
        }
        outBadge.addView(IconView(context, IconType.HEADSET, Color.WHITE).apply {
            layoutParams = LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(8) }
        })
        p2OutText = TextView(context).apply {
            text = "Audio Perangkat"; setTextColor(Color.WHITE); textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        outBadge.addView(p2OutText)
        attachGelTap(outBadge) { openIntent(Settings.ACTION_SOUND_SETTINGS) }
        card.addView(outBadge)

        p.addView(card)

        val castPill = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER
            background = LiquidGlassGelDrawable(dpF(99f), glassTintPercent, false, 0)
            setPadding(dp(18), dp(10), dp(18), dp(10))
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16) }
        }
        castPill.addView(IconView(context, IconType.MIRROR, Color.WHITE).apply {
            layoutParams = LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(10) }
        })
        castPill.addView(TextView(context).apply {
            text = "Kontrol Speaker & TV Lain"; setTextColor(Color.WHITE); textSize = 12.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        })
        attachGelTap(castPill) { openIntent("android.settings.CAST_SETTINGS") }
        p.addView(castPill)
        return p
    }

    private fun buildPage3Connectivity(): LinearLayout {
        val p = LinearLayout(context).apply {
            orientation = VERTICAL; clipChildren = false; clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        }

        val airRes = wideConnPill(IconType.AIRPLANE, "Mode Pesawat", "Mati") { toggleAirplane() }
        p3AirPill = airRes.first; p3AirSub = airRes.second
        p.addView(p3AirPill)
        p.addView(View(context).apply { layoutParams = LayoutParams(1, dp(14)) })

        val rowA = LinearLayout(context).apply {
            orientation = HORIZONTAL; clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(142))
        }
        val wifiRes = squareConnTile(IconType.WIFI, "Wi-Fi", "Mati") { toggleWifi() }
        p3WifiTile = wifiRes.first; p3WifiSub = wifiRes.second
        val shareRes = squareConnTile(IconType.AIRDROP, "Quick Share", "Siap") {
            openIntent("android.settings.NEARBY_SHARING_SETTINGS", Settings.ACTION_WIRELESS_SETTINGS)
        }
        p3ShareTile = shareRes.first
        rowA.addView(p3WifiTile.apply { layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(7) } })
        rowA.addView(p3ShareTile.apply { layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(7) } })
        p.addView(rowA)
        p.addView(View(context).apply { layoutParams = LayoutParams(1, dp(14)) })

        val rowB = LinearLayout(context).apply {
            orientation = HORIZONTAL; clipChildren = false; clipToPadding = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(142))
        }
        val dataRes = squareConnTile(IconType.SIGNAL, "Data Seluler", "Mati") { toggleData() }
        p3DataTile = dataRes.first; p3DataSub = dataRes.second
        val btRes = squareConnTile(IconType.BLUETOOTH, "Bluetooth", "Mati") { toggleBluetooth() }
        p3BtTile = btRes.first; p3BtSub = btRes.second
        rowB.addView(p3DataTile.apply { layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(7) } })
        rowB.addView(p3BtTile.apply { layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(7) } })
        p.addView(rowB)
        p.addView(View(context).apply { layoutParams = LayoutParams(1, dp(14)) })

        val hotRes = wideConnPill(IconType.HOTSPOT, "Hotspot Pribadi", "Pengaturan") {
            openIntent("android.settings.TETHER_SETTINGS", Settings.ACTION_WIRELESS_SETTINGS)
        }
        p3HotspotPill = hotRes.first
        p.addView(p3HotspotPill)
        p.addView(View(context).apply { layoutParams = LayoutParams(1, dp(12)) })

        val vpnRes = wideConnPill(IconType.VPN, "VPN", "Pengaturan") { openIntent(Settings.ACTION_VPN_SETTINGS) }
        p3VpnPill = vpnRes.first
        p.addView(p3VpnPill)
        p.addView(View(context).apply { layoutParams = LayoutParams(1, dp(12)) })

        val nfcRes = wideConnPill(IconType.NFC, "NFC", "Mati") { openIntent(Settings.ACTION_NFC_SETTINGS) }
        p3NfcPill = nfcRes.first; p3NfcSub = nfcRes.second
        p.addView(p3NfcPill)

        return p
    }

    private fun wideConnPill(icType: IconType, title: String, sub: String, onClick: () -> Unit): Pair<LinearLayout, TextView> {
        val pill = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = LiquidGlassGelDrawable(dpF(99f), glassTintPercent, false, 0)
            setPadding(dp(16), dp(12), dp(18), dp(12))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(68))
        }
        val circle = FrameLayout(context).apply {
            background = LiquidGlassGelDrawable(dpF(99f), 25, false, 0)
            layoutParams = LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(14) }
        }
        circle.addView(IconView(context, icType, Color.WHITE).apply {
            layoutParams = FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER)
        })
        val texts = LinearLayout(context).apply { orientation = VERTICAL }
        val t1 = TextView(context).apply {
            text = title; setTextColor(Color.WHITE); textSize = 14.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        val t2 = TextView(context).apply {
            text = sub; setTextColor(Color.argb(185, 255, 255, 255)); textSize = 12.5f
        }
        texts.addView(t1); texts.addView(t2)
        pill.addView(circle); pill.addView(texts)
        attachGelTap(pill, onClick)
        return Pair(pill, t2)
    }

    private fun squareConnTile(icType: IconType, title: String, sub: String, onClick: () -> Unit): Pair<LinearLayout, TextView> {
        val tile = LinearLayout(context).apply {
            orientation = VERTICAL; gravity = Gravity.BOTTOM or Gravity.START
            background = LiquidGlassGelDrawable(dpF(30f), glassTintPercent, false, 0)
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        val circle = FrameLayout(context).apply {
            background = LiquidGlassGelDrawable(dpF(99f), 25, false, 0)
            layoutParams = LayoutParams(dp(44), dp(44))
        }
        circle.addView(IconView(context, icType, Color.WHITE).apply {
            layoutParams = FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER)
        })
        val spacer = View(context).apply { layoutParams = LayoutParams(1, 0, 1f) }
        val t1 = TextView(context).apply {
            text = title; setTextColor(Color.WHITE); textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        val t2 = TextView(context).apply {
            text = sub; setTextColor(Color.argb(185, 255, 255, 255)); textSize = 12f
        }
        tile.addView(circle); tile.addView(spacer); tile.addView(t1); tile.addView(t2)
        attachGelTap(tile, onClick)
        return Pair(tile, t2)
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
                setColor(Color.argb(242, 252, 253, 255))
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
            if (iconType == IconType.SUN) {
                iconView.setIconColor(if (prog > 0.25f) Color.argb(220, 45, 48, 56) else Color.WHITE)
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
        val icSize = (sizeDp * 0.44f).roundToInt()
        val ic = IconView(context, type, Color.WHITE).apply {
            layoutParams = FrameLayout.LayoutParams(dp(icSize), dp(icSize), Gravity.CENTER)
        }
        box.addView(ic)
        attachGelTap(box, onClick)
        return box
    }

    private fun flatIconBtn(type: IconType, onClick: () -> Unit): FrameLayout {
        val box = FrameLayout(context).apply {
            layoutParams = LayoutParams(dp(38), dp(30))
            setPadding(dp(8), dp(4), dp(8), dp(4))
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
                    v.pivotX = v.width / 2f; v.pivotY = v.height / 2f
                    (v.background as? LiquidGlassGelDrawable)?.setPressedGlow(1f)
                    v.animate().cancel()
                    v.animate().scaleX(1.13f).scaleY(1.09f).setDuration(110)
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

    private fun updateGelState(view: View, active: Boolean, activeColor: Int, activeIconCol: Int, offIconCol: Int, isPill: Boolean) {
        val r = if (view === p3WifiTile || view === p3ShareTile || view === p3DataTile || view === p3BtTile) dpF(30f) else dpF(99f)
        if (view === p3WifiTile || view === p3ShareTile || view === p3DataTile || view === p3BtTile ||
            view === p3AirPill || view === p3VpnPill || view === p3NfcPill || view === p3HotspotPill) {
            val circle = (view as ViewGroup).getChildAt(0)
            circle.background = LiquidGlassGelDrawable(dpF(99f), 25, active, activeColor)
            val ic = (circle as? ViewGroup)?.getChildAt(0) as? IconView
            ic?.setIconColor(if (active) activeIconCol else offIconCol)
            return
        }
        view.background = LiquidGlassGelDrawable(r, glassTintPercent, active, activeColor)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val c = view.getChildAt(i)
                if (c is IconView) c.setIconColor(if (active) activeIconCol else offIconCol)
                if (c is TextView) c.setTextColor(if (active) activeIconCol else offIconCol)
            }
        }
    }

    @Suppress("MissingPermission")
    private fun updateSimAndBattery() {
        val cap = try { batMgr?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100 } catch (_: Throwable) { 100 }
        batteryText.text = "$cap%"
        try {
            val subs = subMgr?.activeSubscriptionInfoList
            if (!subs.isNullOrEmpty()) {
                sim1Text.text = subs[0].carrierName?.toString()?.ifBlank { "SIM 1" } ?: "SIM 1"
                if (subs.size > 1) {
                    sim2Row.visibility = View.VISIBLE
                    sim2Text.text = subs[1].carrierName?.toString()?.ifBlank { "SIM 2" } ?: "SIM 2"
                } else {
                    sim2Row.visibility = View.GONE
                }
            } else {
                val op = telMgr?.networkOperatorName?.ifBlank { "Infinix" } ?: "Infinix"
                sim1Text.text = op
                sim2Row.visibility = View.GONE
            }
        } catch (_: Throwable) {}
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
        val ok = try { if (adp == null) false else if (adp.isEnabled) adp.disable() else adp.enable() } catch (_: Throwable) { false }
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

    private fun isAirplaneOn() = try { Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1 } catch (_: Throwable) { false }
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

    private fun isSilentOn() = try { audio.ringerMode != AudioManager.RINGER_MODE_NORMAL } catch (_: Throwable) { false }
    private fun toggleSilent() {
        try {
            audio.ringerMode = if (isSilentOn()) AudioManager.RINGER_MODE_NORMAL else AudioManager.RINGER_MODE_VIBRATE
            refreshStates()
        } catch (_: Throwable) { openIntent(Settings.ACTION_SOUND_SETTINGS) }
    }

    private fun isDndOn() = try {
        (notifMgr?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL) != NotificationManager.INTERRUPTION_FILTER_ALL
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
            updateGelState(flashBtn, flashOn, Color.WHITE, Color.parseColor("#FF9F0A"), Color.WHITE, false)
        } catch (_: Throwable) {}
    }

    private fun isAutoRotateOn() = try { Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1 } catch (_: Throwable) { false }
    private fun toggleAutoRotate() {
        try {
            Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (isAutoRotateOn()) 0 else 1)
            refreshStates()
        } catch (_: Throwable) { openIntent(Settings.ACTION_DISPLAY_SETTINGS) }
    }

    private fun isPowerSaverOn() = try { pwrMgr?.isPowerSaveMode == true } catch (_: Throwable) { false }
    private fun togglePowerSaver() {
        var ok = false
        try {
            pwrMgr?.let {
                it.javaClass.getMethod("setPowerSaveModeEnabled", Boolean::class.javaPrimitiveType).invoke(it, !isPowerSaverOn())
                ok = true
            }
        } catch (_: Throwable) {}
        if (!ok) openIntent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
        postDelayed({ refreshStates() }, 250)
    }

    private fun isNfcOn() = try { NfcAdapter.getDefaultAdapter(context)?.isEnabled == true } catch (_: Throwable) { false }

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

    private fun activeMedia(): MediaController? = try { mediaMgr?.getActiveSessions(null)?.firstOrNull() } catch (_: Throwable) { null }

    private fun updateMediaInfo() {
        val c = activeMedia()
        if (c == null) {
            p1MediaTitle.text = "Now Playing"; p1MediaArtist.text = "Audio"; p1MediaArt.setImageDrawable(null); p1PlayIc.setType(IconType.PLAY)
            p2MediaTitle.text = "Now Playing"; p2MediaArtist.text = "Tidak Ada Media"; p2MediaArt.setImageDrawable(null); p2PlayIc.setType(IconType.PLAY)
            p2DurationMs = 0L; p2Seek.progress = 0; p2TimeElapsed.text = "0:00"; p2TimeLeft.text = "-0:00"
            return
        }
        val meta = c.metadata
        val t = meta?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Playing Media"
        val a = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "Audio"
        val bmp = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val artDrw = bmp?.let { BitmapDrawable(resources, it) }
        val playing = c.playbackState?.state == PlaybackState.STATE_PLAYING

        p1MediaTitle.text = t; p1MediaArtist.text = a; p1MediaArt.setImageDrawable(artDrw)
        p1PlayIc.setType(if (playing) IconType.PAUSE else IconType.PLAY)
        p2MediaTitle.text = t; p2MediaArtist.text = a; p2MediaArt.setImageDrawable(artDrw)
        p2PlayIc.setType(if (playing) IconType.PAUSE else IconType.PLAY)

        p2DurationMs = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val pos = c.playbackState?.position ?: 0L
        if (p2DurationMs > 0) {
            p2Seek.progress = ((pos.toFloat() / p2DurationMs.toFloat()) * 1000f).roundToInt().coerceIn(0, 1000)
            p2TimeElapsed.text = fmtTime(pos)
            p2TimeLeft.text = "-${fmtTime((p2DurationMs - pos).coerceAtLeast(0L))}"
        }
        p2VolSeek.progress = (getVol() * 100).roundToInt()
    }

    private fun fmtTime(ms: Long): String {
        val sec = (ms / 1000).coerceAtLeast(0)
        return "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}"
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
        try { context.startActivity(Intent(AlarmClock.ACTION_SET_TIMER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: Throwable) { openAppByCategory(Intent.CATEGORY_DEFAULT, "deskclock") }
    }

    private fun openAppByCategory(cat: String, pkgKeyword: String) {
        try { context.startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, cat).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: Throwable) {}
        try {
            val pm = context.packageManager
            val match = pm.getInstalledApplications(0).firstOrNull { it.packageName.contains(pkgKeyword, true) }
            match?.let { pm.getLaunchIntentForPackage(it.packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { i -> context.startActivity(i) } }
        } catch (_: Throwable) {}
    }

    private fun openIntent(action: String, fallback: String? = null) {
        try { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: Throwable) { if (fallback != null) openIntent(fallback) }
    }

    private fun addSpacer(hDp: Int) = addView(View(context).apply { layoutParams = LayoutParams(1, dp(hDp)) })
    private fun dp(v: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).roundToInt()
    private fun dpF(v: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    enum class IconType {
        PLUS, POWER, SIGNAL, BATTERY, HEADSET, HEART, MUSIC_NOTE, WAVE_ANTENNA,
        AIRPLANE, AIRDROP, WIFI, BLUETOOTH, HOTSPOT, VPN, NFC,
        SILENT_BELL, ROTATE_LOCK, MOON, SUN, VOLUME,
        FLASH, TIMER, CALC, CAMERA, MIRROR, QR, BAT_SAVER,
        PREV, PLAY, PAUSE, NEXT
    }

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
                        val bh = h * (0.28f + i * 0.22f)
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
                IconType.HEADSET -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.10f
                    canvas.drawArc(cx - s * 0.30f, cy - s * 0.30f, cx + s * 0.30f, cy + s * 0.24f, 180f, 180f, false, p)
                    p.style = Paint.Style.FILL
                    canvas.drawRoundRect(cx - s * 0.36f, cy - s * 0.04f, cx - s * 0.18f, cy + s * 0.28f, 5f, 5f, p)
                    canvas.drawRoundRect(cx + s * 0.18f, cy - s * 0.04f, cx + s * 0.36f, cy + s * 0.28f, 5f, 5f, p)
                }
                IconType.HEART -> {
                    p.style = Paint.Style.FILL
                    val path = Path().apply {
                        moveTo(cx, cy + s * 0.34f)
                        cubicTo(cx - s * 0.48f, cy + s * 0.04f, cx - s * 0.38f, cy - s * 0.36f, cx, cy - s * 0.12f)
                        cubicTo(cx + s * 0.38f, cy - s * 0.36f, cx + s * 0.48f, cy + s * 0.04f, cx, cy + s * 0.34f)
                    }
                    canvas.drawPath(path, p)
                }
                IconType.MUSIC_NOTE -> {
                    p.style = Paint.Style.FILL
                    canvas.drawCircle(cx - s * 0.14f, cy + s * 0.22f, s * 0.11f, p)
                    canvas.drawCircle(cx + s * 0.18f, cy + s * 0.16f, s * 0.11f, p)
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.09f
                    canvas.drawLine(cx - s * 0.05f, cy + s * 0.22f, cx - s * 0.05f, cy - s * 0.24f, p)
                    canvas.drawLine(cx + s * 0.27f, cy + s * 0.16f, cx + s * 0.27f, cy - s * 0.30f, p)
                    canvas.drawLine(cx - s * 0.05f, cy - s * 0.24f, cx + s * 0.27f, cy - s * 0.30f, p)
                }
                IconType.WAVE_ANTENNA -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.09f
                    canvas.drawArc(cx - s * 0.22f, cy - s * 0.22f, cx + s * 0.22f, cy + s * 0.22f, -45f, 90f, false, p)
                    canvas.drawArc(cx - s * 0.22f, cy - s * 0.22f, cx + s * 0.22f, cy + s * 0.22f, 135f, 90f, false, p)
                    p.style = Paint.Style.FILL
                    canvas.drawCircle(cx, cy - s * 0.04f, s * 0.07f, p)
                    p.style = Paint.Style.STROKE
                    canvas.drawLine(cx, cy, cx, cy + s * 0.32f, p)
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
                IconType.AIRDROP -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.085f
                    for (i in 1..3) {
                        val r = s * (0.11f * i)
                        canvas.drawArc(cx - r, cy - r, cx + r, cy + r, 130f, 280f, false, p)
                    }
                    p.style = Paint.Style.FILL
                    canvas.drawCircle(cx, cy, s * 0.06f, p)
                }
                IconType.WIFI -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.105f
                    for (i in 1..3) {
                        val r = s * (0.165f * i)
                        canvas.drawArc(cx - r, cy + s * 0.18f - r, cx + r, cy + s * 0.18f + r, -135f, 90f, false, p)
                    }
                    p.style = Paint.Style.FILL; canvas.drawCircle(cx, cy + s * 0.24f, s * 0.075f, p)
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
                IconType.HOTSPOT -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.09f
                    canvas.drawCircle(cx - s * 0.12f, cy, s * 0.14f, p)
                    canvas.drawCircle(cx + s * 0.12f, cy, s * 0.14f, p)
                }
                IconType.VPN -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.085f
                    canvas.drawCircle(cx, cy, s * 0.30f, p)
                    canvas.drawOval(cx - s * 0.14f, cy - s * 0.30f, cx + s * 0.14f, cy + s * 0.30f, p)
                    canvas.drawLine(cx - s * 0.30f, cy, cx + s * 0.30f, cy, p)
                }
                IconType.NFC -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.095f
                    val path = Path().apply {
                        moveTo(cx - s * 0.16f, cy + s * 0.24f); lineTo(cx - s * 0.16f, cy - s * 0.24f)
                        lineTo(cx + s * 0.16f, cy + s * 0.24f); lineTo(cx + s * 0.16f, cy - s * 0.24f)
                    }
                    canvas.drawPath(path, p)
                }
                IconType.SILENT_BELL -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.085f
                    canvas.drawArc(cx - s * 0.22f, cy - s * 0.26f, cx + s * 0.22f, cy + s * 0.14f, 180f, 180f, false, p)
                    canvas.drawLine(cx - s * 0.22f, cy - s * 0.06f, cx - s * 0.28f, cy + s * 0.18f, p)
                    canvas.drawLine(cx + s * 0.22f, cy - s * 0.06f, cx + s * 0.28f, cy + s * 0.18f, p)
                    canvas.drawLine(cx - s * 0.28f, cy + s * 0.18f, cx + s * 0.28f, cy + s * 0.18f, p)
                    canvas.drawLine(cx - s * 0.30f, cy - s * 0.26f, cx + s * 0.30f, cy + s * 0.30f, p)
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
                    canvas.drawArc(cx + s * 0.04f, cy - s * 0.24f, cx + s * 0.28f, cy + s * 0.24f, -55f, 110f, false, p)
                }
                IconType.FLASH -> {
                    p.style = Paint.Style.FILL
                    val path = Path().apply {
                        moveTo(cx - s * 0.16f, cy - s * 0.32f); lineTo(cx + s * 0.16f, cy - s * 0.32f)
                        lineTo(cx + s * 0.09f, cy - s * 0.10f); lineTo(cx + s * 0.09f, cy + s * 0.34f)
                        lineTo(cx - s * 0.09f, cy + s * 0.34f); lineTo(cx - s * 0.09f, cy - s * 0.10f); close()
                    }
                    canvas.drawPath(path, p)
                }
                IconType.TIMER -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.085f
                    canvas.drawCircle(cx, cy + s * 0.05f, s * 0.29f, p)
                    canvas.drawLine(cx - s * 0.10f, cy - s * 0.33f, cx + s * 0.10f, cy - s * 0.33f, p)
                    canvas.drawLine(cx, cy + s * 0.05f, cx + s * 0.14f, cy - s * 0.09f, p)
                }
                IconType.CALC -> {
                    p.style = Paint.Style.FILL
                    canvas.drawRoundRect(cx - s * 0.24f, cy - s * 0.32f, cx + s * 0.24f, cy + s * 0.32f, 8f, 8f, p)
                    p.color = Color.argb(180, 20, 22, 30)
                    canvas.drawRoundRect(cx - s * 0.15f, cy - s * 0.22f, cx + s * 0.15f, cy - s * 0.08f, 3f, 3f, p)
                    for (r in 0..1) for (c in 0..2) canvas.drawCircle(cx - s * 0.11f + c * s * 0.11f, cy + s * 0.04f + r * s * 0.13f, s * 0.038f, p)
                }
                IconType.CAMERA -> {
                    p.style = Paint.Style.FILL
                    canvas.drawRoundRect(cx - s * 0.32f, cy - s * 0.18f, cx + s * 0.32f, cy + s * 0.25f, 9f, 9f, p)
                    canvas.drawRoundRect(cx - s * 0.12f, cy - s * 0.26f, cx + s * 0.12f, cy - s * 0.15f, 4f, 4f, p)
                    p.color = Color.argb(190, 20, 22, 30)
                    canvas.drawCircle(cx, cy + s * 0.035f, s * 0.13f, p)
                }
                IconType.MIRROR -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.085f
                    canvas.drawRoundRect(cx - s * 0.28f, cy - s * 0.25f, cx + s * 0.12f, cy + s * 0.13f, 5f, 5f, p)
                    canvas.drawRoundRect(cx - s * 0.12f, cy - s * 0.09f, cx + s * 0.28f, cy + s * 0.27f, 5f, 5f, p)
                }
                IconType.QR -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.085f
                    canvas.drawRoundRect(cx - s * 0.28f, cy - s * 0.28f, cx - s * 0.06f, cy - s * 0.06f, 3f, 3f, p)
                    canvas.drawRoundRect(cx + s * 0.06f, cy - s * 0.28f, cx + s * 0.28f, cy - s * 0.06f, 3f, 3f, p)
                    canvas.drawRoundRect(cx - s * 0.28f, cy + s * 0.06f, cx - s * 0.06f, cy + s * 0.28f, 3f, 3f, p)
                    p.style = Paint.Style.FILL
                    canvas.drawRect(cx + s * 0.08f, cy + s * 0.08f, cx + s * 0.26f, cy + s * 0.26f, p)
                }
                IconType.BAT_SAVER -> {
                    p.style = Paint.Style.FILL
                    canvas.drawRoundRect(cx - s * 0.22f, cy - s * 0.22f, cx + s * 0.22f, cy + s * 0.30f, 8f, 8f, p)
                    canvas.drawRoundRect(cx - s * 0.09f, cy - s * 0.30f, cx + s * 0.09f, cy - s * 0.20f, 3f, 3f, p)
                    p.color = Color.argb(200, 20, 22, 30)
                    val bolt = Path().apply {
                        moveTo(cx + s * 0.03f, cy - s * 0.12f); lineTo(cx - s * 0.09f, cy + s * 0.04f)
                        lineTo(cx, cy + s * 0.04f); lineTo(cx - s * 0.03f, cy + s * 0.20f)
                        lineTo(cx + s * 0.09f, cy + s * 0.01f); lineTo(cx, cy + s * 0.01f); close()
                    }
                    canvas.drawPath(bolt, p)
                }
                IconType.PLAY -> {
                    p.style = Paint.Style.FILL
                    val path = Path().apply { moveTo(cx - s * 0.22f, cy - s * 0.30f); lineTo(cx + s * 0.30f, cy); lineTo(cx - s * 0.22f, cy + s * 0.30f); close() }
                    canvas.drawPath(path, p)
                }
                IconType.PAUSE -> {
                    p.style = Paint.Style.FILL
                    canvas.drawRoundRect(cx - s * 0.24f, cy - s * 0.28f, cx - s * 0.06f, cy + s * 0.28f, 4f, 4f, p)
                    canvas.drawRoundRect(cx + s * 0.06f, cy - s * 0.28f, cx + s * 0.24f, cy + s * 0.28f, 4f, 4f, p)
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
                    activeColor, adjustAlpha(activeColor, 225), Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, r, r, bodyPaint)
            } else if (tintPercent > 0 || pressedGlow > 0f) {
                // Bening seperti kristal kaca Apple (alpha sangat ringan agar latar belakang blur tetap hidup)
                val aTop = (16 + tintPercent * 0.45f + pressedGlow * 40f).roundToInt().coerceIn(14, 110)
                val aBot = (26 + tintPercent * 0.55f + pressedGlow * 25f).roundToInt().coerceIn(20, 125)
                val lum = (255).let { (48 + pressedGlow * 130f).roundToInt().coerceIn(48, 210) }
                bodyPaint.shader = LinearGradient(
                    0f, rect.top, 0f, rect.bottom,
                    Color.argb(aTop, lum, lum + 2, lum + 8),
                    Color.argb(aBot, 22, 24, 32),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, r, r, bodyPaint)
            }

            val inset = 2f
            val innerRect = RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
            val topSheen = ((if (active) 75 else 38) + pressedGlow * 85f).roundToInt().coerceAtMost(195)
            val botSheen = ((if (active) 30 else 20) + pressedGlow * 50f).roundToInt().coerceAtMost(130)
            sheenPaint.shader = LinearGradient(
                0f, innerRect.top, 0f, innerRect.bottom,
                intArrayOf(
                    Color.argb(topSheen, 255, 255, 255),
                    Color.argb(0, 255, 255, 255),
                    Color.argb(0, 255, 255, 255),
                    Color.argb(botSheen, 255, 255, 255)
                ),
                floatArrayOf(0f, 0.22f, 0.80f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(innerRect, maxOf(1f, r - inset), maxOf(1f, r - inset), sheenPaint)

            rimPaint.strokeWidth = 2.4f + pressedGlow * 1.0f
            val hiRim = ((if (active) 230 else 200) + pressedGlow * 55f).roundToInt().coerceAtMost(255)
            rimPaint.shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                intArrayOf(
                    Color.argb(hiRim, 255, 255, 255),
                    Color.argb(30 + (pressedGlow * 55f).roundToInt(), 255, 255, 255),
                    Color.argb(26 + (pressedGlow * 50f).roundToInt(), 255, 255, 255),
                    Color.argb((150 + pressedGlow * 80f).roundToInt().coerceAtMost(245), 255, 255, 255)
                ),
                floatArrayOf(0f, 0.35f, 0.65f, 1f),
                Shader.TileMode.CLAMP
            )
            val s = 1.2f
            canvas.drawRoundRect(rect.left + s, rect.top + s, rect.right - s, rect.bottom - s, r, r, rimPaint)
        }

        private fun adjustAlpha(c: Int, a: Int) = Color.argb(a, Color.red(c), Color.green(c), Color.blue(c))
        override fun setAlpha(alpha: Int) { bodyPaint.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { bodyPaint.colorFilter = cf }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
