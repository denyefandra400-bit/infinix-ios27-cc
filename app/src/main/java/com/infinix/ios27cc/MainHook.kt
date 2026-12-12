package com.infinix.ios27cc

import android.content.Context
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XSharedPreferences
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

class MainHook : IXposedHookLoadPackage {

    companion object {
        private const val TAG = "[iOS27CC-Infinix]"
        private const val MODULE_PKG = "com.infinix.ios27cc"
        private const val PREFS_NAME = "ios27_cc_prefs"
        private const val VIEW_TAG = "IOS27_LIQUID_GLASS_CC"
    }

    @Volatile private var activeCtrl: Any? = null
    @Volatile private var activeIosView: Ios27ControlCenterView? = null
    @Volatile private var activeRootView: View? = null
    @Volatile private var touchCaptured = false
    @Volatile private var panelOpen = false
    private var hookedRootDispatch = false
    private var dumpedRootLayers = false

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != "com.android.systemui") return

        val prefs = XSharedPreferences(MODULE_PKG, PREFS_NAME)
        prefs.makeWorldReadable()

        // Hook BlurUtils agar SystemUI tetap mempertahankan live blur saat panel terbuka
        val blurUtils = XposedHelpers.findClassIfExists(
            "com.android.systemui.statusbar.BlurUtils",
            lpparam.classLoader
        )
        if (blurUtils != null) {
            try {
                XposedBridge.hookAllMethods(blurUtils, "applyBlur", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (!panelOpen) return
                        if (param.args.size >= 2 && param.args[1] is Int) {
                            val r = param.args[1] as Int
                            if (r < 90) param.args[1] = 95
                        }
                        if (param.args.size >= 3 && param.args[2] is Boolean) {
                            param.args[2] = false
                        }
                    }
                })
            } catch (_: Throwable) {}
        }

        val ctrlClass = XposedHelpers.findClassIfExists(
            "com.transsion.systemui.controlcenter.ControlCenterController",
            lpparam.classLoader
        )
        if (ctrlClass != null) {
            for (method in ctrlClass.declaredMethods) {
                val n = method.name.lowercase()
                if (n.contains("qs") || n.contains("view") || n.contains("panel") ||
                    n.contains("attach") || n.contains("init") || n.contains("create")
                ) {
                    XposedBridge.hookMethod(method, object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            val ctrl = param.thisObject ?: return
                            activeCtrl = ctrl
                            tryInject(ctrl, prefs)
                        }
                    })
                }
            }
        }

        val sysClock = XposedHelpers.findClassIfExists(
            "androidx.slice.SystemClock",
            lpparam.classLoader
        )
        if (sysClock != null) {
            try {
                XposedBridge.hookAllMethods(sysClock, "setListening", object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        if (param.args.size < 2) return
                        val surfaces = param.args[0] ?: return
                        val listening = param.args[1] as? Boolean ?: return
                        val ctrl = try {
                            XposedHelpers.callMethod(surfaces, "getControlCenterController")
                        } catch (_: Throwable) { null } ?: return
                        activeCtrl = ctrl
                        panelOpen = listening
                        if (listening) {
                            tryInject(ctrl, prefs)
                            activeIosView?.post {
                                activeIosView?.refreshStates()
                                activeRootView?.let { applyLiveBlurWindow(it, true) }
                            }
                        } else {
                            touchCaptured = false
                            activeRootView?.post {
                                activeRootView?.let { applyLiveBlurWindow(it, false) }
                            }
                        }
                    }
                })
            } catch (_: Throwable) {}
        }
    }

    private fun tryInject(ctrl: Any, prefs: XSharedPreferences) {
        prefs.reload()
        if (!prefs.getBoolean("module_enabled", true)) return

        val mQS = try { XposedHelpers.getObjectField(ctrl, "mQS") } catch (_: Throwable) { null }
        if (mQS != null) {
            val qsView = try { XposedHelpers.callMethod(mQS, "getView") as? View } catch (_: Throwable) { null }
            if (qsView != null) {
                qsView.post { injectInto(qsView, prefs) }
                return
            }
        }
        try {
            for (f in ctrl.javaClass.declaredFields) {
                f.isAccessible = true
                val obj = f.get(ctrl)
                if (obj is View) {
                    obj.post { injectInto(obj, prefs) }
                    break
                }
            }
        } catch (_: Throwable) {}
    }

    private fun injectInto(target: View, prefs: XSharedPreferences) {
        val tint = prefs.getInt("glass_tint", 35)
        val radius = prefs.getInt("corner_radius", 28)
        val isCompose = target.javaClass.name.contains("ComposeView", ignoreCase = true)
        val parent = target.parent as? ViewGroup

        val container: ViewGroup = if (isCompose && parent != null) {
            target.visibility = View.GONE
            parent
        } else if (target is ViewGroup) {
            for (i in 0 until target.childCount) {
                val c = target.getChildAt(i)
                if (c.tag != VIEW_TAG) c.visibility = View.GONE
            }
            target
        } else if (parent != null) {
            target.visibility = View.GONE
            parent
        } else return

        container.clipChildren = false
        container.clipToPadding = false

        var iosView = container.findViewWithTag<Ios27ControlCenterView>(VIEW_TAG)
        if (iosView == null) {
            iosView = Ios27ControlCenterView(container.context, tint, radius).apply {
                tag = VIEW_TAG
                isClickable = true
                isFocusable = true
                elevation = 120f
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            container.addView(iosView)
        }
        iosView.bringToFront()
        iosView.refreshStates()
        activeIosView = iosView

        val root = container.rootView
        activeRootView = root
        hookRootTouchIfNeeded(root)
        applyLiveBlurWindow(root, panelOpen)
    }

    private fun applyLiveBlurWindow(root: View, enable: Boolean) {
        if (!root.isAttachedToWindow) return
        val wm = root.context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val crossBlur = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try { wm.isCrossWindowBlurEnabled } catch (_: Throwable) { false }
        } else false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val lp = root.layoutParams as? WindowManager.LayoutParams
                if (lp != null) {
                    if (enable) {
                        lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                        lp.blurBehindRadius = 95
                        lp.dimAmount = 0.16f
                    } else {
                        lp.blurBehindRadius = 0
                    }
                    wm.updateViewLayout(root, lp)
                }
            } catch (_: Throwable) {}
        }

        // Atur lapisan scrim gelap / screenshot statis di root agar latar belakang tetap live & bening
        if (root is ViewGroup) {
            if (!dumpedRootLayers && enable) {
                dumpedRootLayers = true
                val layers = (0 until root.childCount).joinToString(", ") { i ->
                    val ch = root.getChildAt(i)
                    "${ch.javaClass.simpleName}(vis=${ch.visibility},a=${ch.alpha})"
                }
                XposedBridge.log("$TAG RootLayers [crossBlur=$crossBlur]: $layers")
            }

            val ios = activeIosView
            for (i in 0 until root.childCount) {
                val ch = root.getChildAt(i)
                if (ios != null && isAncestorOf(ch, ios)) continue
                val name = ch.javaClass.name.lowercase()
                if (name.contains("scrim")) {
                    ch.alpha = if (enable) 0.20f else 1.0f
                } else if (crossBlur && (ch is ImageView || name.contains("blur") || name.contains("backdrop"))) {
                    ch.alpha = if (enable) 0.0f else 1.0f
                }
            }
        }
    }

    private fun isAncestorOf(candidate: View, child: View): Boolean {
        var cur: View? = child
        while (cur != null) {
            if (cur === candidate) return true
            cur = cur.parent as? View
        }
        return false
    }

    private fun hookRootTouchIfNeeded(root: View) {
        if (hookedRootDispatch) return
        hookedRootDispatch = true
        var cls: Class<*>? = root.javaClass
        while (cls != null && cls != Any::class.java) {
            val m = try {
                cls.getDeclaredMethod("dispatchTouchEvent", MotionEvent::class.java)
            } catch (_: Throwable) { null }
            if (m != null) {
                XposedBridge.hookMethod(m, object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (param.thisObject !== activeRootView) return
                        val ev = param.args[0] as? MotionEvent ?: return
                        val iosView = activeIosView ?: return
                        if (!iosView.isAttachedToWindow || !iosView.isShown) return

                        val isListening = try {
                            activeCtrl?.let { XposedHelpers.getBooleanField(it, "mListening") } ?: true
                        } catch (_: Throwable) { true }

                        if (!isListening && !touchCaptured) return
                        if (!isEffectivelyVisible(iosView, root)) return

                        val action = ev.actionMasked
                        if (action == MotionEvent.ACTION_DOWN) {
                            touchCaptured = iosView.isInteractiveTouch(ev.rawX, ev.rawY)
                        }

                        if (touchCaptured) {
                            val rootLoc = IntArray(2)
                            val iosLoc = IntArray(2)
                            root.getLocationOnScreen(rootLoc)
                            iosView.getLocationOnScreen(iosLoc)
                            val copy = MotionEvent.obtain(ev)
                            copy.offsetLocation(
                                (rootLoc[0] - iosLoc[0]).toFloat(),
                                (rootLoc[1] - iosLoc[1]).toFloat()
                            )
                            iosView.dispatchTouchEvent(copy)
                            copy.recycle()
                            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                                touchCaptured = false
                            }
                            param.result = true
                        }
                    }
                })
                break
            }
            cls = cls.superclass
        }
    }

    private fun isEffectivelyVisible(v: View, root: View): Boolean {
        var cur: View? = v
        while (cur != null) {
            if (cur.visibility != View.VISIBLE || cur.alpha < 0.1f) return false
            if (cur === root) break
            cur = cur.parent as? View
        }
        val loc = IntArray(2)
        v.getLocationOnScreen(loc)
        val h = v.resources.displayMetrics.heightPixels
        return loc[1] > -150 && loc[1] < h
    }
}
