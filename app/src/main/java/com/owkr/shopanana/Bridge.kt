package com.owkr.shopanana

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.VibrationEffect
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.webkit.JavascriptInterface
import android.webkit.WebView

/** Everything the page can ask the phone to do. Exposed to JS as `Shop`. */
class Bridge(private val ctx: Context, private val web: WebView) {

    @Volatile var insetTop = 0f
    @Volatile var insetBottom = 0f

    private val prefs = ctx.getSharedPreferences("shopanana", Context.MODE_PRIVATE)
    private val vibrator = (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator

    @JavascriptInterface fun insets(): String = "$insetTop,$insetBottom"

    // the list is saved here as well as in the page, so clearing WebView data never loses it
    @JavascriptInterface fun load(): String = prefs.getString("list", "") ?: ""
    @JavascriptInterface fun save(json: String) { prefs.edit().putString("list", json).apply() }

    @JavascriptInterface fun copy(text: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Shopping list", text))
    }

    @JavascriptInterface fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        web.post { ctx.startActivity(Intent.createChooser(send, "Share list").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Named haptics, built from Pixel's haptic primitives where the phone supports them. */
    @JavascriptInterface fun haptic(kind: String) {
        web.post {
            fun comp(vararg p: Triple<Int, Float, Int>): Boolean {
                val ids = p.map { it.first }.toIntArray()
                if (!vibrator.areAllPrimitivesSupported(*ids)) return false
                val b = VibrationEffect.startComposition()
                p.forEach { b.addPrimitive(it.first, it.second, it.third) }
                vibrator.vibrate(b.compose())
                return true
            }
            val ok = when (kind) {
                "check" -> comp(Triple(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.8f, 0),
                                Triple(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.5f, 40))
                "uncheck" -> comp(Triple(VibrationEffect.Composition.PRIMITIVE_TICK, 0.6f, 0))
                "tick" -> comp(Triple(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.7f, 0))
                "delete" -> comp(Triple(VibrationEffect.Composition.PRIMITIVE_THUD, 0.7f, 0))
                "add" -> comp(Triple(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.6f, 0),
                              Triple(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.8f, 30))
                "shred" -> comp(*Array(8) { Triple(VibrationEffect.Composition.PRIMITIVE_TICK, 1f, if (it == 0) 0 else 45) })
                "tada" -> comp(Triple(VibrationEffect.Composition.PRIMITIVE_SPIN, 0.8f, 0),
                               Triple(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f, 60))
                else -> false
            }
            if (!ok) {
                web.performHapticFeedback(
                    when (kind) {
                        "uncheck", "tick" -> HapticFeedbackConstants.CLOCK_TICK
                        "delete" -> HapticFeedbackConstants.REJECT
                        else -> HapticFeedbackConstants.CONFIRM
                    }
                )
            }
        }
    }
}
