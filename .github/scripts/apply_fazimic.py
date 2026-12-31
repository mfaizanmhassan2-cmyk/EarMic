#!/usr/bin/env python3
"""Apply the maintained FaziMic branding and UI patch to the upstream source archive."""
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else "EarMic").resolve()


def edit(rel: str, transform):
    path = ROOT / rel
    if not path.is_file():
        raise SystemExit(f"Required source file not found: {path}")
    original = path.read_text(encoding="utf-8")
    updated = transform(original)
    if updated == original:
        raise SystemExit(f"Patch made no changes to {rel}; source version may have changed")
    path.write_text(updated, encoding="utf-8")


def replace_once(text: str, old: str, new: str, label: str) -> str:
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"Expected exactly one {label} anchor; found {count}")
    return text.replace(old, new, 1)


RGB_AND_ANIMATION = r'''    private fun showRgbDialog() {
        var red = Color.red(accent)
        var green = Color.green(accent)
        var blue = Color.blue(accent)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        val preview = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44))
        }
        fun updatePreview() {
            val color = Color.rgb(red, green, blue)
            preview.background = GradientDrawable().apply {
                setColor(color)
                cornerRadius = dp(14).toFloat()
                setStroke(dp(2), Color.WHITE)
            }
        }
        content.addView(preview)
        fun addChannel(name: String, initial: Int, onValue: (Int) -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(12), 0, 0)
            }
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val value = label("$name: $initial", 14f, Color.WHITE, true).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            line.addView(value)
            row.addView(line)
            val seek = SeekBar(this).apply {
                max = 255
                progress = initial
                progressTintList = ColorStateList.valueOf(accent)
                thumbTintList = ColorStateList.valueOf(accent)
            }
            seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                    value.text = "$name: $progress"
                    onValue(progress)
                    updatePreview()
                }
                override fun onStartTrackingTouch(bar: SeekBar?) = Unit
                override fun onStopTrackingTouch(bar: SeekBar?) = Unit
            })
            row.addView(seek)
            content.addView(row)
        }
        addChannel("Red", red) { red = it }
        addChannel("Green", green) { green = it }
        addChannel("Blue", blue) { blue = it }
        updatePreview()
        AlertDialog.Builder(this)
            .setTitle("Customize RGB color")
            .setMessage("Adjust the red, green and blue channels. The selected color is used for accents, button outlines and the app glow.")
            .setView(content)
            .setPositiveButton("Apply") { _, _ ->
                prefs().edit().putInt("faziAccent", Color.rgb(red, green, blue)).apply()
                recreate()
            }
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Reset") { _, _ ->
                prefs().edit().remove("faziAccent").apply()
                recreate()
            }
            .show()
    }

'''

CUSTOM_VIEWS = r'''    private class GlowBorderView(context: Context, private val accentColor: () -> Int) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(context, 2.2f)
        }
        // Keep drawing hardware-accelerated; avoid a full-screen software shadow layer.
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val inset = dp(context, 14f)
            val color = accentColor()
            paint.color = color
            val half = paint.strokeWidth / 2f
            val rect = RectF(inset + half, inset + half, width - inset - half, height - inset - half)
            canvas.drawRoundRect(rect, dp(context, 24f), dp(context, 24f), paint)
        }
        companion object {
            private fun dp(context: Context, value: Float) = value * context.resources.displayMetrics.density
        }
    }

    private class AnimatedEqualizerView(context: Context, private val accentColor: () -> Int,\n        private val animationsEnabled: () -> Boolean) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val count = BAR_COUNT
            val gap = width * 0.012f
            val barWidth = ((width - gap * (count - 1)) / count).coerceAtLeast(1f)
            val phase = if (animationsEnabled())\n                (System.nanoTime() % 2_400_000_000L).toFloat() / 2_400_000_000f else 0f
            val mid = height / 2f
            val maxHalf = height * 0.42f
            paint.color = accentColor()
            for (i in 0 until count) {
                val wave = (sin(i * 0.57 + phase * PI * 2.0) + 1.0) / 2.0
                val secondary = (sin(i * 0.21 - phase * PI * 3.0) + 1.0) / 2.0
                val half = (height * (0.12 + 0.72 * (wave * 0.68 + secondary * 0.32))).toFloat()
                    .coerceAtMost(maxHalf)
                val left = i * (barWidth + gap)
                rect.set(left, mid - half, left + barWidth, mid + half)
                canvas.drawRoundRect(rect, barWidth / 2f, barWidth / 2f, paint)
            }
            // Cap decorative redraws at 30 fps to reduce CPU and battery use.\n            if (isShown && animationsEnabled()) postInvalidateDelayed(33)
        }
        companion object { private const val BAR_COUNT = 30 }
    }

'''


