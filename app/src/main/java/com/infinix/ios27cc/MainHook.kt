package com.infinix.ios27cc

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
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

    private var dumpedFields = false

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != "com.android.systemui") return

        val prefs = XSharedPreferences(MODULE_PKG, PREFS_NAME)
        prefs.makeWorldReadable()
        XposedBridge.log("$TAG Aktif di com.android.systemui")

        val ctrlClass = XposedHelpers.findClassIfExists(
            "com.transsion.systemui.controlcenter.ControlCenterController",
            lpparam.classLoader
        )

        if (ctrlClass != null) {
            XposedBridge.log("$TAG Menemukan ControlCenterController")
            XposedBridge.hookAllConstructors(ctrlClass, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    param.thisObject?.let { dumpFieldsOnce(it) }
                }
            })

            for (method in ctrlClass.declaredMethods) {
                val n = method.name.lowercase()
                if (n.contains("qs") || n.contains("view") || n.contains("panel") ||
                    n.contains("attach") || n.contains("init") || n.contains("create")
                ) {
                    XposedBridge.hookMethod(method, object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            param.thisObject?.let { tryInject(it, prefs) }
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
                        if (!listening) return
                        val ctrl = try {
                            XposedHelpers.callMethod(surfaces, "getControlCenterController")
                        } catch (_: Throwable) { null } ?: return
                        dumpFieldsOnce(ctrl)
                        tryInject(ctrl, prefs)
                    }
                })
            } catch (_: Throwable) {}
        }
    }

    private fun dumpFieldsOnce(ctrl: Any) {
        if (dumpedFields) return
        dumpedFields = true
        try {
            val info = ctrl.javaClass.declaredFields.joinToString("\n") { f ->
                f.isAccessible = true
                val v = try { f.get(ctrl)?.javaClass?.name ?: "null" } catch (_: Throwable) { "?" }
                "  - ${f.name} (${f.type.simpleName}) = $v"
            }
            XposedBridge.log("$TAG Fields:\n$info")
        } catch (_: Throwable) {}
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
            if (parent.findViewWithTag<View>(VIEW_TAG) != null) return
            target.visibility = View.GONE
            parent
        } else if (target is ViewGroup) {
            if (target.findViewWithTag<View>(VIEW_TAG) != null) return
            for (i in 0 until target.childCount) target.getChildAt(i).visibility = View.GONE
            target
        } else if (parent != null) {
            if (parent.findViewWithTag<View>(VIEW_TAG) != null) return
            target.visibility = View.GONE
            parent
        } else return

        val view = Ios27ControlCenterView(container.context, tint, radius).apply {
            tag = VIEW_TAG
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        container.addView(view)
        XposedBridge.log("$TAG Terpasang di ${container.javaClass.name}")
    }
}
