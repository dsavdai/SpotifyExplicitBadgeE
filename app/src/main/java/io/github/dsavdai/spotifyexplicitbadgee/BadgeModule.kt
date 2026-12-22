package io.github.dsavdai.spotifyexplicitbadgee

import android.app.Application
import android.content.res.Resources
import android.graphics.Canvas
import android.util.Log
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XC_MethodHook.MethodHookParam
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

class BadgeModule : IXposedHookLoadPackage {
    private val tag = "SpotifyExplicitE"
    private val imageTag = 0x6e450102
    private val busy = ThreadLocal<Boolean>()
    private val errors = AtomicInteger()
    // Preserve provenance without matching ordinary song titles named E.
    private val resourceE = String(charArrayOf('E'))

    private fun report(where: String, failure: Throwable) {
        if (errors.incrementAndGet() <= 10) Log.w(tag, where, failure)
    }

    private fun hook(type: Class<*>, name: String, after: Boolean = false,
                     action: (MethodHookParam) -> Unit) {
        try {
            XposedBridge.hookAllMethods(type, name, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (!after) dispatch(param)
                }
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (after && !param.hasThrowable()) dispatch(param)
                }
                private fun dispatch(p: MethodHookParam) {
                    if (busy.get() == true) return
                    busy.set(true)
                    try {
                        action(p)
                    } catch (failure: Throwable) {
                        report(name, failure)
                    } finally {
                        busy.remove()
                    }
                }
            })
        } catch (failure: Throwable) {
            report(name, failure)
        }
    }

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != TARGET) return
        for (name in listOf("getText", "getString")) {
            hook(Resources::class.java, name, after = true) { p ->
                val value = p.result as? CharSequence ?: return@hook
                if (value.length > 12 || value.toString().trim() != LABEL) return@hook
                val res = p.thisObject as Resources
                val id = p.args.firstOrNull() as? Int ?: return@hook
                if (id != 0 && res.getResourcePackageName(id) == TARGET &&
                    res.getResourceEntryName(id).contains("explicit", true)) {
                    p.result = resourceE
                }
            }
        }

        hook(TextView::class.java, "setText") { p ->
            // Intercept the char array and public CharSequence/BufferType overloads.
            // Integer resource overloads and setText(CharSequence) delegate here.
            val view = p.thisObject as TextView
            if (p.args.size == 3 && p.args[0] is CharArray && view !is EditText) {
                val chars = p.args[0] as CharArray
                val start = p.args[1] as Int
                val count = p.args[2] as Int
                if (start < 0 || count < 0 || count > chars.size - start) return@hook
                val token = if (count <= 12) String(chars, start, count) else null
                if (view.convert(token, false) == "E" && token != "E") {
                    p.args[0] = charArrayOf('E')
                    p.args[1] = 0
                    p.args[2] = 1
                }
                return@hook
            }
            if (p.args.size != 2 || p.args[0] is Int) return@hook
            if (view is EditText || p.args[1] == TextView.BufferType.EDITABLE) return@hook
            val input = p.args[0] as? CharSequence
            p.args[0] = view.convert(input, input === resourceE)
        }
        hook(TextView::class.java, "onMeasure") { p ->
            (p.thisObject as TextView).square(p.args)
        }

        hook(Application::class.java, "attach", after = true) { p ->
            val loader = (p.thisObject as Application).classLoader
            try {
                val compat = Class.forName("androidx.appcompat.widget.AppCompatTextView", false, loader)
                hook(compat, "setTextFuture", after = true) { future ->
                    // AppCompat consumes the Future on measure and calls setText.
                    // Never get() the Future or read view.text inside this callback.
                    if (future.args.firstOrNull() != null) (future.thisObject as View).requestLayout()
                }
            } catch (_: ClassNotFoundException) {
                // Optional AndroidX class. Platform setText remains active.
            }
        }

        hook(View::class.java, "setContentDescription", after = true) { p ->
            val view = p.thisObject as View
            val desc = p.args.firstOrNull() as? CharSequence
            if (desc != null && desc.length <= 12 && desc.toString().trim() == LABEL) {
                Log.d(tag, "Explicit description on ${view.javaClass.simpleName}")
            }
            if (view is ImageView && (view.getTag(imageTag) == true || view.isExplicitIcon())) {
                view.setTag(imageTag, if (view.isExplicitIcon()) true else null)
                view.requestLayout()
                view.invalidate()
            }
        }

        hook(ImageView::class.java, "onMeasure") { p ->
            val v = p.thisObject as ImageView
            if (v.drawable == null || !v.isExplicitIcon()) return@hook
            val badgeDp = if (v.isNowPlayingContext()) 16f else 12.5f
            val side = (badgeDp * v.resources.displayMetrics.density).roundToInt()
            for (arg in p.args) {
                val spec = arg as Int
                if (View.MeasureSpec.getMode(spec) == View.MeasureSpec.EXACTLY &&
                    View.MeasureSpec.getSize(spec) > 4 * side) return@hook
            }
            val exact = View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY)
            p.args[0] = exact
            p.args[1] = exact
        }

        // Draw in place. Re-evaluate the live view each frame, never overwrite its drawable.
        hook(ImageView::class.java, "onDraw") { p ->
            val v = p.thisObject as ImageView
            val density = v.resources.displayMetrics.density
            if (v.width > 60 * density || v.height > 28 * density || v.drawable == null) return@hook
            if (!v.isExplicitIcon()) return@hook
            val maxSide = ((if (v.isNowPlayingContext()) 16f else 12.5f) * density).roundToInt()
            val side = minOf(v.width, v.height, maxSide)
            if (side <= 0) return@hook
            val x = (v.width - side) / 2
            val y = (v.height - side) / 2
            BadgeArt(side).apply {
                setBounds(x, y, x + side, y + side)
                draw(p.args[0] as Canvas)
            }
            p.result = null
        }
        Log.i(tag, "Hooks installed in ${lpparam.processName}")
    }

    private fun ImageView.isExplicitIcon(): Boolean {
        val desc = contentDescription?.toString()?.trim()
        return desc == LABEL || contentDescription === resourceE ||
            ((desc.isNullOrEmpty() || desc == "E") && entry().contains("explicit"))
    }
}