def patch_main(s: str) -> str:
    if "showRgbDialog()" in s or "AnimatedEqualizerView" in s:
        raise SystemExit("MainActivity already contains FaziMic customization")
    s = replace_once(s, "import android.content.ClipData\n", "import android.content.ClipData\nimport android.content.Context\n", "Context import")
    s = replace_once(s, "import android.graphics.Color\n", "import android.graphics.Color\nimport android.graphics.Canvas\n", "Canvas import")
    s = replace_once(s, "import android.graphics.Paint\n", "import android.graphics.Paint\nimport android.graphics.RectF\n", "RectF import")
    s = replace_once(s, "import android.view.Gravity\n", "import android.view.Gravity\nimport android.widget.FrameLayout\n", "FrameLayout import")
    s = replace_once(s, "import android.widget.TextView\n", "import android.widget.TextView\nimport kotlin.math.PI\nimport kotlin.math.sin\n", "math imports")
    s = replace_once(s, "    private val accent = Color.rgb(59, 130, 246)\n", "    private val accent: Int\n        get() = prefs().getInt(\"faziAccent\", Color.rgb(59, 130, 246))\n", "accent property")
    s = replace_once(s, "    private fun prefs() = getSharedPreferences(\"settings\", MODE_PRIVATE)\n\n", "    private fun prefs() = getSharedPreferences(\"settings\", MODE_PRIVATE)\n\n" + RGB_AND_ANIMATION, "RGB dialog insertion")
    s = replace_once(s, "    private fun tr(s: String) = L.t(this, s)\n", "    private fun tr(s: String) = L.t(this, s)\n\n" + CUSTOM_VIEWS, "custom drawing views insertion")
    s = s.replace("EarMic", "FaziMic")
    s = s.replace('"mic3"', '"fazimic_main"')
    s = s.replace('background = shape(Color.TRANSPARENT, dp(26), Color.DKGRAY)', 'background = shape(Color.TRANSPARENT, dp(26), accent)')
    s = replace_once(s, "        root.addView(header)\n", """        root.addView(header)
        val equalizer = AnimatedEqualizerView(this, { accent }) {\n            prefs().getBoolean("faziAnimation", true) &&\n                Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f\n        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)).apply {
                topMargin = dp(14)
            }
            background = shape(card, dp(16), accent)
            contentDescription = "Animated equalizer decoration; visual only"
        }
        root.addView(equalizer)
        val animationSwitch = Switch(this).apply {\n            text = "Smooth animations"\n            textSize = 15f\n            setTextColor(Color.WHITE)\n            isChecked = prefs().getBoolean("faziAnimation", true)\n            setPadding(0, dp(10), 0, dp(4))\n            setOnCheckedChangeListener { _, enabled ->\n                prefs().edit().putBoolean("faziAnimation", enabled).apply()\n                equalizer.invalidate()\n            }\n        }\n        root.addView(animationSwitch)\n        root.addView(button("Customize RGB colors") { showRgbDialog() })
""", "equalizer UI insertion")
    s = s.replace("https://github.com/ashes-remain/FaziMic/releases", "https://github.com/mfaizanmhassan2-cmyk/EarMic/releases")
    s = s.replace("https://github.com/ashes-remain/EarMic/releases", "https://github.com/mfaizanmhassan2-cmyk/EarMic/releases")
    s = s.replace("    }\n\n\n    private fun label", "    }\n\n    private fun label")
    s = replace_once(s, "        setContentView(ScrollView(this).apply { setBackgroundColor(bg); addView(root) })\n", """        val scroller = ScrollView(this).apply { setBackgroundColor(bg); addView(root) }
        val shell = FrameLayout(this).apply {
            addView(scroller, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(GlowBorderView(this@MainActivity) { accent }, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        setContentView(shell)
""", "glow border host insertion")
    return s


edit("app/src/main/java/com/example/earmic/MainActivity.kt", patch_main)
for rel in [
    "app/src/main/java/com/example/earmic/MicService.kt",
    "app/src/main/java/com/example/earmic/MicTile.kt",
    "app/src/main/java/com/example/earmic/L.kt",
]:
    edit(rel, lambda s: s.replace("EarMic", "FaziMic").replace('"mic3"', '"fazimic_main"'))
edit("app/src/main/java/com/example/earmic/Devices.kt", lambda s: s.replace("Should this connecting device start EarMic?", "Should this connecting device start FaziMic?"))
edit("app/src/main/AndroidManifest.xml", lambda s: s.replace('android:label="EarMic"', 'android:label="FaziMic"'))

def patch_gradle(s: str) -> str:
    s = replace_once(s, 'versionCode = 1619', 'versionCode = 1620', 'version code')
    return replace_once(s, 'versionName = "2.10"', 'versionName = "2.11"', 'version name')

edit("app/build.gradle.kts", patch_gradle)
print("FaziMic source patch applied successfully")