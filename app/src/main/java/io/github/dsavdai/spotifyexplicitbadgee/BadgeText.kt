package io.github.dsavdai.spotifyexplicitbadgee

import android.app.Activity
import android.content.ContextWrapper
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ImageSpan
import android.text.style.ReplacementSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.TextView
import kotlin.math.roundToInt

internal const val LABEL = "儿童不宜"
internal const val TARGET = "com.spotify.music"
// Private keyed tag, outside the usual 0x7f app resource range.
private const val STATE = 0x6e450101

internal fun View.entry(): String = try {
    if (id == View.NO_ID || id == 0) "" else resources.getResourceEntryName(id).lowercase()
} catch (_: android.content.res.Resources.NotFoundException) { "" }

internal fun View.isNowPlayingContext(): Boolean {
    var ctx = context
    while (ctx is ContextWrapper) {
        if (ctx is Activity) {
            return ctx.javaClass.name.contains("nowplaying", ignoreCase = true)
        }
        ctx = ctx.baseContext
    }
    return false
}

private class Original(v: TextView) {
    val background = v.background
    val relative = v.isPaddingRelative
    val left = if (relative) v.paddingStart else v.paddingLeft
    val right = if (relative) v.paddingEnd else v.paddingRight
    val top = v.paddingTop
    val bottom = v.paddingBottom
    val colors = v.textColors
    val size = v.textSize
    val font = v.typeface
    val include = v.includeFontPadding
    val gravity = v.gravity
    val scale = v.textScaleX
    val sizes = if (v.autoSizeTextType == TextView.AUTO_SIZE_TEXT_TYPE_UNIFORM)
        v.autoSizeTextAvailableSizes.copyOf() else null
    val side = run {
        val density = v.resources.displayMetrics.density
        val dp = if (v.isNowPlayingContext()) {
            if (size >= 15 * density) 16f else 15f
        } else {
            (size / density * 0.9f).coerceIn(11.5f, 12.5f)
        }
        (dp * density).roundToInt()
    }

    fun applyTo(v: TextView) {
        if (sizes != null && sizes.isNotEmpty()) v.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE)
        v.background = GradientDrawable().apply {
            setColor(0xffb3b3b3.toInt())
            cornerRadius = side / 8f
        }
        v.setPadding(0, 0, 0, 0)
        v.gravity = Gravity.CENTER
        v.includeFontPadding = false
        v.typeface = Typeface.DEFAULT_BOLD
        v.textScaleX = 1f
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, side * 0.76f)
        v.setTextColor(0xff121212.toInt())
    }

    fun restore(v: TextView) {
        v.background = background
        if (relative) v.setPaddingRelative(left, top, right, bottom)
        else v.setPadding(left, top, right, bottom)
        v.gravity = gravity
        v.includeFontPadding = include
        v.typeface = font
        v.textScaleX = scale
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        v.setTextColor(colors)
        if (sizes != null && sizes.isNotEmpty()) {
            v.setAutoSizeTextTypeUniformWithPresetSizes(sizes, TypedValue.COMPLEX_UNIT_PX)
        }
    }
}

internal fun TextView.square(specs: Array<Any?>) {
    val state = getTag(STATE) as? Original ?: return
    val exact = View.MeasureSpec.makeMeasureSpec(state.side, View.MeasureSpec.EXACTLY)
    specs[0] = exact
    specs[1] = exact
}

private fun TextView.inline(input: CharSequence): CharSequence {
    val sp = input as? Spanned
    val density = resources.displayMetrics.density
    var copy: SpannableString? = null
    fun mark(a: Int, b: Int, old: ReplacementSpan? = null) {
        val out = copy ?: SpannableString(input).also { copy = it }
        if (old != null) out.removeSpan(old)
        out.setSpan(BadgeSpan(density), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    if (sp != null) {
        for (span in sp.getSpans(0, sp.length, ReplacementSpan::class.java)) {
            if (span is BadgeSpan) continue
            val a = sp.getSpanStart(span)
            val b = sp.getSpanEnd(span)
            if (a < 0 || b <= a || b - a > 8) continue
            val token = sp.subSequence(a, b).toString().trim()
            val explicit = entry().contains("explicit") ||
                (span as? ImageSpan)?.source?.contains("explicit", true) == true ||
                span.javaClass.simpleName.contains("explicit", true) ||
                (android.os.Build.VERSION.SDK_INT >= 30 &&
                    span.contentDescription?.toString()?.trim() == LABEL)
            if (token == LABEL || (explicit && token in listOf("", "E", "\uFFFC", "x"))) {
                mark(a, b, span)
            }
        }
    }
    // A bare prefix needs an artist field or an isolated style run as evidence.
    if (input.length > LABEL.length && input.startsWith(LABEL) && input[LABEL.length].isWhitespace()) {
        val n = LABEL.length
        val runs = sp?.getSpans(0, n, Any::class.java)
        val isolated = sp != null && runs != null && runs.any {
            sp.getSpanStart(it) == 0 && sp.getSpanEnd(it) == n
        }
        if ((isolated || entry().contains("artist")) &&
            runs?.none { it is ReplacementSpan } != false) mark(0, n)
    }
    return copy ?: input
}

internal fun TextView.convert(input: CharSequence?, fromResource: Boolean): CharSequence? {
    val old = getTag(STATE) as? Original
    val token = input?.takeIf { it.length <= 12 }?.toString()?.trim()
    val badge = token == LABEL || (token == "E" && (fromResource || entry().contains("explicit")))
    if (badge) {
        if (old == null) {
            val state = Original(this)
            setTag(STATE, state)
            try {
                state.applyTo(this)
            } catch (failure: Throwable) {
                state.restore(this)
                setTag(STATE, null)
                throw failure
            }
        }
        return "E"
    }
    if (old != null) {
        old.restore(this)
        setTag(STATE, null)
        requestLayout()
    }
    return if (input != null) inline(input) else null
}
